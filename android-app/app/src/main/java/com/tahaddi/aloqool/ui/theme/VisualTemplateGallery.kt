package com.tahaddi.aloqool.ui.theme

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tahaddi.aloqool.R
import com.tahaddi.aloqool.data.model.CustomTemplateItem

data class VisualTemplatePreviewItem(
    val id: String,
    val category: String, // BG, LOGO, BUTTON, PROFILE, LOGIN, HOME, QUESTION, RESULT, ROOM, TRANSITION, PALETTE, FONT
    val key: String,
    val title: String,
    val description: String,
    val accent: Color
)

/**
 * Maps built-in illustrated background keys to their bundled high-art WebP drawables.
 */
fun backgroundDrawableFor(style: String): Int? = when (style) {
    "ART_CYBER" -> R.drawable.tpl_bg_cyber
    "ART_SPACE" -> R.drawable.tpl_bg_space
    "ART_ROYAL_PALACE" -> R.drawable.tpl_bg_royal_palace
    "ART_GOLDEN_ARENA" -> R.drawable.tpl_bg_golden_arena
    "ART_NEON_CITY" -> R.drawable.tpl_bg_neon_city
    "ART_CRIMSON_DUEL" -> R.drawable.tpl_bg_crimson_duel
    "ART_ARCTIC_GLASS" -> R.drawable.tpl_bg_arctic_glass
    else -> null
}

fun buildAllBuiltInTemplateItems(): List<VisualTemplatePreviewItem> {
    val out = mutableListOf<VisualTemplatePreviewItem>()
    var idx = 1
    DesignStudioCatalog.animatedBgs.forEach { (k, label) ->
        out += VisualTemplatePreviewItem("TPL-${idx++}", "BG", k, label, "خلفية ألعاب كاملة تنعكس على جميع الشاشات", RoyalBlue)
    }
    DesignStudioCatalog.logoStyles.forEach { (k, label) ->
        out += VisualTemplatePreviewItem("TPL-${idx++}", "LOGO", k, label, "إطار ومظهر شعار وهوية اللعبة", RoyalGold)
    }
    DesignStudioCatalog.buttonStyles.forEach { (k, label) ->
        out += VisualTemplatePreviewItem("TPL-${idx++}", "BUTTON", k, label, "تصميم وشكل جميع أزرار التفاعل", RoyalEmerald)
    }
    DesignStudioCatalog.profileStyles.forEach { (k, label) ->
        out += VisualTemplatePreviewItem("TPL-${idx++}", "PROFILE", k, label, "تصميم بطاقة وبانر الملف الشخصي", RoyalPurple)
    }
    DesignStudioCatalog.loginStyles.forEach { (k, label) ->
        out += VisualTemplatePreviewItem("TPL-${idx++}", "LOGIN", k, label, "تصميم شاشة تسجيل الدخول والترحيب", RoyalGold)
    }
    DesignStudioCatalog.homeStyles.forEach { (k, label) ->
        out += VisualTemplatePreviewItem("TPL-${idx++}", "HOME", k, label, "تنظيم وشكل الصفحة الرئيسية للعبة", RoyalBlue)
    }
    DesignStudioCatalog.questionStyles.forEach { (k, label) ->
        out += VisualTemplatePreviewItem("TPL-${idx++}", "QUESTION", k, label, "تصميم بطاقة السؤال وأزرار الخيارات", RoyalGold)
    }
    DesignStudioCatalog.resultStyles.forEach { (k, label) ->
        out += VisualTemplatePreviewItem("TPL-${idx++}", "RESULT", k, label, "تصميم شاشة النتائج والتتويج", RoyalEmerald)
    }
    DesignStudioCatalog.roomStyles.forEach { (k, label) ->
        out += VisualTemplatePreviewItem("TPL-${idx++}", "ROOM", k, label, "تصميم غرف اللعب والدردشة الصوتية", RoyalPurple)
    }
    DesignStudioCatalog.transitionStyles.forEach { (k, label) ->
        out += VisualTemplatePreviewItem("TPL-${idx++}", "TRANSITION", k, label, "حركة وسرعة التنقل بين الصفحات", Color(0xFF38BDF8))
    }
    DesignStudioCatalog.palettes.forEach { (k, label, c) ->
        out += VisualTemplatePreviewItem("TPL-${idx++}", "PALETTE", k, label, "لوحة ألوان وهوية متكاملة للتطبيق", c)
    }
    DesignStudioCatalog.fontStyles.forEach { (k, label) ->
        out += VisualTemplatePreviewItem("TPL-${idx++}", "FONT", k, label, "خط عربي واضح لقراءة الأسئلة والقوائم", RoyalGold)
    }
    return out
}

