package com.tahaddi.aloqool.ui.theme

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tahaddi.aloqool.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * High-speed LRU-cached image decoder supporting BOTH `data:image/...;base64,...` data URIs
 * (which Coil AsyncImage does NOT decode natively) AND standard `https://` URLs.
 */
object SmartImageCache {
    private val cache = LruCache<String, ImageBitmap>(48)

    fun keyFor(source: String): String = "${source.length}_${source.hashCode()}_${source.takeLast(16)}"

    fun get(source: String): ImageBitmap? = cache.get(keyFor(source))

    fun put(source: String, bitmap: ImageBitmap) {
        cache.put(keyFor(source), bitmap)
    }
}

@Composable
fun SmartImage(
    source: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fallback: @Composable () -> Unit = {}
) {
    if (source.startsWith("data:image", ignoreCase = true)) {
        val cached = remember(source) { SmartImageCache.get(source) }
        val decoded by produceState<ImageBitmap?>(initialValue = cached, key1 = source) {
            if (value == null) {
                value = withContext(Dispatchers.Default) {
                    runCatching {
                        val commaIdx = source.indexOf(',')
                        if (commaIdx <= 0) return@runCatching null
                        val raw = Base64.decode(source.substring(commaIdx + 1), Base64.DEFAULT)
                        val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return@runCatching null
                        val img = bmp.asImageBitmap()
                        SmartImageCache.put(source, img)
                        img
                    }.getOrNull()
                }
            }
        }
        if (decoded != null) {
            Image(
                bitmap = decoded!!,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier
            )
        } else {
            fallback()
        }
    } else {
        AsyncImage(
            model = source,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    }
}

/**
 * Smooth Hardware-Accelerated Background + Custom Admin Image Background.
 * Static gradient mode uses 0% continuous CPU/GPU for ultra-fast battery-friendly scrolling.
 */
@Composable
fun AnimatedGameBackground(
    style: String,
    customBgUri: String?,
    modifier: Modifier = Modifier
) {
    val bgBase = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        bgBase,
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        bgBase
                    )
                )
            )
    ) {
        // Optional Admin-uploaded Custom Background Image (supports Base64 & HTTPS!)
        if (!customBgUri.isNullOrBlank()) {
            SmartImage(
                source = customBgUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgBase.copy(alpha = 0.36f))
            )
        }

        if (style != "NONE") {
            val infinite = rememberInfiniteTransition(label = "bgAnim")
            val phase by infinite.animateFloat(
                initialValue = 0f,
                targetValue = (2 * PI).toFloat(),
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 12000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "phase"
            )

            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                when (style) {
                    "COSMIC_STARS" -> {
                        for (i in 0 until 26) {
                            val seed = i * 1.618f
                            val x = ((sin(seed * 3.1f + phase * 0.15f) * 0.5f + 0.5f) * w)
                            val y = (((i * 0.039f + phase / (2 * PI).toFloat()) % 1f) * h)
                            val r = 2.5f + (i % 4) * 1.6f
                            val alpha = 0.25f + 0.45f * ((sin(phase * 2f + i) + 1f) / 2f)
                            drawCircle(
                                color = if (i % 3 == 0) RoyalGoldLight.copy(alpha = alpha) else Color.White.copy(alpha = alpha),
                                radius = r,
                                center = Offset(x, y)
                            )
                        }
                    }
                    "GOLDEN_PARTICLES" -> {
                        for (i in 0 until 20) {
                            val x = ((cos(i * 1.9f + phase * 0.4f) * 0.45f + 0.5f) * w)
                            val y = h - (((i * 0.052f + phase / (2 * PI).toFloat()) % 1f) * h)
                            val r = 4f + (i % 5) * 3f
                            drawCircle(
                                color = RoyalGold.copy(alpha = 0.22f),
                                radius = r * 2.2f,
                                center = Offset(x, y)
                            )
                            drawCircle(
                                color = RoyalGoldLight.copy(alpha = 0.55f),
                                radius = r,
                                center = Offset(x, y)
                            )
                        }
                    }
                    "CYBER_NEON" -> {
                        val gridStep = 90f
                        val shiftY = (phase / (2 * PI).toFloat()) * gridStep
                        var y = shiftY % gridStep
                        while (y < h) {
                            drawLine(
                                color = primary.copy(alpha = 0.14f),
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 1.5f
                            )
                            y += gridStep
                        }
                        var x = 0f
                        while (x < w) {
                            drawLine(
                                color = secondary.copy(alpha = 0.10f),
                                start = Offset(x, 0f),
                                end = Offset(x, h),
                                strokeWidth = 1.2f
                            )
                            x += gridStep
                        }
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(primary.copy(alpha = 0.26f), Color.Transparent),
                                center = Offset(w * (0.5f + 0.3f * cos(phase)), h * 0.25f),
                                radius = w * 0.65f
                            )
                        )
                    }
                    "EMERALD_WAVES" -> {
                        val cx1 = w * (0.25f + 0.25f * sin(phase))
                        val cy1 = h * (0.22f + 0.08f * cos(phase))
                        val cx2 = w * (0.75f + 0.20f * cos(phase))
                        val cy2 = h * (0.78f + 0.08f * sin(phase))
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(RoyalEmerald.copy(alpha = 0.28f), Color.Transparent),
                                center = Offset(cx1, cy1),
                                radius = w * 0.7f
                            )
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(RoyalGold.copy(alpha = 0.20f), Color.Transparent),
                                center = Offset(cx2, cy2),
                                radius = w * 0.65f
                            )
                        )
                    }
                    "IOS_MESH" -> {
                        val cx1 = w * (0.28f + 0.18f * sin(phase))
                        val cy1 = h * (0.18f + 0.08f * cos(phase))
                        val cx2 = w * (0.74f - 0.16f * cos(phase))
                        val cy2 = h * (0.76f + 0.09f * sin(phase))
                        drawCircle(Brush.radialGradient(listOf(IosBlue.copy(alpha = 0.24f), Color.Transparent), Offset(cx1, cy1), w * 0.78f))
                        drawCircle(Brush.radialGradient(listOf(Color(0xFF5E5CE6).copy(alpha = 0.20f), Color.Transparent), Offset(cx2, cy2), w * 0.72f))
                    }
                    "CRIMSON_PULSE" -> {
                        val pulseR = w * (0.62f + 0.12f * sin(phase * 2f))
                        drawCircle(Brush.radialGradient(listOf(Color(0xFFF43F5E).copy(alpha = 0.26f), Color.Transparent), Offset(w * 0.5f, h * 0.25f), pulseR))
                        drawCircle(Brush.radialGradient(listOf(RoyalGold.copy(alpha = 0.18f), Color.Transparent), Offset(w * 0.5f, h * 0.85f), w * 0.6f))
                    }
                    "SUNSET_GLOW" -> {
                        val cx = w * (0.5f + 0.25f * cos(phase))
                        drawCircle(Brush.radialGradient(listOf(Color(0xFFF97316).copy(alpha = 0.24f), Color.Transparent), Offset(cx, h * 0.2f), w * 0.75f))
                        drawCircle(Brush.radialGradient(listOf(Color(0xFFEC4899).copy(alpha = 0.20f), Color.Transparent), Offset(w - cx, h * 0.8f), w * 0.72f))
                    }
                    "ARCTIC_MIST" -> {
                        val cx = w * (0.3f + 0.3f * sin(phase))
                        drawCircle(Brush.radialGradient(listOf(Color(0xFF38BDF8).copy(alpha = 0.22f), Color.Transparent), Offset(cx, h * 0.25f), w * 0.75f))
                        drawCircle(Brush.radialGradient(listOf(Color(0xFF2DD4BF).copy(alpha = 0.18f), Color.Transparent), Offset(w - cx, h * 0.75f), w * 0.70f))
                    }
                    else -> { // ROYAL_AURORA (default smooth 60fps aurora)
                        val cx1 = w * (0.2f + 0.25f * sin(phase))
                        val cy1 = h * (0.18f + 0.08f * cos(phase))
                        val cx2 = w * (0.8f - 0.22f * cos(phase))
                        val cy2 = h * (0.75f + 0.10f * sin(phase))
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(primary.copy(alpha = 0.22f), Color.Transparent),
                                center = Offset(cx1, cy1),
                                radius = w * 0.72f
                            )
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(secondary.copy(alpha = 0.20f), Color.Transparent),
                                center = Offset(cx2, cy2),
                                radius = w * 0.68f
                            )
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tactile 3D Raised Game Button with glossy gradient top, beveled 3D depth lip,
 * and smooth press-down animation (Ludo King / Supercell 3D feel).
 */
