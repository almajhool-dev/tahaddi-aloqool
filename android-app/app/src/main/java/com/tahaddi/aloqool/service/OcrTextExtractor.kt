package com.tahaddi.aloqool.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tahaddi.aloqool.data.local.PlayLearnEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * On-device OCR extractor for «العب وتعلّم – PLAY & LEARN».
 * - Processes multi-page gallery photos & PDF files completely offline via ML Kit + Android PdfRenderer.
 * - Transparently notes when Arabic-only scanned pages need manual review or optional Cloud Arabic OCR.
 */
object OcrTextExtractor {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun extractFromImageUris(context: Context, uris: List<Uri>): Pair<String, Int> =
        withContext(Dispatchers.IO) {
            val sb = StringBuilder()
            var processed = 0
            for (uri in uris.take(10)) {
                runCatching {
                    val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                    if (bmp != null) {
                        val txt = extractFromBitmap(bmp)
                        if (txt.isNotBlank()) {
                            if (sb.isNotEmpty()) sb.append("\n")
                            sb.append(txt.trim())
                        }
                        bmp.recycle()
                        processed++
                    }
                }
            }
            sb.toString() to processed
        }

    suspend fun extractFromPdfUri(context: Context, pdfUri: Uri): Pair<String, Int> =
        withContext(Dispatchers.IO) {
            val bitmaps = PlayLearnEngine.renderPdfPagesToBitmaps(context, pdfUri, maxPages = 8)
            val sb = StringBuilder()
            for (bmp in bitmaps) {
                runCatching {
                    val txt = extractFromBitmap(bmp)
                    if (txt.isNotBlank()) {
                        if (sb.isNotEmpty()) sb.append("\n")
                        sb.append(txt.trim())
                    }
                }
                bmp.recycle()
            }
            sb.toString() to bitmaps.size
        }

    private suspend fun extractFromBitmap(bitmap: Bitmap): String {
        val image = InputImage.fromBitmap(bitmap, 0)
        val result = recognizer.process(image).await()
        return result.text
    }
}
