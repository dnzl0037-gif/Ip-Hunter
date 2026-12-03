package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.engine.HuntStatus
import com.example.ui.HuntViewModel
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.IpHunterTheme

private const val ROUTE_ONBOARDING = "onboarding"
private const val ROUTE_DASHBOARD = "dashboard"
private const val ROUTE_SETTINGS = "settings"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IpHunterTheme {
                IpHunterRoot(
                    onKeepScreenOnChanged = { keepOn ->
                        if (keepOn) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun IpHunterRoot(
    onKeepScreenOnChanged: (Boolean) -> Unit,
    viewModel: HuntViewModel = viewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()

    val isRunning = state.hunt.status == HuntStatus.RUNNING ||
        state.hunt.status == HuntStatus.STOPPING

    DisposableEffect(isRunning) {
        onKeepScreenOnChanged(isRunning)
        onDispose {
            onKeepScreenOnChanged(false)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSystemStatus()
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val notifLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
            onResult = { /* Notification permission handled gracefully */ }
        )
        LaunchedEffect(Unit) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val startDestination = if (!state.isAccessibilityEnabled && !state.settings.onboardingCompleted) {
        ROUTE_ONBOARDING
    } else {
        ROUTE_DASHBOARD
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
    ) {
        composable(ROUTE_ONBOARDING) {
            OnboardingScreen(
                isAccessibilityEnabled = state.isAccessibilityEnabled,
                tileLabelOverride = state.settings.tileLabelOverride,
                testToggleState = state.testToggle,
                showBackButton = navController.previousBackStackEntry != null,
                onBack = { navController.popBackStack() },
                onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings(context) },
                onOpenAppInfo = { viewModel.openAppDetailsSettings(context) },
                onSaveTileLabel = { viewModel.saveTileLabelOverride(it) },
                onRunTestToggle = { viewModel.runTestToggle(it) },
                onContinueToDashboard = {
                    viewModel.markOnboardingCompleted()
                    navController.navigate(ROUTE_DASHBOARD) {
                        popUpTo(ROUTE_ONBOARDING) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }

        composable(ROUTE_DASHBOARD) {
            DashboardScreen(
                state = state,
                onStartOrStop = { viewModel.startOrStopHunt() },
                onDismissAlarm = { viewModel.dismissAlarm() },
                onClearError = { viewModel.clearError() },
                onClearLogs = { viewModel.clearLogs() },
                onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings(context) },
                onOpenWifiSettings = { viewModel.openWifiSettings(context) },
                onRunTestToggle = { viewModel.runTestToggle() },
                onNavigateSetup = { navController.navigate(ROUTE_ONBOARDING) },
                onNavigateSettings = { navController.navigate(ROUTE_SETTINGS) },
            )
        }

        composable(ROUTE_SETTINGS) {
            SettingsScreen(
                settings = state.settings,
                isAccessibilityEnabled = state.isAccessibilityEnabled,
                testToggleState = state.testToggle,
                onBack = { navController.popBackStack() },
                onSaveTargetPattern = { viewModel.saveTargetPattern(it) },
                onSaveTileLabel = { viewModel.saveTileLabelOverride(it) },
                onRunTestToggle = { viewModel.runTestToggle(it) },
                onSaveTimingAndLimits = { onSec, waitSec, maxAtt, pauseSec ->
                    viewModel.saveTimingAndLimits(onSec, waitSec, maxAtt, pauseSec)
                },
                onResetDefaults = { viewModel.resetDefaults() },
            )
        }
    }
}
