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
    val category: String, // BUTTON, SETTINGS, BG, HOME, PROFILE, QUESTION, ROOM, LOGO, LOGIN, RESULT, PALETTE, TRANSITION, FONT
    val key: String,
    val title: String,
    val description: String,
    val accent: Color,
    val secondaryColor: Color = accent.copy(alpha = 0.7f),
    val configUpdates: Map<String, String> = emptyMap()
)

private data class AccentFinish(val code: String, val nameAr: String, val hex: String, val color: Color)

private val finishes12 = listOf(
    AccentFinish("gold", "ذهبي ملكي", "#F59E0B", Color(0xFFF59E0B)),
    AccentFinish("cyan", "سايبر سماوي", "#22D3EE", Color(0xFF22D3EE)),
    AccentFinish("emerald", "زمردي", "#10B981", Color(0xFF10B981)),
    AccentFinish("crimson", "قرمزي ناري", "#F43F5E", Color(0xFFF43F5E)),
    AccentFinish("violet", "بنفسجي نيون", "#A855F7", Color(0xFFA855F7)),
    AccentFinish("iosblue", "أزرق iOS", "#0A84FF", Color(0xFF0A84FF)),
    AccentFinish("rose", "وردي أنيق", "#EC4899", Color(0xFFEC4899)),
    AccentFinish("amber", "كهرماني", "#F97316", Color(0xFFF97316)),
    AccentFinish("teal", "فيروزي", "#14B8A6", Color(0xFF14B8A6)),
    AccentFinish("silver", "فضي بلاتيني", "#CBD5E1", Color(0xFFCBD5E1)),
    AccentFinish("lime", "ليموني حيوي", "#84CC16", Color(0xFF84CC16)),
    AccentFinish("indigo", "نيلي عميق", "#6366F1", Color(0xFF6366F1))
)

private val bgGrades8 = listOf(
    AccentFinish("pure", "أصلي نقي", "", Color(0xFF38BDF8)),
    AccentFinish("cyan", "توهّج سايبر", "#22D3EE", Color(0xFF22D3EE)),
    AccentFinish("gold", "دفء ذهبي", "#F59E0B", Color(0xFFF59E0B)),
    AccentFinish("emerald", "ضباب زمردي", "#10B981", Color(0xFF10B981)),
    AccentFinish("violet", "سديم بنفسجي", "#A855F7", Color(0xFFA855F7)),
    AccentFinish("crimson", "صدام ناري", "#F43F5E", Color(0xFFF43F5E)),
    AccentFinish("obsidian", "أوبسيديان داكن", "#090D16", Color(0xFF94A3B8)),
    AccentFinish("rose", "شفق وردي", "#EC4899", Color(0xFFEC4899))
)

/**
 * Lazily cached 520 distinct visual templates — ZERO main-thread allocation on Admin open.
 */
object BuiltInTemplatesCache {
    val all: List<VisualTemplatePreviewItem> by lazy { buildAllBuiltInTemplateItems() }
}

fun backgroundDrawableFor(style: String): Int? = when (style) {
    "ART_CYBER" -> R.drawable.tpl_bg_cyber
    "ART_SPACE" -> R.drawable.tpl_bg_space
    "ART_ROYAL_PALACE" -> R.drawable.tpl_bg_royal_palace
    "ART_GOLDEN_ARENA" -> R.drawable.tpl_bg_golden_arena
    "ART_NEON_CITY" -> R.drawable.tpl_bg_neon_city
    "ART_CRIMSON_DUEL" -> R.drawable.tpl_bg_crimson_duel
    "ART_ARCTIC_GLASS" -> R.drawable.tpl_bg_arctic_glass
    "ART_DUEL_SWORDS" -> R.drawable.art_challenge_duel
    "ART_VAULT_GATE" -> R.drawable.art_private_room
    "ART_GLOBAL_STADIUM" -> R.drawable.art_public_rooms
    else -> null
}

