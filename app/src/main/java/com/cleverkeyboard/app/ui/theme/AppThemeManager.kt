package com.cleverkeyboard.app.ui.theme

import android.content.Context
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color

data class AppThemePreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val isDark: Boolean = true,
    val bgStart: Color,
    val bgEnd: Color,
    val cardBg: Color,
    val cardStroke: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val iconBg: Color,
    val navPillBg: Color,
    val navPillSelectedBg: Color,
    val navPillSelectedText: Color
) {
    companion object {
        // 1. Premium Hybrid Obsidian (Apple + Gboard + Nothing OS)
        val OBSIDIAN = AppThemePreset(
            id = "obsidian",
            name = "Obsidian",
            subtitle = "Premium graphite surfaces with Apple + Nothing OS depth",
            isDark = true,
            bgStart = Color(0xFF17191F),
            bgEnd = Color(0xFF17191F),
            cardBg = Color(0xFF20242D),
            cardStroke = Color(0xFF343A45),
            textPrimary = Color(0xFFF2F5FA),
            textSecondary = Color(0xFF929AA8),
            textMuted = Color(0xFF6B7280),
            accent = Color(0xFF80BFFF),
            iconBg = Color(0xFF292D36),
            navPillBg = Color(0xFF20242D),
            navPillSelectedBg = Color(0xFF80BFFF),
            navPillSelectedText = Color(0xFF17191F)
        )

        // 2. Ultra-Refined Minimal Porcelain (Architectural Light)
        val PORCELAIN = AppThemePreset(
            id = "porcelain",
            name = "Porcelain",
            subtitle = "Ultra-refined architectural light minimalism with deep graphite contrast",
            isDark = false,
            bgStart = Color(0xFFF8FAFC),
            bgEnd = Color(0xFFF1F5F9),
            cardBg = Color(0xFFFFFFFF),
            cardStroke = Color(0xFFE2E8F0),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF64748B),
            textMuted = Color(0xFF94A3B8),
            accent = Color(0xFF0284C7),
            iconBg = Color(0xFFF1F5F9),
            navPillBg = Color(0xFFE2E8F0),
            navPillSelectedBg = Color(0xFF0F172A),
            navPillSelectedText = Color(0xFFFFFFFF)
        )

        // 3. Nordic Aurora (Deep Graphite with Radiant Cyan Glow)
        val AURORA = AppThemePreset(
            id = "aurora",
            name = "Aurora",
            subtitle = "Deep Nordic graphite slate with radiant emerald cyan highlights",
            isDark = true,
            bgStart = Color(0xFF0B1518),
            bgEnd = Color(0xFF101C22),
            cardBg = Color(0xFF15242A),
            cardStroke = Color(0xFF203740),
            textPrimary = Color(0xFFF0FDFA),
            textSecondary = Color(0xFF99F6E4),
            textMuted = Color(0xFF5EEAD4),
            accent = Color(0xFF2DD4BF),
            iconBg = Color(0xFF1A2E36),
            navPillBg = Color(0xFF122026),
            navPillSelectedBg = Color(0xFF2DD4BF),
            navPillSelectedText = Color(0xFF042F2E)
        )

        // 4. Pure AMOLED Stealth Black
        val ONYX_STEALTH = AppThemePreset(
            id = "onyx_stealth",
            name = "Onyx Stealth",
            subtitle = "Pure AMOLED pitch black with clean platinum highlights",
            isDark = true,
            bgStart = Color(0xFF000000),
            bgEnd = Color(0xFF08080A),
            cardBg = Color(0xFF111114),
            cardStroke = Color(0xFF24242A),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFA1A1AA),
            textMuted = Color(0xFF71717A),
            accent = Color(0xFFFFFFFF),
            iconBg = Color(0xFF18181D),
            navPillBg = Color(0xFF141418),
            navPillSelectedBg = Color(0xFFFFFFFF),
            navPillSelectedText = Color(0xFF000000)
        )

        // 2. Apple Titanium Slate
        val TITANIUM_SLATE = AppThemePreset(
            id = "titanium_slate",
            name = "Titanium Slate",
            subtitle = "Brushed Apple Titanium slate with iced frost accents",
            isDark = true,
            bgStart = Color(0xFF0F1217),
            bgEnd = Color(0xFF151922),
            cardBg = Color(0xFF1E232F),
            cardStroke = Color(0xFF2D3546),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFF94A3B8),
            textMuted = Color(0xFF64748B),
            accent = Color(0xFF60A5FA),
            iconBg = Color(0xFF252C3A),
            navPillBg = Color(0xFF1A1F2B),
            navPillSelectedBg = Color(0xFF60A5FA),
            navPillSelectedText = Color(0xFF0F172A)
        )

        // 3. Scandinavian Clean Light Minimalism
        val NORDIC_ALABASTER = AppThemePreset(
            id = "nordic_alabaster",
            name = "Nordic Alabaster",
            subtitle = "Crisp architectural light minimalism with deep charcoal contrast",
            isDark = false,
            bgStart = Color(0xFFF8FAFC),
            bgEnd = Color(0xFFF1F5F9),
            cardBg = Color(0xFFFFFFFF),
            cardStroke = Color(0xFFE2E8F0),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF64748B),
            textMuted = Color(0xFF94A3B8),
            accent = Color(0xFF0F172A),
            iconBg = Color(0xFFF1F5F9),
            navPillBg = Color(0xFFE2E8F0),
            navPillSelectedBg = Color(0xFF0F172A),
            navPillSelectedText = Color(0xFFFFFFFF)
        )

        // 4. Swiss Watch Luxury Espresso & Gold
        val ESPRESSO_BRONZE = AppThemePreset(
            id = "espresso_bronze",
            name = "Espresso Bronze",
            subtitle = "Dark roasted espresso with rich champagne gold & bronze",
            isDark = true,
            bgStart = Color(0xFF120E0C),
            bgEnd = Color(0xFF1A1411),
            cardBg = Color(0xFF241D19),
            cardStroke = Color(0xFF3B2F29),
            textPrimary = Color(0xFFFAF5F0),
            textSecondary = Color(0xFFB8A89C),
            textMuted = Color(0xFF8C7B70),
            accent = Color(0xFFD4AF37),
            iconBg = Color(0xFF2C231E),
            navPillBg = Color(0xFF1D1714),
            navPillSelectedBg = Color(0xFFD4AF37),
            navPillSelectedText = Color(0xFF14110F)
        )

        // 5. Imperial British Racing Green
        val MIDNIGHT_EMERALD = AppThemePreset(
            id = "midnight_emerald",
            name = "Midnight Emerald",
            subtitle = "Ultra-deep imperial pine with radiant jade & mint accents",
            isDark = true,
            bgStart = Color(0xFF05120A),
            bgEnd = Color(0xFF091B0F),
            cardBg = Color(0xFF0E2818),
            cardStroke = Color(0xFF1A452B),
            textPrimary = Color(0xFFECFDF5),
            textSecondary = Color(0xFF86EFAC),
            textMuted = Color(0xFF4ADE80),
            accent = Color(0xFF34D399),
            iconBg = Color(0xFF143621),
            navPillBg = Color(0xFF0A1F13),
            navPillSelectedBg = Color(0xFF34D399),
            navPillSelectedText = Color(0xFF05160E)
        )

        // 6. Dieter Rams Bauhaus Industrial Minimal
        val MONOCHROME_SWISS = AppThemePreset(
            id = "monochrome_swiss",
            name = "Monochrome Swiss",
            subtitle = "Dieter Rams industrial aesthetic with iconic international orange",
            isDark = true,
            bgStart = Color(0xFF141416),
            bgEnd = Color(0xFF1A1A1E),
            cardBg = Color(0xFF222228),
            cardStroke = Color(0xFF34343E),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFA1A1AA),
            textMuted = Color(0xFF71717A),
            accent = Color(0xFFFF5722),
            iconBg = Color(0xFF2B2B33),
            navPillBg = Color(0xFF1D1D22),
            navPillSelectedBg = Color(0xFFFF5722),
            navPillSelectedText = Color(0xFFFFFFFF)
        )

        // 7. Haute Couture Velvet & Cabernet Wine
        val BORDEAUX_VELVET = AppThemePreset(
            id = "bordeaux_velvet",
            name = "Bordeaux Velvet",
            subtitle = "Haute couture dark cabernet with rose champagne touches",
            isDark = true,
            bgStart = Color(0xFF120409),
            bgEnd = Color(0xFF1A070D),
            cardBg = Color(0xFF260B14),
            cardStroke = Color(0xFF421524),
            textPrimary = Color(0xFFFFF1F2),
            textSecondary = Color(0xFFFDA4AF),
            textMuted = Color(0xFFF43F5E),
            accent = Color(0xFFFB7185),
            iconBg = Color(0xFF300E1A),
            navPillBg = Color(0xFF1E0710),
            navPillSelectedBg = Color(0xFFFB7185),
            navPillSelectedText = Color(0xFF18060D)
        )

        // 8. Ginza Cyber Midnight Electric Violet
        val TOKYO_CYBER = AppThemePreset(
            id = "tokyo_cyber",
            name = "Tokyo Cyber",
            subtitle = "Sleek neon ginza dark with glowing electric violet",
            isDark = true,
            bgStart = Color(0xFF08080E),
            bgEnd = Color(0xFF0F0F1B),
            cardBg = Color(0xFF17172A),
            cardStroke = Color(0xFF2B2B4D),
            textPrimary = Color(0xFFFDF4FF),
            textSecondary = Color(0xFFC4B5FD),
            textMuted = Color(0xFF8B5CF6),
            accent = Color(0xFFA855F7),
            iconBg = Color(0xFF20203B),
            navPillBg = Color(0xFF131322),
            navPillSelectedBg = Color(0xFFA855F7),
            navPillSelectedText = Color(0xFF0F0B1E)
        )

        val HERO_PRESETS = listOf(
            OBSIDIAN,
            PORCELAIN,
            AURORA
        )

        val ALL_PRESETS = listOf(
            OBSIDIAN,
            PORCELAIN,
            AURORA,
            ONYX_STEALTH,
            TITANIUM_SLATE
        )
    }
}

object AppThemeManager {
    private const val PREFS_NAME = "clever_app_theme_prefs"
    private const val KEY_APP_THEME_ID = "selected_app_theme_id"

    private val _currentAppTheme = mutableStateOf(AppThemePreset.OBSIDIAN)
    val currentAppTheme: State<AppThemePreset> = _currentAppTheme

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedId = prefs.getString(KEY_APP_THEME_ID, AppThemePreset.OBSIDIAN.id)
        val match = AppThemePreset.ALL_PRESETS.firstOrNull { it.id == savedId } ?: AppThemePreset.OBSIDIAN
        _currentAppTheme.value = match
    }

    fun setAppTheme(context: Context, theme: AppThemePreset) {
        _currentAppTheme.value = theme
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_APP_THEME_ID, theme.id).apply()
    }
}
