package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.TestToggleUiState
import com.example.ui.components.CalibrationCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    isAccessibilityEnabled: Boolean,
    tileLabelOverride: String,
    testToggleState: TestToggleUiState,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onSaveTileLabel: (String) -> Unit,
    onRunTestToggle: (String) -> Unit,
    onContinueToDashboard: () -> Unit,
) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.setup_title)) },
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("setup_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                            )
                        }
                    }
                },
            )
        }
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
                MonochromeRadarHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                )

                // Live Accessibility Status Pill
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isAccessibilityEnabled) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_accessibility_status"),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = if (isAccessibilityEnabled) {
                                Icons.Default.CheckCircle
                            } else {
                                Icons.Default.Warning
                            },
                            contentDescription = null,
                            tint = if (isAccessibilityEnabled) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.tertiary
                            },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isAccessibilityEnabled) {
                                    stringResource(R.string.status_service_enabled)
                                } else {
                                    stringResource(R.string.status_service_disabled)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isAccessibilityEnabled) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                },
                            )
                            Text(
                                text = if (isAccessibilityEnabled) {
                                    "Ready to toggle Airplane Mode and run calibration."
                                } else {
                                    "Enable \"IP Hunter Toggle Helper\" in Accessibility Settings."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isAccessibilityEnabled) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                },
                            )
                        }
                    }
                }

                // Explanation Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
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
                                imageVector = Icons.Default.AccessibilityNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = stringResource(R.string.setup_why_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Text(
                            text = stringResource(R.string.setup_why_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = stringResource(R.string.setup_restricted_note),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = onOpenAccessibilitySettings,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("open_accessibility_settings_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text(stringResource(R.string.btn_open_accessibility_settings))
                            }
                            OutlinedButton(
                                onClick = onOpenAppInfo,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("open_app_info_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("App Info")
                            }
                        }
                    }
                }

                // Calibration Card
                CalibrationCard(
                    tileLabelOverride = tileLabelOverride,
                    testToggleState = testToggleState,
                    isAccessibilityEnabled = isAccessibilityEnabled,
                    onSaveTileLabel = onSaveTileLabel,
                    onRunTestToggle = onRunTestToggle,
                )

                // Continue CTA
                if (isAccessibilityEnabled) {
                    Button(
                        onClick = onContinueToDashboard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("continue_dashboard_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(stringResource(R.string.btn_continue_dashboard))
                    }
                } else {
                    TextButton(
                        onClick = onContinueToDashboard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("skip_setup_button"),
                    ) {
                        Text("Skip for now & open Dashboard")
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun MonochromeRadarHeader(modifier: Modifier = Modifier) {
    val lineColor = MaterialTheme.colorScheme.onSurface
    val gridColor = MaterialTheme.colorScheme.outline
    val bgColor = MaterialTheme.colorScheme.surface

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(1.dp, gridColor),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor)
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = (minOf(size.width, size.height) * 0.42f)

            // Crosshair axes
            drawLine(
                color = gridColor,
                start = Offset(0f, center.y),
                end = Offset(size.width, center.y),
                strokeWidth = 1.5f,
            )
            drawLine(
                color = gridColor,
                start = Offset(center.x, 0f),
                end = Offset(center.x, size.height),
                strokeWidth = 1.5f,
            )

            // Concentric radar rings
            drawCircle(
                color = gridColor,
                radius = maxRadius,
                center = center,
                style = Stroke(width = 2f),
            )
            drawCircle(
                color = lineColor.copy(alpha = 0.65f),
                radius = maxRadius * 0.66f,
                center = center,
                style = Stroke(width = 2.5f),
            )
            drawCircle(
                color = lineColor,
                radius = maxRadius * 0.33f,
                center = center,
                style = Stroke(width = 3f),
            )

            // Cardinal reticle ticks
            val tick = maxRadius * 0.2f
            drawLine(lineColor, Offset(center.x, center.y - maxRadius - tick * 0.4f), Offset(center.x, center.y - maxRadius + tick * 0.6f), strokeWidth = 4f)
            drawLine(lineColor, Offset(center.x, center.y + maxRadius - tick * 0.6f), Offset(center.x, center.y + maxRadius + tick * 0.4f), strokeWidth = 4f)
            drawLine(lineColor, Offset(center.x - maxRadius - tick * 0.4f, center.y), Offset(center.x - maxRadius + tick * 0.6f, center.y), strokeWidth = 4f)
            drawLine(lineColor, Offset(center.x + maxRadius - tick * 0.6f, center.y), Offset(center.x + maxRadius + tick * 0.4f, center.y), strokeWidth = 4f)

            // Center dot
            drawCircle(
                color = lineColor,
                radius = 7f,
                center = center,
            )
        }
    }
}

