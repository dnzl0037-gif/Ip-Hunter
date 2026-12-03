package com.example.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class HuntStatus {
    IDLE,
    RUNNING,
    STOPPING,
    MATCHED,
    ERROR,
}

enum class HuntPhase(val label: String) {
    IDLE("Idle"),
    TURNING_AIRPLANE_ON("Turning Airplane ON"),
    HOLDING_AIRPLANE_ON("Airplane Mode ON"),
    TURNING_AIRPLANE_OFF("Turning Airplane OFF"),
    POLLING_IP("Waiting for Cellular IP"),
    COOLDOWN("Cycle Cooldown"),
    RESTORING_CONNECTION("Restoring Connection"),
    MATCHED("Target IP Matched!"),
    ERROR("Stopped on Error"),
}

enum class AttemptOutcome {
    NO_MATCH,
    MATCHED,
    NO_IP_TIMEOUT,
    TOGGLE_FAILED,
}

data class AttemptLogEntry(
    val attemptNumber: Int,
    val ip: String?,
    val outcome: AttemptOutcome,
    val detail: String,
    val timestampMs: Long = System.currentTimeMillis(),
) {
    fun formatLine(): String = when (outcome) {
        AttemptOutcome.NO_MATCH -> "#$attemptNumber ${ip ?: "unknown"} - no match"
        AttemptOutcome.MATCHED -> "#$attemptNumber ${ip ?: "unknown"} - MATCH!"
        AttemptOutcome.NO_IP_TIMEOUT -> "#$attemptNumber no IP ($detail)"
        AttemptOutcome.TOGGLE_FAILED -> "#$attemptNumber toggle failed ($detail)"
    }
}

sealed interface TestToggleUiState {
    data object Idle : TestToggleUiState
    data object Running : TestToggleUiState
    data class Success(
        val foundLabel: String,
        val usedFallbackSettings: Boolean,
    ) : TestToggleUiState

    data class Failure(val reason: String) : TestToggleUiState
}

data class HuntUiState(
    val status: HuntStatus = HuntStatus.IDLE,
    val phase: HuntPhase = HuntPhase.IDLE,
    val attemptCount: Int = 0,
    val failedCycles: Int = 0,
    val consecutiveToggleFailures: Int = 0,
    val currentIp: String? = null,
    val matchedIp: String? = null,
    val alarmActive: Boolean = false,
    val startTimeElapsedMs: Long? = null,
    val elapsedMs: Long = 0L,
    val phaseDetail: String = "",
    val errorMessage: String? = null,
    val logs: List<AttemptLogEntry> = emptyList(),
)

object HuntStateHolder {
    private val _state = MutableStateFlow(HuntUiState())
    val state: StateFlow<HuntUiState> = _state.asStateFlow()

    fun update(transform: (HuntUiState) -> HuntUiState) {
        _state.update(transform)
    }

    fun appendLog(entry: AttemptLogEntry) {
        _state.update { current ->
            val updated = (listOf(entry) + current.logs).take(500)
            current.copy(logs = updated)
        }
    }

    fun clearLogs() {
        _state.update { it.copy(logs = emptyList()) }
    }

    fun dismissMatchBanner() {
        _state.update { current ->
            if (current.status == HuntStatus.MATCHED) {
                current.copy(
                    status = HuntStatus.IDLE,
                    phase = HuntPhase.IDLE,
                    alarmActive = false,
                    phaseDetail = "",
                )
            } else {
                current.copy(alarmActive = false)
            }
        }
    }

    fun clearError() {
        _state.update { current ->
            if (current.status == HuntStatus.ERROR) {
                current.copy(
                    status = HuntStatus.IDLE,
                    phase = HuntPhase.IDLE,
                    errorMessage = null,
                    phaseDetail = "",
                )
            } else {
                current.copy(errorMessage = null)
            }
        }
    }
}