/**
 * Full Visual Preview Modal — opens when tapping any built-in template card.
 * Shows large real artwork preview, template ID, description, Favorite toggle, Apply, Undo, and Back.
 */
@Composable
fun VisualTemplatePreviewDialog(
    item: VisualTemplatePreviewItem,
    isFavorite: Boolean,
    canUndo: Boolean,
    customLogoUri: String?,
    onToggleFavorite: () -> Unit,
    onApply: () -> Unit,
    onUndo: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, tint = item.accent)
                    Column {
                        Text(item.title, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${item.id} • ${categoryArabicLabel(item.category)}", fontSize = 11.sp, color = RoyalGold)
                    }
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "مفضلة",
                        tint = if (isFavorite) RoyalCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.5.dp, item.accent.copy(alpha = 0.75f), RoundedCornerShape(20.dp))
                ) {
                    TemplateArtworkRenderer(item = item, large = true, customLogoUri = customLogoUri)
                }
                Text(
                    item.description,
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
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (canUndo) {
                    TextButton(onClick = {
                        onUndo()
                        onDismiss()
                    }) {
                        Text("استعادة السابق", color = RoyalGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("رجوع", fontSize = 12.sp)
                }
            }
        }
    )
}

/**
 * Dialog for Owner to upload a new custom visual template directly from phone gallery.
 */
@Composable
fun CustomTemplateUploadDialog(
    photoUri: Uri,
    loading: Boolean,
    onSubmit: (name: String, description: String, category: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf("BG") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.CloudUpload, contentDescription = null, tint = RoyalEmerald)
                Text("رفع قالب جديد من الهاتف", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.5.dp, RoyalEmerald, RoundedCornerShape(16.dp))
                ) {
                    AsyncImage(
                        model = photoUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم القالب") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("وصف القالب") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("اختر التصنيف:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DesignStudioCatalog.templateCategories10.take(10)) { (code, label) ->
                        FilterChip(
                            selected = selectedCat == code,
                            onClick = { selectedCat = code },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !loading && name.trim().length >= 2,
                colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald),
                onClick = { onSubmit(name.trim(), desc.trim(), selectedCat) }
            ) {
                Text(if (loading) "جاري الرفع..." else "نشر القالب الآن", color = Color.White, fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

/**
 * Dialog for previewing, editing, publishing/hiding, applying, or deleting an Owner-uploaded cloud template.
 */
@Composable
fun CustomTemplateManageDialog(
    item: CustomTemplateItem,
    onApply: () -> Unit,
    onSaveEdit: (name: String, desc: String, sortOrder: Int, published: Boolean) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(item.id) { mutableStateOf(item.name) }
    var desc by remember(item.id) { mutableStateOf(item.description) }
    var sortText by remember(item.id) { mutableStateOf(item.sortOrder.toString()) }
    var published by remember(item.id) { mutableStateOf(item.isPublished) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(item.name, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                Text("${categoryArabicLabel(item.category)} • مرات الاستخدام: ${item.usageCount}", fontSize = 11.sp, color = RoyalGold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.5.dp, RoyalGold, RoundedCornerShape(16.dp))
                ) {
                    SmartImage(source = item.imageDataUri, contentDescription = null, modifier = Modifier.fillMaxSize())
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم القالب") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("الوصف") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = sortText,
                        onValueChange = { sortText = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text("الترتيب") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1.2f)) {
                        Text(if (published) "منشور" else "مخفي", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Switch(checked = published, onCheckedChange = { published = it })
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald),
                    onClick = {
                        onApply()
                        onDismiss()
                    }
                ) {
                    Text("تطبيق", color = Color.White, fontWeight = FontWeight.ExtraBold)
                }
                Button(
                    onClick = {
                        onSaveEdit(name, desc, sortText.toIntOrNull() ?: 0, published)
                        onDismiss()
                    }
                ) {
                    Text("حفظ التعديل")
                }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    onDelete()
                    onDismiss()
                }) {
                    Text("حذف", color = RoyalCrimson, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onDismiss) { Text("إغلاق") }
            }
        }
    )
}

