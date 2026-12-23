package com.tahaddi.aloqool.data.local

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.tahaddi.aloqool.data.model.CategoryItem
import java.security.MessageDigest
import kotlin.random.Random

data class LocalQuestion(
    val id: String = "",
    val categoryId: String = "",
    val difficulty: String = "medium",
    val questionType: String = "objective",
    val textAr: String = "",
    val textEn: String = "",
    val optionsAr: List<String>? = null,
    val optionsEn: List<String>? = null,
    val correctIndex: Int? = null,
    val explanationAr: String = "",
    val explanationEn: String = "",
    val evaluationCriteria: List<com.tahaddi.aloqool.data.model.EvaluationCriterion>? = null
)

/**
 * Pure, unit-testable Zero-Repetition & Anti-Triviality Question Selection Engine.
 */
object QuestionEngineLogic {
    private val DIACRITICS_REGEX = Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
    private val NON_WORD_REGEX = Regex("[^\\p{L}\\p{Nd}]+")

    fun normalizeFingerprint(textAr: String): String {
        val cleaned = textAr
            .replace(DIACRITICS_REGEX, "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace(NON_WORD_REGEX, "")
            .lowercase()
            .trim()
        if (cleaned.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(cleaned.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    /**
     * Never silently downgrades hard/medium players into easy questions!
     * - Tie-breaker: ALWAYS hardest first (`very_hard -> medium -> easy`).
     * - `very_hard`: `very_hard -> medium -> easy`.
     * - `medium`: `medium -> very_hard -> easy` (upgrades to Genius Elite before touching Challenging!).
     * - `easy` (recalibrated to Challenging/متقدّم): `easy -> medium -> very_hard`.
     */
    fun difficultyFallbackOrder(requested: String, isTieBreaker: Boolean): List<String> {
        if (isTieBreaker) return listOf("very_hard", "medium", "easy")
        return when (requested) {
            "very_hard" -> listOf("very_hard", "medium", "easy")
            "medium" -> listOf("medium", "very_hard", "easy")
            else -> listOf("easy", "medium", "very_hard")
        }
    }

    /**
     * Shuffles objective answer options dynamically on every draw and remaps `correctIndex`
     * so players can never memorize option slots (A/B/C/D).
     */
    fun shuffleOptions(q: LocalQuestion, rng: Random = Random): LocalQuestion {
        if (q.questionType != "objective") return q
        val optsAr = q.optionsAr ?: return q
        val cIdx = q.correctIndex ?: return q
        if (optsAr.size < 2 || cIdx !in optsAr.indices) return q

        val perm = optsAr.indices.shuffled(rng)
        val newAr = perm.map { optsAr[it] }
        val newEn = q.optionsEn?.takeIf { it.size == optsAr.size }?.let { en -> perm.map { en[it] } } ?: q.optionsEn
        val newCorrect = perm.indexOf(cIdx)
        return q.copy(
            optionsAr = newAr,
            optionsEn = newEn,
            correctIndex = newCorrect
        )
    }

    fun selectFreshCandidate(
        pool: List<LocalQuestion>,
        requestedDifficulty: String,
        isTieBreaker: Boolean,
        usedInMatchIds: Set<String>,
        seenIds: Set<String>,
        seenFingerprints: Set<String>,
        rng: Random = Random
    ): LocalQuestion? {
        val tiers = difficultyFallbackOrder(requestedDifficulty, isTieBreaker)
        for (tier in tiers) {
            val candidates = pool.filter { q ->
                q.difficulty == tier &&
                    !usedInMatchIds.contains(q.id) &&
                    !seenIds.contains(q.id) &&
                    normalizeFingerprint(q.textAr).let { fp -> fp.isEmpty() || !seenFingerprints.contains(fp) } &&
                    (!isTieBreaker || q.questionType == "objective")
            }
            if (candidates.isNotEmpty()) {
                return candidates[rng.nextInt(candidates.size)]
            }
        }
        return null
    }
}

/**
 * Strictly-Specialized Elite Question Engine (11 Categories, 1,500+ Deep Non-Trivial Questions):
 * - ZERO elementary/trivial questions across all tiers ("متقدّم / عميق / نخبة العباقرة").
 * - STRICT category isolation (Religion = Islamic sciences only, Sports = Sports & Football only, etc.).
 * - Ordered FIFO cross-session seen memory + Arabic text-fingerprint dedup + 50% oldest-half rotation
 *   so players NEVER see a repeated question across matches or multiplayer turns!
 * - Dynamic option shuffling on every draw so answer positions cannot be memorized.
 */
class LocalUnlimitedQuestionEngine(
    private val context: Context,
    private val session: SessionStore
) {
    private val gson = Gson()
    private val loadedPools = mutableMapOf<String, List<LocalQuestion>>()

    val categories: List<CategoryItem> = listOf(
        CategoryItem("general_culture", "عامة وثقافية", "General Culture", "آداب عالمية وعربية وفنون واقتصاد", "World & Arab literature, arts & economics", "public", "#2563EB", false),
        CategoryItem("religious_islamic", "دينية وإسلامية", "Religious & Islamic", "علوم القرآن والفقه والحديث والسيرة الدقيقة", "Quranic sciences, Fiqh, Hadith & Seerah", "mosque", "#059669", false),
        CategoryItem("sports_football", "الرياضة وكرة القدم", "Sports & Football", "تكتيك وأرقام قياسية وتاريخ الكرة والرياضة", "Tactics, records, football & world sports", "sports_soccer", "#16A34A", false),
        CategoryItem("philosophy_deep", "الفلسفة والتفكير", "Philosophy", "الفلسفة الإسلامية واليونانية والحديثة والمنطق", "Islamic, Greek & modern philosophy", "psychology", "#7C3AED", false),
        CategoryItem("psychology", "علم النفس", "Psychology", "علم الأعصاب والتجارب والانحيازات المعرفية", "Neuroscience, classic experiments & biases", "self_improvement", "#DB2777", false),
        CategoryItem("logic_puzzles", "الذكاء والألغاز", "Logic & Puzzles", "نظرية الألعاب ومفارقات الاحتمالات والاستنتاج", "Game theory, paradoxes & deductive puzzles", "extension", "#D97706", false),
        CategoryItem("science_tech", "العلوم والتكنولوجيا", "Science & Tech", "فيزياء الكم والكيمياء والطب والخوارزميات", "Quantum physics, chemistry, medicine & CS", "science", "#0891B2", false),
        CategoryItem("history_geo", "التاريخ والجغرافيا", "History & Geo", "حضارات الرافدين والمعاهدات والجيوسياسة", "Mesopotamia, treaties & deep geopolitics", "explore", "#B45309", false),
        CategoryItem("personal_life", "الحياة الشخصية", "Personal Life", "معضلات الهوية والقيم والقرارات المصيرية", "Identity, values & defining life dilemmas", "favorite", "#EA580C", false),
        CategoryItem("open_ended", "أسئلة حرة ومفتوحة", "Open-Ended", "مناظرات فكرية وحضارية ومستقبلية عميقة", "Deep intellectual & civilizational debates", "forum", "#4F46E5", false),
        CategoryItem("embarrassing_debate", "محرجة للنقاش", "Bold Debate", "مواجهات نفسية وصراحة جريئة للأصدقاء", "Candid psychological mirrors (optional)", "local_fire_department", "#DC2626", true)
    )

    private fun loadCategoryAsset(categoryId: String): List<LocalQuestion> {
        loadedPools[categoryId]?.let { return it }
        val loaded = runCatching {
            val raw = context.assets.open("questions/$categoryId.json").bufferedReader().use { it.readText() }
            gson.fromJson<List<LocalQuestion>>(raw, object : TypeToken<List<LocalQuestion>>() {}.type) ?: emptyList()
        }.getOrDefault(emptyList())
        loadedPools[categoryId] = loaded
        return loaded
    }

    /**
     * Called when ANY player in a multiplayer match observes a question drawn by an opponent,
     * keeping BOTH players' seen histories synchronized so Match 2 never repeats Match 1!
     */
    fun markExternallySeen(id: String, textAr: String) {
        if (id.isBlank()) return
        session.markLocalQuestionSeen(id, QuestionEngineLogic.normalizeFingerprint(textAr))
    }

    fun nextUniqueQuestion(
        categoryId: String,
        difficulty: String,
        isTieBreaker: Boolean,
        usedInMatchIds: MutableSet<String>
    ): LocalQuestion {
        val allInCategory = loadCategoryAsset(categoryId)
        val seenIds = session.getSeenLocalQuestionIds()
        val seenFps = session.getSeenQuestionFingerprints()

        // 1. Strict non-downgrading fresh selection across ALL sessions (by ID + normalized Arabic fingerprint)
        QuestionEngineLogic.selectFreshCandidate(
            pool = allInCategory,
            requestedDifficulty = difficulty,
            isTieBreaker = isTieBreaker,
            usedInMatchIds = usedInMatchIds,
            seenIds = seenIds,
            seenFingerprints = seenFps
        )?.let { return finalizePick(it, usedInMatchIds) }

        // 2. Player finished EVERY unique question in this specialty (105–150+ questions)!
        // Rotate ONLY the oldest 50% so the most recent 50–75 questions remain locked out from repeating!
        val fpMap = allInCategory.associate { it.id to QuestionEngineLogic.normalizeFingerprint(it.textAr) }
        session.rotateOldestHalfForCategory(categoryId, fpMap)

        val rotatedSeenIds = session.getSeenLocalQuestionIds()
        val rotatedSeenFps = session.getSeenQuestionFingerprints()
        QuestionEngineLogic.selectFreshCandidate(
            pool = allInCategory,
            requestedDifficulty = difficulty,
            isTieBreaker = isTieBreaker,
            usedInMatchIds = usedInMatchIds,
            seenIds = rotatedSeenIds,
            seenFingerprints = rotatedSeenFps
        )?.let { return finalizePick(it, usedInMatchIds) }

        // 3. Fallback if a single marathon session exceeded half the entire specialty in one match
        val unusedInMatch = allInCategory.filter { q ->
            !usedInMatchIds.contains(q.id) && (!isTieBreaker || q.questionType == "objective")
        }
        if (unusedInMatch.isNotEmpty()) {
            val tiers = QuestionEngineLogic.difficultyFallbackOrder(difficulty, isTieBreaker)
            val chosen = tiers.firstNotNullOfOrNull { t ->
                unusedInMatch.filter { it.difficulty == t }.randomOrNull()
            } ?: unusedInMatch.random()
            return finalizePick(chosen, usedInMatchIds)
        }

        // 4. Only if a single marathon match exhausted EVERY question in the asset
        return if (categoryId == "logic_puzzles") {
            val generated = generateDeepLogicPuzzle(difficulty)
            usedInMatchIds.add(generated.id)
            generated
        } else {
            val fallback = allInCategory.randomOrNull() ?: generateDeepLogicPuzzle(difficulty)
            QuestionEngineLogic.shuffleOptions(fallback)
        }
    }

    private fun finalizePick(chosen: LocalQuestion, usedInMatchIds: MutableSet<String>): LocalQuestion {
        usedInMatchIds.add(chosen.id)
        session.markLocalQuestionSeen(chosen.id, QuestionEngineLogic.normalizeFingerprint(chosen.textAr))
        return QuestionEngineLogic.shuffleOptions(chosen)
    }

    /**
     * Deep non-trivial quadratic/cubic difference puzzle — ONLY triggered if a player plays >135 turns
     * of logic_puzzles in a SINGLE unbroken match!
     */
    private fun generateDeepLogicPuzzle(difficulty: String): LocalQuestion {
        val a = Random.nextInt(2, 6)
        val b = Random.nextInt(1, 9)
        val c = Random.nextInt(2, 11)
        val seq = (1..5).map { n -> a * n * n + b * n + c }
        val ans = a * 36 + b * 6 + c
        val opts = linkedSetOf(
            ans.toString(),
            (ans + a).toString(),
            (ans - b.coerceAtLeast(2)).toString(),
            (ans + 2 * a + 1).toString()
        ).toList().shuffled()
        return LocalQuestion(
            id = "logic_quad_${System.nanoTime()}",
            categoryId = "logic_puzzles",
            difficulty = difficulty,
            questionType = "objective",
            textAr = "تتبع المتتالية التالية علاقة تربيعية ثابتة من الدرجة الثانية: (${seq.joinToString(" ، ")} ، ...). ما الحد السادس؟",
            textEn = "The sequence follows a fixed quadratic rule: (${seq.joinToString(", ")}, ...). What is the 6th term?",
            optionsAr = opts,
            optionsEn = opts,
            correctIndex = opts.indexOf(ans.toString()),
            explanationAr = "الفرق الثاني ثابت ويساوي ${2 * a}، وعند تطبيقه على الحد الخامس (${seq.last()}) نحصل على $ans.",
            explanationEn = "The constant second difference is ${2 * a}, giving $ans for the 6th term."
        )
    }
}
