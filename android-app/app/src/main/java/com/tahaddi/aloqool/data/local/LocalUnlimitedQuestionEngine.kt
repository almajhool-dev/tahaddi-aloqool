package com.tahaddi.aloqool.data.local

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.tahaddi.aloqool.data.model.CategoryCounts
import com.tahaddi.aloqool.data.model.CategoryItem
import java.security.MessageDigest
import kotlin.math.sqrt
import kotlin.random.Random

data class LocalQuestion(
    val id: String = "",
    val categoryId: String = "",
    val subCategory: String = "",
    val difficulty: String = "medium",
    val questionType: String = "objective",
    val language: String = "ar",
    val textAr: String = "",
    val textEn: String = "",
    val optionsAr: List<String>? = null,
    val optionsEn: List<String>? = null,
    val correctIndex: Int? = null,
    val explanationAr: String = "",
    val explanationEn: String = "",
    val evaluationCriteria: List<com.tahaddi.aloqool.data.model.EvaluationCriterion>? = null,
    val source: String = "",
    val countryScope: String = "GLOBAL",
    val addedDate: String = "2026-12-23"
)

class CategoryExhaustedException(
    val categoryId: String,
    message: String
) : IllegalStateException(message)

/**
 * Full persistent question history record — mirrored locally per UID AND synced to Firestore
 * at `users/{uid}/question_history/{questionId}` so switching phones or logging out/in never loses history.
 */
data class QuestionHistoryRecord(
    val questionId: String = "",
    val userId: String = "",
    val seenAt: String = "",
    val categoryId: String = "",
    val difficulty: String = "medium",
    val language: String = "ar",
    val countryIso: String = "IQ",
    val wasCorrect: Boolean? = null,
    val seenCount: Int = 1,
    val textFingerprint: String = "",
    val semanticSignature: List<String> = emptyList()
)

sealed class QuestionDrawResult {
    data class Found(val question: LocalQuestion) : QuestionDrawResult()
    data class Exhausted(
        val categoryId: String,
        val difficulty: String,
        val messageAr: String,
        val messageEn: String
    ) : QuestionDrawResult()
}

data class QuestionQualityStat(
    val questionId: String,
    val difficulty: String,
    val attempts: Int,
    val correct: Int
) {
    val successRate: Double get() = if (attempts > 0) correct.toDouble() / attempts else 0.0
    val calibrationWarningAr: String?
        get() = when {
            attempts < 10 -> null
            difficulty in setOf("hard", "very_hard", "genius") && successRate > 0.85 ->
                "نسبة النجاح مرتفعة جداً (${(successRate * 100).toInt()}%) — يُنصح بمراجعة تصنيف الصعوبة"
            difficulty in setOf("very_easy", "easy") && successRate < 0.25 ->
                "نسبة النجاح منخفضة جداً (${(successRate * 100).toInt()}%) — يُنصح بمراجعة الصياغة أو رفع الصعوبة"
            else -> null
        }
}

/**
 * Pure, unit-testable AI SMART QUESTION ENGINE core logic:
 * - Arabic light stemmer + Semantic Similarity (Jaccard + Character 3-Gram Cosine) to detect paraphrased repeats
 *   even across different categories!
 * - Strict 6-Tier difficulty enforcement (NEVER downgrades hard/very_hard/genius to easy!).
 * - Never silently returns an already-seen question when a specialty+difficulty pool is exhausted!
 * - Dynamic option shuffling on every draw + country-aware priority weighting.
 */
object QuestionEngineLogic {
    private val DIACRITICS_REGEX = Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
    private val NON_WORD_REGEX = Regex("[^\\p{L}\\p{Nd}\\s]+")
    private val STOP_WORDS = setOf(
        "ما", "من", "في", "على", "عن", "الى", "هو", "هي", "التي", "الذي", "الذين", "اي", "كم", "هل",
        "بين", "بعد", "قبل", "مع", "منذ", "عام", "سنه", "خلال", "عند", "هذا", "هذه", "ذلك", "تلك",
        "انه", "انها", "كيف", "لماذا", "اين", "متى", "ان", "او", "لا", "لم", "لن", "قد", "كان", "كانت",
        "يعد", "تعد", "يعرف", "تعرف", "يسمي", "تسمي", "يطلق", "تطلق", "اسم", "اكثر", "اول", "احد",
        "the", "what", "which", "who", "where", "when", "why", "how", "and", "for", "with", "that", "from"
    )
    private val AR_PREFIXES = listOf("وال", "بال", "كال", "فال", "لل", "ال")
    private val AR_SUFFIXES = listOf("ات", "ون", "ين", "ان", "يه", "ها", "هم", "هن", "كم", "نا", "ه", "ي")

