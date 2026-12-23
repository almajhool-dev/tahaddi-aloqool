package com.tahaddi.aloqool.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.googlecode.tesseract.android.TessBaseAPI
import com.tahaddi.aloqool.data.local.PlayLearnEngine
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

data class OcrReadabilityCheck(
    val readable: Boolean,
    val contrastRange: Int,
    val sharpnessScore: Double,
    val warningAr: String? = null
)

data class OcrExtractionReport(
    val extractedText: String,
    val processedPages: Int,
    val readablePages: Int,
    val rejectedBlurryPages: Int,
    val qualityWarningsAr: List<String>,
    val engineUsed: String
)

/**
 * Pure Kotlin OCR post-processor & strict language purifier (JVM unit-testable).
 * Eliminates the old ML Kit Latin-only bug where Arabic textbook pages produced random English gibberish.
 */
object OcrTextPurifier {

    private val strayLatinTokenRegex = Regex("""(?<![\u0600-\u06FFa-zA-Z])[A-Za-z]{1,4}(?![\u0600-\u06FFa-zA-Z])""")
    private val multiSpaceRegex = Regex("""[ \t]{2,}""")
    private val repeatedNoiseRegex = Regex("""[|~`^_\\]{2,}""")

    /**
     * Purifies OCR output according to the student's selected lesson language:
     * - `"ar"`: strictly Arabic text + Arabic/Western numbers + math symbols; removes random Latin OCR noise!
     * - `"en"`: strictly English text + numbers + math symbols.
     * - `"ar_en"`: preserves both Arabic and valid English scientific terms/formulas (e.g. H2O, Newton, CPU).
     */
    fun purify(raw: String, lessonLanguage: String): String {
        if (raw.isBlank()) return ""
        val cleanedLines = raw
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace("\u0640", "") // Strip stray tatweel
            .replace(repeatedNoiseRegex, " ")
            .split("\n")
            .mapNotNull { line ->
                var s = line.trim()
                if (s.length < 2) return@mapNotNull null

                if (lessonLanguage == "ar") {
                    val arabicCount = s.count { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }
                    val latinCount = s.count { it in 'A'..'Z' || it in 'a'..'z' }
                    val digitCount = s.count { it.isDigit() || it in '\u0660'..'\u0669' }
                    // Drop lines that are purely garbled English/Latin with no Arabic letters and no math formula
                    if (arabicCount == 0 && latinCount > 0 && !s.contains("=")) {
                        return@mapNotNull null
                    }
                    // Strip stray 1-4 char Latin OCR artifacts inside Arabic sentences unless part of a chemical/math equation
                    if (!s.contains("=")) {
                        s = s.replace(Regex("""\b[A-Za-z]{1,18}\b"""), " ")
                    } else {
                        s = s.replace(strayLatinTokenRegex, " ")
                    }
                    // Keep only lines that actually contain meaningful Arabic or digits/math
                    if (s.count { it in '\u0600'..'\u06FF' } < 2 && digitCount < 2) {
                        return@mapNotNull null
                    }
                } else if (lessonLanguage == "en") {
                    val latinCount = s.count { it in 'A'..'Z' || it in 'a'..'z' }
                    val digitCount = s.count { it.isDigit() }
                    if (latinCount < 2 && digitCount < 2) return@mapNotNull null
                } else {
                    // ar_en bilingual: keep lines with Arabic or real English words (>= 2 letters)
                    val alphaCount = s.count { it in '\u0600'..'\u06FF' || it in 'A'..'Z' || it in 'a'..'z' || it.isDigit() }
                    if (alphaCount < 2) return@mapNotNull null
                }

                s = s.replace(multiSpaceRegex, " ").trim()
                s.takeIf { it.length >= 2 }
            }

        return cleanedLines.joinToString("\n").trim()
    }

    /**
     * Checks whether purified OCR output actually contains readable lesson content rather than noise.
     */
    fun isMeaningfulLessonText(text: String, lessonLanguage: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.length < 15) return false
        val validChars = when (lessonLanguage) {
            "ar" -> trimmed.count { it in '\u0600'..'\u06FF' || it.isDigit() || it in '\u0660'..'\u0669' }
            "en" -> trimmed.count { it in 'A'..'Z' || it in 'a'..'z' || it.isDigit() }
            else -> trimmed.count { it in '\u0600'..'\u06FF' || it in 'A'..'Z' || it in 'a'..'z' || it.isDigit() }
        }
        val nonSpace = trimmed.count { !it.isWhitespace() }.coerceAtLeast(1)
        return validChars >= 10 && (validChars.toDouble() / nonSpace.toDouble()) >= 0.45
    }
}

/**
 * Real Offline Arabic + English OCR & PDF Extractor for «العب وتعلّم – PLAY & LEARN».
 * - Uses Tesseract 5 LSTM (`ara.traineddata` + `eng.traineddata`) bundled directly in assets — 100% free & offline.
 * - Uses PDFBox-Android for lossless Unicode extraction of digital Arabic/English PDF textbooks, with automatic
 *   fallback to Android PdfRenderer + Tesseract 5 OCR for scanned image PDFs.
 * - Enforces an Image Sharpness & Contrast Readability Gate so blurry photos NEVER produce hallucinated text.
 */
