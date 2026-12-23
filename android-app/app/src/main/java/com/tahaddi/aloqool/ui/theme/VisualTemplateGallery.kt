package com.tahaddi.aloqool.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class VisualTemplatePreviewItem(
    val category: String, // PALETTE, BG, QUESTION, PROFILE, BUTTON, FONT
    val key: String,
    val title: String,
    val accent: Color
)

/**
 * Full Visual Preview Modal — opens when tapping any template card.
 * Shows a large live visual mockup, "Apply Template", optional "Undo Previous", and "Back".
 */
@Composable
fun VisualTemplatePreviewDialog(
    item: VisualTemplatePreviewItem,
    canUndo: Boolean,
    onApply: () -> Unit,
    onUndo: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Visibility, contentDescription = null, tint = item.accent)
                Text(item.title, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.5.dp, item.accent.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                ) {
                    when (item.category) {
                        "PALETTE" -> MiniPaletteArtwork(item.key, item.accent, large = true)
                        "BG" -> MiniBackgroundArtwork(item.key, large = true)
                        "QUESTION" -> MiniQuestionCardArtwork(item.key, item.accent, large = true)
                        "PROFILE" -> MiniProfileCardArtwork(item.key, item.accent, large = true)
                        "BUTTON" -> MiniButtonArtwork(item.key, item.accent, large = true)
                        "FONT" -> MiniFontArtwork(item.key, item.accent, large = true)
                    }
                }
                Text(
                    "معاينة حية للتصميم قبل تطبيقه مباشرة على واجهة اللعبة لجميع اللاعبين.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = item.accent)
            ) {
                Text("تطبيق القالب", fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (canUndo) {
                    TextButton(onClick = {
                        onUndo()
                        onDismiss()
                    }) {
                        Text("استعادة السابق", color = RoyalGold, fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("رجوع")
                }
            }
        }
    )
}

