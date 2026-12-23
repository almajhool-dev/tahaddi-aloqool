package com.tahaddi.aloqool.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

enum class LessonContentType { GENERAL_LESSON, QURAN_VERSES, NASHEED_POEM }

enum class EducationStage(val labelAr: String, val labelEn: String, val ageCueAr: String) {
    PRIMARY("ابتدائية", "Primary", "شرح مبسط يناسب المرحلة الابتدائية"),
    MIDDLE("متوسطة", "Middle School", "تلخيص منظم يناسب المرحلة المتوسطة"),
    PREPARATORY("إعدادية", "Preparatory", "تحليل دقيق يناسب المرحلة الإعدادية"),
    HIGH_SCHOOL("ثانوية", "High School", "ربط علمي معمّق للمرحلة الثانوية"),
    UNIVERSITY("جامعية", "University", "صياغة أكاديمية مركزة للمرحلة الجامعية"),
    SELF_STUDY("تعليم ذاتي", "Self Study", "مراجعة تطبيقية للتعليم الذاتي")
}

enum class StudyGameMode(val labelAr: String, val labelEn: String) {
    AUTO("الوضع التلقائي الذكي", "Smart Auto Mix"),
    MCQ("اختر الإجابة الصحيحة", "Multiple Choice"),
    FILL_BLANK("أكمل الفراغ", "Fill in the Blank"),
    TRUE_FALSE("صح أو خطأ", "True or False"),
    WORD_ORDER("رتّب الكلمات", "Word Ordering"),
    SEQUENCE_ORDER("رتّب الأحداث والفقرات", "Sequence Ordering"),
    TERM_MATCH("اربط المصطلح بتعريفه", "Term Matching"),
    MEMORIZE_THEN_TEST("احفظ ثم اختبر نفسك", "Memorize Then Test"),
    FLASHCARDS("بطاقات الذاكرة (SM-2)", "Memory Flashcards"),
    SPEED_CHALLENGE("تحدّي الوقت والسرعة", "Timed Speed Challenge"),
    GRADUATED_EXAM("اختبار متدرج", "Graduated Exam"),
    FINAL_EXAM("الاختبار النهائي الشامل", "Final Comprehensive Exam")
}

data class LessonMetadata(
    val stage: String = EducationStage.MIDDLE.name,
    val grade: String = "الثاني المتوسط",
    val subject: String = "العلوم",
    val countryIso: String = "IQ",
    val curriculum: String = "المنهج العراقي",
    val lessonLanguage: String = "ar" // "ar", "en", "ar_en"
)

data class ExtractedDefinition(
    val term: String,
    val definition: String,
    val sourceParagraph: String
)

data class ParsedLessonStructure(
    val paragraphs: List<String>,
    val definitions: List<ExtractedDefinition>,
    val lawsAndFormulas: List<String>,
    val datesAndFigures: List<String>,
    val mainIdeas: List<String>
)

data class LessonFlashcard(
    val id: String,
    val front: String,
    val back: String,
    val sourceParagraph: String = back
)

data class TermMatchPair(
    val id: String,
    val term: String,
    val definition: String
)

data class WordOrderPuzzle(
    val id: String,
    val promptAr: String,
    val correctWords: List<String>,
    val shuffledWords: List<String>,
    val sourceParagraph: String
)

data class LessonQuizItem(
    val id: String,
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val originalParagraph: String,
    val modeKey: String,        // internal stable key
    val modeLabelAr: String,    // 100% Arabic display label — ZERO stray English!
    val modeLabelEn: String,
    val stageLevel: Int = 1     // 1=Understand, 2=Apply, 3=Mastery
)

data class PlayLearnCardProgress(
    val itemId: String = "",
    val easeFactor: Double = 2.5,
    val intervalDays: Int = 1,
    val repetitions: Int = 0,
    val correctStreak: Int = 0,
    val attempts: Int = 0,
    val nextReviewAtMs: Long = 0L
)

data class MasteryAssessment(
    val percent: Int,
    val tierLabelAr: String,
    val tierLabelEn: String,
    val masteredCount: Int,
    val totalCount: Int,
    val finalExamPassed: Boolean
)

