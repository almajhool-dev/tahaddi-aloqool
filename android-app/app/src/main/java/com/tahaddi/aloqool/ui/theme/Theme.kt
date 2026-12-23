package com.tahaddi.aloqool.ui.theme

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

private val DarkColors = darkColorScheme(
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

private val LightColors = lightColorScheme(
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

@Composable
fun TahaddiTheme(
    darkTheme: Boolean,
    language: String,
    content: @Composable () -> Unit
) {
    val direction = if (language == "en") LayoutDirection.Ltr else LayoutDirection.Rtl
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content
        )
    }
}

fun tr(lang: String, ar: String, en: String): String = if (lang == "en") en else ar
