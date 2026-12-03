package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessibility.AirplaneAccessibilityService
import com.example.accessibility.ToggleResult
import com.example.data.HuntSettings
import com.example.data.SettingsRepository
import com.example.domain.IpPattern
import com.example.engine.HuntStateHolder
import com.example.engine.HuntStatus
import com.example.engine.HuntUiState
import com.example.engine.TestToggleUiState
import com.example.network.CellularIpReader
import com.example.network.NetworkSnapshot
import com.example.service.IpHunterService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainAppState(
    val settings: HuntSettings = HuntSettings(),
    val hunt: HuntUiState = HuntUiState(),
    val network: NetworkSnapshot = NetworkSnapshot(),
    val isAccessibilityEnabled: Boolean = false,
    val testToggle: TestToggleUiState = TestToggleUiState.Idle,
)

class HuntViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val settingsRepository = SettingsRepository(appContext)
    private val ipReader = CellularIpReader(appContext)

    private val accessibilityEnabledInSettings = MutableStateFlow(
        AirplaneAccessibilityService.isServiceEnabledInSettings(appContext)
    )
    private val testToggleState = MutableStateFlow<TestToggleUiState>(TestToggleUiState.Idle)

    val uiState: StateFlow<MainAppState> = combine(
        settingsRepository.settingsFlow,
        HuntStateHolder.state,
        ipReader.observeNetworkSnapshot(),
        AirplaneAccessibilityService.isConnected,
        accessibilityEnabledInSettings,
        testToggleState,
    ) { values ->
        val settings = values[0] as HuntSettings
        val hunt = values[1] as HuntUiState
        val network = values[2] as NetworkSnapshot
        val connected = values[3] as Boolean
        val enabledInSettings = values[4] as Boolean
        val testToggle = values[5] as TestToggleUiState

        MainAppState(
            settings = settings,
            hunt = hunt,
            network = network,
            isAccessibilityEnabled = connected || enabledInSettings,
            testToggle = testToggle,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainAppState(
            isAccessibilityEnabled = AirplaneAccessibilityService.isServiceEnabledInSettings(appContext),
            network = ipReader.snapshot(),
        )
    )

    fun refreshSystemStatus() {
        accessibilityEnabledInSettings.value =
            AirplaneAccessibilityService.isServiceEnabledInSettings(appContext)
    }

    fun startOrStopHunt() {
        val current = uiState.value
        if (current.hunt.status == HuntStatus.RUNNING || current.hunt.status == HuntStatus.STOPPING) {
            IpHunterService.stopHunt(appContext)
            return
        }

        if (!current.isAccessibilityEnabled || AirplaneAccessibilityService.instance == null) {
            HuntStateHolder.update {
                it.copy(
                    status = HuntStatus.ERROR,
                    errorMessage = "Enable the IP Hunter Accessibility Service before starting."
                )
            }
            return
        }

        val patternError = IpPattern.validateError(current.settings.targetPattern)
        if (patternError != null) {
            HuntStateHolder.update {
                it.copy(
                    status = HuntStatus.ERROR,
                    errorMessage = "Invalid target pattern: $patternError"
                )
            }
            return
        }

        IpHunterService.startHunt(appContext)
    }

    fun dismissAlarm() {
        IpHunterService.dismissAlarm(appContext)
    }

    fun clearError() {
        HuntStateHolder.clearError()
    }

    fun clearLogs() {
        HuntStateHolder.clearLogs()
    }

    fun runTestToggle(overrideLabel: String? = null) {
        if (testToggleState.value is TestToggleUiState.Running) return
        val activeHunt = uiState.value.hunt.status
        if (activeHunt == HuntStatus.RUNNING || activeHunt == HuntStatus.STOPPING) {
            testToggleState.value = TestToggleUiState.Failure(
                "Stop the active hunt before running the calibration test."
            )
            return
        }

        viewModelScope.launch {
            val service = AirplaneAccessibilityService.instance
            if (service == null) {
                testToggleState.value = TestToggleUiState.Failure(
                    "Accessibility Service is not active. Enable it in Accessibility Settings first."
                )
                return@launch
            }

            testToggleState.value = TestToggleUiState.Running
            val labelToUse = (overrideLabel ?: uiState.value.settings.tileLabelOverride).trim()

            // Start from OFF if currently ON so we always test ON -> OFF cleanly
            if (ipReader.isAirplaneModeOn()) {
                service.setAirplaneMode(desiredOn = false, tileLabelOverride = labelToUse, maxAttempts = 2)
                delay(800L)
            }

            val onResult = service.setAirplaneMode(
                desiredOn = true,
                tileLabelOverride = labelToUse,
                maxAttempts = 3,
            )

            if (onResult is ToggleResult.Failure) {
                testToggleState.value = TestToggleUiState.Failure(
                    "Failed to turn Airplane Mode ON: ${onResult.reason}"
                )
                return@launch
            }

            delay(1800L)

            val offResult = service.setAirplaneMode(
                desiredOn = false,
                tileLabelOverride = labelToUse,
                maxAttempts = 3,
            )

            testToggleState.value = when (offResult) {
                is ToggleResult.Success -> {
                    val onSuccess = onResult as ToggleResult.Success
                    TestToggleUiState.Success(
                        foundLabel = onSuccess.foundLabel,
                        usedFallbackSettings = onSuccess.usedFallbackSettings || offResult.usedFallbackSettings,
                    )
                }
                is ToggleResult.Failure -> {
                    TestToggleUiState.Failure(
                        "Turned ON, but failed to turn Airplane Mode OFF: ${offResult.reason}"
                    )
                }
            }
        }
    }

    fun resetTestToggleState() {
        testToggleState.value = TestToggleUiState.Idle
    }

    fun saveTargetPattern(pattern: String) {
        viewModelScope.launch {
            settingsRepository.setTargetPattern(pattern)
        }
    }

    fun saveTileLabelOverride(label: String) {
        viewModelScope.launch {
            settingsRepository.setTileLabelOverride(label)
        }
    }

    fun saveTimingAndLimits(
        airplaneOnDurationSec: Int,
        ipWaitTimeoutSec: Int,
        maxAttempts: Int,
        pauseBetweenCyclesSec: Int,
    ) {
        viewModelScope.launch {
            settingsRepository.setTimingAndLimits(
                airplaneOnDurationSec = airplaneOnDurationSec,
                ipWaitTimeoutSec = ipWaitTimeoutSec,
                maxAttempts = maxAttempts,
                pauseBetweenCyclesSec = pauseBetweenCyclesSec,
            )
        }
    }

    fun resetDefaults() {
        viewModelScope.launch {
            settingsRepository.resetToDefaults()
        }
    }

    fun markOnboardingCompleted() {
        viewModelScope.launch {
            settingsRepository.setOnboardingCompleted(true)
        }
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openWifiSettings(context: Context) {
        val intent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
