package com.cleverkeyboard.app.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Composable
fun CleverKeyboardTheme(
    appTheme: AppThemePreset = AppThemeManager.currentAppTheme.value,
    content: @Composable () -> Unit
) {
    val colorScheme = if (appTheme.isDark) {
        darkColorScheme(
            primary = appTheme.accent,
            secondary = appTheme.accent,
            tertiary = appTheme.accent,
            background = appTheme.bgStart,
            surface = appTheme.bgEnd,
            onPrimary = if (appTheme.accent == appTheme.textPrimary) appTheme.bgStart else appTheme.textPrimary,
            onSecondary = appTheme.textPrimary,
            onBackground = appTheme.textPrimary,
            onSurface = appTheme.textPrimary
        )
    } else {
        lightColorScheme(
            primary = appTheme.accent,
            secondary = appTheme.accent,
            tertiary = appTheme.accent,
            background = appTheme.bgStart,
            surface = appTheme.cardBg,
            onPrimary = appTheme.navPillSelectedText,
            onSecondary = appTheme.textPrimary,
            onBackground = appTheme.textPrimary,
            onSurface = appTheme.textPrimary
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = appTheme.bgStart.toArgb()
            window.navigationBarColor = appTheme.bgEnd.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !appTheme.isDark
            controller.isAppearanceLightNavigationBars = !appTheme.isDark
        }
    }

    CompositionLocalProvider(LocalAppThemeColors provides appTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
