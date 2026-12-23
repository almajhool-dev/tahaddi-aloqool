package com.tahaddi.aloqool.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

val RoyalNavy = Color(0xFF0B1026)
val RoyalSurface = Color(0xFF141C3A)
val RoyalCard = Color(0xFF1C274E)
val RoyalGold = Color(0xFFF59E0B)
val RoyalGoldLight = Color(0xFFFDE68A)
val RoyalEmerald = Color(0xFF10B981)
val RoyalCrimson = Color(0xFFEF4444)
val RoyalBlue = Color(0xFF3B82F6)
val RoyalPurple = Color(0xFF8B5CF6)
val IosBlue = Color(0xFF007AFF)
val IosGreen = Color(0xFF34C759)

val LocalDesignConfig = staticCompositionLocalOf { DesignThemeConfig() }

private fun darkPaletteForTemplate(template: String): ColorScheme = when (template) {
    "IOS_IPHONE" -> darkColorScheme(
        primary = IosBlue,
        onPrimary = Color.White,
        secondary = IosGreen,
        onSecondary = Color.White,
        tertiary = Color(0xFFFF9F0A),
        onTertiary = Color.Black,
        background = Color(0xFF000000),
        onBackground = Color(0xFFFFFFFF),
        surface = Color(0xFF1C1C1E),
        onSurface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFF2C2C2E),
        onSurfaceVariant = Color(0xFFAEAEB2),
        error = Color(0xFFFF453A),
        onError = Color.White
    )
    "ESPORTS_PRO" -> darkColorScheme(
        primary = Color(0xFFF43F5E), onPrimary = Color.White,
        secondary = Color(0xFFFACC15), onSecondary = Color(0xFF111827),
        tertiary = Color(0xFF22C55E), onTertiary = Color.White,
        background = Color(0xFF09090B), onBackground = Color(0xFFFAFAFA),
        surface = Color(0xFF141418), onSurface = Color(0xFFFAFAFA),
        surfaceVariant = Color(0xFF1F1F27), onSurfaceVariant = Color(0xFFD4D4D8),
        error = Color(0xFFEF4444), onError = Color.White
    )
    "CYBER_VIOLET" -> darkColorScheme(
        primary = Color(0xFFA855F7), onPrimary = Color.White,
        secondary = Color(0xFF22D3EE), onSecondary = Color(0xFF0B1026),
        tertiary = Color(0xFFEC4899), onTertiary = Color.White,
        background = Color(0xFF0D0620), onBackground = Color(0xFFF5F3FF),
        surface = Color(0xFF170D33), onSurface = Color(0xFFF5F3FF),
        surfaceVariant = Color(0xFF23144D), onSurfaceVariant = Color(0xFFDDD6FE),
        error = Color(0xFFF43F5E), onError = Color.White
    )
    "GOLD_MAJLIS" -> darkColorScheme(
        primary = Color(0xFFF59E0B), onPrimary = Color(0xFF111827),
        secondary = Color(0xFF10B981), onSecondary = Color.White,
        tertiary = Color(0xFFFBBF24), onTertiary = Color(0xFF111827),
        background = Color(0xFF041C16), onBackground = Color(0xFFECFDF5),
        surface = Color(0xFF092A22), onSurface = Color(0xFFECFDF5),
        surfaceVariant = Color(0xFF103B30), onSurfaceVariant = Color(0xFFA7F3D0),
        error = Color(0xFFEF4444), onError = Color.White
    )
    "ULTRA_CLEAN" -> darkColorScheme(
        primary = Color(0xFF38BDF8), onPrimary = Color(0xFF0F172A),
        secondary = Color(0xFF34D399), onSecondary = Color(0xFF0F172A),
        tertiary = Color(0xFFFBBF24), onTertiary = Color(0xFF0F172A),
        background = Color(0xFF0F172A), onBackground = Color(0xFFF8FAFC),
        surface = Color(0xFF1E293B), onSurface = Color(0xFFF8FAFC),
        surfaceVariant = Color(0xFF27354A), onSurfaceVariant = Color(0xFFCBD5E1),
        error = Color(0xFFF87171), onError = Color.White
    )
    "MIDNIGHT_ROSE" -> darkColorScheme(
        primary = Color(0xFFEC4899), onPrimary = Color.White,
        secondary = Color(0xFFF59E0B), onSecondary = Color(0xFF111827),
        tertiary = Color(0xFF38BDF8), onTertiary = Color(0xFF0F172A),
        background = Color(0xFF1A0714), onBackground = Color(0xFFFDF2F8),
        surface = Color(0xFF2B0E22), onSurface = Color(0xFFFDF2F8),
        surfaceVariant = Color(0xFF3D1631), onSurfaceVariant = Color(0xFFFBCFE8),
        error = Color(0xFFFB7185), onError = Color.White
    )
    "DESERT_GOLD" -> darkColorScheme(
        primary = Color(0xFFD97706), onPrimary = Color.White,
        secondary = Color(0xFFFBBF24), onSecondary = Color(0xFF1C1917),
        tertiary = Color(0xFF10B981), onTertiary = Color.White,
        background = Color(0xFF1C130A), onBackground = Color(0xFFFEF3C7),
        surface = Color(0xFF2B1D10), onSurface = Color(0xFFFEF3C7),
        surfaceVariant = Color(0xFF3D2A18), onSurfaceVariant = Color(0xFFFDE68A),
        error = Color(0xFFEF4444), onError = Color.White
    )
    "OCEAN_GLASS" -> darkColorScheme(
        primary = Color(0xFF06B6D4), onPrimary = Color(0xFF082F49),
        secondary = Color(0xFF38BDF8), onSecondary = Color(0xFF082F49),
        tertiary = Color(0xFF34D399), onTertiary = Color(0xFF082F49),
        background = Color(0xFF041826), onBackground = Color(0xFFECFEFF),
        surface = Color(0xFF0A273B), onSurface = Color(0xFFECFEFF),
        surfaceVariant = Color(0xFF123852), onSurfaceVariant = Color(0xFFA5F3FC),
        error = Color(0xFFF43F5E), onError = Color.White
    )
    "NEON_MATRIX" -> darkColorScheme(
        primary = Color(0xFF22C55E), onPrimary = Color(0xFF052E16),
        secondary = Color(0xFF4ADE80), onSecondary = Color(0xFF052E16),
        tertiary = Color(0xFFFACC15), onTertiary = Color(0xFF052E16),
        background = Color(0xFF041008), onBackground = Color(0xFFDCFCE7),
        surface = Color(0xFF0A1F11), onSurface = Color(0xFFDCFCE7),
        surfaceVariant = Color(0xFF12301C), onSurfaceVariant = Color(0xFF86EFAC),
        error = Color(0xFFEF4444), onError = Color.White
    )
    "AMETHYST_LUX" -> darkColorScheme(
        primary = Color(0xFF8B5CF6), onPrimary = Color.White,
        secondary = Color(0xFFF59E0B), onSecondary = Color(0xFF111827),
        tertiary = Color(0xFF2DD4BF), onTertiary = Color(0xFF0F172A),
        background = Color(0xFF120B29), onBackground = Color(0xFFF5F3FF),
        surface = Color(0xFF1E1442), onSurface = Color(0xFFF5F3FF),
        surfaceVariant = Color(0xFF2C1E5C), onSurfaceVariant = Color(0xFFDDD6FE),
        error = Color(0xFFF43F5E), onError = Color.White
    )
    "OBSIDIAN_PRO" -> darkColorScheme(
        primary = Color(0xFFF8FAFC), onPrimary = Color(0xFF09090B),
        secondary = Color(0xFFF59E0B), onSecondary = Color(0xFF09090B),
        tertiary = Color(0xFF10B981), onTertiary = Color.White,
        background = Color(0xFF09090B), onBackground = Color(0xFFFAFAFA),
        surface = Color(0xFF18181B), onSurface = Color(0xFFFAFAFA),
        surfaceVariant = Color(0xFF27272A), onSurfaceVariant = Color(0xFFA1A1AA),
        error = Color(0xFFEF4444), onError = Color.White
    )
    else -> darkColorScheme(
        primary = RoyalGold, onPrimary = Color(0xFF111827),
        secondary = RoyalBlue, onSecondary = Color.White,
        tertiary = RoyalEmerald, onTertiary = Color.White,
        background = RoyalNavy, onBackground = Color(0xFFF8FAFC),
        surface = RoyalSurface, onSurface = Color(0xFFF8FAFC),
        surfaceVariant = RoyalCard, onSurfaceVariant = Color(0xFFCBD5E1),
        error = RoyalCrimson, onError = Color.White
    )
}