fun categoryArabicLabel(cat: String): String =
    DesignStudioCatalog.templateCategories10.firstOrNull { it.first == cat }?.second ?: cat

@Composable
fun VisualTemplateGridCard(
    item: VisualTemplatePreviewItem,
    isSelected: Boolean,
    isFavorite: Boolean,
    customLogoUri: String?,
    onToggleFavorite: () -> Unit,
    onPreviewTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isSelected) 2.2.dp else 1.dp,
            color = if (isSelected) item.accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
        ),
        modifier = modifier.clickable { onPreviewTap() }
    ) {
        Column(Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp)
                    .clip(RoundedCornerShape(13.dp))
            ) {
                TemplateArtworkRenderer(item = item, large = false, customLogoUri = customLogoUri)
                // Template ID chip
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier.align(Alignment.TopStart).padding(5.dp)
                ) {
                    Text(
                        item.id,
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                // Favorite heart toggle
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f))
                        .clickable { onToggleFavorite() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = null,
                        tint = if (isFavorite) RoyalCrimson else Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
                if (isSelected) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = RoyalEmerald,
                        modifier = Modifier.align(Alignment.BottomStart).padding(5.dp)
                    ) {
                        Text(
                            "مُطبّق ✓",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                item.title,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                categoryArabicLabel(item.category),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = item.accent.copy(alpha = 0.16f),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "معاينة وتطبيق",
                        color = item.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun TemplateArtworkRenderer(
    item: VisualTemplatePreviewItem,
    large: Boolean,
    customLogoUri: String?
) {
    when (item.category) {
        "BG" -> MiniBackgroundArtwork(item.key, large)
        "LOGO" -> MiniLogoArtwork(item.key, customLogoUri, large)
        "BUTTON" -> MiniButtonArtwork(item.key, item.accent, large)
        "PROFILE" -> MiniProfileCardArtwork(item.key, item.accent, large)
        "LOGIN" -> MiniLoginArtwork(item.key, customLogoUri, large)
        "HOME" -> MiniHomeArtwork(item.key, large)
        "QUESTION" -> MiniQuestionCardArtwork(item.key, item.accent, large)
        "RESULT" -> MiniResultArtwork(item.key, large)
        "ROOM" -> MiniRoomArtwork(item.key, large)
        "TRANSITION" -> MiniTransitionArtwork(item.key, large)
        "PALETTE" -> MiniPaletteArtwork(item.key, item.accent, large)
        "FONT" -> MiniFontArtwork(item.key, item.accent, large)
    }
}

@Composable
private fun MiniBackgroundArtwork(style: String, large: Boolean) {
    val drawableId = backgroundDrawableFor(style)
    if (drawableId != null) {
        Image(
            painter = painterResource(drawableId),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        return
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val base = when (style) {
            "COSMIC_STARS" -> listOf(Color(0xFF050714), Color(0xFF1F1147))
            "GOLDEN_PARTICLES" -> listOf(Color(0xFF1C1304), Color(0xFF422806))
            else -> listOf(Color(0xFF0A0F1E), Color(0xFF141E36))
        }
        drawRect(Brush.verticalGradient(base))
        if (style != "NONE") {
            val count = if (large) 32 else 16
            for (i in 0 until count) {
                val x = ((i * 73 + 19) % 100) / 100f * w
                val y = ((i * 41 + 11) % 100) / 100f * h
                drawCircle(
                    color = if (style == "GOLDEN_PARTICLES") RoyalGoldLight else Color.White.copy(alpha = 0.85f),
                    radius = if (large) 3.2f else 2f,
                    center = Offset(x, y)
                )
            }
        }
    }
}

@Composable
private fun MiniLogoArtwork(style: String, customLogoUri: String?, large: Boolean) {
    val bgRes = when (style) {
        "NEON_HEX_GLOW" -> R.drawable.tpl_bg_cyber
        "IOS_SQUIRCLE" -> R.drawable.tpl_bg_arctic_glass
        "ESPORTS_SHIELD" -> R.drawable.tpl_bg_crimson_duel
        "EMERALD_CREST" -> R.drawable.tpl_bg_royal_palace
        else -> R.drawable.tpl_bg_golden_arena
    }
    val shape = when (style) {
        "IOS_SQUIRCLE" -> RoundedCornerShape(if (large) 28.dp else 14.dp)
        "ESPORTS_SHIELD" -> RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 28.dp, bottomEnd = 28.dp)
        "NEON_HEX_GLOW" -> RoundedCornerShape(if (large) 16.dp else 10.dp)
        else -> CircleShape
    }
    val ring = when (style) {
        "NEON_HEX_GLOW" -> Color(0xFF22D3EE)
        "IOS_SQUIRCLE" -> Color(0xFF0A84FF)
        "ESPORTS_SHIELD" -> Color(0xFFF43F5E)
        "EMERALD_CREST" -> RoyalEmerald
        "MINIMAL_CLEAN" -> Color.White
        else -> RoyalGold
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Image(painterResource(bgRes), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        Box(
            modifier = Modifier
                .size(if (large) 112.dp else 62.dp)
                .shadow(6.dp, shape)
                .clip(shape)
                .border(3.dp, ring, shape)
        ) {
            if (!customLogoUri.isNullOrBlank()) {
                SmartImage(source = customLogoUri, contentDescription = null, modifier = Modifier.fillMaxSize())
            } else {
                Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

private data class ButtonPreviewSpec(
    val bg: Color,
    val topColor: Color,
    val botColor: Color,
    val lipColor: Color,
    val cornerDp: androidx.compose.ui.unit.Dp,
    val isNeon: Boolean,
    val hasLip: Boolean,
    val label: String
)

@Composable
private fun MiniButtonArtwork(style: String, accent: Color, large: Boolean) {
    val spec = when (style) {
        "3D_BEVEL" -> ButtonPreviewSpec(Color(0xFF0E1630), Color(0xFFFBBF24), Color(0xFFD97706), Color(0xFF92400E), 16.dp, false, true, "زر 3D بارز")
        "NEON_OUTLINE" -> ButtonPreviewSpec(Color(0xFF06091A), Color(0xFF22D3EE), Color(0xFFA855F7), Color.Transparent, 10.dp, true, false, "زر نيون متوهج")
        "PILL_GRADIENT" -> ButtonPreviewSpec(Color(0xFF140B29), Color(0xFFA855F7), Color(0xFFEC4899), Color.Transparent, 50.dp, false, false, "زر كبسولة متدرج")
        "IOS_GLASS" -> ButtonPreviewSpec(Color(0xFF0B1C38), Color(0xFF0A84FF), Color(0xFF005BBB), Color.Transparent, 14.dp, false, false, "زر iOS زجاجي")
        "ESPORTS_SHARP" -> ButtonPreviewSpec(Color(0xFF17080E), Color(0xFFF43F5E), Color(0xFFBE123C), Color(0xFF881337), 5.dp, false, true, "زر Esports حاد")
        else -> ButtonPreviewSpec(Color(0xFF0F172A), Color(0xFF334155), Color(0xFF1E293B), Color.Transparent, 12.dp, false, false, "زر مسطّح هادئ")
    }
    val h = if (large) 56.dp else 36.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(spec.bg)
            .padding(if (large) 24.dp else 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(if (spec.hasLip) h + 7.dp else h)) {
            if (spec.hasLip) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(h)
                        .align(Alignment.BottomCenter)
                        .clip(RoundedCornerShape(spec.cornerDp))
                        .background(spec.lipColor)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(h)
                    .align(Alignment.TopCenter)
                    .clip(RoundedCornerShape(spec.cornerDp))
                    .background(
                        if (spec.isNeon) Brush.horizontalGradient(listOf(spec.topColor.copy(alpha = 0.22f), spec.botColor.copy(alpha = 0.14f)))
                        else Brush.horizontalGradient(listOf(spec.topColor, spec.botColor))
                    )
                    .border(
                        width = if (spec.isNeon) 2.5.dp else 1.2.dp,
                        brush = if (spec.isNeon) Brush.horizontalGradient(listOf(spec.topColor, spec.botColor))
                        else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.5f), Color.Transparent)),
                        shape = RoundedCornerShape(spec.cornerDp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    spec.label,
                    color = if (spec.isNeon) spec.topColor else if (style == "3D_BEVEL") Color(0xFF111827) else Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = if (large) 16.sp else 10.sp
                )
            }
        }
    }
}

@Composable
private fun MiniLoginArtwork(style: String, customLogoUri: String?, large: Boolean) {
    val bgRes = when (style) {
        "CYBER_PORTAL" -> R.drawable.tpl_bg_cyber
        "IOS_MINIMAL" -> R.drawable.tpl_bg_arctic_glass
        "ESPORTS_GATE" -> R.drawable.tpl_bg_crimson_duel
        "COSMIC_WELCOME" -> R.drawable.tpl_bg_space
        "GOLD_VIP" -> R.drawable.tpl_bg_golden_arena
        else -> R.drawable.tpl_bg_royal_palace
    }
    val accent = when (style) {
        "CYBER_PORTAL" -> Color(0xFF22D3EE)
        "IOS_MINIMAL" -> Color(0xFF0A84FF)
        "ESPORTS_GATE" -> Color(0xFFF43F5E)
        "COSMIC_WELCOME" -> Color(0xFFA855F7)
        else -> RoyalGold
    }
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(bgRes), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)))
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.84f)
                .clip(RoundedCornerShape(if (large) 18.dp else 10.dp))
                .background(Color(0xCC0D142B))
                .border(1.2.dp, accent, RoundedCornerShape(if (large) 18.dp else 10.dp))
                .padding(if (large) 14.dp else 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (large) 8.dp else 4.dp)
        ) {
            Box(Modifier.size(if (large) 40.dp else 22.dp).clip(CircleShape).border(1.5.dp, accent, CircleShape)) {
                if (!customLogoUri.isNullOrBlank()) SmartImage(customLogoUri, null, Modifier.fillMaxSize())
                else Image(painterResource(R.drawable.ic_launcher_foreground), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Text("تحدّي العقول", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = if (large) 14.sp else 8.sp)
            Box(
                Modifier.fillMaxWidth().height(if (large) 30.dp else 16.dp).clip(RoundedCornerShape(8.dp)).background(accent),
                contentAlignment = Alignment.Center
            ) {
                Text("دخول Google", color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (large) 11.sp else 7.sp)
            }
        }
    }
}

