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
import androidx.compose.ui.graphics.graphicsLayer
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
        val imgBmp = decoded
        if (imgBmp != null) {
            Image(
                bitmap = imgBmp,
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
        // 1. Optional Admin-uploaded Custom Background Image (supports Base64 & HTTPS!)
        val designCfg = LocalDesignConfig.current
        val builtInArtRes = backgroundDrawableFor(style)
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
                    .background(bgBase.copy(alpha = 0.42f))
            )
        } else if (builtInArtRes != null) {
            Image(
                painter = painterResource(builtInArtRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (designCfg.bgTintHex.isNotBlank()) {
                val grade = DesignStudioCatalog.parseHexColor(designCfg.bgTintHex, Color.Transparent)
                Box(modifier = Modifier.fillMaxSize().background(grade.copy(alpha = 0.24f)))
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgBase.copy(alpha = 0.44f))
            )
        }

        if (style != "NONE" && builtInArtRes == null) {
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
    loading: Boolean = false,
    height: Dp = 56.dp
) {
    val design = LocalDesignConfig.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    var lastTapMs by remember { mutableLongStateOf(0L) }
    val isInteractive = enabled && !loading

    val overrideHex = design.buttonAccentHex
    val isDefaultGoldBtn = topColor == Color(0xFFFBBF24) && bottomColor == Color(0xFFD97706)
    val effTop = if (isDefaultGoldBtn && overrideHex.isNotBlank()) DesignStudioCatalog.parseHexColor(overrideHex, topColor) else topColor
    val effBot = if (isDefaultGoldBtn && overrideHex.isNotBlank()) {
        Color((effTop.red * 0.72f).coerceIn(0f, 1f), (effTop.green * 0.72f).coerceIn(0f, 1f), (effTop.blue * 0.72f).coerceIn(0f, 1f), 1f)
    } else bottomColor
    val effLip = if (isDefaultGoldBtn && overrideHex.isNotBlank()) {
        Color((effTop.red * 0.45f).coerceIn(0f, 1f), (effTop.green * 0.45f).coerceIn(0f, 1f), (effTop.blue * 0.45f).coerceIn(0f, 1f), 1f)
    } else lipColor
    val effText = if (isDefaultGoldBtn && overrideHex.isNotBlank()) {
        val lum = 0.299f * effTop.red + 0.587f * effTop.green + 0.114f * effTop.blue
        if (lum > 0.65f) Color(0xFF111827) else Color.White
    } else textColor

    val corner = when (design.buttonStyle) {
        "PILL_GRADIENT" -> 50.dp
        "ESPORTS_SHARP" -> 10.dp
        "IOS_GLASS" -> 16.dp
        "SOFT_FLAT" -> 18.dp
        else -> 20.dp
    }
    val has3dLip = design.buttonStyle == "3D_BEVEL" || design.buttonStyle == "ESPORTS_SHARP"
    val isOutlineNeon = design.buttonStyle == "NEON_OUTLINE"
    val topOffset by animateDpAsState(targetValue = if (has3dLip && (pressed || !isInteractive)) 4.dp else 0.dp, label = "btn3dOff")
    val scale by animateFloatAsState(targetValue = if (pressed && isInteractive) 0.97f else 1f, label = "btnScale")

    Box(
        modifier = modifier
            .height(if (has3dLip) height + 5.dp else height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = isInteractive,
                onClick = {
                    val now = System.currentTimeMillis()
                    if (now - lastTapMs < 110L) return@clickable
                    lastTapMs = now
                    val t0 = System.currentTimeMillis()
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    onClick()
                    com.tahaddi.aloqool.service.PerformanceMonitor.recordActionLatency(System.currentTimeMillis() - t0)
                }
            )
    ) {
        if (has3dLip) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .align(Alignment.BottomCenter)
                    .shadow(2.dp, RoundedCornerShape(corner))
                    .clip(RoundedCornerShape(corner))
                    .background(if (isInteractive) effLip else Color(0xFF334155))
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .graphicsLayer { translationY = topOffset.toPx() }
                .clip(RoundedCornerShape(corner))
                .background(
                    when {
                        !isInteractive -> Brush.verticalGradient(listOf(Color(0xFF475569), Color(0xFF334155)))
                        isOutlineNeon -> Brush.verticalGradient(listOf(effTop.copy(alpha = 0.22f), effBot.copy(alpha = 0.14f)))
                        design.buttonStyle == "IOS_GLASS" -> Brush.verticalGradient(listOf(effTop.copy(alpha = 0.92f), effBot.copy(alpha = 0.96f)))
                        else -> Brush.verticalGradient(listOf(effTop, effBot))
                    }
                )
                .border(
                    width = if (isOutlineNeon) 2.dp else 1.2.dp,
                    brush = if (isOutlineNeon) Brush.horizontalGradient(listOf(effTop, effBot))
                    else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)),
                    shape = RoundedCornerShape(corner)
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                val effectiveTextColor = when {
                    !isInteractive -> Color(0xFFCBD5E1)
                    isOutlineNeon -> effTop
                    else -> effText
                }
                if (loading) {
                    androidx.compose.material3.CircularProgressIndicator(
                        color = effectiveTextColor,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                } else if (icon != null) {
                    Icon(icon, contentDescription = null, tint = effectiveTextColor, modifier = Modifier.size(21.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    color = effectiveTextColor,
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
    val logoShape = when (design.logoStyle) {
        "IOS_SQUIRCLE" -> RoundedCornerShape(size * 0.24f)
        "NEON_HEX_GLOW" -> RoundedCornerShape(size * 0.18f)
        "ESPORTS_SHIELD" -> RoundedCornerShape(topStart = size * 0.22f, topEnd = size * 0.22f, bottomStart = size * 0.42f, bottomEnd = size * 0.42f)
        else -> CircleShape
    }
    val ringColor = when (design.logoStyle) {
        "NEON_HEX_GLOW" -> Color(0xFF22D3EE)
        "IOS_SQUIRCLE" -> IosBlue
        "ESPORTS_SHIELD" -> Color(0xFFF43F5E)
        "EMERALD_CREST" -> RoyalEmerald
        "MINIMAL_CLEAN" -> Color.White.copy(alpha = 0.85f)
        else -> if (design.isIosMode) IosBlue else RoyalGold
    }
    Box(
        modifier = Modifier
            .size(size)
            .shadow(4.dp, logoShape)
            .clip(logoShape)
            .border(2.5.dp, Brush.linearGradient(listOf(ringColor.copy(alpha = 0.95f), ringColor, ringColor.copy(alpha = 0.45f))), logoShape)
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
 * Real In-App Mandatory / Optional OTA Update UI (supports SHA-256 + Digital Signing Certificate Verification
 * and Android Package Installer via FileProvider).
 */
@Composable
fun ForceUpdateOverlay3D(
    language: String,
    currentVersion: String,
    latestVersion: String,
    releaseDate: String,
    message: String,
    updateUrl: String,
    expectedSha256: String = "",
    isMandatory: Boolean = true,
    isAdmin: Boolean = false,
    onDismissOptional: (() -> Unit)? = null,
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
            .background(
                if (isMandatory) Brush.verticalGradient(listOf(RoyalNavy, Color(0xFF172554), RoyalNavy))
                else Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.78f), Color.Black.copy(alpha = 0.85f)))
            )
            .padding(22.dp),
        contentAlignment = Alignment.Center
    ) {
        GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(RoyalGold.copy(alpha = 0.28f), Color.Transparent)))
                        .border(1.5.dp, RoyalGold, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(40.dp))
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (isMandatory) tr(language, "تحديث إجباري جديد", "Mandatory Update Ready")
                    else tr(language, "تحديث جديد متوفر", "New Update Available"),
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                // Current Version -> New Version Pill
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            "v$currentVersion",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text("←", fontWeight = FontWeight.ExtraBold, color = RoyalGold)
                    androidx.compose.material3.Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RoyalEmerald.copy(alpha = 0.2f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, RoyalEmerald)
                    ) {
                        Text(
                            "v$latestVersion",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = RoyalEmerald,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                if (releaseDate.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        tr(language, "تاريخ النشر: $releaseDate", "Released: $releaseDate"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(12.dp))
                androidx.compose.material3.Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            tr(language, "ما الجديد في هذا الإصدار:", "What's New:"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = RoyalGold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = message.ifBlank {
                                tr(language, "مزايا وتحسينات جديدة في الأداء والأمان — اضغط تحديث الآن للتنزيل والتثبيت المباشر من داخل التطبيق.", "New performance and security improvements — tap Update Now to install in-app.")
                            },
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    }
                }
                if (downloading || progress > 0) {
                    Spacer(Modifier.height(14.dp))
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
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
                val errStr = statusError
                if (!errStr.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(errStr, color = RoyalCrimson, fontSize = 12.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(16.dp))
                GameButton3D(
                    text = when {
                        downloading -> tr(language, "جاري التحديث ($progress%)...", "Updating ($progress%)...")
                        progress == 100 -> tr(language, "تثبيت التحديث الآن", "Install Update Now")
                        else -> tr(language, "تحديث الآن", "Update Now")
                    },
                    icon = Icons.Default.SystemUpdate,
                    enabled = !downloading,
                    loading = downloading,
                    onClick = {
                        val target = updateUrl.ifBlank { "https://almajhool-dev.github.io/tahaddi-aloqool/tahaddi-v6.0.0.apk" }
                        downloading = true
                        statusError = null
                        scope.launch {
                            val res = com.tahaddi.aloqool.service.InAppUpdater.downloadAndInstall(
                                context = context,
                                apkUrl = target,
                                expectedSha256 = expectedSha256
                            ) { pct, label ->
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
                Spacer(Modifier.height(6.dp))
                Text(
                    tr(language, "يتم التحقق تلقائياً من سلامة الملف والتوقيع الرقمي قبل التثبيت مع حفظ جميع بياناتك", "File integrity & signing certificate are verified automatically; all user data is preserved"),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (!isMandatory && onDismissOptional != null) {
                    Spacer(Modifier.height(4.dp))
                    androidx.compose.material3.TextButton(onClick = onDismissOptional) {
                        Text(tr(language, "تأجيل لاحقاً", "Remind Me Later"), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (isMandatory && isAdmin && onAdminBypass != null) {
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

/**
 * In-App Blue Verified Account Badge (Section 14):
 * Shown for the Founder/Owner account and Admin-verified player accounts across Profile, Friends, Chats, Rooms & Leaderboards.
 * Clearly represents in-app verification within Tahaddi Al-Oqool.
 */
@Composable
fun VerifiedBadgeIcon(
    isVerified: Boolean,
    isOwner: Boolean = false,
    size: Dp = 17.dp,
    modifier: Modifier = Modifier
) {
    if (!isVerified && !isOwner) return
    val badgeBlue = Color(0xFF1D9BF0)
    val ringColor = if (isOwner) RoyalGold else Color.White.copy(alpha = 0.85f)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(badgeBlue)
            .border(if (isOwner) 1.5.dp else 1.dp, ringColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "✓",
            color = Color.White,
            fontSize = (size.value * 0.62f).sp,
            fontWeight = FontWeight.Black,
            lineHeight = (size.value * 0.7f).sp
        )
    }
}

/**
 * Persistent App-Wide Translucent Mini-Player Bar (Section 2):
 * Stays docked smoothly above the floating navigation bar while playing full-length audio across ANY screen!
 */
@Composable
fun PersistentAudioMiniPlayer(
    audioState: com.tahaddi.aloqool.service.GlobalAudioUiState,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onClose: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = audioState.currentTrack ?: return
    val progress = if (audioState.durationMs > 0L) {
        (audioState.positionMs.toFloat() / audioState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xE810182E))
            .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .clickable { onOpenFullPlayer() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1E293B)),
                contentAlignment = Alignment.Center
            ) {
                if (track.artworkUrl.isNotBlank()) {
                    SmartImage(
                        source = track.artworkUrl,
                        contentDescription = track.title,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text("♪", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 18.sp)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1
                )
                Text(
                    text = "${track.artist} • ${if (audioState.isBuffering) "جاري التحميل..." else if (!track.isPreview) "مقطع كامل" else "معاينة 0:30"}",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
            androidx.compose.material3.IconButton(onClick = onPrev, modifier = Modifier.size(34.dp)) {
                Text("⏮", color = Color.White, fontSize = 14.sp)
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF38BDF8))
                    .clickable { onTogglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (audioState.isPlaying) "❚❚" else "▶",
                    color = Color(0xFF04101D),
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp
                )
            }
            androidx.compose.material3.IconButton(onClick = onNext, modifier = Modifier.size(34.dp)) {
                Text("⏭", color = Color.White, fontSize = 14.sp)
            }
            androidx.compose.material3.IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                Text("✕", color = Color(0xFFCBD5E1), fontSize = 13.sp)
            }
        }
        androidx.compose.material3.LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp),
            color = Color(0xFF38BDF8),
            trackColor = Color.White.copy(alpha = 0.12f)
        )
    }
}

/**
 * Full-Screen 1-on-1 Incoming & Active Private Voice Call Overlay (Section 6):
 * - Plays real system Android Ringtone (`RingtoneManager`) while ringing and auto-stops on answer/decline/dispose!
 * - Shows live call timer (`MM:SS`), real WebRTC status (`جاري الاتصال` / `متصل مباشر`), Mute Mic, Speakerphone, and End Call!
 */
@Composable
fun IncomingAndActiveDirectCallOverlay(
    incomingCall: com.tahaddi.aloqool.data.model.DirectCallDto?,
    activeCall: com.tahaddi.aloqool.data.model.DirectCallDto?,
    myUserId: String,
    micMuted: Boolean,
    speakerOn: Boolean,
    voiceStatus: String,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit
) {
    val call = activeCall ?: incomingCall ?: return
    val isIncomingRinging = activeCall == null && incomingCall != null
    val context = LocalContext.current

    // Play genuine Android ringtone while incoming call is ringing
    DisposableEffect(isIncomingRinging, call.id) {
        val ringtone = if (isIncomingRinging) {
            runCatching {
                val uri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE)
                android.media.RingtoneManager.getRingtone(context, uri)?.also { it.play() }
            }.getOrNull()
        } else null
        onDispose {
            runCatching { ringtone?.stop() }
        }
    }

    var elapsedSec by remember(call.id, call.status) { mutableIntStateOf(0) }
    LaunchedEffect(call.id, call.status) {
        if (call.status == "ACCEPTED") {
            val base = if (call.acceptedAtMs > 0L) ((System.currentTimeMillis() - call.acceptedAtMs) / 1000L).toInt().coerceAtLeast(0) else 0
            elapsedSec = base
            while (true) {
                kotlinx.coroutines.delay(1000L)
                elapsedSec += 1
            }
        } else {
            elapsedSec = 0
        }
    }

    val peerName = if (call.callerId == myUserId) call.calleeName else call.callerName
    val peerPhoto = if (call.callerId == myUserId) call.calleePhotoUrl else call.callerPhotoUrl
    val statusText = when {
        isIncomingRinging -> "مكالمة صوتية واردة..."
        call.status == "RINGING" -> "جاري الرنين عند $peerName..."
        call.status == "ACCEPTED" -> {
            val mm = elapsedSec / 60
            val ss = elapsedSec % 60
            val timeStr = "%02d:%02d".format(mm, ss)
            val linkStr = when (voiceStatus) {
                "CONNECTED" -> "متصل بصوت واضح"
                "RECONNECTING" -> "جاري إعادة الاتصال..."
                "FAILED" -> "مشكلة شبكة — يحاول إعادة الربط"
                else -> "جاري ربط الصوت..."
            }
            "$timeStr • $linkStr"
        }
        else -> "جاري إنهاء المكالمة..."
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF060B1E), Color(0xFF102046), Color(0xFF060B1E))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(28.dp))
                Text(
                    text = if (isIncomingRinging) "مكالمة واردة • تحدّي العقول" else "مكالمة صوتية خاصة مشفّرة",
                    color = Color(0xFF38BDF8),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(26.dp))
                Box(
                    modifier = Modifier
                        .size(126.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1E293B))
                        .border(3.dp, if (call.status == "ACCEPTED") RoyalEmerald else RoyalGold, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (!peerPhoto.isNullOrBlank()) {
                        SmartImage(
                            source = peerPhoto,
                            contentDescription = peerName,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = peerName.take(1).uppercase(),
                            color = Color.White,
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = peerName,
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = statusText,
                    color = if (call.status == "ACCEPTED") RoyalEmerald else RoyalGoldLight,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }

            if (isIncomingRinging) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 36.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(RoyalCrimson)
                                .clickable { onReject() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("✕", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("رفض", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(RoyalEmerald)
                                .clickable { onAccept() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("✓", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("قبول", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 36.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(if (micMuted) RoyalGold else Color.White.copy(alpha = 0.14f))
                                .clickable { onToggleMute() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (micMuted) "كتم" else "مايك", color = if (micMuted) Color.Black else Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(if (micMuted) "المايك مكتوم" else "المايك يعمل", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(RoyalCrimson)
                                .clickable { onEnd() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("إنهاء", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("إغلاق المكالمة", color = Color(0xFFFCA5A5), fontSize = 11.sp)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(if (speakerOn) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.14f))
                                .clickable { onToggleSpeaker() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (speakerOn) "خارجي" else "سماعة", color = if (speakerOn) Color.Black else Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(if (speakerOn) "مكبر الصوت" else "سماعة الأذن", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

