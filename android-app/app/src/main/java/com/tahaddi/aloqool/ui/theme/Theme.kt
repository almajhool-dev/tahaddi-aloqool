package com.tahaddi.aloqool.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

val RoyalNavy = Color(0xFF0B1026)
val RoyalSurface = Color(0xFF141C3A)
val RoyalCard = Color(0xFF1C274E)
val RoyalGold = Color(0xFFF59E0B)
val RoyalGoldLight = Color(0xFFFDE68A)
val RoyalEmerald = Color(0xFF10B981)
val RoyalCrimson = Color(0xFFEF4444)
val RoyalBlue = Color(0xFF3B82F6)
val RoyalPurple = Color(0xFF8B5CF6)

private fun darkPaletteForTemplate(template: String): ColorScheme = when (template) {
    "ESPORTS_PRO" -> darkColorScheme(
        primary = Color(0xFFF43F5E),
        onPrimary = Color.White,
        secondary = Color(0xFFFACC15),
        onSecondary = Color(0xFF111827),
        tertiary = Color(0xFF22C55E),
        onTertiary = Color.White,
        background = Color(0xFF09090B),
        onBackground = Color(0xFFFAFAFA),
        surface = Color(0xFF141418),
        onSurface = Color(0xFFFAFAFA),
        surfaceVariant = Color(0xFF1F1F27),
        onSurfaceVariant = Color(0xFFD4D4D8),
        error = Color(0xFFEF4444),
        onError = Color.White
    )
    "CYBER_VIOLET" -> darkColorScheme(
        primary = Color(0xFFA855F7),
        onPrimary = Color.White,
        secondary = Color(0xFF22D3EE),
        onSecondary = Color(0xFF0B1026),
        tertiary = Color(0xFFEC4899),
        onTertiary = Color.White,
        background = Color(0xFF0D0620),
        onBackground = Color(0xFFF5F3FF),
        surface = Color(0xFF170D33),
        onSurface = Color(0xFFF5F3FF),
        surfaceVariant = Color(0xFF23144D),
        onSurfaceVariant = Color(0xFFDDD6FE),
        error = Color(0xFFF43F5E),
        onError = Color.White
    )
    "GOLD_MAJLIS" -> darkColorScheme(
        primary = Color(0xFFF59E0B),
        onPrimary = Color(0xFF111827),
        secondary = Color(0xFF10B981),
        onSecondary = Color.White,
        tertiary = Color(0xFFFBBF24),
        onTertiary = Color(0xFF111827),
        background = Color(0xFF041C16),
        onBackground = Color(0xFFECFDF5),
        surface = Color(0xFF092A22),
        onSurface = Color(0xFFECFDF5),
        surfaceVariant = Color(0xFF103B30),
        onSurfaceVariant = Color(0xFFA7F3D0),
        error = Color(0xFFEF4444),
        onError = Color.White
    )
    "ULTRA_CLEAN" -> darkColorScheme(
        primary = Color(0xFF38BDF8),
        onPrimary = Color(0xFF0F172A),
        secondary = Color(0xFF34D399),
        onSecondary = Color(0xFF0F172A),
        tertiary = Color(0xFFFBBF24),
        onTertiary = Color(0xFF0F172A),
        background = Color(0xFF0F172A),
        onBackground = Color(0xFFF8FAFC),
        surface = Color(0xFF1E293B),
        onSurface = Color(0xFFF8FAFC),
        surfaceVariant = Color(0xFF27354A),
        onSurfaceVariant = Color(0xFFCBD5E1),
        error = Color(0xFFF87171),
        onError = Color.White
    )
    else -> darkColorScheme(
        primary = RoyalGold,
        onPrimary = Color(0xFF111827),
        secondary = RoyalBlue,
        onSecondary = Color.White,
        tertiary = RoyalEmerald,
        onTertiary = Color.White,
        background = RoyalNavy,
        onBackground = Color(0xFFF8FAFC),
        surface = RoyalSurface,
        onSurface = Color(0xFFF8FAFC),
        surfaceVariant = RoyalCard,
        onSurfaceVariant = Color(0xFFCBD5E1),
        error = RoyalCrimson,
        onError = Color.White
    )
}

