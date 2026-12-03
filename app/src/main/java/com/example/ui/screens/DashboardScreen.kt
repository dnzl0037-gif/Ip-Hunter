package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.AttemptLogEntry
import com.example.engine.AttemptOutcome
import com.example.engine.HuntPhase
import com.example.engine.HuntStatus
import com.example.engine.TestToggleUiState
import com.example.ui.MainAppState
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: MainAppState,
    onStartOrStop: () -> Unit,
    onDismissAlarm: () -> Unit,
    onClearError: () -> Unit,
    onClearLogs: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onRunTestToggle: () -> Unit,
    onNavigateSetup: () -> Unit,
    onNavigateSettings: () -> Unit,
) {
    val isRunning = state.hunt.status == HuntStatus.RUNNING ||
        state.hunt.status == HuntStatus.STOPPING

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CellTower,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onNavigateSetup,
                        modifier = Modifier.testTag("nav_setup_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = stringResource(R.string.nav_setup),
                        )
                    }
                    IconButton(
                        onClick = onNavigateSettings,
                        modifier = Modifier.testTag("nav_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = stringResource(R.string.nav_settings),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val isWide = maxWidth >= 720.dp

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        item {
                            DashboardControlsColumn(
                                state = state,
                                isRunning = isRunning,
                                onStartOrStop = onStartOrStop,
                                onDismissAlarm = onDismissAlarm,
                                onClearError = onClearError,
                                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                                onOpenWifiSettings = onOpenWifiSettings,
                                onRunTestToggle = onRunTestToggle,
                                onNavigateSettings = onNavigateSettings,
                            )
                        }
                    }

                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(bottom = 16.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        AttemptLogPanel(
                            logs = state.hunt.logs,
                            onClearLogs = onClearLogs,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 28.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            DashboardControlsColumn(
                                state = state,
                                isRunning = isRunning,
                                onStartOrStop = onStartOrStop,
                                onDismissAlarm = onDismissAlarm,
                                onClearError = onClearError,
                                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                                onOpenWifiSettings = onOpenWifiSettings,
                                onRunTestToggle = onRunTestToggle,
                                onNavigateSettings = onNavigateSettings,
                            )
                        }

                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${stringResource(R.string.log_title)} (${state.hunt.logs.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                if (state.hunt.logs.isNotEmpty()) {
                                    TextButton(
                                        onClick = onClearLogs,
                                        modifier = Modifier.testTag("clear_log_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteSweep,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.btn_clear_log))
                                    }
                                }
                            }
                        }

                        if (state.hunt.logs.isEmpty()) {
                            item {
                                EmptyLogCard()
                            }
                        } else {
                            items(
                                items = state.hunt.logs,
                                key = { "${it.attemptNumber}_${it.timestampMs}" },
                            ) { entry ->
                                AttemptLogRow(entry = entry)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardControlsColumn(
    state: MainAppState,
    isRunning: Boolean,
    onStartOrStop: () -> Unit,
    onDismissAlarm: () -> Unit,
    onClearError: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onRunTestToggle: () -> Unit,
    onNavigateSettings: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Matched IP Card (stays visible when matched IP is captured)
        AnimatedVisibility(visible = state.hunt.matchedIp != null) {
            state.hunt.matchedIp?.let { matched ->
                MatchedIpCard(
                    matchedIp = matched,
                    pattern = state.settings.targetPattern,
                    alarmActive = state.hunt.alarmActive,
                    onDismissAlarm = onDismissAlarm,
                )
            }
        }

        // Error Banner
        AnimatedVisibility(visible = state.hunt.errorMessage != null) {
            state.hunt.errorMessage?.let { msg ->
                ErrorAlertCard(
                    message = msg,
                    onDismiss = onClearError,
                    onOpenSettings = onNavigateSettings,
                )
            }
        }

        // Wi-Fi Connected Warning
        AnimatedVisibility(visible = state.network.isWifiConnected) {
            WifiWarningCard(onOpenWifiSettings = onOpenWifiSettings)
        }

        // Hero Telemetry Card
        TelemetryHeroCard(
            state = state,
            onEditPattern = onNavigateSettings,
        )

        // Screen-on and unlock notice
        AnimatedVisibility(visible = isRunning) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Default.ScreenLockPortrait,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.screen_on_notice),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        // Big Start / Stop CTA Button
        val buttonColor by animateColorAsState(
            targetValue = if (isRunning) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.primary
            },
            label = "startStopColor",
        )
        val buttonContentColor by animateColorAsState(
            targetValue = if (isRunning) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onPrimary
            },
            label = "startStopContentColor",
        )

        Button(
            onClick = onStartOrStop,
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .testTag("start_stop_button"),
            shape = RoundedCornerShape(16.dp),
            border = if (isRunning) {
                BorderStroke(1.5.dp, MaterialTheme.colorScheme.onBackground)
            } else {
                null
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = buttonColor,
                contentColor = buttonContentColor,
            ),
        ) {
            Icon(
                imageVector = if (isRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = if (isRunning) {
                    stringResource(R.string.btn_stop_hunt)
                } else {
                    stringResource(R.string.btn_start_hunt)
                },
                style = MaterialTheme.typography.titleLarge,
            )
        }

        // Accessibility Status Card
        AccessibilityStatusCard(
            isEnabled = state.isAccessibilityEnabled,
            testToggleState = state.testToggle,
            isRunning = isRunning,
            onOpenSettings = onOpenAccessibilitySettings,
            onTestToggle = onRunTestToggle,
        )
    }
}

@Composable
private fun MatchedIpCard(
    matchedIp: String,
    pattern: String,
    alarmActive: Boolean,
    onDismissAlarm: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("matched_ip_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (alarmActive) {
                        Icons.Default.NotificationsActive
                    } else {
                        Icons.Default.CheckCircle
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    text = if (alarmActive) "TARGET IP MATCHED — ALARM ACTIVE" else "MATCHED IP CAPTURED",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }

            Text(
                text = matchedIp,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )

            Text(
                text = "Matches pattern $pattern",
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )

            if (alarmActive) {
                Button(
                    onClick = onDismissAlarm,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("dismiss_alarm_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                ) {
                    Text(stringResource(R.string.btn_dismiss_alarm))
                }
            }
        }
    }
}

@Composable
private fun ErrorAlertCard(
    message: String,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("error_alert_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Error,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
                Text(
                    text = "Hunt Error",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onOpenSettings) {
                    Text("Settings")
                }
                TextButton(onClick = onDismiss) {
                    Text("Dismiss")
                }
            }
        }
    }
}