fun buildAllBuiltInTemplateItems(): List<VisualTemplatePreviewItem> {
    val out = ArrayList<VisualTemplatePreviewItem>(520)
    var idx = 1
    fun nextId(): String = "TPL-${idx++.toString().padStart(3, '0')}"

    // 1. BUTTONS: 6 architectures × 12 finishes = 72
    DesignStudioCatalog.buttonStyles.forEach { (arch, archName) ->
        finishes12.forEach { f ->
            out += VisualTemplatePreviewItem(
                id = nextId(),
                category = "BUTTON",
                key = "${arch}_${f.code}",
                title = "$archName — ${f.nameAr}",
                description = "يطبق شكل الزر ($archName) مع اللون (${f.nameAr}) على جميع أزرار اللعبة.",
                accent = f.color,
                configUpdates = mapOf("buttonStyle" to arch, "buttonAccentHex" to f.hex)
            )
        }
    }

    // 2. SETTINGS: 5 architectures × 12 finishes = 60
    DesignStudioCatalog.settingsStyles.forEach { (arch, archName) ->
        finishes12.forEach { f ->
            out += VisualTemplatePreviewItem(
                id = nextId(),
                category = "SETTINGS",
                key = "${arch}_${f.code}",
                title = "$archName — ${f.nameAr}",
                description = "يطبق تصميم شاشة الإعدادات والقوائم ($archName) بلون (${f.nameAr}).",
                accent = f.color,
                configUpdates = mapOf("settingsStyle" to arch, "settingsAccentHex" to f.hex)
            )
        }
    }

    // 3. BACKGROUNDS: 8 illustrated WebP scenes × 8 atmospheric color grades = 64
    DesignStudioCatalog.animatedBgs.forEach { (bgKey, bgName) ->
        bgGrades8.forEach { g ->
            out += VisualTemplatePreviewItem(
                id = nextId(),
                category = "BG",
                key = "${bgKey}_${g.code}",
                title = "$bgName — ${g.nameAr}",
                description = "خلفية مصوّرة عالية الدقة ($bgName) بدرجة (${g.nameAr}) لكافة الشاشات.",
                accent = g.color,
                secondaryColor = if (g.hex.isNotBlank()) DesignStudioCatalog.parseHexColor(g.hex, g.color) else Color.Transparent,
                configUpdates = mapOf("animatedBg" to bgKey, "bgTintHex" to g.hex)
            )
        }
    }

    // 4. HOME: 8 styles × 6 finishes = 48
    DesignStudioCatalog.homeStyles.forEach { (k, name) ->
        finishes12.take(6).forEach { f ->
            out += VisualTemplatePreviewItem(
                id = nextId(),
                category = "HOME",
                key = "${k}_${f.code}",
                title = "$name — ${f.nameAr}",
                description = "تصميم وتنسيق الصفحة الرئيسية بنمط $name.",
                accent = f.color,
                configUpdates = mapOf("homeStyle" to k, "buttonAccentHex" to f.hex)
            )
        }
    }

    // 5. PROFILE: 8 styles × 6 finishes = 48
    DesignStudioCatalog.profileStyles.forEach { (k, name) ->
        finishes12.take(6).forEach { f ->
            out += VisualTemplatePreviewItem(
                id = nextId(),
                category = "PROFILE",
                key = "${k}_${f.code}",
                title = "$name — ${f.nameAr}",
                description = "بطاقة ملف شخصي مستقيمة ومتماثلة بنمط $name.",
                accent = f.color,
                configUpdates = mapOf("profileTemplate" to k)
            )
        }
    }

    // 6. QUESTION: 8 styles × 6 finishes = 48
    DesignStudioCatalog.questionStyles.forEach { (k, name) ->
        finishes12.take(6).forEach { f ->
            out += VisualTemplatePreviewItem(
                id = nextId(),
                category = "QUESTION",
                key = "${k}_${f.code}",
                title = "$name — ${f.nameAr}",
                description = "تصميم بطاقة السؤال وخيارات الإجابة بنمط $name.",
                accent = f.color,
                configUpdates = mapOf("questionTemplate" to k)
            )
        }
    }

    // 7. ROOM: 8 styles × 6 finishes = 48
    DesignStudioCatalog.roomStyles.forEach { (k, name) ->
        finishes12.take(6).forEach { f ->
            out += VisualTemplatePreviewItem(
                id = nextId(),
                category = "ROOM",
                key = "${k}_${f.code}",
                title = "$name — ${f.nameAr}",
                description = "تصميم غرف اللعب والدردشة الصوتية بنمط $name.",
                accent = f.color,
                configUpdates = mapOf("roomTemplate" to k)
            )
        }
    }

    // 8. LOGO: 6 styles × 6 finishes = 36
    DesignStudioCatalog.logoStyles.forEach { (k, name) ->
        finishes12.take(6).forEach { f ->
            out += VisualTemplatePreviewItem(
                id = nextId(),
                category = "LOGO",
                key = "${k}_${f.code}",
                title = "$name — ${f.nameAr}",
                description = "إطار شعار اللعبة داخل البداية والدخول والرئيسية.",
                accent = f.color,
                configUpdates = mapOf("logoStyle" to k)
            )
        }
    }

    // 9. LOGIN: 6 styles × 6 finishes = 36
    DesignStudioCatalog.loginStyles.forEach { (k, name) ->
        finishes12.take(6).forEach { f ->
            out += VisualTemplatePreviewItem(
                id = nextId(),
                category = "LOGIN",
                key = "${k}_${f.code}",
                title = "$name — ${f.nameAr}",
                description = "تصميم شاشة تسجيل الدخول عبر Google.",
                accent = f.color,
                configUpdates = mapOf("loginStyle" to k)
            )
        }
    }

    // 10. RESULT: 6 styles × 6 finishes = 36
    DesignStudioCatalog.resultStyles.forEach { (k, name) ->
        finishes12.take(6).forEach { f ->
            out += VisualTemplatePreviewItem(
                id = nextId(),
                category = "RESULT",
                key = "${k}_${f.code}",
                title = "$name — ${f.nameAr}",
                description = "تصميم شاشة نتائج المباراة والتتويج.",
                accent = f.color,
                configUpdates = mapOf("resultStyle" to k)
            )
        }
    }

    // 11. PALETTE: 12
    DesignStudioCatalog.palettes.forEach { (k, label, c) ->
        out += VisualTemplatePreviewItem(
            id = nextId(),
            category = "PALETTE",
            key = k,
            title = label,
            description = "لوحة ألوان وهوية متكاملة للتطبيق.",
            accent = c,
            configUpdates = mapOf("uiTemplate" to k, "iosMode" to (k == "IOS_IPHONE").toString())
        )
    }

    // 12. TRANSITION: 6
    DesignStudioCatalog.transitionStyles.forEach { (k, label) ->
        out += VisualTemplatePreviewItem(
            id = nextId(),
            category = "TRANSITION",
            key = k,
            title = label,
            description = "حركة وسرعة الانتقال بين صفحات اللعبة.",
            accent = Color(0xFF38BDF8),
            configUpdates = mapOf("transitionStyle" to k)
        )
    }

    // 13. FONT: 6
    DesignStudioCatalog.fontStyles.forEach { (k, label) ->
        out += VisualTemplatePreviewItem(
            id = nextId(),
            category = "FONT",
            key = k,
            title = label,
            description = "خط عربي واضح لقراءة الأسئلة والقوائم.",
            accent = RoyalGold,
            configUpdates = mapOf("fontStyle" to k)
        )
    }

    return out
}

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
                        Text(item.title, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        .height(225.dp)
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
                TextButton(onClick = onDismiss) { Text("رجوع", fontSize = 12.sp) }
            }
        }
    )
}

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
                    AsyncImage(model = photoUri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم القالب") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("وصف القالب") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                Text("اختر التصنيف:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DesignStudioCatalog.templateCategories10.take(10)) { (code, label) ->
                        FilterChip(selected = selectedCat == code, onClick = { selectedCat = code }, label = { Text(label, fontSize = 11.sp) })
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
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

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
                    onClick = { onApply(); onDismiss() }
                ) { Text("تطبيق", color = Color.White, fontWeight = FontWeight.ExtraBold) }
                Button(onClick = { onSaveEdit(name, desc, sortText.toIntOrNull() ?: 0, published); onDismiss() }) { Text("حفظ التعديل") }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onDelete(); onDismiss() }) { Text("حذف", color = RoyalCrimson, fontWeight = FontWeight.Bold) }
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
                    .height(112.dp)
                    .clip(RoundedCornerShape(13.dp))
            ) {
                TemplateArtworkRenderer(item = item, large = false, customLogoUri = customLogoUri)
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
            Text(item.title, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(categoryArabicLabel(item.category), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Spacer(Modifier.height(5.dp))
            Surface(shape = RoundedCornerShape(8.dp), color = item.accent.copy(alpha = 0.16f), modifier = Modifier.fillMaxWidth()) {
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

@Composable
fun TemplateArtworkRenderer(item: VisualTemplatePreviewItem, large: Boolean, customLogoUri: String?) {
    val arch = item.configUpdates.values.firstOrNull().orEmpty()
    when (item.category) {
        "BUTTON" -> MiniButtonArtwork(item.configUpdates["buttonStyle"] ?: arch, item.accent, large)
        "SETTINGS" -> MiniSettingsArtwork(item.configUpdates["settingsStyle"] ?: arch, item.accent, large)
        "BG" -> MiniBackgroundArtwork(item.configUpdates["animatedBg"] ?: arch, item.configUpdates["bgTintHex"].orEmpty(), large)
        "LOGO" -> MiniLogoArtwork(item.configUpdates["logoStyle"] ?: arch, item.accent, customLogoUri, large)
        "PROFILE" -> MiniProfileCardArtwork(item.configUpdates["profileTemplate"] ?: arch, item.accent, large)
        "LOGIN" -> MiniLoginArtwork(item.configUpdates["loginStyle"] ?: arch, item.accent, customLogoUri, large)
        "HOME" -> MiniHomeArtwork(item.configUpdates["homeStyle"] ?: arch, item.accent, large)
        "QUESTION" -> MiniQuestionCardArtwork(item.configUpdates["questionTemplate"] ?: arch, item.accent, large)
        "RESULT" -> MiniResultArtwork(item.configUpdates["resultStyle"] ?: arch, item.accent, large)
        "ROOM" -> MiniRoomArtwork(item.configUpdates["roomTemplate"] ?: arch, item.accent, large)
        "TRANSITION" -> MiniTransitionArtwork(item.key, large)
        "PALETTE" -> MiniPaletteArtwork(item.key, item.accent, large)
        "FONT" -> MiniFontArtwork(item.key, item.accent, large)
    }
}

@Composable
private fun MiniBackgroundArtwork(style: String, tintHex: String, large: Boolean) {
    val drawableId = backgroundDrawableFor(style)
    if (drawableId != null) {
        Box(Modifier.fillMaxSize()) {
            Image(painter = painterResource(drawableId), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (tintHex.isNotBlank()) {
                val tint = DesignStudioCatalog.parseHexColor(tintHex, Color.Transparent)
                Box(Modifier.fillMaxSize().background(tint.copy(alpha = 0.28f)))
            }
        }
        return
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF0A0F1E), Color(0xFF141E36))))
    }
}

@Composable
private fun MiniSettingsArtwork(style: String, accent: Color, large: Boolean) {
    val bg = when (style) {
        "CYBER_CONSOLE" -> Color(0xFF070C1E)
        "IOS_GROUPED" -> Color(0xFF0C0F14)
        "ESPORTS_TACTICAL" -> Color(0xFF140B10)
        "GLASS_FROST" -> Color(0xFF121A2F)
        else -> Color(0xFF111629)
    }
    val rowCorner = if (style == "ESPORTS_TACTICAL") 6.dp else if (style == "IOS_GROUPED") 12.dp else 10.dp
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .padding(if (large) 14.dp else 7.dp),
        verticalArrangement = Arrangement.spacedBy(if (large) 8.dp else 5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(if (large) 10.dp else 6.dp).clip(CircleShape).background(accent))
            Text("إعدادات اللعبة", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = if (large) 12.sp else 7.5.sp)
        }
        repeat(if (large) 4 else 3) { i ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(rowCorner))
                    .background(Color.White.copy(alpha = if (style == "GLASS_FROST") 0.12f else 0.06f))
                    .border(0.8.dp, accent.copy(alpha = if (i == 0) 0.7f else 0.25f), RoundedCornerShape(rowCorner))
                    .padding(horizontal = if (large) 10.dp else 6.dp, vertical = if (large) 8.dp else 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.fillMaxWidth(0.55f).height(if (large) 6.dp else 3.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.7f)))
                Box(
                    Modifier
                        .size(width = if (large) 26.dp else 16.dp, height = if (large) 13.dp else 8.dp)
                        .clip(CircleShape)
                        .background(if (i % 2 == 0) accent else Color.White.copy(alpha = 0.22f))
                )
            }
        }
    }
}

