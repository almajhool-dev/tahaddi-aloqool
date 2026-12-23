package com.tahaddi.aloqool.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure deterministic crop math — unit-tested to ensure zero out-of-bounds crashes
 * across portrait, landscape, and square gallery photos.
 */
object IconCropMath {
    data class CropBounds(val left: Int, val top: Int, val size: Int)

    fun computeSquareCrop(
        srcWidth: Int,
        srcHeight: Int,
        zoom: Float,
        panXFraction: Float,
        panYFraction: Float
    ): CropBounds {
        val safeW = srcWidth.coerceAtLeast(1)
        val safeH = srcHeight.coerceAtLeast(1)
        val clampedZoom = zoom.coerceIn(1f, 3f)
        val baseSide = min(safeW, safeH)
        val cropSide = (baseSide / clampedZoom).roundToInt().coerceIn(1, baseSide)
        val maxShiftX = (safeW - cropSide) / 2f
        val maxShiftY = (safeH - cropSide) / 2f
        val centerX = safeW / 2f - panXFraction.coerceIn(-1f, 1f) * maxShiftX
        val centerY = safeH / 2f - panYFraction.coerceIn(-1f, 1f) * maxShiftY
        val left = (centerX - cropSide / 2f).roundToInt().coerceIn(0, (safeW - cropSide).coerceAtLeast(0))
        val top = (centerY - cropSide / 2f).roundToInt().coerceIn(0, (safeH - cropSide).coerceAtLeast(0))
        return CropBounds(left, top, cropSide)
    }

