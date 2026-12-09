package com.cleverkeyboard.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * CompositionLocal providing the active AppThemePreset throughout the Compose hierarchy.
 */
val LocalAppThemeColors = staticCompositionLocalOf { AppThemePreset.ONYX_STEALTH }

// Dynamic Base Palette
val DarkBackground: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.bgStart

val DarkSurface: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.bgEnd

val DarkCard: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.cardBg

val CardStroke: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.cardStroke

val AccentPurple: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.accent

val AccentPurpleDark: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.accent

val AccentGold: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.accent

val AccentNeonGreen: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.accent

val TextPrimary: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.textPrimary

val TextSecondary: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.textSecondary

val TextMuted: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.textMuted

// Universal status feedback colors
val SuccessGreen = Color(0xFF4ADE80)
val WarningYellow = Color(0xFFFBBF24)
val ErrorRed = Color(0xFFF87171)

// Modern Minimal UI Colors (dynamically resolved to current AppThemePreset)
val ModernBgStart: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.bgStart

val ModernBgEnd: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.bgEnd

val ModernCardBg: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.cardBg

val ModernCardStroke: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.cardStroke

val ModernCyan: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.accent

val ModernBlue: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.accent

val ModernGold: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.accent

val ModernIconBg: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeColors.current.iconBg