private fun lightPaletteForTemplate(template: String): ColorScheme = when (template) {
    "IOS_IPHONE" -> lightColorScheme(
        primary = IosBlue,
        onPrimary = Color.White,
        secondary = IosGreen,
        onSecondary = Color.White,
        tertiary = Color(0xFFFF9500),
        onTertiary = Color.White,
        background = Color(0xFFF2F2F7),
        onBackground = Color(0xFF000000),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF000000),
        surfaceVariant = Color(0xFFFFFFFF),
        onSurfaceVariant = Color(0xFF6C6C70),
        error = Color(0xFFFF3B30),
        onError = Color.White
    )
    "ESPORTS_PRO" -> lightColorScheme(
        primary = Color(0xFFE11D48), onPrimary = Color.White,
        secondary = Color(0xFFD97706), onSecondary = Color.White,
        tertiary = Color(0xFF16A34A), onTertiary = Color.White,
        background = Color(0xFFFFF1F2), onBackground = Color(0xFF18181B),
        surface = Color.White, onSurface = Color(0xFF18181B),
        surfaceVariant = Color(0xFFFFE4E6), onSurfaceVariant = Color(0xFF3F3F46),
        error = Color(0xFFDC2626), onError = Color.White
    )
    "CYBER_VIOLET", "AMETHYST_LUX" -> lightColorScheme(
        primary = Color(0xFF7C3AED), onPrimary = Color.White,
        secondary = Color(0xFF0891B2), onSecondary = Color.White,
        tertiary = Color(0xFFDB2777), onTertiary = Color.White,
        background = Color(0xFFF5F3FF), onBackground = Color(0xFF1E1B4B),
        surface = Color.White, onSurface = Color(0xFF1E1B4B),
        surfaceVariant = Color(0xFFEDE9FE), onSurfaceVariant = Color(0xFF4C1D95),
        error = Color(0xFFE11D48), onError = Color.White
    )
    "GOLD_MAJLIS", "NEON_MATRIX" -> lightColorScheme(
        primary = Color(0xFF047857), onPrimary = Color.White,
        secondary = Color(0xFFD97706), onSecondary = Color.White,
        tertiary = Color(0xFF10B981), onTertiary = Color.White,
        background = Color(0xFFECFDF5), onBackground = Color(0xFF064E3B),
        surface = Color.White, onSurface = Color(0xFF064E3B),
        surfaceVariant = Color(0xFFD1FAE5), onSurfaceVariant = Color(0xFF065F46),
        error = Color(0xFFDC2626), onError = Color.White
    )
    "MIDNIGHT_ROSE" -> lightColorScheme(
        primary = Color(0xFFDB2777), onPrimary = Color.White,
        secondary = Color(0xFFD97706), onSecondary = Color.White,
        tertiary = Color(0xFF0284C7), onTertiary = Color.White,
        background = Color(0xFFFDF2F8), onBackground = Color(0xFF500724),
        surface = Color.White, onSurface = Color(0xFF500724),
        surfaceVariant = Color(0xFFFCE7F3), onSurfaceVariant = Color(0xFF831843),
        error = Color(0xFFDC2626), onError = Color.White
    )
    "DESERT_GOLD" -> lightColorScheme(
        primary = Color(0xFFB45309), onPrimary = Color.White,
        secondary = Color(0xFF059669), onSecondary = Color.White,
        tertiary = Color(0xFFD97706), onTertiary = Color.White,
        background = Color(0xFFFFFBEB), onBackground = Color(0xFF451A03),
        surface = Color.White, onSurface = Color(0xFF451A03),
        surfaceVariant = Color(0xFFFEF3C7), onSurfaceVariant = Color(0xFF78350F),
        error = Color(0xFFDC2626), onError = Color.White
    )
    "ULTRA_CLEAN", "OCEAN_GLASS" -> lightColorScheme(
        primary = Color(0xFF0284C7), onPrimary = Color.White,
        secondary = Color(0xFF059669), onSecondary = Color.White,
        tertiary = Color(0xFFD97706), onTertiary = Color.White,
        background = Color(0xFFF0F9FF), onBackground = Color(0xFF0F172A),
        surface = Color.White, onSurface = Color(0xFF0F172A),
        surfaceVariant = Color(0xFFE0F2FE), onSurfaceVariant = Color(0xFF334155),
        error = Color(0xFFDC2626), onError = Color.White
    )
    else -> lightColorScheme(
        primary = Color(0xFF1D4ED8), onPrimary = Color.White,
        secondary = Color(0xFFD97706), onSecondary = Color.White,
        tertiary = Color(0xFF059669), onTertiary = Color.White,
        background = Color(0xFFF1F5F9), onBackground = Color(0xFF0F172A),
        surface = Color.White, onSurface = Color(0xFF0F172A),
        surfaceVariant = Color(0xFFE2E8F0), onSurfaceVariant = Color(0xFF334155),
        error = Color(0xFFDC2626), onError = Color.White
    )
}

