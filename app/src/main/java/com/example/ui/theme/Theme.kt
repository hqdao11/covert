package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT
}

private val MonochromeDarkScheme = darkColorScheme(
    primary = MonoPureWhite,
    onPrimary = MonoBlack,
    primaryContainer = MonoBlackSurfaceElevated,
    onPrimaryContainer = MonoPureWhite,
    secondary = MonoBlackSoftText,
    onSecondary = MonoBlack,
    secondaryContainer = MonoBlackSurface,
    onSecondaryContainer = MonoPureWhite,
    tertiary = MonoBlackMuted,
    onTertiary = MonoBlack,
    background = MonoBlack,
    onBackground = MonoPureWhite,
    surface = MonoBlack,
    onSurface = MonoPureWhite,
    surfaceVariant = MonoBlackSurface,
    onSurfaceVariant = MonoBlackMuted,
    surfaceContainerLowest = MonoBlack,
    surfaceContainerLow = MonoBlackSurface,
    surfaceContainer = MonoBlackSurface,
    surfaceContainerHigh = MonoBlackSurfaceElevated,
    surfaceContainerHighest = MonoBlackBorder,
    outline = MonoBlackBorder,
    outlineVariant = MonoBlackBorder,
    error = MonoPureWhite,
    onError = MonoBlack,
    errorContainer = MonoBlackSurfaceElevated,
    onErrorContainer = MonoPureWhite
)

private val MonochromeLightScheme = lightColorScheme(
    primary = MonoBlack,
    onPrimary = MonoWhite,
    primaryContainer = MonoWhiteSurfaceElevated,
    onPrimaryContainer = MonoBlack,
    secondary = MonoWhiteSoftText,
    onSecondary = MonoWhite,
    secondaryContainer = MonoWhiteSurface,
    onSecondaryContainer = MonoBlack,
    tertiary = MonoWhiteMuted,
    onTertiary = MonoWhite,
    background = MonoWhite,
    onBackground = MonoBlack,
    surface = MonoWhite,
    onSurface = MonoBlack,
    surfaceVariant = MonoWhiteSurface,
    onSurfaceVariant = MonoWhiteMuted,
    surfaceContainerLowest = MonoWhite,
    surfaceContainerLow = MonoWhiteSurface,
    surfaceContainer = MonoWhiteSurface,
    surfaceContainerHigh = MonoWhiteSurfaceElevated,
    surfaceContainerHighest = MonoWhiteBorder,
    outline = MonoWhiteBorder,
    outlineVariant = MonoWhiteBorder,
    error = MonoBlack,
    onError = MonoWhite,
    errorContainer = MonoWhiteSurfaceElevated,
    onErrorContainer = MonoBlack
)

val MonoShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MonoConvertTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val colorScheme = if (isDark) MonochromeDarkScheme else MonochromeLightScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !isDark
            insetsController.isAppearanceLightNavigationBars = !isDark
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MonoTypography,
        shapes = MonoShapes,
        content = content
    )
}