@Composable
fun VisualGallerySection(
    title: String,
    subtitle: String,
    items: List<VisualTemplatePreviewItem>,
    selectedKey: String,
    onPreviewTap: (VisualTemplatePreviewItem) -> Unit
) {
    GameCard3D(accent = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items, key = { "${it.category}_${it.key}" }) { item ->
                val isSelected = item.key == selectedKey
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (isSelected) 2.2.dp else 1.dp,
                        color = if (isSelected) item.accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier
                        .width(148.dp)
                        .clickable { onPreviewTap(item) }
                ) {
                    Column(Modifier.padding(7.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(92.dp)
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            when (item.category) {
                                "PALETTE" -> MiniPaletteArtwork(item.key, item.accent, large = false)
                                "BG" -> MiniBackgroundArtwork(item.key, large = false)
                                "QUESTION" -> MiniQuestionCardArtwork(item.key, item.accent, large = false)
                                "PROFILE" -> MiniProfileCardArtwork(item.key, item.accent, large = false)
                                "BUTTON" -> MiniButtonArtwork(item.key, item.accent, large = false)
                                "FONT" -> MiniFontArtwork(item.key, item.accent, large = false)
                            }
                            if (isSelected) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = RoyalEmerald,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(18.dp)
                                        .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            item.title,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

private fun paletteColors(key: String): Triple<Color, Color, Color> = when (key) {
    "IOS_IPHONE" -> Triple(Color(0xFF000000), Color(0xFF1C1C1E), Color(0xFF007AFF))
    "ESPORTS_PRO" -> Triple(Color(0xFF09090B), Color(0xFF1F1F27), Color(0xFFF43F5E))
    "CYBER_VIOLET" -> Triple(Color(0xFF0D0620), Color(0xFF23144D), Color(0xFFA855F7))
    "GOLD_MAJLIS" -> Triple(Color(0xFF041C16), Color(0xFF103B30), Color(0xFF10B981))
    "ULTRA_CLEAN" -> Triple(Color(0xFF0F172A), Color(0xFF27354A), Color(0xFF38BDF8))
    "MIDNIGHT_ROSE" -> Triple(Color(0xFF1A0714), Color(0xFF3D1631), Color(0xFFEC4899))
    "DESERT_GOLD" -> Triple(Color(0xFF1C130A), Color(0xFF3D2A18), Color(0xFFD97706))
    "OCEAN_GLASS" -> Triple(Color(0xFF041826), Color(0xFF123852), Color(0xFF06B6D4))
    "NEON_MATRIX" -> Triple(Color(0xFF041008), Color(0xFF12301C), Color(0xFF22C55E))
    "AMETHYST_LUX" -> Triple(Color(0xFF120B29), Color(0xFF2C1E5C), Color(0xFF8B5CF6))
    "OBSIDIAN_PRO" -> Triple(Color(0xFF09090B), Color(0xFF27272A), Color(0xFFE4E4E7))
    else -> Triple(RoyalNavy, RoyalCard, RoyalGold)
}

@Composable
private fun MiniPaletteArtwork(key: String, accent: Color, large: Boolean) {
    val (bg, card, primary) = paletteColors(key)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bg, card.copy(alpha = 0.7f))))
            .padding(if (large) 14.dp else 7.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Mini Game Top Bar
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (large) 18.dp else 10.dp).clip(CircleShape).background(primary))
            Box(Modifier.width(if (large) 86.dp else 46.dp).height(if (large) 9.dp else 5.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.85f)))
            Box(Modifier.size(if (large) 14.dp else 8.dp).clip(CircleShape).background(RoyalEmerald))
        }
        // Mini Hero HUD Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(if (large) 12.dp else 7.dp))
                .background(card)
                .border(1.dp, primary.copy(alpha = 0.6f), RoundedCornerShape(if (large) 12.dp else 7.dp))
                .padding(if (large) 10.dp else 5.dp),
            verticalArrangement = Arrangement.spacedBy(if (large) 6.dp else 3.dp)
        ) {
            Text(
                "تحدّي العقول",
                color = Color.White,
                fontSize = if (large) 13.sp else 8.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Box(Modifier.fillMaxWidth(0.75f).height(if (large) 6.dp else 3.dp).clip(RoundedCornerShape(4.dp)).background(primary))
        }
        // Mini Action Grid + Play CTA
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier.weight(1f).height(if (large) 36.dp else 18.dp).clip(RoundedCornerShape(8.dp))
                    .background(Brush.horizontalGradient(listOf(primary, accent))),
                contentAlignment = Alignment.Center
            ) {
                Text("العب الآن", color = Color.White, fontSize = if (large) 11.sp else 7.sp, fontWeight = FontWeight.ExtraBold)
            }
            Box(
                Modifier.weight(1f).height(if (large) 36.dp else 18.dp).clip(RoundedCornerShape(8.dp))
                    .background(card)
                    .border(1.dp, primary.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("الغرف", color = Color.White, fontSize = if (large) 11.sp else 7.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun MiniBackgroundArtwork(style: String, large: Boolean) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val baseColors = when (style) {
            "IOS_MESH" -> listOf(Color(0xFF090D1F), Color(0xFF102A5C))
            "COSMIC_STARS" -> listOf(Color(0xFF050714), Color(0xFF1A103D))
            "GOLDEN_PARTICLES" -> listOf(Color(0xFF1A1205), Color(0xFF3B2406))
            "CYBER_NEON" -> listOf(Color(0xFF0A041A), Color(0xFF1B0B3B))
            "EMERALD_WAVES" -> listOf(Color(0xFF031712), Color(0xFF064E3B))
            "CRIMSON_PULSE" -> listOf(Color(0xFF1F070E), Color(0xFF4C0D22))
            "SUNSET_GLOW" -> listOf(Color(0xFF240F08), Color(0xFF5C1D3A))
            "ARCTIC_MIST" -> listOf(Color(0xFF061A29), Color(0xFF0E3A54))
            "ROYAL_AURORA" -> listOf(Color(0xFF0B1026), Color(0xFF1B2B65))
            else -> listOf(Color(0xFF0B1026), Color(0xFF141C3A))
        }
        drawRect(Brush.verticalGradient(baseColors))
        val orb1 = when (style) {
            "IOS_MESH" -> IosBlue
            "GOLDEN_PARTICLES" -> RoyalGold
            "CYBER_NEON" -> Color(0xFF22D3EE)
            "EMERALD_WAVES" -> RoyalEmerald
            "CRIMSON_PULSE" -> Color(0xFFF43F5E)
            "SUNSET_GLOW" -> Color(0xFFF97316)
            "ARCTIC_MIST" -> Color(0xFF38BDF8)
            else -> RoyalPurple
        }
        drawCircle(Brush.radialGradient(listOf(orb1.copy(alpha = 0.55f), Color.Transparent), Offset(w * 0.25f, h * 0.3f), w * 0.65f))
        drawCircle(Brush.radialGradient(listOf(RoyalGold.copy(alpha = 0.32f), Color.Transparent), Offset(w * 0.8f, h * 0.78f), w * 0.55f))
        if (style == "COSMIC_STARS" || style == "GOLDEN_PARTICLES") {
            val count = if (large) 26 else 14
            for (i in 0 until count) {
                val x = ((i * 73 + 19) % 100) / 100f * w
                val y = ((i * 41 + 11) % 100) / 100f * h
                drawCircle(
                    color = if (style == "GOLDEN_PARTICLES") RoyalGoldLight else Color.White.copy(alpha = 0.8f),
                    radius = if (large) 2.5f else 1.6f,
                    center = Offset(x, y)
                )
            }
        }
        if (style == "CYBER_NEON") {
            val step = if (large) 24f else 14f
            var y = h * 0.45f
            while (y < h) {
                drawLine(Color(0xFF22D3EE).copy(alpha = 0.28f), Offset(0f, y), Offset(w, y), 1f)
                y += step
            }
        }
    }
}

@Composable
private fun MiniQuestionCardArtwork(style: String, accent: Color, large: Boolean) {
    val borderColor = when (style) {
        "MILLIONAIRE_STAGE" -> Color(0xFF38BDF8)
        "NEON_BORDER" -> Color(0xFF22D3EE)
        "ESPORTS_HUD" -> Color(0xFFF43F5E)
        "ROYAL_FRAME", "GOLD_ELEGANT" -> RoyalGold
        "IOS_GLASS" -> Color.White.copy(alpha = 0.3f)
        else -> accent
    }
    val corner = when (style) {
        "ESPORTS_HUD" -> 6.dp
        "IOS_GLASS" -> 16.dp
        else -> 12.dp
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0C1226))
            .padding(if (large) 14.dp else 6.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(corner))
                .background(if (style == "GRADIENT_POP") Brush.linearGradient(listOf(Color(0xFF312E81), Color(0xFF701A75))) else Brush.verticalGradient(listOf(Color(0xFF1C274E), Color(0xFF131B38))))
                .border(1.5.dp, borderColor, RoundedCornerShape(corner))
                .padding(if (large) 12.dp else 5.dp)
        ) {
            Text(
                "ما هي عاصمة الدولة العباسية؟",
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (large) 13.sp else 7.sp,
                maxLines = 2
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(RoyalEmerald.copy(alpha = 0.25f)).border(1.dp, RoyalEmerald, RoundedCornerShape(8.dp)).padding(vertical = if (large) 8.dp else 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("أ. بغداد", color = Color.White, fontSize = if (large) 11.sp else 7.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1E293B)).border(1.dp, borderColor.copy(alpha = 0.4f), RoundedCornerShape(8.dp)).padding(vertical = if (large) 8.dp else 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("ب. دمشق", color = Color.White, fontSize = if (large) 11.sp else 7.sp)
            }
        }
    }
}

