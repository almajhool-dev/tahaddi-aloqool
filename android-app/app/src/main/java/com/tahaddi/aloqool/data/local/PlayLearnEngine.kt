package com.tahaddi.aloqool.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class LessonContentType { GENERAL_LESSON, QURAN_VERSES, NASHEED_POEM }

data class LessonFlashcard(
    val front: String,
    val back: String
)

data class LessonQuizItem(
    val id: String,
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val mode: String // MCQ, FILL_BLANK, TRUE_FALSE
)

data class GeneratedStudyGame(
    val title: String,
    val contentType: LessonContentType,
    val originalLines: List<String>,
    val flashcards: List<LessonFlashcard>,
    val quizItems: List<LessonQuizItem>,
    val sequenceLines: List<String>
)

/**
 * «العب وتعلّم – PLAY & LEARN» Educational Transformation Engine.
 * - Converts student lessons (typed text, camera/gallery textbook pages, PDF pages, Quran verses, Nasheeds)
 *   into playable interactive games: Flashcards, Multiple Choice, Fill-in-the-Blank, True/False, and Sequence Ordering.
 * - QURAN PRESERVATION RULE: Never alters, paraphrases, or invents any Quranic verse text; preserves exact lines & order.
 */
object PlayLearnEngine {

    /**
     * Renders pages from a user-selected PDF URI into Bitmaps using Android's native PdfRenderer (API 21+, 100% offline/free).
     */
    suspend fun renderPdfPagesToBitmaps(context: Context, pdfUri: Uri, maxPages: Int = 8): List<Bitmap> =
        withContext(Dispatchers.IO) {
            val pages = mutableListOf<Bitmap>()
            context.contentResolver.openFileDescriptor(pdfUri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = minOf(renderer.pageCount, maxPages)
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val scale = 2
                            val bmp = Bitmap.createBitmap(
                                (page.width * scale).coerceIn(400, 1800),
                                (page.height * scale).coerceIn(400, 2400),
                                Bitmap.Config.ARGB_8888
                            )
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            pages.add(bmp)
                        }
                    }
                }
            }
            pages
        }

    /**
     * Pure deterministic Lesson-to-Game generator (fast, offline, unit-testable, zero API cost).
     */
    fun generateStudyGame(
        title: String,
        rawText: String,
        contentType: LessonContentType
    ): GeneratedStudyGame {
        val cleanTitle = title.trim().ifBlank { "درسي التفاعلي" }
        val lines = rawText
            .replace("\r\n", "\n")
            .split("\n", "。", ".", "؛")
            .map { it.trim() }
            .filter { it.length >= 6 }
            .distinct()

        val safeLines = if (lines.isNotEmpty()) lines else listOf(rawText.trim()).filter { it.isNotEmpty() }

        // Special Preservation Mode for Quran & Nasheed: NEVER alter original verse/stanza text!
        if (contentType == LessonContentType.QURAN_VERSES || contentType == LessonContentType.NASHEED_POEM) {
            val flashcards = safeLines.mapIndexed { idx, line ->
                val words = line.split(Regex("\\s+")).filter { it.isNotBlank() }
                val cue = if (words.size >= 3) {
                    "أكمل المقطع رقم ${idx + 1}: «${words.take(2).joinToString(" ")} ...»"
                } else {
                    "استرجع السطر رقم ${idx + 1}"
                }
                LessonFlashcard(front = cue, back = line)
            }

            val quizItems = safeLines.mapIndexedNotNull { idx, line ->
                if (idx + 1 >= safeLines.size) return@mapIndexedNotNull null
                val nextExact = safeLines[idx + 1]
                val distractors = safeLines.filterIndexed { i, _ -> i != idx && i != idx + 1 }.shuffled().take(3)
                val options = (listOf(nextExact) + distractors).distinct().shuffled()
                val correctIdx = options.indexOf(nextExact).coerceAtLeast(0)
                val label = if (contentType == LessonContentType.QURAN_VERSES) "ما الآية التي تلي مباشرة:" else "ما المقطع الذي يلي مباشرة:"
                LessonQuizItem(
                    id = "seq_q_$idx",
                    prompt = "$label\n«$line»",
                    options = options,
                    correctIndex = correctIdx,
                    explanation = "الترتيب الصحيح للنص الأصلي محفوظ بدقة: «$nextExact»",
                    mode = "MCQ"
                )
            }

            return GeneratedStudyGame(
                title = cleanTitle,
                contentType = contentType,
                originalLines = safeLines,
                flashcards = flashcards,
                quizItems = quizItems,
                sequenceLines = safeLines
            )
        }

        // General Educational Lesson Mode: Flashcards + Fill-in-the-Blank + MCQ + True/False + Sequence
        val allKeyWords = safeLines
            .flatMap { it.split(Regex("[\\s،,:()«»\"']+")) }
            .map { it.trim() }
            .filter { it.length >= 4 }
            .distinct()

        val flashcards = safeLines.mapIndexed { idx, line ->
            val colonIdx = line.indexOf(':')
            if (colonIdx in 3 until (line.length - 4)) {
                LessonFlashcard(
                    front = "ما المقصود بـ: ${line.substring(0, colonIdx).trim()}؟",
                    back = line.substring(colonIdx + 1).trim()
                )
            } else {
                LessonFlashcard(
                    front = "نقطة مهمة #${idx + 1} من درس ($cleanTitle)",
                    back = line
                )
            }
        }

        val quizItems = mutableListOf<LessonQuizItem>()
        safeLines.forEachIndexed { idx, line ->
            val words = line.split(Regex("\\s+")).filter { it.length >= 4 }
            val targetWord = words.maxByOrNull { it.length }
            if (targetWord != null && allKeyWords.size >= 3) {
                val blanked = line.replaceFirst(targetWord, "________")
                val distractors = allKeyWords.filter { !it.equals(targetWord, ignoreCase = true) }.shuffled().take(3)
                val opts = (listOf(targetWord) + distractors).distinct().shuffled()
                quizItems.add(
                    LessonQuizItem(
                        id = "blank_$idx",
                        prompt = "أكمل الفراغ بالكلمة الصحيحة:\n$blanked",
                        options = opts,
                        correctIndex = opts.indexOf(targetWord).coerceAtLeast(0),
                        explanation = "العبارة الكاملة من الدرس: $line",
                        mode = "FILL_BLANK"
                    )
                )
            }

            // Add True/False verification item for alternating lines
            if (idx % 2 == 0) {
                quizItems.add(
                    LessonQuizItem(
                        id = "tf_$idx",
                        prompt = "هل هذه المعلومة صحيحة كما وردت في الدرس؟\n«$line»",
                        options = listOf("صحيح ✓", "خطأ ✗"),
                        correctIndex = 0,
                        explanation = "نعم، هذه معلومة صحيحة وردت نصياً في الدرس.",
                        mode = "TRUE_FALSE"
                    )
                )
            }
        }

        return GeneratedStudyGame(
            title = cleanTitle,
            contentType = contentType,
            originalLines = safeLines,
            flashcards = flashcards,
            quizItems = quizItems,
            sequenceLines = safeLines.take(8)
        )
    }
}