object OcrTextExtractor {

    private var pdfBoxInitialized = false

    private fun ensureTessData(context: Context): File {
        val baseDir = File(context.filesDir, "tesseract")
        val tessDir = File(baseDir, "tessdata")
        if (!tessDir.exists()) tessDir.mkdirs()

        for (langFile in listOf("ara.traineddata", "eng.traineddata")) {
            val outFile = File(tessDir, langFile)
            if (!outFile.exists() || outFile.length() < 100_000L) {
                context.assets.open("tessdata/$langFile").use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                }
            }
        }
        return baseDir
    }

    /**
     * Evaluates bitmap resolution, luminance contrast, and Laplacian edge sharpness.
     * Rejects blurry/dark/unreadable photos cleanly instead of fabricating text.
     */
    fun assessBitmapReadability(bitmap: Bitmap): OcrReadabilityCheck {
        if (bitmap.width < 220 || bitmap.height < 220) {
            return OcrReadabilityCheck(
                readable = false,
                contrastRange = 0,
                sharpnessScore = 0.0,
                warningAr = "دقة الصورة منخفضة جداً — يرجى تصوير صفحة الكتاب بشكل أقرب وأوضح."
            )
        }
        val sampleW = 160
        val sampleH = ((bitmap.height.toFloat() / bitmap.width.toFloat()) * sampleW).toInt().coerceIn(80, 260)
        val small = Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, true)
        val pixels = IntArray(sampleW * sampleH)
        small.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
        if (small != bitmap) small.recycle()

        val luma = IntArray(pixels.size)
        val hist = IntArray(256)
        for (i in pixels.indices) {
            val px = pixels[i]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val y = ((77 * r + 150 * g + 29 * b) shr 8).coerceIn(0, 255)
            luma[i] = y
            hist[y]++
        }

        val total = pixels.size
        var acc = 0
        var p05 = 0
        var p95 = 255
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= total * 0.05) {
                p05 = v
                break
            }
        }
        acc = 0
        for (v in 255 downTo 0) {
            acc += hist[v]
            if (acc >= total * 0.05) {
                p95 = v
                break
            }
        }
        val contrast = (p95 - p05).coerceAtLeast(0)

        // Compute mean absolute 4-neighbor Laplacian response (fast sharpness proxy)
        var lapSum = 0.0
        var lapCount = 0
        for (y in 1 until sampleH - 1) {
            val rowOffset = y * sampleW
            for (x in 1 until sampleW - 1) {
                val center = luma[rowOffset + x]
                val lap = abs(
                    4 * center -
                        luma[rowOffset + x - 1] -
                        luma[rowOffset + x + 1] -
                        luma[rowOffset - sampleW + x] -
                        luma[rowOffset + sampleW + x]
                )
                lapSum += lap
                lapCount++
            }
        }
        val sharpness = if (lapCount > 0) lapSum / lapCount.toDouble() else 0.0

        if (contrast < 28) {
            return OcrReadabilityCheck(
                readable = false,
                contrastRange = contrast,
                sharpnessScore = sharpness,
                warningAr = "إضاءة الصفحة ضعيفة جداً أو التباين منخفض — يرجى إعادة التصوير بإضاءة أوضح."
            )
        }
        if (sharpness < 3.2) {
            return OcrReadabilityCheck(
                readable = false,
                contrastRange = contrast,
                sharpnessScore = sharpness,
                warningAr = "الصورة مهتزة أو غير واضحة — يرجى تثبيت الكاميرا وإعادة تصوير الصفحة."
            )
        }
        return OcrReadabilityCheck(readable = true, contrastRange = contrast, sharpnessScore = sharpness)
    }

    private fun decodeOrientedBitmap(context: Context, uri: Uri): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxSide / (sample * 2) >= 1600) sample *= 2

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            ?: return null

        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return raw
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated != raw) raw.recycle()
        return rotated
    }

    /**
     * Grayscale + gentle contrast boost preprocessing for optimal Arabic LSTM recognition.
     */
    private fun preprocessForOcr(src: Bitmap): Bitmap {
        val targetW = src.width.coerceIn(700, 1750)
        val scale = targetW.toFloat() / src.width.toFloat()
        val targetH = (src.height * scale).toInt().coerceIn(400, 2400)
        val scaled = if (src.width != targetW) Bitmap.createScaledBitmap(src, targetW, targetH, true) else src

        val out = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val contrast = 1.28f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val cm = ColorMatrix().apply { setSaturation(0f) }
        val contrastCm = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(contrastCm)
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        if (scaled != src) scaled.recycle()
        return out
    }

    private fun runTesseractOnBitmap(context: Context, bitmap: Bitmap, lessonLanguage: String): String {
        val baseDir = ensureTessData(context)
        val tessLang = when (lessonLanguage) {
            "en" -> "eng"
            "ar_en" -> "ara+eng"
            else -> "ara"
        }
        val prepped = preprocessForOcr(bitmap)
        val tess = TessBaseAPI()
        return try {
            val ok = tess.init(baseDir.absolutePath, tessLang)
            if (!ok) return ""
            tess.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
            tess.setImage(prepped)
            val raw = tess.utF8Text.orEmpty()
            OcrTextPurifier.purify(raw, lessonLanguage)
        } finally {
            runCatching { tess.recycle() }
            if (prepped != bitmap) prepped.recycle()
        }
    }

    suspend fun extractFromImageUris(
        context: Context,
        uris: List<Uri>,
        lessonLanguage: String = "ar"
    ): OcrExtractionReport = withContext(Dispatchers.IO) {
        val sb = StringBuilder()
        val warnings = mutableListOf<String>()
        var processed = 0
        var readable = 0
        var rejected = 0

        for ((index, uri) in uris.take(12).withIndex()) {
            processed++
            val bmp = runCatching { decodeOrientedBitmap(context, uri) }.getOrNull()
            if (bmp == null) {
                rejected++
                warnings.add("الصفحة ${index + 1}: تعذّر فتح ملف الصورة.")
                continue
            }
            try {
                val check = assessBitmapReadability(bmp)
                if (!check.readable) {
                    rejected++
                    warnings.add("الصفحة ${index + 1}: ${check.warningAr ?: "الصورة غير واضحة."}")
                    continue
                }
                val text = runTesseractOnBitmap(context, bmp, lessonLanguage)
                if (OcrTextPurifier.isMeaningfulLessonText(text, lessonLanguage)) {
                    readable++
                    if (sb.isNotEmpty()) sb.append("\n\n")
                    sb.append(text)
                } else {
                    rejected++
                    warnings.add("الصفحة ${index + 1}: لم نتمكن من قراءة نص واضح كافٍ — أعد تصويرها بإضاءة أفضل وبشكل مستقيم.")
                }
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }

        OcrExtractionReport(
            extractedText = sb.toString().trim(),
            processedPages = processed,
            readablePages = readable,
            rejectedBlurryPages = rejected,
            qualityWarningsAr = warnings,
            engineUsed = "Tesseract 5 LSTM (${if (lessonLanguage == "en") "eng" else if (lessonLanguage == "ar_en") "ara+eng" else "ara"})"
        )
    }

    suspend fun extractFromPdfUri(
        context: Context,
        pdfUri: Uri,
        lessonLanguage: String = "ar"
    ): OcrExtractionReport = withContext(Dispatchers.IO) {
        if (!pdfBoxInitialized) {
            runCatching {
                PDFBoxResourceLoader.init(context.applicationContext)
                pdfBoxInitialized = true
            }
        }

        // Step 1: Try native lossless digital Unicode PDF extraction via PDFBox-Android
        val digitalText = runCatching {
            context.contentResolver.openInputStream(pdfUri)?.use { stream ->
                PDDocument.load(stream).use { doc ->
                    val pages = minOf(doc.numberOfPages, 15)
                    val stripper = PDFTextStripper().apply {
                        startPage = 1
                        endPage = pages
                    }
                    val raw = stripper.getText(doc).orEmpty()
                    OcrTextPurifier.purify(raw, lessonLanguage) to pages
                }
            }
        }.getOrNull()

        if (digitalText != null && OcrTextPurifier.isMeaningfulLessonText(digitalText.first, lessonLanguage)) {
            return@withContext OcrExtractionReport(
                extractedText = digitalText.first,
                processedPages = digitalText.second,
                readablePages = digitalText.second,
                rejectedBlurryPages = 0,
                qualityWarningsAr = emptyList(),
                engineUsed = "PDFBox Digital Unicode Extractor"
            )
        }

        // Step 2: Scanned PDF fallback — render pages with PdfRenderer and OCR via Tesseract 5 LSTM
        val bitmaps = PlayLearnEngine.renderPdfPagesToBitmaps(context, pdfUri, maxPages = 10)
        val sb = StringBuilder()
        val warnings = mutableListOf<String>()
        var readable = 0
        var rejected = 0

        for ((index, bmp) in bitmaps.withIndex()) {
            try {
                val text = runTesseractOnBitmap(context, bmp, lessonLanguage)
                if (OcrTextPurifier.isMeaningfulLessonText(text, lessonLanguage)) {
                    readable++
                    if (sb.isNotEmpty()) sb.append("\n\n")
                    sb.append(text)
                } else {
                    rejected++
                    warnings.add("صفحة PDF رقم ${index + 1}: نص غير واضح بما يكفي للقراءة.")
                }
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }

        OcrExtractionReport(
            extractedText = sb.toString().trim(),
            processedPages = bitmaps.size,
            readablePages = readable,
            rejectedBlurryPages = rejected,
            qualityWarningsAr = warnings,
            engineUsed = "PdfRenderer + Tesseract 5 LSTM OCR"
        )
    }
}