@Composable
private fun MiniProfileCardArtwork(style: String, accent: Color, large: Boolean) {
    val bannerColors = when (style) {
        "GOLD_VIP", "ROYAL_BANNER" -> listOf(Color(0xFF78350F), Color(0xFF1E1B4B))
        "ESPORTS_CARD" -> listOf(Color(0xFF881337), Color(0xFF18181B))
        "NEON_GAMER" -> listOf(Color(0xFF3B0764), Color(0xFF0E7490))
        "IOS_CONTACT" -> listOf(Color(0xFF1C1C1E), Color(0xFF2C2C2E))
        else -> listOf(Color(0xFF1E3A8A), Color(0xFF0F172A))
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(bannerColors))
            .padding(if (large) 14.dp else 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(if (large) 56.dp else 28.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.25f))
                .border(2.dp, accent, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text("ع", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = if (large) 20.sp else 11.sp)
        }
        Spacer(Modifier.height(if (large) 8.dp else 3.dp))
        Text("فارس العقول", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = if (large) 14.sp else 8.sp)
        Text("Lv.42 • 85 فوز", color = RoyalGoldLight, fontSize = if (large) 11.sp else 7.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MiniButtonArtwork(style: String, accent: Color, large: Boolean) {
    val corner = when (style) {
        "PILL_GRADIENT" -> 50.dp
        "ESPORTS_SHARP" -> 6.dp
        "IOS_GLASS" -> 14.dp
        else -> 12.dp
    }
    val isOutline = style == "NEON_OUTLINE"
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0D132B))
            .padding(if (large) 24.dp else 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (large) 52.dp else 32.dp)
                .clip(RoundedCornerShape(corner))
                .background(
                    if (isOutline) Brush.horizontalGradient(listOf(accent.copy(alpha = 0.18f), accent.copy(alpha = 0.08f)))
                    else Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.72f)))
                )
                .border(
                    width = if (isOutline) 2.dp else 1.dp,
                    color = if (isOutline) accent else Color.White.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(corner)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "بدء التحدي الآن",
                color = if (isOutline) accent else Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (large) 15.sp else 9.sp
            )
        }
    }
}

@Composable
private fun MiniFontArtwork(fontStyle: String, accent: Color, large: Boolean) {
    val family = DesignStudioCatalog.fontFamilyFor(fontStyle)
    val weight = when (fontStyle) {
        "BOLD_GAMING" -> FontWeight.Black
        "ELEGANT_THIN" -> FontWeight.Light
        else -> FontWeight.Bold
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
            .padding(if (large) 16.dp else 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "تحدّي العقول",
            fontFamily = family,
            fontWeight = weight,
            color = accent,
            fontSize = if (large) 24.sp else 13.sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "ساحة الذكاء والمنافسة • 123",
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            color = Color.White.copy(alpha = 0.85f),
            fontSize = if (large) 13.sp else 8.sp,
            textAlign = TextAlign.Center
        )
    }
}
