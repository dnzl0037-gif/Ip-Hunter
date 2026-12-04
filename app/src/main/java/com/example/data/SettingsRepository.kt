package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.IpPattern
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.huntDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ip_hunter_settings"
)

data class HuntSettings(
    val targetPattern: String = IpPattern.DEFAULT_PATTERN,
    val tileLabelOverride: String = "",
    val airplaneOnDurationSec: Int = DEFAULT_AIRPLANE_ON_SEC,
    val ipWaitTimeoutSec: Int = DEFAULT_IP_WAIT_TIMEOUT_SEC,
    val maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
    val pauseBetweenCyclesSec: Int = DEFAULT_PAUSE_BETWEEN_CYCLES_SEC,
    val onboardingCompleted: Boolean = false,
) {
    companion object {
        const val DEFAULT_AIRPLANE_ON_SEC = 1
        const val DEFAULT_IP_WAIT_TIMEOUT_SEC = 25
        const val DEFAULT_MAX_ATTEMPTS = 1000
        const val DEFAULT_PAUSE_BETWEEN_CYCLES_SEC = 0
        const val MIN_CYCLE_TOTAL_MS = 4_000L
    }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val TARGET_PATTERN = stringPreferencesKey("target_pattern")
        val TILE_LABEL_OVERRIDE = stringPreferencesKey("tile_label_override")
        val AIRPLANE_ON_DURATION_SEC = intPreferencesKey("airplane_on_duration_sec")
        val IP_WAIT_TIMEOUT_SEC = intPreferencesKey("ip_wait_timeout_sec")
        val MAX_ATTEMPTS = intPreferencesKey("max_attempts")
        val PAUSE_BETWEEN_CYCLES_SEC = intPreferencesKey("pause_between_cycles_sec")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }

    val settingsFlow: Flow<HuntSettings> = context.huntDataStore.data.map { prefs ->
        HuntSettings(
            targetPattern = prefs[Keys.TARGET_PATTERN] ?: IpPattern.DEFAULT_PATTERN,
            tileLabelOverride = prefs[Keys.TILE_LABEL_OVERRIDE] ?: "",
            airplaneOnDurationSec = (prefs[Keys.AIRPLANE_ON_DURATION_SEC]
                ?: HuntSettings.DEFAULT_AIRPLANE_ON_SEC).coerceIn(1, 60),
            ipWaitTimeoutSec = (prefs[Keys.IP_WAIT_TIMEOUT_SEC]
                ?: HuntSettings.DEFAULT_IP_WAIT_TIMEOUT_SEC).coerceIn(5, 120),
            maxAttempts = (prefs[Keys.MAX_ATTEMPTS]
                ?: HuntSettings.DEFAULT_MAX_ATTEMPTS).coerceIn(0, 100_000),
            pauseBetweenCyclesSec = (prefs[Keys.PAUSE_BETWEEN_CYCLES_SEC]
                ?: HuntSettings.DEFAULT_PAUSE_BETWEEN_CYCLES_SEC).coerceIn(0, 120),
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
        )
    }

    suspend fun getSnapshot(): HuntSettings = settingsFlow.first()

    suspend fun setTargetPattern(pattern: String) {
        context.huntDataStore.edit { prefs ->
            prefs[Keys.TARGET_PATTERN] = pattern.trim()
        }
    }

    suspend fun setTileLabelOverride(label: String) {
        context.huntDataStore.edit { prefs ->
            prefs[Keys.TILE_LABEL_OVERRIDE] = label.trim()
        }
    }

    suspend fun setTimingAndLimits(
        airplaneOnDurationSec: Int,
        ipWaitTimeoutSec: Int,
        maxAttempts: Int,
        pauseBetweenCyclesSec: Int,
    ) {
        context.huntDataStore.edit { prefs ->
            prefs[Keys.AIRPLANE_ON_DURATION_SEC] = airplaneOnDurationSec.coerceIn(1, 60)
            prefs[Keys.IP_WAIT_TIMEOUT_SEC] = ipWaitTimeoutSec.coerceIn(5, 120)
            prefs[Keys.MAX_ATTEMPTS] = maxAttempts.coerceIn(0, 100_000)
            prefs[Keys.PAUSE_BETWEEN_CYCLES_SEC] = pauseBetweenCyclesSec.coerceIn(0, 120)
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.huntDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun resetToDefaults() {
        context.huntDataStore.edit { prefs ->
            prefs[Keys.TARGET_PATTERN] = IpPattern.DEFAULT_PATTERN
            prefs[Keys.TILE_LABEL_OVERRIDE] = ""
            prefs[Keys.AIRPLANE_ON_DURATION_SEC] = HuntSettings.DEFAULT_AIRPLANE_ON_SEC
            prefs[Keys.IP_WAIT_TIMEOUT_SEC] = HuntSettings.DEFAULT_IP_WAIT_TIMEOUT_SEC
            prefs[Keys.MAX_ATTEMPTS] = HuntSettings.DEFAULT_MAX_ATTEMPTS
            prefs[Keys.PAUSE_BETWEEN_CYCLES_SEC] = HuntSettings.DEFAULT_PAUSE_BETWEEN_CYCLES_SEC
        }
    }
}
