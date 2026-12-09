package com.cleverkeyboard.app.ui.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cleverkeyboard.app.ui.theme.LocalAppThemeColors

/**
 * 8-point spacing scale used across all screens and components.
 */
object CkSpace {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
}

/**
 * Consistent corner radius scale.
 */
object CkRadius {
    val xs = 8.dp
    val sm = 10.dp
    val md = 12.dp
    val lg = 16.dp
    val pill = 999.dp
}

/**
 * Sophisticated, restrained typography hierarchy.
 */
object CkType {
    val pageTitle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    )
    val screenTitle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp
    )
    val sectionHeading = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp
    )
    val cardHeading = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    )
    val body = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
    val supporting = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    )
    val caption = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
    val meta = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp
    )
}

enum class CkTone {
    Neutral,
    Accent,
    Success,
    Warning,
    Danger
}

/**
 * Resolved semantic colors derived cleanly from the active AppThemePreset.
 */
object CkColors {
    val canvas: Color
        @Composable @ReadOnlyComposable
        get() = LocalAppThemeColors.current.bgStart

    val canvasSecondary: Color
        @Composable @ReadOnlyComposable
        get() = LocalAppThemeColors.current.bgEnd

    val surface: Color
        @Composable @ReadOnlyComposable
        get() = LocalAppThemeColors.current.cardBg

    val surfaceSubtle: Color
        @Composable @ReadOnlyComposable
        get() = LocalAppThemeColors.current.iconBg

    val border: Color
        @Composable @ReadOnlyComposable
        get() = LocalAppThemeColors.current.cardStroke

    val borderSubtle: Color
        @Composable @ReadOnlyComposable
        get() = LocalAppThemeColors.current.cardStroke.copy(alpha = 0.65f)

    val textPrimary: Color
        @Composable @ReadOnlyComposable
        get() = LocalAppThemeColors.current.textPrimary

    val textSecondary: Color
        @Composable @ReadOnlyComposable
        get() = LocalAppThemeColors.current.textSecondary

    val textMuted: Color
        @Composable @ReadOnlyComposable
        get() = LocalAppThemeColors.current.textMuted

    val accent: Color
        @Composable @ReadOnlyComposable
        get() = LocalAppThemeColors.current.accent

    val onAccent: Color
        @Composable @ReadOnlyComposable
        get() = LocalAppThemeColors.current.navPillSelectedText

    val navRailBg: Color
        @Composable @ReadOnlyComposable
        get() = LocalAppThemeColors.current.navPillBg

    val isDark: Boolean
        @Composable @ReadOnlyComposable
        get() = LocalAppThemeColors.current.isDark

    val success: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalAppThemeColors.current.isDark) Color(0xFF4ADE80) else Color(0xFF15803D)

    val warning: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalAppThemeColors.current.isDark) Color(0xFFFBBF24) else Color(0xFFB45309)

    val danger: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalAppThemeColors.current.isDark) Color(0xFFF87171) else Color(0xFFDC2626)

    val dangerSurface: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalAppThemeColors.current.isDark) Color(0xFF2D161C) else Color(0xFFFEF2F2)
}