@Composable
private fun MiniButtonArtwork(style: String, accent: Color, large: Boolean) {
    val cornerDp = when (style) {
        "PILL_GRADIENT" -> 50.dp
        "ESPORTS_SHARP" -> 5.dp
        "IOS_GLASS" -> 14.dp
        "NEON_OUTLINE" -> 10.dp
        "SOFT_FLAT" -> 12.dp
        else -> 16.dp
    }
    val isNeon = style == "NEON_OUTLINE"
    val hasLip = style == "3D_BEVEL" || style == "ESPORTS_SHARP"
    val botColor = Color(
        red = (accent.red * 0.72f).coerceIn(0f, 1f),
        green = (accent.green * 0.72f).coerceIn(0f, 1f),
        blue = (accent.blue * 0.72f).coerceIn(0f, 1f),
        alpha = 1f
    )
    val lipColor = Color(
        red = (accent.red * 0.45f).coerceIn(0f, 1f),
        green = (accent.green * 0.45f).coerceIn(0f, 1f),
        blue = (accent.blue * 0.45f).coerceIn(0f, 1f),
        alpha = 1f
    )
    val h = if (large) 56.dp else 36.dp
    val lum = 0.299f * accent.red + 0.587f * accent.green + 0.114f * accent.blue
    val txtColor = if (isNeon) accent else if (lum > 0.65f) Color(0xFF0F172A) else Color.White

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF090E1E))
            .padding(if (large) 24.dp else 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(if (hasLip) h + 7.dp else h)) {
            if (hasLip) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(h)
                        .align(Alignment.BottomCenter)
                        .clip(RoundedCornerShape(cornerDp))
                        .background(lipColor)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(h)
                    .align(Alignment.TopCenter)
                    .clip(RoundedCornerShape(cornerDp))
                    .background(
                        if (isNeon) Brush.horizontalGradient(listOf(accent.copy(alpha = 0.24f), accent.copy(alpha = 0.08f)))
                        else Brush.horizontalGradient(listOf(accent, botColor))
                    )
                    .border(
                        width = if (isNeon) 2.2.dp else 1.2.dp,
                        color = if (isNeon) accent else Color.White.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(cornerDp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text("العب الآن", color = txtColor, fontWeight = FontWeight.ExtraBold, fontSize = if (large) 16.sp else 10.sp)
            }
        }
    }
}

