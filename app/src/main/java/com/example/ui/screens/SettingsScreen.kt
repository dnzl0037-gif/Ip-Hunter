package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pattern
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.HuntSettings
import com.example.domain.IpPattern
import com.example.engine.TestToggleUiState
import com.example.ui.components.CalibrationCard
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: HuntSettings,
    isAccessibilityEnabled: Boolean,
    testToggleState: TestToggleUiState,
    onBack: () -> Unit,
    onSaveTargetPattern: (String) -> Unit,
    onSaveTileLabel: (String) -> Unit,
    onRunTestToggle: (String) -> Unit,
    onSaveTimingAndLimits: (Int, Int, Int, Int) -> Unit,
    onResetDefaults: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var patternInput by remember(settings.targetPattern) { mutableStateOf(settings.targetPattern) }
    var airplaneOnInput by remember(settings.airplaneOnDurationSec) {
        mutableStateOf(settings.airplaneOnDurationSec.toString())
    }
    var ipWaitInput by remember(settings.ipWaitTimeoutSec) {
        mutableStateOf(settings.ipWaitTimeoutSec.toString())
    }
    var maxAttemptsInput by remember(settings.maxAttempts) {
        mutableStateOf(settings.maxAttempts.toString())
    }
    var pauseInput by remember(settings.pauseBetweenCyclesSec) {
        mutableStateOf(settings.pauseBetweenCyclesSec.toString())
    }

    LaunchedEffect(settings) {
        patternInput = settings.targetPattern
        airplaneOnInput = settings.airplaneOnDurationSec.toString()
        ipWaitInput = settings.ipWaitTimeoutSec.toString()
        maxAttemptsInput = settings.maxAttempts.toString()
        pauseInput = settings.pauseBetweenCyclesSec.toString()
    }

    val patternError = IpPattern.validateError(patternInput)
    val patternPresets = listOf("100.120.*.250", "100.120.99.*", "100.*.*.250", "100.120.*.*")

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_settings)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Target IP Pattern Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Pattern,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Target IPv4 Pattern",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }

                        OutlinedTextField(
                            value = patternInput,
                            onValueChange = { patternInput = it },
                            label = { Text("Pattern with * wildcards") },
                            placeholder = { Text("100.120.*.250") },
                            isError = patternError != null,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = MonoFontFamily,
                            ),
                            supportingText = {
                                Text(
                                    patternError
                                        ?: "Use * for any octet (0-255). Example: 100.120.*.250"
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pattern_input"),
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            patternPresets.forEach { preset ->
                                FilterChip(
                                    selected = patternInput.trim() == preset,
                                    onClick = { patternInput = preset },
                                    label = {
                                        Text(
                                            text = preset,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = MonoFontFamily,
                                            ),
                                        )
                                    },
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (patternError == null) {
                                    onSaveTargetPattern(patternInput.trim())
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Target pattern saved")
                                    }
                                }
                            },
                            enabled = patternError == null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_pattern_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Save Target Pattern")
                        }
                    }
                }

                // Calibration & Tile Label Override Card
                CalibrationCard(
                    tileLabelOverride = settings.tileLabelOverride,
                    testToggleState = testToggleState,
                    isAccessibilityEnabled = isAccessibilityEnabled,
                    onSaveTileLabel = { label ->
                        onSaveTileLabel(label)
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Tile label override saved")
                        }
                    },
                    onRunTestToggle = onRunTestToggle,
                )

                // Timing & Limits Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Cycle Timing & Limits",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            FilterChip(
                                selected = airplaneOnInput == "1" && pauseInput == "0",
                                onClick = {
                                    airplaneOnInput = "1"
                                    pauseInput = "0"
                                },
                                label = { Text("Fast (4s/cycle)") },
                                modifier = Modifier.testTag("preset_fast_timing"),
                            )
                            FilterChip(
                                selected = airplaneOnInput == "4" && pauseInput == "3",
                                onClick = {
                                    airplaneOnInput = "4"
                                    pauseInput = "3"
                                },
                                label = { Text("Standard (8s+)") },
                                modifier = Modifier.testTag("preset_standard_timing"),
                            )
                        }

                        OutlinedTextField(
                            value = airplaneOnInput,
                            onValueChange = { airplaneOnInput = it.filter { c -> c.isDigit() } },
                            label = { Text("Airplane Mode ON duration (seconds)") },
                            supportingText = { Text("Default: 1s (1-60s)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("airplane_duration_input"),
                        )

                        OutlinedTextField(
                            value = ipWaitInput,
                            onValueChange = { ipWaitInput = it.filter { c -> c.isDigit() } },
                            label = { Text("IP wait timeout (seconds)") },
                            supportingText = { Text("Polls cellular IP every 0.5s. Default: 25s (5-120s)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ip_wait_timeout_input"),
                        )

                        OutlinedTextField(
                            value = maxAttemptsInput,
                            onValueChange = { maxAttemptsInput = it.filter { c -> c.isDigit() } },
                            label = { Text("Max attempts (0 = unlimited)") },
                            supportingText = { Text("Default: 1000") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("max_attempts_input"),
                        )

                        OutlinedTextField(
                            value = pauseInput,
                            onValueChange = { pauseInput = it.filter { c -> c.isDigit() } },
                            label = { Text("Pause between cycles (seconds)") },
                            supportingText = {
                                Text("Default: 0s. Safety speed cap enforces >= 4s total per cycle.")
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pause_cycles_input"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onResetDefaults()
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Reset to default settings")
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("reset_defaults_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Reset Defaults")
                            }
                            Button(
                                onClick = {
                                    val onSec = airplaneOnInput.toIntOrNull()
                                        ?: HuntSettings.DEFAULT_AIRPLANE_ON_SEC
                                    val waitSec = ipWaitInput.toIntOrNull()
                                        ?: HuntSettings.DEFAULT_IP_WAIT_TIMEOUT_SEC
                                    val maxAtt = maxAttemptsInput.toIntOrNull()
                                        ?: HuntSettings.DEFAULT_MAX_ATTEMPTS
                                    val pauseSec = pauseInput.toIntOrNull()
                                        ?: HuntSettings.DEFAULT_PAUSE_BETWEEN_CYCLES_SEC

                                    onSaveTimingAndLimits(onSec, waitSec, maxAtt, pauseSec)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Timing & limits saved")
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("save_settings_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Save Timing")
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