private fun typographyForStyle(fontStyle: String, isIos: Boolean): Typography {
    val family = DesignStudioCatalog.fontFamilyFor(fontStyle)
    val letterSpacing = when {
        isIos || fontStyle == "IOS_SF_CLEAN" -> (-0.3).sp
        fontStyle == "BOLD_GAMING" -> 0.4.sp
        fontStyle == "COMPACT_TECH" -> 0.2.sp
        else -> 0.sp
    }
    val bodyWeight = when (fontStyle) {
        "BOLD_GAMING" -> FontWeight.SemiBold
        "ELEGANT_THIN" -> FontWeight.Light
        else -> FontWeight.Normal
    }
    return Typography(
        headlineMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 24.sp, letterSpacing = letterSpacing),
        titleLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = letterSpacing),
        titleMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, letterSpacing = letterSpacing),
        bodyLarge = TextStyle(fontFamily = family, fontWeight = bodyWeight, fontSize = 15.sp, letterSpacing = letterSpacing),
        bodyMedium = TextStyle(fontFamily = family, fontWeight = bodyWeight, fontSize = 13.sp, letterSpacing = letterSpacing),
        labelLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = letterSpacing)
    )
}

@Composable
fun TahaddiTheme(
    darkTheme: Boolean,
    language: String,
    designConfig: DesignThemeConfig = DesignThemeConfig(),
    content: @Composable () -> Unit
) {
    val direction = if (LocalizationEngine.isRtl(language)) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(
        LocalLayoutDirection provides direction,
        LocalDesignConfig provides designConfig
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) darkPaletteForTemplate(designConfig.paletteKey) else lightPaletteForTemplate(designConfig.paletteKey),
            typography = typographyForStyle(designConfig.fontStyle, designConfig.isIosMode),
            content = content
        )
    }
}

fun tr(lang: String, ar: String, en: String): String = if (LocalizationEngine.isRtl(lang)) ar else en