@Composable
private fun MiniLogoArtwork(style: String, accent: Color, customLogoUri: String?, large: Boolean) {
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
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Image(painterResource(bgRes), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        Box(
            modifier = Modifier
                .size(if (large) 112.dp else 62.dp)
                .shadow(6.dp, shape)
                .clip(shape)
                .border(3.dp, accent, shape)
        ) {
            if (!customLogoUri.isNullOrBlank()) SmartImage(source = customLogoUri, contentDescription = null, modifier = Modifier.fillMaxSize())
            else Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun MiniLoginArtwork(style: String, accent: Color, customLogoUri: String?, large: Boolean) {
    val bgRes = when (style) {
        "CYBER_PORTAL" -> R.drawable.tpl_bg_cyber
        "IOS_MINIMAL" -> R.drawable.tpl_bg_arctic_glass
        "ESPORTS_GATE" -> R.drawable.tpl_bg_crimson_duel
        "COSMIC_WELCOME" -> R.drawable.tpl_bg_space
        "GOLD_VIP" -> R.drawable.tpl_bg_golden_arena
        else -> R.drawable.tpl_bg_royal_palace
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
            Box(Modifier.fillMaxWidth().height(if (large) 30.dp else 16.dp).clip(RoundedCornerShape(8.dp)).background(accent), contentAlignment = Alignment.Center) {
                Text("دخول Google", color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (large) 11.sp else 7.sp)
            }
        }
    }
}

@Composable
private fun MiniHomeArtwork(style: String, accent: Color, large: Boolean) {
    val bgRes = when (style) {
        "ESPORTS_DECK" -> R.drawable.tpl_bg_crimson_duel
        "IOS_CLEAN" -> R.drawable.tpl_bg_arctic_glass
        "LUXURY_GOLD" -> R.drawable.tpl_bg_golden_arena
        "GLASS_CARDS", "COSMIC_STAGE" -> R.drawable.tpl_bg_space
        "CYBER_HUB" -> R.drawable.tpl_bg_cyber
        "COMPACT_FAST" -> R.drawable.tpl_bg_neon_city
        else -> R.drawable.tpl_bg_royal_palace
    }
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(bgRes), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
        Column(modifier = Modifier.fillMaxSize().padding(if (large) 12.dp else 6.dp), verticalArrangement = Arrangement.spacedBy(if (large) 8.dp else 4.dp)) {
            Box(
                Modifier.fillMaxWidth().height(if (large) 42.dp else 22.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xEE131C36))
                    .border(1.dp, accent, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text("فارس العقول • Lv.45", color = accent, fontSize = if (large) 12.sp else 7.sp, fontWeight = FontWeight.ExtraBold)
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Image(painterResource(R.drawable.art_private_room), null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)))
                Image(painterResource(R.drawable.art_challenge_duel), null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)))
            }
        }
    }
}

