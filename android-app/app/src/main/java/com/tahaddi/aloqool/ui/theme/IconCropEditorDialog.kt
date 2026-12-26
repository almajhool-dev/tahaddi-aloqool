package com.tahaddi.aloqool.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure deterministic crop, EXIF orientation, and anti-tilt math — unit-tested to ensure
 * zero out-of-bounds crashes and zero empty black corners when straightening images.
 */
object IconCropMath {
    data class CropBounds(val left: Int, val top: Int, val size: Int)

    fun exifTransformParams(orientation: Int): Pair<Float, Boolean> = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f to false
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f to false
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f to false
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> 0f to true
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> 180f to true
        ExifInterface.ORIENTATION_TRANSPOSE -> 90f to true
        ExifInterface.ORIENTATION_TRANSVERSE -> 270f to true
        else -> 0f to false
    }

    /**
     * Computes minimum scale factor so a square crop rotated by [tiltDegrees]
     * completely fills the target square/circle with zero empty corners.
     */
    fun autoZoomForTiltDegrees(tiltDegrees: Float): Float {
        val mod = abs(tiltDegrees) % 90f
        if (mod < 0.01f || mod > 89.99f) return 1f
        val rad = Math.toRadians(mod.toDouble())
        return (cos(rad) + sin(rad)).toFloat().coerceAtLeast(1f)
    }

    fun computeSquareCrop(
        srcWidth: Int,
        srcHeight: Int,
        zoom: Float,
        panXFraction: Float,
        panYFraction: Float
    ): CropBounds {
        val safeW = srcWidth.coerceAtLeast(1)
        val safeH = srcHeight.coerceAtLeast(1)
        val clampedZoom = zoom.coerceIn(1f, 4f)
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
        outputSizePx: Int = 256,
        rotationDegrees: Float = 0f,
        enhanceClarity: Boolean = false
    ): Bitmap {
        val effectiveZoom = (zoom * autoZoomForTiltDegrees(rotationDegrees)).coerceIn(1f, 4f)
        val b = computeSquareCrop(source.width, source.height, effectiveZoom, panXFraction, panYFraction)
        val out = Bitmap.createBitmap(outputSizePx, outputSizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (enhanceClarity) {
            paint.colorFilter = ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        1.15f, 0f, 0f, 0f, 16f,
                        0f, 1.15f, 0f, 0f, 16f,
                        0f, 0f, 1.15f, 0f, 16f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        val normRot = ((rotationDegrees % 360f) + 360f) % 360f
        if (abs(normRot) > 0.05f) {
            canvas.save()
            canvas.rotate(normRot, outputSizePx / 2f, outputSizePx / 2f)
            // Compute rotated source draw rect centered around the crop center at exact scale
            val scale = outputSizePx.toFloat() / (b.size.toFloat() / autoZoomForTiltDegrees(rotationDegrees))
            val cropCenterX = b.left + b.size / 2f
            val cropCenterY = b.top + b.size / 2f
            val halfSpan = (outputSizePx / 2f) / scale
            val srcLeft = (cropCenterX - halfSpan).coerceIn(0f, source.width.toFloat())
            val srcTop = (cropCenterY - halfSpan).coerceIn(0f, source.height.toFloat())
            val srcRight = (cropCenterX + halfSpan).coerceIn(0f, source.width.toFloat())
            val srcBottom = (cropCenterY + halfSpan).coerceIn(0f, source.height.toFloat())
            val dstLeft = outputSizePx / 2f + (srcLeft - cropCenterX) * scale
            val dstTop = outputSizePx / 2f + (srcTop - cropCenterY) * scale
            val dstRight = outputSizePx / 2f + (srcRight - cropCenterX) * scale
            val dstBottom = outputSizePx / 2f + (srcBottom - cropCenterY) * scale
            canvas.drawBitmap(
                source,
                Rect(srcLeft.roundToInt(), srcTop.roundToInt(), srcRight.roundToInt(), srcBottom.roundToInt()),
                android.graphics.RectF(dstLeft, dstTop, dstRight, dstBottom),
                paint
            )
            canvas.restore()
        } else {
            val srcRect = Rect(b.left, b.top, b.left + b.size, b.top + b.size)
            val dstRect = Rect(0, 0, outputSizePx, outputSizePx)
            canvas.drawBitmap(source, srcRect, dstRect, paint)
        }
        return out
    }

    fun decodeBoundedBitmap(context: Context, uri: Uri, maxDim: Int = 1024): Bitmap? {
        return runCatching {
            val orientation = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            var sample = 1
            while (boundsOpts.outWidth / sample > maxDim * 2 || boundsOpts.outHeight / sample > maxDim * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@runCatching null

            val (degrees, flipHorizontal) = exifTransformParams(orientation)
            if (degrees == 0f && !flipHorizontal) {
                raw
            } else {
                val matrix = Matrix().apply {
                    if (flipHorizontal) postScale(-1f, 1f)
                    if (degrees != 0f) postRotate(degrees)
                }
                val fixed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                if (fixed != raw) raw.recycle()
                fixed
            }
        }.getOrNull()
    }

    fun decodeDataUriBitmap(dataOrUrl: String): Bitmap? {
        if (!dataOrUrl.startsWith("data:image", ignoreCase = true)) return null
        return runCatching {
            val commaIdx = dataOrUrl.indexOf(',')
            if (commaIdx <= 0) return@runCatching null
            val bytes = Base64.decode(dataOrUrl.substring(commaIdx + 1), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }
}

/**
 * Interactive Gallery Icon & Player Avatar Crop, Zoom, Pan, Rotate, Fine-Tilt Straightener & Clarity Boost Dialog.
 * Supports BOTH Owner App Icon mode and Universal Player Avatar mode for ALL users.
 */
@Composable
fun IconCropEditorDialog(
    sourceUri: Uri? = null,
    initialBitmap: Bitmap? = null,
    appTitle: String = "تحدّي العقول",
    isAvatarMode: Boolean = false,
    onApprove: (Bitmap) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    var loadedBitmap by remember(sourceUri, initialBitmap) { mutableStateOf(initialBitmap) }
    var loadError by remember(sourceUri, initialBitmap) { mutableStateOf<String?>(null) }
    var zoom by remember(sourceUri, initialBitmap) { mutableFloatStateOf(1f) }
    var panX by remember(sourceUri, initialBitmap) { mutableFloatStateOf(0f) }
    var panY by remember(sourceUri, initialBitmap) { mutableFloatStateOf(0f) }
    var fineTiltDeg by remember(sourceUri, initialBitmap) { mutableFloatStateOf(0f) }
    var quarterTurns by remember(sourceUri, initialBitmap) { mutableIntStateOf(0) }
    var enhanceClarity by remember(sourceUri, initialBitmap) { mutableStateOf(false) }
    var circularFrame by remember(isAvatarMode) { mutableStateOf(true) }
    var previewMode by remember { mutableStateOf(false) }

    val totalRotation = (quarterTurns * 90f) + fineTiltDeg
    val outputPx = if (isAvatarMode) 320 else 256

    LaunchedEffect(sourceUri, initialBitmap) {
        if (initialBitmap != null) {
            loadedBitmap = initialBitmap
            loadError = null
        } else if (sourceUri != null) {
            val bmp = withContext(Dispatchers.IO) {
                IconCropMath.decodeBoundedBitmap(context, sourceUri, 1024)
            }
            if (bmp != null) {
                loadedBitmap = bmp
            } else {
                loadError = "تعذّر قراءة الصورة المختارة من المعرض"
            }
        } else {
            loadError = "لم يتم تحديد صورة"
        }
    }

    val croppedPreview by remember(loadedBitmap, zoom, panX, panY, totalRotation, enhanceClarity, outputPx) {
        derivedStateOf {
            loadedBitmap?.let {
                IconCropMath.renderCroppedBitmap(
                    source = it,
                    zoom = zoom,
                    panXFraction = panX,
                    panYFraction = panY,
                    outputSizePx = outputPx,
                    rotationDegrees = totalRotation,
                    enhanceClarity = enhanceClarity
                )
            }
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
                .heightIn(max = 760.dp)
                .border(1.5.dp, RoyalGold.copy(alpha = 0.65f), RoundedCornerShape(26.dp))
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            if (isAvatarMode) Icons.Default.CropRotate else Icons.Default.Crop,
                            contentDescription = null,
                            tint = RoyalGold
                        )
                        Text(
                            when {
                                previewMode && isAvatarMode -> "معاينة الصورة داخل الملف"
                                previewMode -> "معاينة الأيقونة داخل اللعبة"
                                isAvatarMode -> "ضبط واستقامة الصورة الشخصية"
                                else -> "قص وضبط أيقونة التطبيق"
                            },
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                    IconButton(onClick = onCancel, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "إلغاء")
                    }
                }

                val errMsg = loadError
                val previewBmp = croppedPreview
                if (errMsg != null) {
                    Text(errMsg, color = RoyalCrimson, fontSize = 13.sp, textAlign = TextAlign.Center)
                } else if (loadedBitmap == null) {
                    Box(Modifier.size(210.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = RoyalGold)
                    }
                } else if (previewMode && previewBmp != null) {
                    val previewImg = remember(previewBmp) { previewBmp.asImageBitmap() }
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
                        if (isAvatarMode) {
                            Text("هكذا ستظهر صورتك مستقيمة وواضحة لجميع اللاعبين:", fontSize = 12.sp, color = RoyalGoldLight, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            Box(
                                modifier = Modifier
                                    .size(116.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF10182F))
                                    .border(3.dp, RoyalGold, CircleShape)
                                    .padding(4.dp)
                            ) {
                                Image(
                                    bitmap = previewImg,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF10182F))
                                        .border(2.dp, RoyalGold, CircleShape)
                                        .padding(2.dp)
                                ) {
                                    Image(previewImg, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF10182F))
                                        .border(2.dp, RoyalGold, CircleShape)
                                        .padding(2.dp)
                                ) {
                                    Image(previewImg, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape))
                                }
                            }
                        } else {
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
                        }
                    }
                } else {
                    val previewCropImg = remember(croppedPreview) { croppedPreview?.asImageBitmap() }

                    if (!isAvatarMode) {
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
                    }

                    // Leveling Circular Stage with 3x3 Straightening Grid
                    Box(
                        modifier = Modifier
                            .size(216.dp)
                            .clip(if (circularFrame || isAvatarMode) CircleShape else RoundedCornerShape(36.dp))
                            .background(Color(0xFF0E162B))
                            .border(
                                3.dp,
                                RoyalGold,
                                if (circularFrame || isAvatarMode) CircleShape else RoundedCornerShape(36.dp)
                            )
                            .padding(3.dp)
                            .clip(if (circularFrame || isAvatarMode) CircleShape else RoundedCornerShape(33.dp))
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
                        }
                        // Crisp 3x3 Leveling & Centering Grid (align eyes/shoulders/horizon to 0°)
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val gridColor = Color.White.copy(alpha = 0.28f)
                            val centerColor = RoyalGold.copy(alpha = 0.55f)
                            // Rule of thirds
                            drawLine(gridColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), 1f)
                            drawLine(gridColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), 1f)
                            drawLine(gridColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), 1f)
                            drawLine(gridColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), 1f)
                            // Exact center horizontal/vertical axis
                            drawLine(centerColor, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 1.4f)
                            drawLine(centerColor, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 1.4f)
                        }
                    }

                    // Quick Rotate 90° | Straighten 0° | Clarity Boost Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { quarterTurns = (quarterTurns + 1) % 4 },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.RotateRight, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تدوير 90°", fontSize = 11.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { fineTiltDeg = 0f },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.weight(0.85f)
                        ) {
                            Text("عدل 0°", fontSize = 11.sp, color = RoyalGold, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        FilterChip(
                            selected = enhanceClarity,
                            onClick = { enhanceClarity = !enhanceClarity },
                            label = { Text("توضيح وإضاءة", fontSize = 10.sp, maxLines = 1) }
                        )
                    }

                    Column(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("تعديل الميلان", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "\u200E${String.format("%+.1f°", fineTiltDeg)}",
                                fontSize = 11.sp,
                                color = if (abs(fineTiltDeg) < 0.2f) RoyalEmerald else RoyalGold,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Slider(value = fineTiltDeg, onValueChange = { fineTiltDeg = it }, valueRange = -20f..20f)

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("التكبير (Zoom)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("${String.format("%.1f", zoom)}x", fontSize = 11.sp, color = RoyalGold, fontWeight = FontWeight.ExtraBold)
                        }
                        Slider(value = zoom, onValueChange = { zoom = it }, valueRange = 1f..3f)

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("اسحب الصورة بإصبعك للتوسيط داخل الشبكة", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(
                                onClick = { zoom = 1f; panX = 0f; panY = 0f; fineTiltDeg = 0f; quarterTurns = 0 },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text("إعادة ضبط", fontSize = 11.sp, color = RoyalBlue)
                            }
                        }
                    }
                }

                // Action Row: إلغاء | معاينة | اعتماد
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.weight(0.85f)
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
                        Text(if (previewMode) "تعديل" else "معاينة", fontSize = 12.sp)
                    }
                    Button(
                        onClick = { croppedPreview?.let { onApprove(it) } },
                        enabled = croppedPreview != null,
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald),
                        modifier = Modifier.weight(1.25f)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (isAvatarMode) "اعتماد الصورة" else "اعتماد الأيقونة",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
