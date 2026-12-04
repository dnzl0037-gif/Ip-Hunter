package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.accessibility.AirplaneAccessibilityService
import com.example.accessibility.ToggleResult
import com.example.data.HuntSettings
import com.example.data.SettingsRepository
import com.example.domain.IpPattern
import com.example.engine.AttemptLogEntry
import com.example.engine.AttemptOutcome
import com.example.engine.HuntPhase
import com.example.engine.HuntStateHolder
import com.example.engine.HuntStatus
import com.example.network.CellularIpReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class IpHunterService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var huntJob: Job? = null
    private var elapsedTickerJob: Job? = null
    private var partialWakeLock: PowerManager.WakeLock? = null
    @Suppress("DEPRECATION")
    private var screenWakeLock: PowerManager.WakeLock? = null

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var ipReader: CellularIpReader
    private lateinit var notificationManager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(applicationContext)
        ipReader = CellularIpReader(applicationContext)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannels()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startHuntLoop()
            ACTION_STOP -> stopHuntLoop()
            ACTION_DISMISS_ALARM -> {
                MatchAlertPlayer.stop(applicationContext)
                notificationManager.cancel(NOTIF_ID_MATCH)
                HuntStateHolder.dismissMatchBanner()
                if (huntJob?.isActive != true) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun startHuntLoop() {
        if (huntJob?.isActive == true) return

        // Stop any prior alarm before starting a new hunt
        MatchAlertPlayer.stop(applicationContext)
        notificationManager.cancel(NOTIF_ID_MATCH)

        val notification = buildStatusNotification(
            attempt = 0,
            currentIp = ipReader.readCellularIpv4(),
            phase = "Starting…",
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIF_ID_STATUS,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIF_ID_STATUS, notification)
        }

        acquireWakeLocks()

        val huntStartElapsed = SystemClock.elapsedRealtime()
        HuntStateHolder.update {
            it.copy(
                status = HuntStatus.RUNNING,
                phase = HuntPhase.IDLE,
                attemptCount = 0,
                failedCycles = 0,
                consecutiveToggleFailures = 0,
                currentIp = ipReader.readCellularIpv4(),
                matchedIp = null,
                alarmActive = false,
                startTimeElapsedMs = huntStartElapsed,
                elapsedMs = 0L,
                errorMessage = null,
                phaseDetail = "Initializing hunt…",
            )
        }

        elapsedTickerJob?.cancel()
        elapsedTickerJob = serviceScope.launch {
            while (isActive) {
                delay(1000L)
                val nowElapsed = SystemClock.elapsedRealtime() - huntStartElapsed
                HuntStateHolder.update { current ->
                    if (current.status == HuntStatus.RUNNING) {
                        current.copy(elapsedMs = nowElapsed)
                    } else {
                        current
                    }
                }
            }
        }

        huntJob = serviceScope.launch {
            var lastTileOverride = ""
            try {
                while (isActive) {
                    val settings = settingsRepository.getSnapshot()
                    lastTileOverride = settings.tileLabelOverride

                    val pattern = IpPattern.parseOrNull(settings.targetPattern)
                    if (pattern == null) {
                        failWithError("Invalid target pattern: ${settings.targetPattern}")
                        break
                    }

                    val service = AirplaneAccessibilityService.instance
                    if (service == null) {
                        failWithError("Accessibility Service is disconnected. Enable it in Setup.")
                        break
                    }

                    val nextAttempt = HuntStateHolder.state.value.attemptCount + 1
                    val cycleStartElapsed = SystemClock.elapsedRealtime()

                    HuntStateHolder.update {
                        it.copy(
                            attemptCount = nextAttempt,
                            phase = HuntPhase.TURNING_AIRPLANE_ON,
                            phaseDetail = "Toggling Airplane Mode ON…",
                        )
                    }
                    updateStatusNotification(
                        attempt = nextAttempt,
                        currentIp = HuntStateHolder.state.value.currentIp,
                        phase = "Airplane ON…"
                    )

                    // Step 1: Turn Airplane Mode ON (retries up to 3 times internally)
                    val onResult = service.setAirplaneMode(
                        desiredOn = true,
                        tileLabelOverride = settings.tileLabelOverride,
                        maxAttempts = 3,
                    )

                    if (onResult is ToggleResult.Failure) {
                        val shouldStop = handleToggleFailure(
                            attempt = nextAttempt,
                            reason = onResult.reason,
                            service = service,
                            tileOverride = settings.tileLabelOverride,
                        )
                        if (shouldStop) break
                        applyCycleCapDelay(cycleStartElapsed, settings.pauseBetweenCyclesSec)
                        continue
                    }

                    // Step 2: Hold Airplane Mode ON
                    HuntStateHolder.update {
                        it.copy(
                            phase = HuntPhase.HOLDING_AIRPLANE_ON,
                            currentIp = null,
                            phaseDetail = "Holding Airplane Mode ON (${settings.airplaneOnDurationSec}s)…",
                        )
                    }
                    updateStatusNotification(
                        attempt = nextAttempt,
                        currentIp = null,
                        phase = "Airplane ON (${settings.airplaneOnDurationSec}s)"
                    )
                    delay(settings.airplaneOnDurationSec * 1000L)

                    // Step 3: Turn Airplane Mode OFF (retries up to 3 times internally)
                    HuntStateHolder.update {
                        it.copy(
                            phase = HuntPhase.TURNING_AIRPLANE_OFF,
                            phaseDetail = "Toggling Airplane Mode OFF…",
                        )
                    }
                    val offResult = service.setAirplaneMode(
                        desiredOn = false,
                        tileLabelOverride = settings.tileLabelOverride,
                        maxAttempts = 3,
                    )

                    if (offResult is ToggleResult.Failure) {
                        val shouldStop = handleToggleFailure(
                            attempt = nextAttempt,
                            reason = offResult.reason,
                            service = service,
                            tileOverride = settings.tileLabelOverride,
                        )
                        if (shouldStop) break
                        applyCycleCapDelay(cycleStartElapsed, settings.pauseBetweenCyclesSec)
                        continue
                    }

                    // Toggle succeeded: reset consecutive toggle failures
                    HuntStateHolder.update { it.copy(consecutiveToggleFailures = 0) }

                    // Step 4: Poll local cellular IPv4 every 500ms up to timeout
                    var foundIp: String? = null
                    val timeoutSec = settings.ipWaitTimeoutSec
                    val totalSteps = (timeoutSec * 2).coerceAtLeast(1)
                    for (step in 0 until totalSteps) {
                        if (!isActive) break
                        val elapsedSec = (step / 2) + 1
                        HuntStateHolder.update {
                            it.copy(
                                phase = HuntPhase.POLLING_IP,
                                phaseDetail = "Waiting for cellular IP (${elapsedSec}/${timeoutSec}s)…",
                            )
                        }
                        if (step % 2 == 0) {
                            updateStatusNotification(
                                attempt = nextAttempt,
                                currentIp = null,
                                phase = "Waiting IP ${elapsedSec}/${timeoutSec}s"
                            )
                        }
                        val candidate = ipReader.readCellularIpv4()
                        if (candidate != null) {
                            foundIp = candidate
                            break
                        }
                        delay(500L)
                    }

                    if (foundIp != null) {
                        HuntStateHolder.update { it.copy(currentIp = foundIp) }
                        if (pattern.matches(foundIp)) {
                            // MATCH! Stop immediately and alarm!
                            HuntStateHolder.appendLog(
                                AttemptLogEntry(
                                    attemptNumber = nextAttempt,
                                    ip = foundIp,
                                    outcome = AttemptOutcome.MATCHED,
                                    detail = "Pattern ${pattern.raw}",
                                )
                            )
                            HuntStateHolder.update {
                                it.copy(
                                    status = HuntStatus.MATCHED,
                                    phase = HuntPhase.MATCHED,
                                    matchedIp = foundIp,
                                    currentIp = foundIp,
                                    alarmActive = true,
                                    phaseDetail = "Matched $foundIp!",
                                )
                            }
                            triggerMatchAlert(foundIp, pattern.raw, nextAttempt)
                            break
                        } else {
                            HuntStateHolder.appendLog(
                                AttemptLogEntry(
                                    attemptNumber = nextAttempt,
                                    ip = foundIp,
                                    outcome = AttemptOutcome.NO_MATCH,
                                    detail = "Pattern ${pattern.raw}",
                                )
                            )
                            updateStatusNotification(
                                attempt = nextAttempt,
                                currentIp = foundIp,
                                phase = "No match"
                            )
                        }
                    } else {
                        HuntStateHolder.update { it.copy(failedCycles = it.failedCycles + 1) }
                        HuntStateHolder.appendLog(
                            AttemptLogEntry(
                                attemptNumber = nextAttempt,
                                ip = null,
                                outcome = AttemptOutcome.NO_IP_TIMEOUT,
                                detail = "timeout ${timeoutSec}s",
                            )
                        )
                        updateStatusNotification(
                            attempt = nextAttempt,
                            currentIp = null,
                            phase = "No IP (timeout)"
                        )
                    }

                    if (settings.maxAttempts > 0 && nextAttempt >= settings.maxAttempts) {
                        HuntStateHolder.update {
                            it.copy(
                                status = HuntStatus.IDLE,
                                phase = HuntPhase.IDLE,
                                phaseDetail = "Reached max attempts (${settings.maxAttempts}).",
                            )
                        }
                        break
                    }

                    applyCycleCapDelay(cycleStartElapsed, settings.pauseBetweenCyclesSec)
                }
            } catch (_: CancellationException) {
                // Handled in finally block
            } catch (t: Throwable) {
                failWithError("Unexpected error: ${t.message ?: t::class.simpleName}")
            } finally {
                withContext(NonCancellable) {
                    elapsedTickerJob?.cancel()
                    ensureAirplaneModeRestored(lastTileOverride)
                    releaseWakeLocks()

                    val finalState = HuntStateHolder.state.value
                    if (finalState.status == HuntStatus.STOPPING || finalState.status == HuntStatus.RUNNING) {
                        HuntStateHolder.update {
                            it.copy(
                                status = HuntStatus.IDLE,
                                phase = HuntPhase.IDLE,
                                phaseDetail = "Stopped",
                            )
                        }
                    }
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    if (HuntStateHolder.state.value.status != HuntStatus.MATCHED) {
                        stopSelf()
                    }
                }
            }
        }
    }

    private suspend fun handleToggleFailure(
        attempt: Int,
        reason: String,
        service: AirplaneAccessibilityService,
        tileOverride: String,
    ): Boolean {
        if (ipReader.isAirplaneModeOn()) {
            HuntStateHolder.update {
                it.copy(
                    phase = HuntPhase.RESTORING_CONNECTION,
                    phaseDetail = "Restoring mobile connection…",
                )
            }
            service.setAirplaneMode(desiredOn = false, tileLabelOverride = tileOverride, maxAttempts = 3)
        }

        var consecutiveNow = 0
        HuntStateHolder.update {
            consecutiveNow = it.consecutiveToggleFailures + 1
            it.copy(
                failedCycles = it.failedCycles + 1,
                consecutiveToggleFailures = consecutiveNow,
            )
        }

        HuntStateHolder.appendLog(
            AttemptLogEntry(
                attemptNumber = attempt,
                ip = null,
                outcome = AttemptOutcome.TOGGLE_FAILED,
                detail = reason,
            )
        )

        if (consecutiveNow >= MAX_CONSECUTIVE_TOGGLE_FAILURES) {
            failWithError(
                "Stopped after $MAX_CONSECUTIVE_TOGGLE_FAILURES consecutive toggle failures. $reason"
            )
            return true
        }
        return false
    }

    private suspend fun applyCycleCapDelay(cycleStartElapsed: Long, pauseSec: Int) {
        val elapsedCycleMs = SystemClock.elapsedRealtime() - cycleStartElapsed
        val pauseMs = pauseSec * 1000L
        val capRemainingMs = (HuntSettings.MIN_CYCLE_TOTAL_MS - elapsedCycleMs).coerceAtLeast(0L)
        val waitMs = maxOf(pauseMs, capRemainingMs)
        if (waitMs > 0L) {
            HuntStateHolder.update {
                it.copy(
                    phase = HuntPhase.COOLDOWN,
                    phaseDetail = "Next cycle in ${(waitMs / 1000L).coerceAtLeast(1)}s…",
                )
            }
            delay(waitMs)
        }
    }

    private suspend fun ensureAirplaneModeRestored(tileOverride: String) {
        if (!ipReader.isAirplaneModeOn()) return
        HuntStateHolder.update {
            it.copy(
                phase = HuntPhase.RESTORING_CONNECTION,
                phaseDetail = "Restoring connection (turning Airplane Mode OFF)…",
            )
        }
        val service = AirplaneAccessibilityService.instance
        if (service != null) {
            service.setAirplaneMode(
                desiredOn = false,
                tileLabelOverride = tileOverride,
                maxAttempts = 3,
            )
        }
        if (ipReader.isAirplaneModeOn()) {
            HuntStateHolder.update {
                it.copy(
                    status = HuntStatus.ERROR,
                    phase = HuntPhase.ERROR,
                    errorMessage = "Airplane Mode is still ON. Check Accessibility Service or turn it OFF manually.",
                )
            }
        }
    }

    private fun failWithError(message: String) {
        HuntStateHolder.update {
            it.copy(
                status = HuntStatus.ERROR,
                phase = HuntPhase.ERROR,
                errorMessage = message,
                phaseDetail = message,
            )
        }
    }

    private fun stopHuntLoop() {
        val current = HuntStateHolder.state.value
        if (current.status == HuntStatus.RUNNING) {
            HuntStateHolder.update {
                it.copy(
                    status = HuntStatus.STOPPING,
                    phase = HuntPhase.RESTORING_CONNECTION,
                    phaseDetail = "Stopping safely…",
                )
            }
        }
        huntJob?.cancel()
    }

    private fun triggerMatchAlert(matchedIp: String, pattern: String, attempt: Int) {
        MatchAlertPlayer.start(applicationContext)

        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, IpHunterService::class.java).apply {
                action = ACTION_DISMISS_ALARM
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID_MATCH)
            .setSmallIcon(R.drawable.ic_stat_radar)
            .setContentTitle("IP Match Found: $matchedIp")
            .setContentText("Matched $pattern on attempt #$attempt. Tap Dismiss to silence alarm.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.notif_action_dismiss), dismissIntent)
            .build()

        notificationManager.notify(NOTIF_ID_MATCH, notification)
    }

    private fun updateStatusNotification(attempt: Int, currentIp: String?, phase: String) {
        notificationManager.notify(
            NOTIF_ID_STATUS,
            buildStatusNotification(attempt, currentIp, phase)
        )
    }

    private fun buildStatusNotification(
        attempt: Int,
        currentIp: String?,
        phase: String,
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, IpHunterService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val ipLabel = currentIp ?: "—"
        return NotificationCompat.Builder(this, CHANNEL_ID_STATUS)
            .setSmallIcon(R.drawable.ic_stat_radar)
            .setContentTitle("IP Hunter • Attempt #$attempt")
            .setContentText("IP: $ipLabel • $phase")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.notif_action_stop), stopIntent)
            .build()
    }

    private fun ensureNotificationChannels() {
        val statusChannel = NotificationChannel(
            CHANNEL_ID_STATUS,
            getString(R.string.notif_channel_hunt_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_hunt_desc)
            setShowBadge(false)
        }

        val matchChannel = NotificationChannel(
            CHANNEL_ID_MATCH,
            getString(R.string.notif_channel_match_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.notif_channel_match_desc)
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        notificationManager.createNotificationChannel(statusChannel)
        notificationManager.createNotificationChannel(matchChannel)
    }

    private fun acquireWakeLocks() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (partialWakeLock?.isHeld != true) {
            partialWakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "IpHunter::HuntPartialWakeLock"
            ).apply {
                setReferenceCounted(false)
                acquire(6 * 60 * 60 * 1000L)
            }
        }
        if (screenWakeLock?.isHeld != true) {
            @Suppress("DEPRECATION")
            screenWakeLock = pm.newWakeLock(
                PowerManager.SCREEN_DIM_WAKE_LOCK or PowerManager.ON_AFTER_RELEASE,
                "IpHunter::HuntScreenWakeLock"
            ).apply {
                setReferenceCounted(false)
                acquire(6 * 60 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLocks() {
        runCatching {
            if (partialWakeLock?.isHeld == true) partialWakeLock?.release()
        }
        partialWakeLock = null
        runCatching {
            if (screenWakeLock?.isHeld == true) screenWakeLock?.release()
        }
        screenWakeLock = null
    }

    override fun onDestroy() {
        elapsedTickerJob?.cancel()
        huntJob?.cancel()
        releaseWakeLocks()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.action.START_HUNT"
        const val ACTION_STOP = "com.example.action.STOP_HUNT"
        const val ACTION_DISMISS_ALARM = "com.example.action.DISMISS_ALARM"

        private const val CHANNEL_ID_STATUS = "ip_hunter_status"
        private const val CHANNEL_ID_MATCH = "ip_hunter_match_alarm"
        private const val NOTIF_ID_STATUS = 1001
        private const val NOTIF_ID_MATCH = 1002
        private const val MAX_CONSECUTIVE_TOGGLE_FAILURES = 5

        fun startHunt(context: Context) {
            val intent = Intent(context, IpHunterService::class.java).apply {
                action = ACTION_START
            }
            context.startForegroundService(intent)
        }

        fun stopHunt(context: Context) {
            val intent = Intent(context, IpHunterService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun dismissAlarm(context: Context) {
            MatchAlertPlayer.stop(context.applicationContext)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIF_ID_MATCH)
            HuntStateHolder.dismissMatchBanner()
            val intent = Intent(context, IpHunterService::class.java).apply {
                action = ACTION_DISMISS_ALARM
            }
            runCatching { context.startService(intent) }
        }
    }
}