@Composable
private fun MiniResultArtwork(style: String, accent: Color, large: Boolean) {
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.art_leaderboard_trophy), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.3f), Color.Black.copy(alpha = 0.82f)))))
        Column(modifier = Modifier.align(Alignment.BottomCenter).padding(if (large) 14.dp else 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("انتصار أسطوري!", color = accent, fontWeight = FontWeight.Black, fontSize = if (large) 18.sp else 10.sp)
            Text("+180 XP • #1", color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (large) 12.sp else 8.sp)
        }
    }
}

@Composable
private fun MiniRoomArtwork(style: String, accent: Color, large: Boolean) {
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.art_public_rooms), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
        Column(modifier = Modifier.fillMaxSize().padding(if (large) 14.dp else 6.dp), verticalArrangement = Arrangement.SpaceBetween) {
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
                    ) { Icon(Icons.Default.Mic, null, tint = Color.White, modifier = Modifier.size(if (large) 18.dp else 10.dp)) }
                }
            }
        }
    }
}

@Composable
private fun MiniTransitionArtwork(style: String, large: Boolean) {
    val (color, badge, speed) = when (style) {
        "IOS_SPRING" -> Triple(Color(0xFF0A84FF), "Spring iOS", "160ms")
        "ZOOM_FADE" -> Triple(Color(0xFFA855F7), "Zoom + Fade", "130ms")
        "VERTICAL_RISE" -> Triple(RoyalEmerald, "Slide Up", "130ms")
        "CROSSFADE_PURE" -> Triple(RoyalGold, "Pure Fade", "90ms")
        "INSTANT_FAST" -> Triple(Color(0xFFF43F5E), "Instant 0ms", "0ms")
        else -> Triple(Color(0xFF38BDF8), "Fast Slide", "120ms")
    }
    Column(
        modifier = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF0B1124), color.copy(alpha = 0.35f)))).padding(if (large) 16.dp else 8.dp),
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
        modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(bg, card.copy(alpha = 0.7f)))).padding(if (large) 14.dp else 7.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (large) 18.dp else 10.dp).clip(CircleShape).background(primary))
            Box(Modifier.width(if (large) 86.dp else 46.dp).height(if (large) 9.dp else 5.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.85f)))
            Box(Modifier.size(if (large) 14.dp else 8.dp).clip(CircleShape).background(RoyalEmerald))
        }
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(if (large) 12.dp else 7.dp)).background(card)
                .border(1.dp, primary.copy(alpha = 0.6f), RoundedCornerShape(if (large) 12.dp else 7.dp)).padding(if (large) 10.dp else 5.dp),
            verticalArrangement = Arrangement.spacedBy(if (large) 6.dp else 3.dp)
        ) {
            Text("تحدّي العقول", color = Color.White, fontSize = if (large) 13.sp else 8.sp, fontWeight = FontWeight.ExtraBold)
            Box(Modifier.fillMaxWidth(0.75f).height(if (large) 6.dp else 3.dp).clip(RoundedCornerShape(4.dp)).background(primary))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f).height(if (large) 36.dp else 18.dp).clip(RoundedCornerShape(8.dp)).background(Brush.horizontalGradient(listOf(primary, accent))), contentAlignment = Alignment.Center) {
                Text("العب الآن", color = Color.White, fontSize = if (large) 11.sp else 7.sp, fontWeight = FontWeight.ExtraBold)
            }
            Box(Modifier.weight(1f).height(if (large) 36.dp else 18.dp).clip(RoundedCornerShape(8.dp)).background(card).border(1.dp, primary.copy(alpha = 0.4f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                Text("الغرف", color = Color.White, fontSize = if (large) 11.sp else 7.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun MiniQuestionCardArtwork(style: String, accent: Color, large: Boolean) {
    val corner = if (style == "ESPORTS_HUD") 5.dp else if (style == "IOS_GLASS") 18.dp else 12.dp
    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xFF0A1024)).padding(if (large) 14.dp else 6.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(corner))
                .background(Brush.verticalGradient(listOf(Color(0xFF1C274E), Color(0xFF131B38))))
                .border(1.8.dp, accent, RoundedCornerShape(corner)).padding(if (large) 12.dp else 5.dp)
        ) {
            Text("ما هي عاصمة الدولة العباسية؟", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = if (large) 13.sp else 7.5.sp, maxLines = 2)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(RoyalEmerald.copy(alpha = 0.25f)).border(1.dp, RoyalEmerald, RoundedCornerShape(8.dp)).padding(vertical = if (large) 8.dp else 3.dp), contentAlignment = Alignment.Center) {
                Text("أ. بغداد", color = Color.White, fontSize = if (large) 11.sp else 7.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1E293B)).border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp)).padding(vertical = if (large) 8.dp else 3.dp), contentAlignment = Alignment.Center) {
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
    Box(Modifier.fillMaxSize()) {
        if (bgRes != null) {
            Image(painterResource(bgRes), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
        } else {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0E213E), Color(0xFF131D30)))))
            Box(Modifier.fillMaxWidth().height(1.dp).align(Alignment.Center).background(accent.copy(alpha = 0.55f)))
        }
        Column(modifier = Modifier.fillMaxSize().padding(if (large) 14.dp else 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(
                modifier = Modifier.size(if (large) 58.dp else 30.dp).clip(CircleShape).background(Color(0xFF10182F)).border(2.2.dp, accent, CircleShape).padding(2.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.fillMaxSize().clip(CircleShape).background(accent.copy(alpha = 0.25f)).border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape), contentAlignment = Alignment.Center) {
                    Text("ف", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = if (large) 22.sp else 12.sp)
                }
            }
            Spacer(Modifier.height(if (large) 8.dp else 3.dp))
            Text("فارس العقول", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = if (large) 14.sp else 8.sp)
            Surface(shape = RoundedCornerShape(8.dp), color = accent.copy(alpha = 0.28f)) {
                Text("Lv.42 • 85 فوز", color = Color.White, fontSize = if (large) 11.sp else 7.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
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
        modifier = Modifier.fillMaxSize().background(Color(0xFF0F172A)).padding(if (large) 16.dp else 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("تحدّي العقول", fontFamily = family, fontWeight = weight, color = accent, fontSize = if (large) 24.sp else 13.sp)
        Spacer(Modifier.height(4.dp))
        Text("ساحة الذكاء والمنافسة • 123", fontFamily = family, fontWeight = FontWeight.Normal, color = Color.White.copy(alpha = 0.85f), fontSize = if (large) 13.sp else 8.sp, textAlign = TextAlign.Center)
    }
}