@Composable
private fun MiniHomeArtwork(style: String, large: Boolean) {
    val bgRes = when (style) {
        "ESPORTS_DECK" -> R.drawable.tpl_bg_crimson_duel
        "IOS_CLEAN" -> R.drawable.tpl_bg_arctic_glass
        "LUXURY_GOLD" -> R.drawable.tpl_bg_golden_arena
        "GLASS_CARDS" -> R.drawable.tpl_bg_space
        "COMPACT_FAST" -> R.drawable.tpl_bg_neon_city
        else -> R.drawable.tpl_bg_royal_palace
    }
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(bgRes), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
        Column(
            modifier = Modifier.fillMaxSize().padding(if (large) 12.dp else 6.dp),
            verticalArrangement = Arrangement.spacedBy(if (large) 8.dp else 4.dp)
        ) {
            Box(
                Modifier.fillMaxWidth().height(if (large) 42.dp else 22.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xCC162040))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text("فارس العقول • Lv.45", color = RoyalGoldLight, fontSize = if (large) 12.sp else 7.sp, fontWeight = FontWeight.ExtraBold)
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Image(painterResource(R.drawable.art_private_room), null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)))
                Image(painterResource(R.drawable.art_challenge_duel), null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)))
            }
        }
    }
}

@Composable
private fun MiniResultArtwork(style: String, large: Boolean) {
    val accent = when (style) {
        "ESPORTS_PODIUM" -> Color(0xFFF43F5E)
        "NEON_VICTORY" -> Color(0xFF22D3EE)
        "IOS_CLEAN" -> Color(0xFF0A84FF)
        "ROYAL_CROWN" -> Color(0xFFA855F7)
        else -> RoyalGold
    }
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.art_leaderboard_trophy), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.3f), Color.Black.copy(alpha = 0.82f)))))
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).padding(if (large) 14.dp else 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("انتصار أسطوري!", color = accent, fontWeight = FontWeight.Black, fontSize = if (large) 18.sp else 10.sp)
            Text("+180 XP • #1", color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (large) 12.sp else 8.sp)
        }
    }
}