@Composable
fun GameButton3D(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    topColor: Color = Color(0xFFFBBF24),
    bottomColor: Color = Color(0xFFD97706),
    lipColor: Color = Color(0xFF92400E),
    textColor: Color = Color(0xFF111827),
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 58.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val topOffset by animateDpAsState(targetValue = if (pressed || !enabled) 5.dp else 0.dp, label = "btn3dOff")

    Box(
        modifier = modifier
            .height(height + 6.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
    ) {
        // 3D Base / Lip (lightweight 2dp shadow for silky 60/120fps scrolling)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .align(Alignment.BottomCenter)
                .shadow(2.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .background(if (enabled) lipColor else Color(0xFF334155))
        )
        // Raised Glossy Face
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .offset(y = topOffset)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    if (enabled) Brush.verticalGradient(listOf(topColor, bottomColor))
                    else Brush.verticalGradient(listOf(Color(0xFF475569), Color(0xFF334155)))
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent)),
                    shape = RoundedCornerShape(20.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = textColor, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = text,
                    color = if (enabled) textColor else Color(0xFFCBD5E1),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * 3D Layered Glass-Bevel Royal Card (GPU-optimized for zero scroll lag).
 */
@Composable
fun GameCard3D(
    modifier: Modifier = Modifier,
    accent: Color = RoyalGold,
    content: @Composable ColumnScope.() -> Unit
) {
    val design = LocalDesignConfig.current
    val shape = RoundedCornerShape(design.cardCornerDp)
    val borderWidth = if (design.isIosMode) 0.8.dp else 1.5.dp
    val effectiveAccent = if (design.isIosMode) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f) else accent

    Box(
        modifier = modifier
            .shadow(if (design.isIosMode) 1.dp else 3.dp, shape)
            .clip(shape)
            .background(
                if (design.isIosMode) {
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.94f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                        )
                    )
                }
            )
            .border(
                width = borderWidth,
                brush = Brush.verticalGradient(listOf(effectiveAccent.copy(alpha = 0.65f), effectiveAccent.copy(alpha = 0.14f))),
                shape = shape
            )
    ) {
        Column(modifier = Modifier.padding(if (design.isIosMode) 16.dp else 20.dp), content = content)
    }
}