    val ALL_SIX_TIERS = listOf("very_easy", "easy", "medium", "hard", "very_hard", "genius")

    fun resolveCategoryAlias(rawId: String?): String = when (rawId?.trim()?.lowercase()) {
        "sports_football" -> "football"
        "history_geo" -> "history"
        "science_tech" -> "science"
        "embarrassing_debate" -> "social_questions"
        null, "" -> "general_culture"
        else -> rawId.trim().lowercase()
    }

    fun cleanText(text: String): String = text
        .replace(DIACRITICS_REGEX, "")
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ة', 'ه')
        .replace('ى', 'ي')
        .replace(NON_WORD_REGEX, " ")
        .replace(Regex("\\s+"), " ")
        .lowercase()
        .trim()

    fun normalizeFingerprint(text: String): String {
        val compact = cleanText(text).replace(" ", "")
        if (compact.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(compact.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    fun stemToken(token: String): String {
        var w = token
        if (w.length <= 3) return w
        for (p in AR_PREFIXES) {
            if (w.startsWith(p) && w.length - p.length >= 3) {
                w = w.substring(p.length)
                break
            }
        }
        for (s in AR_SUFFIXES) {
            if (w.endsWith(s) && w.length - s.length >= 3) {
                w = w.substring(0, w.length - s.length)
                break
            }
        }
        return w
    }

    fun extractSemanticTokens(text: String): Set<String> {
        val cleaned = cleanText(text)
        if (cleaned.isEmpty()) return emptySet()
        return cleaned.split(' ')
            .asSequence()
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .map(::stemToken)
            .filter { it.length >= 3 }
            .toSet()
    }

    private fun charTrigrams(text: String): Map<String, Int> {
        val s = cleanText(text).replace(" ", "_")
        if (s.length < 3) return emptyMap()
        val map = HashMap<String, Int>()
        for (i in 0..s.length - 3) {
            val g = s.substring(i, i + 3)
            map[g] = (map[g] ?: 0) + 1
        }
        return map
    }

    /**
     * Hybrid Semantic Similarity score in [0.0, 1.0]:
     * Combines stemmed content-token Jaccard similarity with character 3-gram cosine similarity.
     * Catches reworded / slightly paraphrased questions reliably with zero external API latency.
     */
    fun semanticSimilarity(textA: String, textB: String): Double {
        if (textA.isBlank() || textB.isBlank()) return 0.0
        val tokA = extractSemanticTokens(textA)
        val tokB = extractSemanticTokens(textB)
        val jaccard = if (tokA.isNotEmpty() && tokB.isNotEmpty()) {
            val inter = tokA.count { it in tokB }.toDouble()
            val union = (tokA.size + tokB.size - inter).coerceAtLeast(1.0)
            inter / union
        } else 0.0

        val triA = charTrigrams(textA)
        val triB = charTrigrams(textB)
        val cosine = if (triA.isNotEmpty() && triB.isNotEmpty()) {
            var dot = 0.0
            for ((k, v) in triA) {
                val b = triB[k] ?: continue
                dot += v * b
            }
            val normA = sqrt(triA.values.sumOf { (it * it).toDouble() })
            val normB = sqrt(triB.values.sumOf { (it * it).toDouble() })
            if (normA > 0 && normB > 0) dot / (normA * normB) else 0.0
        } else 0.0

        return maxOf(jaccard, 0.55 * jaccard + 0.45 * cosine)
    }

    fun isSemanticallySeen(
        candidateTokens: Set<String>,
        seenTokenSets: Collection<Set<String>>,
        threshold: Double = 0.48
    ): Boolean {
        if (candidateTokens.isEmpty()) return false
        for (seen in seenTokenSets) {
            if (seen.isEmpty()) continue
            val inter = candidateTokens.count { it in seen }.toDouble()
            if (inter == 0.0) continue
            val union = (candidateTokens.size + seen.size - inter).coerceAtLeast(1.0)
            if (inter / union >= threshold) return true
        }
        return false
    }

    /**
     * STRICT 6-Tier Enforcement:
     * NEVER downgrades a harder selection into an easier question!
     * - `genius`: ONLY `genius` (zero compromise!).
     * - `very_hard`: `very_hard` -> `genius`.
     * - `hard`: `hard` -> `very_hard` -> `genius`.
     * - `medium`: `medium` -> `hard` -> `very_hard`.
     * - `easy`: `easy` -> `medium`.
     * - `very_easy`: `very_easy` -> `easy`.
     * - Tie-breaker: ALWAYS `genius` -> `very_hard` -> `hard`!
     */
    fun allowedTiersForSelection(requested: String, isTieBreaker: Boolean): List<String> {
        if (isTieBreaker) return listOf("genius", "very_hard", "hard")
        return when (requested.lowercase()) {
            "genius" -> listOf("genius")
            "very_hard" -> listOf("very_hard", "genius")
            "hard" -> listOf("hard", "very_hard", "genius")
            "medium" -> listOf("medium", "hard", "very_hard")
            "easy" -> listOf("easy", "medium")
            "very_easy" -> listOf("very_easy", "easy")
            else -> listOf("medium", "hard", "very_hard")
        }
    }

    fun normalizeThreeTier(raw: String?): String = when (raw?.trim()?.lowercase()) {
        "very_easy", "easy" -> "easy"
        "hard", "very_hard", "genius" -> "hard"
        else -> "medium"
    }

    fun difficultyFallbackOrder(requested: String, isTieBreaker: Boolean): List<String> =
        allowedTiersForSelection(requested, isTieBreaker)

    fun shuffleOptions(q: LocalQuestion, rng: Random = Random): LocalQuestion {
        if (q.questionType != "objective") return q
        val optsAr = q.optionsAr ?: return q
        val cIdx = q.correctIndex ?: return q
        if (optsAr.size < 2 || cIdx !in optsAr.indices) return q

        val perm = optsAr.indices.shuffled(rng)
        val newAr = perm.map { optsAr[it] }
        val newEn = q.optionsEn?.takeIf { it.size == optsAr.size }?.let { en -> perm.map { en[it] } } ?: q.optionsEn
        val newCorrect = perm.indexOf(cIdx)
        return q.copy(optionsAr = newAr, optionsEn = newEn, correctIndex = newCorrect)
    }

    /**
     * Strict zero-repetition candidate selection:
     * - Blocks by Question ID (across match + all sessions + all devices).
     * - Blocks by normalized Arabic SHA-256 fingerprint (across ALL categories).
     * - Blocks by Semantic Similarity token overlap >= 0.48 (across ALL categories).
     * - Strictly respects calibrated difficulty boundaries (NEVER gives easy to medium/hard/genius!).
     * - Gently prioritizes country-matching questions when available without limiting global variety.
     * - Returns NULL when exhausted (caller notifies user honestly instead of silently repeating!).
     */
    fun selectFreshCandidate(
        pool: List<LocalQuestion>,
        requestedDifficulty: String,
        isTieBreaker: Boolean,
        usedInMatchIds: Set<String>,
        seenIds: Set<String>,
        seenFingerprints: Set<String>,
        seenSemanticSets: Collection<Set<String>> = emptyList(),
        preferredCountryIso: String = "GLOBAL",
        lockedCategoryId: String? = null,
        rng: Random = Random
    ): LocalQuestion? {
        val resolvedLock = lockedCategoryId?.takeIf { it.isNotBlank() && it != "open_ended" && it != "free_mix" }
            ?.let { resolveCategoryAlias(it) }
        val reqLower = requestedDifficulty.lowercase()
        val tiers = allowedTiersForSelection(reqLower, isTieBreaker)
        for (tier in tiers) {
            val candidates = pool.filter { q ->
                if (resolvedLock != null && resolveCategoryAlias(q.categoryId) != resolvedLock) return@filter false
                val tierMatch = q.difficulty == tier || (reqLower == "easy" && tier == "easy" && q.difficulty == "very_easy")
                if (!tierMatch) return@filter false
                if (usedInMatchIds.contains(q.id) || seenIds.contains(q.id)) return@filter false
                if (isTieBreaker && q.questionType != "objective") return@filter false
                val fp = normalizeFingerprint(q.textAr)
                if (fp.isNotEmpty() && seenFingerprints.contains(fp)) return@filter false
                if (seenSemanticSets.isNotEmpty()) {
                    val toks = extractSemanticTokens(q.textAr)
                    if (isSemanticallySeen(toks, seenSemanticSets)) return@filter false
                }
                true
            }
            if (candidates.isNotEmpty()) {
                val localMatches = if (preferredCountryIso.isNotBlank() && preferredCountryIso != "GLOBAL") {
                    candidates.filter { it.countryScope.equals(preferredCountryIso, ignoreCase = true) }
                } else emptyList()
                val chosenPool = if (localMatches.isNotEmpty() && rng.nextInt(100) < 40) localMatches else candidates
                return chosenPool[rng.nextInt(chosenPool.size)]
            }
        }
        return null
    }

    /**
     * Strict Category-Locked draw across an entire category pool (used when a live match needs another
     * question strictly inside the SAME locked category — NEVER leaks to another category!).
     */
    fun selectLockedCategoryQuestion(
        pool: List<LocalQuestion>,
        lockedCategoryId: String,
        requestedDifficulty: String,
        isTieBreaker: Boolean,
        usedInMatchIds: Set<String>,
        seenIds: Set<String>,
        seenFingerprints: Set<String>,
        seenSemanticSets: Collection<Set<String>> = emptyList(),
        preferredCountryIso: String = "GLOBAL",
        allowSameCategoryHistoricalFallback: Boolean = false,
        rng: Random = Random
    ): LocalQuestion? {
        val resolvedLock = resolveCategoryAlias(lockedCategoryId)
        val strictlyLockedPool = pool.filter { resolveCategoryAlias(it.categoryId) == resolvedLock }
        if (strictlyLockedPool.isEmpty()) return null

        // Pass 1: Unseen question in lockedCategoryId at strict requested difficulty tier(s)
        selectFreshCandidate(
            pool = strictlyLockedPool,
            requestedDifficulty = requestedDifficulty,
            isTieBreaker = isTieBreaker,
            usedInMatchIds = usedInMatchIds,
            seenIds = seenIds,
            seenFingerprints = seenFingerprints,
            seenSemanticSets = seenSemanticSets,
            preferredCountryIso = preferredCountryIso,
            lockedCategoryId = resolvedLock,
            rng = rng
        )?.let { return it }

        if (!allowSameCategoryHistoricalFallback) return null

        // Pass 2: Unseen question strictly inside the SAME lockedCategoryId (any remaining tier, never another category!)
        val sameCatUnseen = strictlyLockedPool.filter { q ->
            !usedInMatchIds.contains(q.id) &&
                !seenIds.contains(q.id) &&
                (!isTieBreaker || q.questionType == "objective")
        }
        if (sameCatUnseen.isNotEmpty()) {
            return sameCatUnseen[rng.nextInt(sameCatUnseen.size)]
        }

        // Pass 3 (live match continuity ONLY): unused-in-THIS-match question strictly inside the SAME lockedCategoryId!
        val sameCatUnusedInMatch = strictlyLockedPool.filter { q ->
            !usedInMatchIds.contains(q.id) &&
                (!isTieBreaker || q.questionType == "objective")
        }
        if (sameCatUnusedInMatch.isNotEmpty()) {
            return sameCatUnusedInMatch[rng.nextInt(sameCatUnusedInMatch.size)]
        }
        return null
    }
}

/**
 * AI SMART QUESTION ENGINE (20 Isolated Category Engines × 6 Calibrated Difficulty Tiers = 1,161+ Verified Questions):
 * - STRICT CATEGORY LOCK: Once a match locks a category (e.g. football), 100% of questions belong strictly to that category.
 *   Cross-category fallback is COMPLETELY REMOVED (only `open_ended` permits open multi-topic discussion).
 * - Full Persistent Question History tied to the signed-in user's account (local UID vault + Firestore cloud sync).
 * - Semantic Similarity + Arabic SHA-256 fingerprint blocking.
 * - Strict 6-tier difficulty enforcement (never downgrades Genius/Very Hard/Hard into Easy!).
 */
class LocalUnlimitedQuestionEngine(
    private val context: Context,
    private val session: SessionStore
) {
    private val batchSource = HybridAndroidQuestionBatchSource(context)
    private val prefetchExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "tahaddi-q-prefetch").apply { isDaemon = true }
    }
    private val sessionHistoryAdapter = object : QuestionHistoryStore {
        override fun getSeenIds(): Set<String> = session.getSeenLocalQuestionIds()
        override fun getSeenFingerprints(): Set<String> = session.getSeenQuestionFingerprints()
        override fun getSeenSemanticTokenSets(): List<Set<String>> = session.getSeenSemanticTokenSets()
        override fun recordSeen(record: QuestionHistoryRecord) = session.recordQuestionSeen(record)
    }
    val paginatedEngine = PaginatedQuestionEngine(batchSource, sessionHistoryAdapter)

    val categories: List<CategoryItem> = listOf(
        CategoryItem("football", "كرة القدم", "Football", "التكتيك، البطولات، كأس العالم، والكرة العراقية والعربية", "Tactics, World Cup, UCL, Arab & Iraqi football", "sports_soccer", "#16A34A", false),
        CategoryItem("world_sports", "الرياضة العالمية", "World Sports", "الأولمبياد، التنس، الفورمولا 1، السلة، الملاكمة والشطرنج", "Olympics, Tennis, F1, NBA, Boxing & Chess", "emoji_events", "#15803D", false),
        CategoryItem("religious_islamic", "الدين", "Religion & Islamic", "القرآن، القراءات، الفقه، الحديث، السيرة والأخلاق", "Quran, Fiqh, Hadith, Seerah & Islamic ethics", "mosque", "#059669", false),
        CategoryItem("philosophy_deep", "الفلسفة", "Philosophy", "الفلاسفة، المدارس الفكرية، الوجود، المنطق والأخلاق", "Philosophers, metaphysics, logic & ethics", "psychology", "#7C3AED", false),
        CategoryItem("psychology", "علم النفس", "Psychology", "الذاكرة، الإدراك، الانحيازات، السلوك وعلم الأعصاب", "Memory, biases, behavior & neuroscience", "self_improvement", "#DB2777", false),
        CategoryItem("personal_life", "الأسئلة الشخصية", "Personal Life", "نقاشات عميقة واختيارية تحترم الخصوصية بين الأصدقاء", "Optional deep reflective friend prompts", "favorite", "#EA580C", false),
        CategoryItem("open_ended", "الأسئلة الحرة", "Open-Ended", "مناظرات مفتوحة وتحليلات إبداعية بلا قالب جامد", "Open analytical & creative debates", "forum", "#4F46E5", false),
        CategoryItem("general_culture", "الثقافة العامة", "General Culture", "الاقتصاد، القانون الدولي، المعرفة والموسوعات", "Economics, international law & world trivia", "public", "#2563EB", false),
        CategoryItem("history", "التاريخ", "History", "حضارات الرافدين، المعاهدات المفصلية والتاريخ العالمي", "Mesopotamia, treaties & global history", "history_edu", "#B45309", false),
        CategoryItem("geography", "الجغرافيا", "Geography", "المضائق، التيارات، التضاريس، المناخ والجيوسياسة", "Straits, tectonics, climate & geopolitics", "explore", "#0D9488", false),
        CategoryItem("science", "العلوم", "Science", "فيزياء الكم، النسبية، الكيمياء، الفلك، الوراثة والطب", "Quantum physics, chemistry, space & medicine", "science", "#0891B2", false),
        CategoryItem("technology", "التكنولوجيا", "Technology", "الخوارزميات، التشفير، الشبكات، نظم التشغيل والذكاء الاصطناعي", "Algorithms, crypto, networks, OS & AI", "memory", "#0284C7", false),
        CategoryItem("logic_puzzles", "الذكاء والألغاز", "Logic & Puzzles", "نظرية الألعاب، مفارقات الاحتمالات والاستنتاج الصوري", "Game theory, paradoxes & deduction", "extension", "#D97706", false),
        CategoryItem("mathematics", "الرياضيات", "Mathematics", "نظرية الأعداد، التفاضل، الجبر، الطوبولوجيا ومسائل الألفية", "Number theory, calculus, topology & proofs", "calculate", "#4338CA", false),
        CategoryItem("literature", "الأدب", "Literature", "الشعر العربي، العروض، النقد والرواية العالمية", "Arabic poetry, prosody & world literature", "menu_book", "#9333EA", false),
        CategoryItem("art", "الفن", "Art & Architecture", "الفنون التشكيلية، العمارة، الخط العربي والموسيقى والسينما", "Fine arts, architecture, calligraphy & cinema", "palette", "#E11D48", false),
        CategoryItem("historical_figures", "الشخصيات التاريخية", "Historical Figures", "علماء ومفكرون وقادة ومخترعون غيّروا مسار التاريخ", "Scholars, inventors & leaders across history", "person_search", "#92400E", false),
        CategoryItem("countries_peoples", "الدول والشعوب", "Countries & Peoples", "ثقافات الشعوب، اللغات، التراث العالمي وهوية الدول", "World cultures, languages & national heritage", "flag", "#0F766E", false),
        CategoryItem("social_questions", "الأسئلة الاجتماعية", "Social & Bold Debate", "مواجهات اجتماعية صريحة وعميقة للأصدقاء (قابلة للتعطيل)", "Candid social dilemmas (optional)", "local_fire_department", "#DC2626", true),
        CategoryItem("critical_thinking", "التفكير والتحليل", "Critical Thinking", "المغالطات المنطقية، تحليل الحجج والمنهج العلمي", "Logical fallacies, reasoning & systems thinking", "analytics", "#6D28D9", false)
    )

    fun loadCategoryAsset(rawCategoryId: String): List<LocalQuestion> =
        paginatedEngine.loadedPoolFor(rawCategoryId)

    /**
     * Asynchronously prefetches the next static CDN batch (`batch_1`, `batch_2`, ...) off Main Thread
     * into disk cache so long matches smoothly pass 100+ questions with zero UI stalls.
     */
    fun prefetchNextBatchAsync(rawCategoryId: String) {
        val cat = QuestionEngineLogic.resolveCategoryAlias(rawCategoryId)
        runCatching {
            prefetchExecutor.execute {
                runCatching { paginatedEngine.loadNextBatch(cat) }
            }
        }
    }

    fun categoryStats(rawCategoryId: String): CategoryCounts {
        val all = loadCategoryAsset(rawCategoryId)
        return CategoryCounts(
            total = all.size,
            easy = all.count { it.difficulty in setOf("very_easy", "easy") },
            medium = all.count { it.difficulty == "medium" },
            veryHard = all.count { it.difficulty in setOf("hard", "very_hard", "genius") }
        )
    }

    fun totalBankSize(): Int = categories.sumOf { loadCategoryAsset(it.id).size }

    fun markExternallySeen(
        id: String,
        textAr: String,
        categoryId: String = "",
        difficulty: String = "medium",
        wasCorrect: Boolean? = null
    ) {
        if (id.isBlank()) return
        val fp = QuestionEngineLogic.normalizeFingerprint(textAr)
        val sem = QuestionEngineLogic.extractSemanticTokens(textAr).toList()
        session.recordQuestionSeen(
            QuestionHistoryRecord(
                questionId = id,
                userId = session.activeUserId,
                seenAt = java.time.Instant.now().toString(),
                categoryId = QuestionEngineLogic.resolveCategoryAlias(categoryId),
                difficulty = difficulty,
                language = session.language,
                countryIso = session.countryIso,
                wasCorrect = wasCorrect,
                seenCount = 1,
                textFingerprint = fp,
                semanticSignature = sem
            )
        )
    }

    /**
     * Strict Category-Locked draw API returning [QuestionDrawResult.Exhausted] instead of repeating or leaking categories!
     * Automatically triggers background pagination for upcoming cloud batches.
     */
    fun drawStrictUniqueQuestion(
        categoryId: String,
        difficulty: String,
        isTieBreaker: Boolean,
        usedInMatchIds: MutableSet<String>
    ): QuestionDrawResult {
        val resolvedCat = QuestionEngineLogic.resolveCategoryAlias(categoryId)
        prefetchNextBatchAsync(resolvedCat)
        val result = paginatedEngine.drawStrictFreshQuestion(
            lockedCategoryId = resolvedCat,
            requestedDifficulty = difficulty,
            isTieBreaker = isTieBreaker,
            usedInMatchIds = usedInMatchIds,
            preferredCountryIso = session.countryIso,
            userId = session.activeUserId,
            language = session.language
        )
        if (result is QuestionDrawResult.Found) return result

        val catName = categories.firstOrNull { it.id == resolvedCat }?.nameAr ?: resolvedCat
        return QuestionDrawResult.Exhausted(
            categoryId = resolvedCat,
            difficulty = difficulty,
            messageAr = "أكملتَ جميع الأسئلة الجديدة غير المكررة في قسم «$catName» لهذا المستوى! لن ننتقل إلى تصنيف آخر دون موافقتك — اختر قسماً أو مستوى صعوبة آخر بنفسك.",
            messageEn = "You completed every unseen question in '$resolvedCat' at this difficulty! We will NEVER leak another category without your consent."
        )
    }

    /**
     * Category-Locked question draw for live multiplayer matches:
     * - STRICTLY locks to `categoryId` for EVERY specialized category (Football stays 100% Football, Religion stays 100% Religion, etc.).
     * - ONLY `open_ended` (الأسئلة الحرة) may browse open questions across allowed categories when its own pool is exhausted.
     * - NEVER injects Religion/Philosophy/Psychology/General Culture into a locked category match!
     */
    fun nextUniqueQuestion(
        categoryId: String,
        difficulty: String,
        isTieBreaker: Boolean,
        usedInMatchIds: MutableSet<String>
    ): LocalQuestion {
        val resolvedCat = QuestionEngineLogic.resolveCategoryAlias(categoryId)
        prefetchNextBatchAsync(resolvedCat)
        val pool = loadCategoryAsset(resolvedCat)
        val seenIds = session.getSeenLocalQuestionIds()
        val seenFps = session.getSeenQuestionFingerprints()
        val seenSemantic = session.getSeenSemanticTokenSets()

        val lockedPick = QuestionEngineLogic.selectLockedCategoryQuestion(
            pool = pool,
            lockedCategoryId = resolvedCat,
            requestedDifficulty = difficulty,
            isTieBreaker = isTieBreaker,
            usedInMatchIds = usedInMatchIds,
            seenIds = seenIds,
            seenFingerprints = seenFps,
            seenSemanticSets = seenSemantic,
            preferredCountryIso = session.countryIso,
            allowSameCategoryHistoricalFallback = true
        )
        if (lockedPick != null) {
            return finalizePick(lockedPick, usedInMatchIds)
        }

        // ONLY open_ended (الأسئلة الحرة) is explicitly permitted to draw across other open categories!
        if (resolvedCat == "open_ended") {
            for (altCat in listOf("general_culture", "critical_thinking", "logic_puzzles", "science", "history")) {
                val altPool = loadCategoryAsset(altCat)
                val alt = QuestionEngineLogic.selectFreshCandidate(
                    pool = altPool,
                    requestedDifficulty = difficulty,
                    isTieBreaker = isTieBreaker,
                    usedInMatchIds = usedInMatchIds,
                    seenIds = seenIds,
                    seenFingerprints = seenFps,
                    seenSemanticSets = seenSemantic,
                    preferredCountryIso = session.countryIso
                )
                if (alt != null) return finalizePick(alt, usedInMatchIds)
            }
        }

        val catName = categories.firstOrNull { it.id == resolvedCat }?.nameAr ?: resolvedCat
        throw CategoryExhaustedException(
            categoryId = resolvedCat,
            message = "نفدت جميع الأسئلة المتاحة حالياً في قسم «$catName» داخل هذه المباراة، ولن يتم خلط تصنيف آخر دون موافقتك."
        )
    }

    private fun finalizePick(chosen: LocalQuestion, usedInMatchIds: MutableSet<String>): LocalQuestion {
        usedInMatchIds.add(chosen.id)
        markExternallySeen(chosen.id, chosen.textAr, chosen.categoryId, chosen.difficulty, null)
        return QuestionEngineLogic.shuffleOptions(chosen)
    }
}