@Composable
private fun MiniRoomArtwork(style: String, large: Boolean) {
    val accent = when (style) {
        "ESPORTS_LOBBY" -> Color(0xFFF43F5E)
        "NEON_ARENA" -> Color(0xFF22D3EE)
        "IOS_SHEET" -> Color(0xFF0A84FF)
        "MAJLIS_GOLD" -> RoyalEmerald
        else -> RoyalGold
    }
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.art_public_rooms), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
        Column(
            modifier = Modifier.fillMaxSize().padding(if (large) 14.dp else 6.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(shape = RoundedCornerShape(8.dp), color = accent.copy(alpha = 0.85f)) {
                Text("غرفة صوتية • #4821", color = Color.White, fontSize = if (large) 11.sp else 7.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                repeat(4) { i ->
                    Box(
                        Modifier.size(if (large) 38.dp else 20.dp).clip(CircleShape)
                            .background(if (i < 2) accent.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.15f))
                            .border(1.5.dp, if (i < 2) accent else Color.White.copy(alpha = 0.3f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Mic, null, tint = Color.White, modifier = Modifier.size(if (large) 18.dp else 10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniTransitionArtwork(style: String, large: Boolean) {
    val (color, badge, speed) = when (style) {
        "IOS_SPRING" -> Triple(Color(0xFF0A84FF), "Spring iOS", "180ms")
        "ZOOM_FADE" -> Triple(Color(0xFFA855F7), "Zoom + Fade", "160ms")
        "VERTICAL_RISE" -> Triple(RoyalEmerald, "Slide Up", "150ms")
        "CROSSFADE_PURE" -> Triple(RoyalGold, "Pure Fade", "130ms")
        "INSTANT_FAST" -> Triple(Color(0xFFF43F5E), "Instant 0ms", "0ms")
        else -> Triple(Color(0xFF38BDF8), "60fps Slide", "150ms")
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(Color(0xFF0B1124), color.copy(alpha = 0.35f))))
            .padding(if (large) 16.dp else 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(if (large) 44.dp else 24.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.2f)))
            Icon(Icons.Default.DoubleArrow, null, tint = color, modifier = Modifier.size(if (large) 30.dp else 18.dp))
            Box(Modifier.size(if (large) 48.dp else 28.dp).clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.85f)))
        }
        Spacer(Modifier.height(if (large) 12.dp else 6.dp))
        Text(badge, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = if (large) 15.sp else 9.sp)
        Text("سرعة الانتقال: $speed", color = color, fontSize = if (large) 12.sp else 8.sp, fontWeight = FontWeight.Bold)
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (large) 18.dp else 10.dp).clip(CircleShape).background(primary))
            Box(Modifier.width(if (large) 86.dp else 46.dp).height(if (large) 9.dp else 5.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.85f)))
            Box(Modifier.size(if (large) 14.dp else 8.dp).clip(CircleShape).background(RoyalEmerald))
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(if (large) 12.dp else 7.dp))
                .background(card)
                .border(1.dp, primary.copy(alpha = 0.6f), RoundedCornerShape(if (large) 12.dp else 7.dp))
                .padding(if (large) 10.dp else 5.dp),
            verticalArrangement = Arrangement.spacedBy(if (large) 6.dp else 3.dp)
        ) {
            Text("تحدّي العقول", color = Color.White, fontSize = if (large) 13.sp else 8.sp, fontWeight = FontWeight.ExtraBold)
            Box(Modifier.fillMaxWidth(0.75f).height(if (large) 6.dp else 3.dp).clip(RoundedCornerShape(4.dp)).background(primary))
        }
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
private fun MiniQuestionCardArtwork(style: String, accent: Color, large: Boolean) {
    val borderColor = when (style) {
        "MILLIONAIRE_STAGE" -> Color(0xFF38BDF8)
        "NEON_BORDER" -> Color(0xFF22D3EE)
        "ESPORTS_HUD" -> Color(0xFFF43F5E)
        "ROYAL_FRAME" -> RoyalGold
        "IOS_GLASS" -> Color.White.copy(alpha = 0.35f)
        else -> accent
    }
    val corner = when (style) {
        "ESPORTS_HUD" -> 5.dp
        "IOS_GLASS" -> 18.dp
        else -> 12.dp
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A1024))
            .padding(if (large) 14.dp else 6.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(corner))
                .background(
                    if (style == "GRADIENT_POP") Brush.linearGradient(listOf(Color(0xFF312E81), Color(0xFF701A75)))
                    else Brush.verticalGradient(listOf(Color(0xFF1C274E), Color(0xFF131B38)))
                )
                .border(1.8.dp, borderColor, RoundedCornerShape(corner))
                .padding(if (large) 12.dp else 5.dp)
        ) {
            Text(
                "ما هي عاصمة الدولة العباسية؟",
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (large) 13.sp else 7.5.sp,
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
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1E293B)).border(1.dp, borderColor.copy(alpha = 0.45f), RoundedCornerShape(8.dp)).padding(vertical = if (large) 8.dp else 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("ب. دمشق", color = Color.White, fontSize = if (large) 11.sp else 7.sp)
            }
        }
    }
}