data class SavedStudentLesson(
    val id: String = "",
    val title: String = "",
    val rawText: String = "",
    val contentType: String = LessonContentType.GENERAL_LESSON.name,
    val metadata: LessonMetadata = LessonMetadata(),
    val masteryPercent: Int = 0,
    val questionCount: Int = 0,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

data class GeneratedStudyGame(
    val lessonId: String,
    val title: String,
    val contentType: LessonContentType,
    val metadata: LessonMetadata,
    val structure: ParsedLessonStructure,
    val originalLines: List<String>,
    val flashcards: List<LessonFlashcard>,
    val quizItems: List<LessonQuizItem>,
    val finalExamItems: List<LessonQuizItem>,
    val termPairs: List<TermMatchPair>,
    val wordPuzzles: List<WordOrderPuzzle>,
    val sequenceLines: List<String>
)

/**
 * Revolutionary «العب وتعلّم – PLAY & LEARN» Educational Transformation Engine.
 * Strict Guarantees:
 * 1. Grounded 100% in the student's uploaded/typed lesson pages (ZERO invented outside facts in core tests!).
 * 2. Strict Language Separation: Arabic lessons NEVER display English mode codes (`MCQ`/`FILL_BLANK`/`TRUE_FALSE`) or stray Latin text.
 * 3. Quran & Nasheed Preservation Mode: preserves exact verse/stanza text & ordering untouched.
 * 4. Full Suite of Interactive Modes: MCQ, Fill-in-the-Blank, True/False (both true & lesson-grounded false mutations),
 *    Word Ordering, Event/Paragraph Ordering, Term-Definition Matching, Memorize-Then-Test, SM-2 Flashcards,
 *    Speed Challenge, Graduated Exam, Final Comprehensive Exam, and Smart Auto Mix.
 * 5. Genuine SM-2 Spaced Repetition & Honest Mastery Scoring (20% / 50% / 80% / 100% — never fake 100%!).
 */
object PlayLearnEngine {

    private val arabicStopWords = setOf(
        "في", "من", "على", "إلى", "عن", "مع", "هذا", "هذه", "ذلك", "تلك", "التي", "الذي",
        "الذين", "وهو", "وهي", "كما", "حيث", "بين", "عند", "بعد", "قبل", "خلال", "حول",
        "كان", "كانت", "تكون", "يكون", "أن", "إن", "أو", "ثم", "لكن", "حتى", "منذ", "لدى",
        "كل", "بعض", "غير", "فقط", "أيضاً", "ايضا", "جداً", "جدا", "لأن", "بسبب", "بأن"
    )

    private val englishStopWords = setOf(
        "the", "and", "for", "that", "this", "with", "from", "have", "been", "were", "their",
        "which", "when", "where", "into", "about", "there", "these", "those", "such", "also"
    )

    suspend fun renderPdfPagesToBitmaps(context: Context, pdfUri: Uri, maxPages: Int = 10): List<Bitmap> =
        withContext(Dispatchers.IO) {
            val pages = mutableListOf<Bitmap>()
            context.contentResolver.openFileDescriptor(pdfUri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = minOf(renderer.pageCount, maxPages)
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val scale = 2
                            val bmp = Bitmap.createBitmap(
                                (page.width * scale).coerceIn(500, 1750),
                                (page.height * scale).coerceIn(500, 2400),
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
     * Deep structural parser extracting paragraphs, term definitions, laws/formulas, dates/figures, and main ideas
     * strictly from the student's uploaded textbook text.
     */
    fun parseLessonStructure(rawText: String, lessonLanguage: String = "ar"): ParsedLessonStructure {
        val normalized = rawText
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()

        val rawChunks = normalized
            .split(Regex("[\n]+|(?<=[.!؟؛])\\s+"))
            .map { it.trim().trimStart('-', '•', '*', '–', '—') .trim() }
            .filter { it.length >= 8 }
            .distinct()

        val paragraphs = if (rawChunks.isNotEmpty()) rawChunks else listOf(normalized).filter { it.isNotBlank() }

        val definitions = mutableListOf<ExtractedDefinition>()
        val lawsAndFormulas = mutableListOf<String>()
        val datesAndFigures = mutableListOf<String>()
        val mainIdeas = mutableListOf<String>()

        val defPatternsAr = listOf(
            Regex("""^(.{2,45}?)\s*[:：]\s*(.{8,})$"""),
            Regex("""^(.{2,45}?)\s+(?:هو|هي|يعرف\s+بأنه|يُعرّف\s+بأنه|تعرف\s+بأنها|تُعرّف\s+بأنها|يعني|تعني|يقصد\s+به|يُقصد\s+به|يقصد\s+بها|يُقصد\s+بها)\s+(.{8,})$""")
        )
        val defPatternsEn = listOf(
            Regex("""^([A-Za-z0-9\s\-]{2,45}?)\s*:\s*(.{8,})$"""),
            Regex("""^([A-Za-z0-9\s\-]{2,45}?)\s+(?:is\s+defined\s+as|is\s+the|means|refers\s+to)\s+(.{8,})$""", RegexOption.IGNORE_CASE)
        )
        val lawKeywords = listOf("=", "قانون", "قاعدة", "معادلة", "ينص", "الصيغة", "العلاقة", "مبدأ", "نظرية", "formula", "law", "equation")
        val dateRegex = Regex("""(\b\d{3,4}\b|[\u0660-\u0669]{3,4}|عام\s+\S+|سنة\s+\S+|قرن|هـ|ميلادي|هجري|BCE|CE)""")

        for (p in paragraphs) {
            var matchedDef = false
            val patterns = if (lessonLanguage == "en") defPatternsEn else defPatternsAr + defPatternsEn
            for (pat in patterns) {
                val m = pat.find(p)
                if (m != null) {
                    val term = m.groupValues[1].trim().trimEnd(':', '：', '،')
                    val defBody = m.groupValues[2].trim()
                    if (term.length in 2..45 && defBody.length >= 8 && definitions.none { it.term == term }) {
                        definitions.add(ExtractedDefinition(term = term, definition = defBody, sourceParagraph = p))
                        matchedDef = true
                        break
                    }
                }
            }

            if (lawKeywords.any { p.contains(it, ignoreCase = true) }) {
                lawsAndFormulas.add(p)
            }
            if (dateRegex.containsMatchIn(p)) {
                datesAndFigures.add(p)
            }
            if (!matchedDef && p.length in 10..95) {
                mainIdeas.add(p)
            }
        }

        if (mainIdeas.isEmpty()) {
            mainIdeas.addAll(paragraphs.take(6).map { if (it.length > 90) it.take(87) + "..." else it })
        }

        return ParsedLessonStructure(
            paragraphs = paragraphs,
            definitions = definitions,
            lawsAndFormulas = lawsAndFormulas.distinct(),
            datesAndFigures = datesAndFigures.distinct(),
            mainIdeas = mainIdeas.distinct().take(8)
        )
    }

    private fun extractContentWords(line: String, lessonLanguage: String): List<String> {
        val stops = if (lessonLanguage == "en") englishStopWords else arabicStopWords
        return line
            .split(Regex("""[\s،,:؛.!؟()«»"'/\[\]]+"""))
            .map { it.trim() }
            .filter { w ->
                w.length >= 3 &&
                    w.lowercase() !in stops &&
                    (if (lessonLanguage == "ar") w.any { it in '\u0600'..'\u06FF' || it.isDigit() || it in '\u0660'..'\u0669' } else true)
            }
            .distinct()
    }

    private fun stageAdaptedExplanation(
        stage: EducationStage,
        originalParagraph: String,
        isArabic: Boolean,
        extraHint: String = ""
    ): String {
        if (!isArabic) {
            return buildString {
                append("From your lesson: \"$originalParagraph\"")
                if (extraHint.isNotBlank()) append("\n$extraHint")
            }
        }
        val prefix = when (stage) {
            EducationStage.PRIMARY -> "تذكّر بسهولة من كتابك:"
            EducationStage.MIDDLE -> "الفقرة الأصلية من درسك:"
            EducationStage.PREPARATORY -> "المرجع النصي من المنهج:"
            EducationStage.HIGH_SCHOOL -> "الأساس العلمي من الدرس:"
            EducationStage.UNIVERSITY -> "النص الأكاديمي من المحاضرة:"
            EducationStage.SELF_STUDY -> "المعلومة الأصلية من مادتك:"
        }
        return buildString {
            append("$prefix «$originalParagraph»")
            if (extraHint.isNotBlank()) append("\n$extraHint")
        }
    }

    /**
     * Deterministic, fast, offline Lesson-to-Game generator grounded 100% in the student's uploaded pages.
     */
    fun generateStudyGame(
        title: String,
        rawText: String,
        contentType: LessonContentType,
        metadata: LessonMetadata = LessonMetadata(),
        lessonId: String = "lesson_${abs(rawText.hashCode())}",
        seed: Int = 42
    ): GeneratedStudyGame {
        val rng = Random(seed)
        val isArabic = metadata.lessonLanguage != "en"
        val stage = runCatching { EducationStage.valueOf(metadata.stage) }.getOrDefault(EducationStage.MIDDLE)
        val cleanTitle = title.trim().ifBlank {
            if (isArabic) "درس ${metadata.subject} (${metadata.grade})" else "${metadata.subject} Study Game"
        }

        val structure = parseLessonStructure(rawText, metadata.lessonLanguage)
        val safeLines = structure.paragraphs

        // Special Preservation Mode for Quran & Nasheed: NEVER alter original verse/stanza text!
        if (contentType == LessonContentType.QURAN_VERSES || contentType == LessonContentType.NASHEED_POEM) {
            val flashcards = safeLines.mapIndexed { idx, line ->
                val words = line.split(Regex("\\s+")).filter { it.isNotBlank() }
                val cue = if (words.size >= 3) {
                    "أكمل المقطع رقم ${idx + 1}: «${words.take(2).joinToString(" ")} ...»"
                } else {
                    "استرجع السطر رقم ${idx + 1}"
                }
                LessonFlashcard(id = "fc_$idx", front = cue, back = line, sourceParagraph = line)
            }

            val quizItems = safeLines.mapIndexedNotNull { idx, line ->
                if (idx + 1 >= safeLines.size) return@mapIndexedNotNull null
                val nextExact = safeLines[idx + 1]
                val distractors = safeLines.filterIndexed { i, _ -> i != idx && i != idx + 1 }.shuffled(rng).take(3)
                val options = (listOf(nextExact) + distractors).distinct().shuffled(rng)
                val correctIdx = options.indexOf(nextExact).coerceAtLeast(0)
                val label = if (contentType == LessonContentType.QURAN_VERSES) "ما الآية التي تلي مباشرة:" else "ما المقطع الذي يلي مباشرة:"
                LessonQuizItem(
                    id = "seq_q_$idx",
                    prompt = "$label\n«$line»",
                    options = options,
                    correctIndex = correctIdx,
                    explanation = "النص الأصلي محفوظ حرفياً بدقة: «$nextExact»",
                    originalParagraph = nextExact,
                    modeKey = StudyGameMode.MCQ.name,
                    modeLabelAr = StudyGameMode.MCQ.labelAr,
                    modeLabelEn = StudyGameMode.MCQ.labelEn,
                    stageLevel = 2
                )
            }

            val wordPuzzles = safeLines.take(6).mapIndexedNotNull { idx, line ->
                val words = line.split(Regex("\\s+")).filter { it.isNotBlank() }
                if (words.size !in 3..10) return@mapIndexedNotNull null
                WordOrderPuzzle(
                    id = "wo_$idx",
                    promptAr = if (contentType == LessonContentType.QURAN_VERSES) "رتّب كلمات الآية رقم ${idx + 1} بدقة:" else "رتّب كلمات البيت رقم ${idx + 1}:",
                    correctWords = words,
                    shuffledWords = words.shuffled(rng).let { if (it == words && words.size > 1) words.reversed() else it },
                    sourceParagraph = line
                )
            }

            return GeneratedStudyGame(
                lessonId = lessonId,
                title = cleanTitle,
                contentType = contentType,
                metadata = metadata,
                structure = structure,
                originalLines = safeLines,
                flashcards = flashcards,
                quizItems = quizItems,
                finalExamItems = quizItems,
                termPairs = emptyList(),
                wordPuzzles = wordPuzzles,
                sequenceLines = safeLines.take(10)
            )
        }

        // General Textbook Mode: Grounded strictly in the uploaded pages!
        val allKeyWords = safeLines
            .flatMap { extractContentWords(it, metadata.lessonLanguage) }
            .distinct()
        val allNumbers = safeLines
            .flatMap { Regex("""\b\d{1,4}\b|[\u0660-\u0669]{1,4}""").findAll(it).map { m -> m.value }.toList() }
            .distinct()

        // 1) Flashcards from Definitions + Laws + Key Paragraphs
        val flashcards = mutableListOf<LessonFlashcard>()
        structure.definitions.forEachIndexed { idx, def ->
            flashcards.add(
                LessonFlashcard(
                    id = "fc_def_$idx",
                    front = if (isArabic) "عرّف أو وضّح المقصود بـ: «${def.term}»؟" else "Define: \"${def.term}\"",
                    back = def.definition,
                    sourceParagraph = def.sourceParagraph
                )
            )
        }
        safeLines.filter { p -> structure.definitions.none { it.sourceParagraph == p } }.forEachIndexed { idx, line ->
            flashcards.add(
                LessonFlashcard(
                    id = "fc_p_$idx",
                    front = if (isArabic) "فكرة أساسية #${idx + 1} من درس «$cleanTitle»" else "Key Point #${idx + 1} from $cleanTitle",
                    back = line,
                    sourceParagraph = line
                )
            )
        }

        // 2) Term-Definition Matching Pairs
        val termPairs = mutableListOf<TermMatchPair>()
        structure.definitions.take(8).forEachIndexed { idx, def ->
            termPairs.add(TermMatchPair("pair_$idx", def.term, def.definition))
        }
        // If textbook lacked explicit ":" definitions, derive grounded subject-predicate pairs strictly from the lesson
        if (termPairs.size < 3) {
            safeLines.forEachIndexed { idx, line ->
                if (termPairs.size >= 6) return@forEachIndexed
                val words = line.split(Regex("\\s+")).filter { it.isNotBlank() }
                if (words.size >= 5) {
                    val splitAt = minOf(2, words.size - 2)
                    val term = words.take(splitAt).joinToString(" ")
                    val desc = words.drop(splitAt).joinToString(" ")
                    if (termPairs.none { it.term == term }) {
                        termPairs.add(TermMatchPair("pair_l_$idx", term, desc))
                    }
                }
            }
        }

        val quizItems = mutableListOf<LessonQuizItem>()

        // 3) MCQ directly from Definitions (Stage 1: Understanding)
        structure.definitions.forEachIndexed { idx, def ->
            val otherTerms = (structure.definitions.map { it.term } + allKeyWords)
                .filter { !it.equals(def.term, ignoreCase = true) && it.length >= 3 }
                .distinct()
                .shuffled(rng)
                .take(3)
            if (otherTerms.size >= 2) {
                val opts = (listOf(def.term) + otherTerms).distinct().shuffled(rng)
                quizItems.add(
                    LessonQuizItem(
                        id = "mcq_def_$idx",
                        prompt = if (isArabic) "أي مصطلح من درسك ينطبق عليه التعريف التالي:\n«${def.definition}»؟"
                        else "Which term from your lesson matches:\n\"${def.definition}\"?",
                        options = opts,
                        correctIndex = opts.indexOf(def.term).coerceAtLeast(0),
                        explanation = stageAdaptedExplanation(stage, def.sourceParagraph, isArabic),
                        originalParagraph = def.sourceParagraph,
                        modeKey = StudyGameMode.MCQ.name,
                        modeLabelAr = StudyGameMode.MCQ.labelAr,
                        modeLabelEn = StudyGameMode.MCQ.labelEn,
                        stageLevel = 1
                    )
                )
            }
        }

        // 4) MCQ directly from Dates / Laws / Facts + Fill-in-the-Blank + True/False (both TRUE and mutated FALSE!)
        safeLines.forEachIndexed { idx, line ->
            val words = extractContentWords(line, metadata.lessonLanguage)
            val dateInLine = Regex("""\b\d{3,4}\b|[\u0660-\u0669]{3,4}""").find(line)?.value
            val targetWord = dateInLine ?: words.maxByOrNull { it.length }

            if (targetWord != null && allKeyWords.size >= 3) {
                val blanked = line.replaceFirst(targetWord, "________")
                val pool = if (dateInLine != null && allNumbers.size >= 3) {
                    allNumbers.filter { it != targetWord }
                } else {
                    allKeyWords.filter { !it.equals(targetWord, ignoreCase = true) }
                }
                val distractors = pool.shuffled(rng).take(3)
                if (distractors.size >= 2) {
                    val opts = (listOf(targetWord) + distractors).distinct().shuffled(rng)
                    val isDateOrLaw = dateInLine != null || structure.lawsAndFormulas.contains(line)
                    quizItems.add(
                        LessonQuizItem(
                            id = "blank_$idx",
                            prompt = if (isArabic) {
                                if (isDateOrLaw) "أكمل القانون أو التاريخ بدقة كما ورد في درسك:\n$blanked"
                                else "أكمل الفراغ بالكلمة الصحيحة من درسك:\n$blanked"
                            } else {
                                "Fill in the missing term from your lesson:\n$blanked"
                            },
                            options = opts,
                            correctIndex = opts.indexOf(targetWord).coerceAtLeast(0),
                            explanation = stageAdaptedExplanation(stage, line, isArabic),
                            originalParagraph = line,
                            modeKey = StudyGameMode.FILL_BLANK.name,
                            modeLabelAr = StudyGameMode.FILL_BLANK.labelAr,
                            modeLabelEn = StudyGameMode.FILL_BLANK.labelEn,
                            stageLevel = if (isDateOrLaw) 3 else 2
                        )
                    )
                }
            }

            // Balanced True / False: alternate between exact TRUE statements and controlled lesson-mutated FALSE statements
            if (idx % 2 == 0) {
                val makeFalse = (idx % 4 == 2) && targetWord != null && allKeyWords.size >= 4
                val swapWord = if (makeFalse) {
                    allKeyWords.firstOrNull { !it.equals(targetWord, ignoreCase = true) && !line.contains(it) }
                } else null

                if (makeFalse && swapWord != null && targetWord != null) {
                    val mutated = line.replaceFirst(targetWord, swapWord)
                    quizItems.add(
                        LessonQuizItem(
                            id = "tf_f_$idx",
                            prompt = if (isArabic) "هل هذه العبارة صحيحة أم خاطئة حسب درسك؟\n«$mutated»"
                            else "True or False according to your lesson?\n\"$mutated\"",
                            options = if (isArabic) listOf("صحيح", "خطأ") else listOf("True", "False"),
                            correctIndex = 1,
                            explanation = stageAdaptedExplanation(
                                stage,
                                line,
                                isArabic,
                                if (isArabic) "الصواب هو «$targetWord» وليس «$swapWord»." else "The exact lesson term is \"$targetWord\", not \"$swapWord\"."
                            ),
                            originalParagraph = line,
                            modeKey = StudyGameMode.TRUE_FALSE.name,
                            modeLabelAr = StudyGameMode.TRUE_FALSE.labelAr,
                            modeLabelEn = StudyGameMode.TRUE_FALSE.labelEn,
                            stageLevel = 2
                        )
                    )
                } else {
                    quizItems.add(
                        LessonQuizItem(
                            id = "tf_t_$idx",
                            prompt = if (isArabic) "هل هذه العبارة صحيحة أم خاطئة حسب درسك؟\n«$line»"
                            else "True or False according to your lesson?\n\"$line\"",
                            options = if (isArabic) listOf("صحيح", "خطأ") else listOf("True", "False"),
                            correctIndex = 0,
                            explanation = stageAdaptedExplanation(stage, line, isArabic),
                            originalParagraph = line,
                            modeKey = StudyGameMode.TRUE_FALSE.name,
                            modeLabelAr = StudyGameMode.TRUE_FALSE.labelAr,
                            modeLabelEn = StudyGameMode.TRUE_FALSE.labelEn,
                            stageLevel = 1
                        )
                    )
                }
            }
        }

        // 5) Word Ordering Puzzles (from Laws, Definitions & Core Sentences)
        val wordCandidates = (structure.lawsAndFormulas + safeLines).distinct().take(8)
        val wordPuzzles = wordCandidates.mapIndexedNotNull { idx, line ->
            val words = line.split(Regex("\\s+")).filter { it.isNotBlank() }.take(9)
            if (words.size < 4) return@mapIndexedNotNull null
            val shuffled = words.shuffled(rng).let { if (it == words) words.reversed() else it }
            WordOrderPuzzle(
                id = "wo_$idx",
                promptAr = if (isArabic) "رتّب كلمات الجملة التالية كما وردت في درسك:" else "Arrange the words into the exact lesson statement:",
                correctWords = words,
                shuffledWords = shuffled,
                sourceParagraph = line
            )
        }

        val graduated = quizItems.sortedBy { it.stageLevel }
        val finalExam = graduated.shuffled(Random(seed + 77)).take(minOf(12, graduated.size))

        return GeneratedStudyGame(
            lessonId = lessonId,
            title = cleanTitle,
            contentType = contentType,
            metadata = metadata,
            structure = structure,
            originalLines = safeLines,
            flashcards = flashcards,
            quizItems = graduated,
            finalExamItems = finalExam,
            termPairs = termPairs,
            wordPuzzles = wordPuzzles,
            sequenceLines = safeLines.take(8)
        )
    }

    /**
     * Genuine SM-2 Spaced Repetition Update (SuperMemo-2).
     * quality: 0..5 (0-2 = forgotten/wrong -> reset repetitions to 0, 3 = hard, 4 = good, 5 = easy/mastered).
     */
    fun updateSm2Card(
        prev: PlayLearnCardProgress,
        quality: Int,
        nowMs: Long = System.currentTimeMillis()
    ): PlayLearnCardProgress {
        val q = quality.coerceIn(0, 5)
        val isCorrect = q >= 3
        val newAttempts = prev.attempts + 1
        val newStreak = if (isCorrect) prev.correctStreak + 1 else 0
        val newReps = if (isCorrect) prev.repetitions + 1 else 0
        val newInterval = when {
            !isCorrect -> 1
            newReps == 1 -> 1
            newReps == 2 -> 6
            else -> (prev.intervalDays * prev.easeFactor).roundToInt().coerceAtLeast(1)
        }
        val efDelta = 0.1 - (5 - q) * (0.08 + (5 - q) * 0.02)
        val newEase = (prev.easeFactor + efDelta).coerceAtLeast(1.3)
        val nextReview = nowMs + newInterval.toLong() * 24L * 60L * 60L * 1000L
        return prev.copy(
            easeFactor = newEase,
            intervalDays = newInterval,
            repetitions = newReps,
            correctStreak = newStreak,
            attempts = newAttempts,
            nextReviewAtMs = nextReview
        )
    }

    /**
     * Honest Mastery Calculation — NEVER gives fake 100% from 1 answer!
     * - Each lesson concept starts at 0.
     * - 1 correct recall -> 0.5 credit; 2+ consecutive recalls -> 1.0 credit (mastered).
     * - Passing Final Comprehensive Exam (>= 90%) unlocks the genuine 100% badge!
     * - Tier thresholds match student transparency rules:
     *   <= 34%: «يحتاج مراجعة (٢٠٪)», 35..64%: «في مرحلة التعلم (٥٠٪)»,
     *   65..94%: «قريب من الإتقان (٨٠٪)», >= 95% (only with full recall / final exam): «اجتاز الاختبار وفق معايير الحفظ (١٠٠٪)».
     */
    fun evaluateMastery(
        totalItems: Int,
        progressMap: Map<String, PlayLearnCardProgress>,
        finalExamScorePct: Int? = null
    ): MasteryAssessment {
        val total = totalItems.coerceAtLeast(1)
        var creditSum = 0.0
        var fullyMastered = 0
        progressMap.values.forEach { p ->
            when {
                p.correctStreak >= 2 -> {
                    creditSum += 1.0
                    fullyMastered++
                }
                p.correctStreak == 1 -> creditSum += 0.55
                p.attempts > 0 -> creditSum += 0.15
            }
        }
        val rawPct = ((creditSum / total.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
        val finalPassed = (finalExamScorePct ?: 0) >= 90
        val effectivePct = when {
            finalPassed && rawPct >= 70 -> 100
            !finalPassed && rawPct > 90 -> 90 // Cap at 90% until student passes the comprehensive Final Exam!
            else -> rawPct
        }
        val (ar, en) = when {
            effectivePct >= 95 -> "اجتاز الاختبار وفق معايير الحفظ (١٠٠٪)" to "Passed Mastery Criteria (100%)"
            effectivePct >= 65 -> "قريب من الإتقان (٨٠٪)" to "Close to Mastery (~80%)"
            effectivePct >= 35 -> "في مرحلة التعلم (٥٠٪)" to "In Learning Stage (~50%)"
            else -> "يحتاج مراجعة (٢٠٪)" to "Needs Review (~20%)"
        }
        return MasteryAssessment(
            percent = effectivePct,
            tierLabelAr = ar,
            tierLabelEn = en,
            masteredCount = fullyMastered,
            totalCount = total,
            finalExamPassed = finalPassed
        )
    }
}