private fun lightPaletteForTemplate(template: String): ColorScheme = when (template) {
    "ESPORTS_PRO" -> lightColorScheme(
        primary = Color(0xFFE11D48),
        onPrimary = Color.White,
        secondary = Color(0xFFD97706),
        onSecondary = Color.White,
        tertiary = Color(0xFF16A34A),
        onTertiary = Color.White,
        background = Color(0xFFFFF1F2),
        onBackground = Color(0xFF18181B),
        surface = Color.White,
        onSurface = Color(0xFF18181B),
        surfaceVariant = Color(0xFFFFE4E6),
        onSurfaceVariant = Color(0xFF3F3F46),
        error = Color(0xFFDC2626),
        onError = Color.White
    )
    "CYBER_VIOLET" -> lightColorScheme(
        primary = Color(0xFF7C3AED),
        onPrimary = Color.White,
        secondary = Color(0xFF0891B2),
        onSecondary = Color.White,
        tertiary = Color(0xFFDB2777),
        onTertiary = Color.White,
        background = Color(0xFFF5F3FF),
        onBackground = Color(0xFF1E1B4B),
        surface = Color.White,
        onSurface = Color(0xFF1E1B4B),
        surfaceVariant = Color(0xFFEDE9FE),
        onSurfaceVariant = Color(0xFF4C1D95),
        error = Color(0xFFE11D48),
        onError = Color.White
    )
    "GOLD_MAJLIS" -> lightColorScheme(
        primary = Color(0xFFB45309),
        onPrimary = Color.White,
        secondary = Color(0xFF047857),
        onSecondary = Color.White,
        tertiary = Color(0xFFD97706),
        onTertiary = Color.White,
        background = Color(0xFFECFDF5),
        onBackground = Color(0xFF064E3B),
        surface = Color.White,
        onSurface = Color(0xFF064E3B),
        surfaceVariant = Color(0xFFD1FAE5),
        onSurfaceVariant = Color(0xFF065F46),
        error = Color(0xFFDC2626),
        onError = Color.White
    )
    "ULTRA_CLEAN" -> lightColorScheme(
        primary = Color(0xFF0284C7),
        onPrimary = Color.White,
        secondary = Color(0xFF059669),
        onSecondary = Color.White,
        tertiary = Color(0xFFD97706),
        onTertiary = Color.White,
        background = Color(0xFFF0F9FF),
        onBackground = Color(0xFF0F172A),
        surface = Color.White,
        onSurface = Color(0xFF0F172A),
        surfaceVariant = Color(0xFFE0F2FE),
        onSurfaceVariant = Color(0xFF334155),
        error = Color(0xFFDC2626),
        onError = Color.White
    )
    else -> lightColorScheme(
        primary = Color(0xFF1D4ED8),
        onPrimary = Color.White,
        secondary = Color(0xFFD97706),
        onSecondary = Color.White,
        tertiary = Color(0xFF059669),
        onTertiary = Color.White,
        background = Color(0xFFF1F5F9),
        onBackground = Color(0xFF0F172A),
        surface = Color.White,
        onSurface = Color(0xFF0F172A),
        surfaceVariant = Color(0xFFE2E8F0),
        onSurfaceVariant = Color(0xFF334155),
        error = Color(0xFFDC2626),
        onError = Color.White
    )
}

@Composable
fun TahaddiTheme(
    darkTheme: Boolean,
    language: String,
    template: String = "ROYAL_3D",
    content: @Composable () -> Unit
) {
    val direction = if (language == "en") LayoutDirection.Ltr else LayoutDirection.Rtl
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        MaterialTheme(
            colorScheme = if (darkTheme) darkPaletteForTemplate(template) else lightPaletteForTemplate(template),
            content = content
        )
    }
}

fun tr(lang: String, ar: String, en: String): String = if (lang == "en") en else ar