@Composable
private fun MiniProfileCardArtwork(style: String, accent: Color, large: Boolean) {
    val bgRes = when (style) {
        "GOLD_VIP" -> R.drawable.tpl_bg_golden_arena
        "ESPORTS_CARD" -> R.drawable.tpl_bg_crimson_duel
        "NEON_GAMER" -> R.drawable.tpl_bg_cyber
        "ROYAL_BANNER" -> R.drawable.tpl_bg_royal_palace
        "IOS_CONTACT" -> null
        else -> R.drawable.tpl_bg_space
    }
    val ring = when (style) {
        "GOLD_VIP", "ROYAL_BANNER" -> RoyalGold
        "ESPORTS_CARD" -> Color(0xFFF43F5E)
        "NEON_GAMER" -> Color(0xFF22D3EE)
        "IOS_CONTACT" -> Color(0xFF0A84FF)
        else -> accent
    }
    Box(Modifier.fillMaxSize()) {
        if (bgRes != null) {
            Image(painterResource(bgRes), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFF0E213E), Color(0xFF131D30))))
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .align(Alignment.Center)
                    .background(ring.copy(alpha = 0.45f))
            )
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(if (large) 14.dp else 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(if (large) 58.dp else 30.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF10182F))
                    .border(2.2.dp, ring, CircleShape)
                    .padding(2.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(ring.copy(alpha = 0.25f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("ف", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = if (large) 22.sp else 12.sp)
                }
            }
            Spacer(Modifier.height(if (large) 8.dp else 3.dp))
            Text("فارس العقول", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = if (large) 14.sp else 8.sp)
            Surface(shape = RoundedCornerShape(8.dp), color = ring.copy(alpha = 0.28f)) {
                Text(
                    "Lv.42 • 85 فوز",
                    color = Color.White,
                    fontSize = if (large) 11.sp else 7.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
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