    fun renderCroppedBitmap(
        source: Bitmap,
        zoom: Float,
        panXFraction: Float,
        panYFraction: Float,
        outputSizePx: Int = 256
    ): Bitmap {
        val b = computeSquareCrop(source.width, source.height, zoom, panXFraction, panYFraction)
        val out = Bitmap.createBitmap(outputSizePx, outputSizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val srcRect = Rect(b.left, b.top, b.left + b.size, b.top + b.size)
        val dstRect = Rect(0, 0, outputSizePx, outputSizePx)
        canvas.drawBitmap(source, srcRect, dstRect, paint)
        return out
    }

    fun decodeBoundedBitmap(context: Context, uri: Uri, maxDim: Int = 1024): Bitmap? {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            var sample = 1
            while (boundsOpts.outWidth / sample > maxDim * 2 || boundsOpts.outHeight / sample > maxDim * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
        }.getOrNull()
    }
}

/**
 * Interactive Gallery Icon Crop, Zoom & Position Editor Dialog.
 * Supports touch drag panning, zoom slider (1x–3x), live circular/rounded-square frame preview,
 * dedicated "معاينة" (Full Context Preview), "اعتماد الأيقونة", and "إلغاء".
 */
@Composable
fun IconCropEditorDialog(
    sourceUri: Uri,
    appTitle: String,
    onApprove: (Bitmap) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    var loadedBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(sourceUri) { mutableStateOf<String?>(null) }
    var zoom by remember(sourceUri) { mutableFloatStateOf(1f) }
    var panX by remember(sourceUri) { mutableFloatStateOf(0f) }
    var panY by remember(sourceUri) { mutableFloatStateOf(0f) }
    var circularFrame by remember { mutableStateOf(true) }
    var previewMode by remember { mutableStateOf(false) }

    LaunchedEffect(sourceUri) {
        val bmp = withContext(Dispatchers.IO) {
            IconCropMath.decodeBoundedBitmap(context, sourceUri, 1024)
        }
        if (bmp != null) {
            loadedBitmap = bmp
        } else {
            loadError = "تعذّر قراءة الصورة المختارة من المعرض"
        }
    }

    val croppedPreview by remember(loadedBitmap, zoom, panX, panY) {
        derivedStateOf {
            loadedBitmap?.let { IconCropMath.renderCroppedBitmap(it, zoom, panX, panY, 256) }
        }
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .wrapContentHeight()
                .border(1.5.dp, RoyalGold.copy(alpha = 0.65f), RoundedCornerShape(26.dp))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Crop, contentDescription = null, tint = RoyalGold)
                        Text(
                            if (previewMode) "معاينة الأيقونة داخل اللعبة" else "قص وضبط أيقونة التطبيق",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp
                        )
                    }
                    IconButton(onClick = onCancel, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "إلغاء")
                    }
                }

                if (loadError != null) {
                    Text(loadError!!, color = RoyalCrimson, fontSize = 13.sp, textAlign = TextAlign.Center)
                } else if (loadedBitmap == null) {
                    Box(Modifier.size(210.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = RoyalGold)
                    }
                } else if (previewMode && croppedPreview != null) {
                    // Full In-Game Context Preview (Splash + Home Top Bar + Launcher Tile)
                    val previewImg = remember(croppedPreview) { croppedPreview!!.asImageBitmap() }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF0A0F24))
                            .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("هكذا ستظهر الهوية الجديدة للمستخدمين:", fontSize = 12.sp, color = RoyalGoldLight, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Image(
                                    bitmap = previewImg,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(CircleShape)
                                        .border(2.5.dp, RoyalGold, CircleShape)
                                )
                                Spacer(Modifier.height(4.dp))
                                Text("شعار البداية", fontSize = 10.sp, color = Color.White)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Image(
                                    bitmap = previewImg,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .border(2.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(appTitle, fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF151E3F),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    bitmap = previewImg,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, RoyalGold, CircleShape)
                                )
                                Column {
                                    Text(appTitle, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                                    Text("شريط الصفحة الرئيسية", color = RoyalGoldLight, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                } else {
                    // Interactive Crop / Drag / Zoom Stage
                    val bmp = loadedBitmap!!
                    val imgBitmap = remember(bmp) { bmp.asImageBitmap() }
                    val previewCropImg = remember(croppedPreview) { croppedPreview?.asImageBitmap() }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = circularFrame,
                            onClick = { circularFrame = true },
                            label = { Text("إطار دائري", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = !circularFrame,
                            onClick = { circularFrame = false },
                            label = { Text("إطار مربع مستدير", fontSize = 11.sp) }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(220.dp)
                            .clip(if (circularFrame) CircleShape else RoundedCornerShape(36.dp))
                            .background(Color(0xFF090D1F))
                            .border(
                                2.5.dp,
                                RoyalGold,
                                if (circularFrame) CircleShape else RoundedCornerShape(36.dp)
                            )
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    panX = (panX + dragAmount.x / 180f).coerceIn(-1f, 1f)
                                    panY = (panY + dragAmount.y / 180f).coerceIn(-1f, 1f)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (previewCropImg != null) {
                            Image(
                                bitmap = previewCropImg,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Image(
                                bitmap = imgBitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = zoom
                                        scaleY = zoom
                                    }
                            )
                        }
                        // Crisp alignment crosshair guide
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val guideColor = Color.White.copy(alpha = 0.25f)
                            drawLine(guideColor, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 1f)
                            drawLine(guideColor, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 1f)
                            drawRect(
                                color = RoyalGold.copy(alpha = 0.35f),
                                topLeft = Offset(12f, 12f),
                                size = Size(size.width - 24f, size.height - 24f),
                                style = Stroke(width = 1.2f)
                            )
                        }
                    }

                    Text(
                        "اسحب الصورة بإصبعك لضبط موقعها داخل الإطار أو استخدم شريط التكبير:",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Column(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("التكبير (Zoom)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("${String.format("%.1f", zoom)}x", fontSize = 11.sp, color = RoyalGold, fontWeight = FontWeight.ExtraBold)
                        }
                        Slider(value = zoom, onValueChange = { zoom = it }, valueRange = 1f..3f)

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("الإزاحة الأفقية / العمودية", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            TextButton(
                                onClick = { zoom = 1f; panX = 0f; panY = 0f },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text("توسيط", fontSize = 11.sp, color = RoyalBlue)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Slider(value = panX, onValueChange = { panX = it }, valueRange = -1f..1f, modifier = Modifier.weight(1f))
                            Slider(value = panY, onValueChange = { panY = it }, valueRange = -1f..1f, modifier = Modifier.weight(1f))
                        }
                    }
                }

                // Action Row: معاينة | إلغاء | اعتماد الأيقونة
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.weight(0.9f)
                    ) {
                        Text("إلغاء", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { previewMode = !previewMode },
                        enabled = croppedPreview != null,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            if (previewMode) Icons.Default.Crop else Icons.Default.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (previewMode) "تعديل القص" else "معاينة", fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            croppedPreview?.let { onApprove(it) }
                        },
                        enabled = croppedPreview != null,
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald),
                        modifier = Modifier.weight(1.3f)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("اعتماد الأيقونة", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
            }
        }
    }
}
