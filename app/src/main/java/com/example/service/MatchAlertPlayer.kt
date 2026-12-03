package com.example.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Plays a loud looping alarm sound (on ALARM stream) and strong vibration pattern
 * until explicitly dismissed by the user.
 */
object MatchAlertPlayer {

    private var mediaPlayer: MediaPlayer? = null
    private var toneJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Synchronized
    fun start(context: Context) {
        stop(context)
        startVibration(context)
        if (!startMediaPlayerAlarm(context)) {
            startToneGeneratorFallback()
        }
    }

    @Synchronized
    fun stop(context: Context) {
        toneJob?.cancel()
        toneJob = null
        runCatching {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                reset()
                release()
            }
        }
        mediaPlayer = null
        stopVibration(context)
    }

    private fun startMediaPlayerAlarm(context: Context): Boolean {
        val uris = listOfNotNull(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
        )
        for (uri in uris) {
            val started = runCatching {
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(context.applicationContext, uri)
                    isLooping = true
                    prepare()
                    start()
                }
                mediaPlayer = player
                true
            }.getOrDefault(false)
            if (started) return true
        }
        return false
    }

    private fun startToneGeneratorFallback() {
        toneJob = scope.launch(Dispatchers.Default) {
            val generator = runCatching {
                ToneGenerator(AudioManager.STREAM_ALARM, 100)
            }.getOrNull() ?: return@launch
            try {
                while (isActive) {
                    generator.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 700)
                    delay(950L)
                }
            } finally {
                runCatching { generator.release() }
            }
        }
    }

    private fun startVibration(context: Context) {
        val pattern = longArrayOf(0, 700, 300, 700, 500)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                val vibrator = vm.defaultVibrator
                vibrator.vibrate(
                    VibrationEffect.createWaveform(pattern, 0),
                    attrs
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                @Suppress("DEPRECATION")
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0), attrs)
            }
        }
    }

    private fun stopVibration(context: Context) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.cancel()
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                vibrator.cancel()
            }
        }
    }
}
