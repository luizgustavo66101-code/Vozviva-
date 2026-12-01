package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = AppleBlueDark,
    onPrimary = AppleLightBg,
    primaryContainer = AppleBlueDark.copy(alpha = 0.2f),
    onPrimaryContainer = AppleBlueDark,
    secondary = StatusPurple,
    background = AppleDarkBg,
    surface = AppleSurfaceDark,
    onBackground = AppleTextPrimaryDark,
    onSurface = AppleTextPrimaryDark,
    outline = AppleBorderDark
)

private val LightColorScheme = lightColorScheme(
    primary = AppleBlue,
    onPrimary = AppleLightBg,
    primaryContainer = AppleBlue.copy(alpha = 0.12f),
    onPrimaryContainer = AppleBlue,
    secondary = StatusPurple,
    background = AppleLightBg,
    surface = AppleSurfaceLight,
    onBackground = AppleTextPrimaryLight,
    onSurface = AppleTextPrimaryLight,
    outline = AppleBorderLight
)

@Composable
fun VozVivaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
