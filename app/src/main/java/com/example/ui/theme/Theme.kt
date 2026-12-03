package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = PureWhite,
    onPrimary = PureBlack,
    primaryContainer = SurfaceMutedBlack,
    onPrimaryContainer = PureWhite,
    secondary = PureWhite,
    onSecondary = PureBlack,
    secondaryContainer = PureWhite,
    onSecondaryContainer = PureBlack,
    tertiary = PureWhite,
    onTertiary = PureBlack,
    tertiaryContainer = SurfaceElevatedBlack,
    onTertiaryContainer = PureWhite,
    error = PureWhite,
    onError = PureBlack,
    errorContainer = SurfaceMutedBlack,
    onErrorContainer = PureWhite,
    background = PureBlack,
    onBackground = PureWhite,
    surface = SurfaceBlack,
    onSurface = PureWhite,
    surfaceVariant = SurfaceElevatedBlack,
    onSurfaceVariant = GrayTextDark,
    outline = BorderDark,
)

private val LightColorScheme = lightColorScheme(
    primary = PureBlack,
    onPrimary = PureWhite,
    primaryContainer = SurfaceElevatedWhite,
    onPrimaryContainer = PureBlack,
    secondary = PureBlack,
    onSecondary = PureWhite,
    secondaryContainer = PureBlack,
    onSecondaryContainer = PureWhite,
    tertiary = PureBlack,
    onTertiary = PureWhite,
    tertiaryContainer = SurfaceElevatedWhite,
    onTertiaryContainer = PureBlack,
    error = PureBlack,
    onError = PureWhite,
    errorContainer = SurfaceMutedWhite,
    onErrorContainer = PureBlack,
    background = PureWhite,
    onBackground = PureBlack,
    surface = SurfaceWhite,
    onSurface = PureBlack,
    surfaceVariant = SurfaceElevatedWhite,
    onSurfaceVariant = GrayTextLight,
    outline = BorderLight,
)

@Composable
fun IpHunterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