@Composable
private fun WifiWarningCard(
    onOpenWifiSettings: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wifi_warning_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Wifi,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.wifi_warning_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                    text = stringResource(R.string.wifi_warning_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            OutlinedButton(
                onClick = onOpenWifiSettings,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("wifi_settings_button"),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(stringResource(R.string.btn_wifi_settings))
            }
        }
    }
}

@Composable
private fun TelemetryHeroCard(
    state: MainAppState,
    onEditPattern: () -> Unit,
) {
    val displayedIp = when {
        state.network.isAirplaneModeOn -> "Airplane ON"
        state.hunt.status == HuntStatus.RUNNING && state.hunt.currentIp != null -> state.hunt.currentIp
        state.network.cellularIpv4 != null -> state.network.cellularIpv4
        else -> "No Cellular IP"
    }

    val attemptsLabel = if (state.settings.maxAttempts == 0) {
        "#${state.hunt.attemptCount} / ∞"
    } else {
        "#${state.hunt.attemptCount} / ${state.settings.maxAttempts}"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.label_current_ip),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PhasePill(phase = state.hunt.phase)
            }

            Text(
                text = displayedIp,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 30.sp,
                ),
                color = if (state.network.cellularIpv4 != null && !state.network.isAirplaneModeOn) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("current_ip_text"),
            )

            if (state.hunt.phaseDetail.isNotBlank()) {
                Text(
                    text = state.hunt.phaseDetail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onEditPattern)
                    .testTag("target_pattern_chip"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.label_target_pattern),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = state.settings.targetPattern,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = MonoFontFamily,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = "Edit",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MetricCell(
                    label = stringResource(R.string.label_attempts),
                    value = attemptsLabel,
                    modifier = Modifier.weight(1f),
                )
                MetricCell(
                    label = stringResource(R.string.label_elapsed),
                    value = formatDuration(state.hunt.elapsedMs),
                    modifier = Modifier.weight(1f),
                )
                MetricCell(
                    label = stringResource(R.string.label_failed),
                    value = state.hunt.failedCycles.toString(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PhasePill(phase: HuntPhase) {
    val (bg, fg) = when (phase) {
        HuntPhase.IDLE -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        HuntPhase.MATCHED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        HuntPhase.ERROR -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp),
    ) {
        Text(
            text = phase.label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun MetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = MonoFontFamily,
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun AccessibilityStatusCard(
    isEnabled: Boolean,
    testToggleState: TestToggleUiState,
    isRunning: Boolean,
    onOpenSettings: () -> Unit,
    onTestToggle: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("accessibility_status_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (isEnabled) {
                MaterialTheme.colorScheme.outline
            } else {
                MaterialTheme.colorScheme.tertiary
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            if (isEnabled) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                )
                Icon(
                    imageVector = Icons.Default.AccessibilityNew,
                    contentDescription = null,
                    tint = if (isEnabled) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.tertiary
                    },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isEnabled) {
                            stringResource(R.string.status_service_enabled)
                        } else {
                            stringResource(R.string.status_service_disabled)
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = if (isEnabled) {
                            "Ready to cycle Airplane Mode via Quick Settings."
                        } else {
                            "Required to toggle Airplane Mode automatically."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (testToggleState is TestToggleUiState.Success) {
                Text(
                    text = "Calibration OK • Label: \"${testToggleState.foundLabel}\"",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.secondary,
                )
            } else if (testToggleState is TestToggleUiState.Failure) {
                Text(
                    text = "Test failed: ${testToggleState.reason}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("accessibility_settings_button"),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("Accessibility")
                }
                OutlinedButton(
                    onClick = onTestToggle,
                    enabled = isEnabled && !isRunning && testToggleState !is TestToggleUiState.Running,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("quick_test_toggle_button"),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        if (testToggleState is TestToggleUiState.Running) {
                            stringResource(R.string.btn_testing_toggle)
                        } else {
                            stringResource(R.string.btn_test_toggle)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AttemptLogPanel(
    logs: List<AttemptLogEntry>,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${stringResource(R.string.log_title)} (${logs.size})",
                style = MaterialTheme.typography.titleMedium,
            )
            if (logs.isNotEmpty()) {
                TextButton(onClick = onClearLogs) {
                    Text(stringResource(R.string.btn_clear_log))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (logs.isEmpty()) {
            EmptyLogCard()
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(
                    items = logs,
                    key = { "${it.attemptNumber}_${it.timestampMs}" },
                ) { entry ->
                    AttemptLogRow(entry = entry)
                }
            }
        }
    }
}

@Composable
private fun EmptyLogCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Default.CellTower,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(30.dp),
            )
            Text(
                text = stringResource(R.string.log_empty_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.log_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AttemptLogRow(entry: AttemptLogEntry) {
    val glyph = when (entry.outcome) {
        AttemptOutcome.MATCHED -> "■"
        AttemptOutcome.NO_MATCH -> "○"
        AttemptOutcome.NO_IP_TIMEOUT -> "△"
        AttemptOutcome.TOGGLE_FAILED -> "×"
    }

    val isMatch = entry.outcome == AttemptOutcome.MATCHED

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = if (isMatch) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isMatch) 1.5.dp else 1.dp,
            color = if (isMatch) {
                MaterialTheme.colorScheme.onBackground
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = glyph,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = if (isMatch) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Text(
                text = entry.formatLine(),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = if (isMatch) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Normal
                    },
                ),
                color = if (isMatch) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}

private fun formatDuration(elapsedMs: Long): String {
    val totalSeconds = (elapsedMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