/**
 * Glowing 3D App Logo — supports instant live override from Admin Studio!
 */
@Composable
fun AppLogo3D(size: Dp = 116.dp, customLogoUri: String? = null) {
    val design = LocalDesignConfig.current
    val ringColor = if (design.isIosMode) IosBlue else RoyalGold
    Box(
        modifier = Modifier
            .size(size)
            .shadow(3.dp, CircleShape)
            .clip(CircleShape)
            .border(2.5.dp, Brush.linearGradient(listOf(ringColor.copy(alpha = 0.9f), ringColor, Color(0xFFB45309))), CircleShape)
    ) {
        val defaultLogo: @Composable () -> Unit = {
            Image(
                painter = painterResource(id = R.drawable.app_logo_3d),
                contentDescription = "تحدّي العقول",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (!customLogoUri.isNullOrBlank()) {
            SmartImage(
                source = customLogoUri,
                contentDescription = "تحدّي العقول",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                fallback = defaultLogo
            )
        } else {
            defaultLogo()
        }
    }
}

/**
 * Real In-App Mandatory Auto-Updater Overlay (downloads APK with 0..100% progress bar & launches native installer).
 */
@Composable
fun ForceUpdateOverlay3D(
    language: String,
    latestVersion: String,
    message: String,
    updateUrl: String,
    isAdmin: Boolean = false,
    onAdminBypass: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var statusLabel by remember { mutableStateOf("") }
    var statusError by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(RoyalNavy, Color(0xFF172554), RoyalNavy)))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(14.dp))
                Text(
                    text = tr(language, "تحديث جديد جاهز ($latestVersion)", "New Update Ready ($latestVersion)"),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = message.ifBlank {
                        tr(language, "يتوفر إصدار جديد بمزايا وأمان أقوى — اضغط تحديث للتنزيل والتثبيت المباشر من داخل التطبيق.", "A new update is ready — tap Update to download & install directly inside the app.")
                    },
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp
                )
                if (downloading || progress > 0) {
                    Spacer(Modifier.height(16.dp))
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { (progress / 100f).coerceIn(0f, 1f) },
                        color = RoyalEmerald,
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        statusLabel.ifBlank {
                            tr(language, "جاري تنزيل التحديث داخل التطبيق... $progress%", "Downloading update in-app... $progress%")
                        },
                        fontWeight = FontWeight.Bold,
                        color = RoyalGold,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
                if (!statusError.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(statusError!!, color = RoyalCrimson, fontSize = 12.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(20.dp))
                GameButton3D(
                    text = when {
                        downloading -> tr(language, "جاري التنزيل ($progress%)...", "Downloading ($progress%)...")
                        progress == 100 -> tr(language, "تثبيت التحديث الآن", "Install Update Now")
                        else -> tr(language, "تحديث مباشر من داخل التطبيق", "Update Now In-App")
                    },
                    icon = Icons.Default.SystemUpdate,
                    enabled = !downloading,
                    onClick = {
                        val target = updateUrl.ifBlank { "https://almajhool-dev.github.io/tahaddi-aloqool/tahaddi-v5.0.1.apk" }
                        downloading = true
                        statusError = null
                        scope.launch {
                            val res = com.tahaddi.aloqool.service.InAppUpdater.downloadAndInstall(context, target) { pct, label ->
                                progress = pct
                                statusLabel = label
                            }
                            downloading = false
                            res.onFailure { err ->
                                statusError = err.message ?: "تعذّر التحديث المباشر"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.TextButton(
                    onClick = {
                        val target = updateUrl.ifBlank { "https://almajhool-dev.github.io/tahaddi-aloqool/tahaddi-v5.0.1.apk" }
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) }
                    }
                ) {
                    Text(tr(language, "أو فتح رابط التنزيل بالمتصفح", "Or open download link in browser"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (isAdmin && onAdminBypass != null) {
                    androidx.compose.material3.TextButton(onClick = onAdminBypass) {
                        Text(tr(language, "دخول مؤقت للوحة المدير", "Temporary Admin Access"), fontSize = 11.sp, color = RoyalGold)
                    }
                }
            }
        }
    }
}

/**
 * Live Maintenance Mode Overlay controlled from the Admin Studio.
 */
@Composable
fun MaintenanceOverlay3D(language: String, message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(RoyalNavy, Color(0xFF1E1B4B), RoyalNavy)))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        GameCard3D(accent = RoyalCrimson, modifier = Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Build, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(14.dp))
                Text(
                    text = tr(language, "اللعبة مغلقة مؤقتاً للصيانة", "Game Temporarily Closed"),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = message.ifBlank { tr(language, "نجري تحسينات وتحديثات سريعة وسنعود قريباً.", "We are making quick upgrades and will be right back.") },
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Anti-Tamper Integrity Shield Overlay — blocks re-signed / modified / hooked APKs.
 */
@Composable
fun SecurityTamperOverlay3D(language: String, reason: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF09090B))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        GameCard3D(accent = RoyalCrimson, modifier = Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Security, contentDescription = null, tint = RoyalCrimson, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(14.dp))
                Text(
                    text = tr(language, "تم إيقاف التطبيق لأسباب أمنية", "Security Integrity Violation"),
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = RoyalCrimson,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = tr(
                        language,
                        "تم اكتشاف تعديل غير مصرّح به على ملف التطبيق ($reason). يرجى تثبيت النسخة الرسمية فقط.",
                        "Unauthorized app tampering detected ($reason). Please install the official release."
                    ),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }
        }
    }
}
