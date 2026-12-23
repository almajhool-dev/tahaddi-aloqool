package com.tahaddi.aloqool.data.local

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.tahaddi.aloqool.data.model.CategoryItem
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
 * Strictly-Specialized Millionaire-Tier Question Engine (11 Categories):
 * - ZERO repetitive Zakat math or reworded fill-in-the-blank templates!
 * - STRICT category isolation (Religion = Religion only, Sports = Sports & Football only,
 *   Psychology = Psychology only, Philosophy = Philosophy only, etc.).
 * - Persistent seen-question memory across sessions via SessionStore so you never see
 *   the same question twice until you complete every unique question in that specialty!
 */
class LocalUnlimitedQuestionEngine(
    private val context: Context,
    private val session: SessionStore
) {
    private val gson = Gson()
    private val loadedPools = mutableMapOf<String, List<LocalQuestion>>()

    val categories: List<CategoryItem> = listOf(
        CategoryItem("general_culture", "عامة وثقافية", "General Culture", "ثقافة عالمية وآداب وفنون", "World culture, arts & trivia", "public", "#2563EB", false),
        CategoryItem("religious_islamic", "دينية وإسلامية", "Religious & Islamic", "القرآن والسيرة والصحابة والفقه", "Quran, Seerah & Islamic knowledge", "mosque", "#059669", false),
        CategoryItem("sports_football", "الرياضة وكرة القدم", "Sports & Football", "كأس العالم ودوري الأبطال وأساطير الكرة", "World Cup, Champions League & sports", "sports_soccer", "#16A34A", false),
        CategoryItem("philosophy_deep", "الفلسفة والتفكير", "Philosophy", "الفلاسفة والمدارس الفكرية والمنطق", "Philosophers, ethics & deep ideas", "psychology", "#7C3AED", false),
        CategoryItem("psychology", "علم النفس", "Psychology", "التجارب النفسية والانحيازات والسلوك", "Experiments, biases & behavior", "self_improvement", "#DB2777", false),
        CategoryItem("logic_puzzles", "الذكاء والألغاز", "Logic & Puzzles", "ألغاز ذكاء واستنتاج ومتتاليات", "Brain teasers & deductive puzzles", "extension", "#D97706", false),
        CategoryItem("science_tech", "العلوم والتكنولوجيا", "Science & Tech", "الفيزياء والفضاء والطب والبرمجة", "Physics, space, medicine & tech", "science", "#0891B2", false),
        CategoryItem("history_geo", "التاريخ والجغرافيا", "History & Geo", "الحضارات والتاريخ والعواصم", "Civilizations, history & geography", "explore", "#B45309", false),
        CategoryItem("personal_life", "الحياة الشخصية", "Personal Life", "تجارب ومواقف وقيم حياتية", "Life stories, values & choices", "favorite", "#EA580C", false),
        CategoryItem("open_ended", "أسئلة حرة ومفتوحة", "Open-Ended", "نقاشات إبداعية وتحليلية", "Creative & analytical debates", "forum", "#4F46E5", false),
        CategoryItem("embarrassing_debate", "محرجة للنقاش", "Bold Debate", "أسئلة صريحة للأصدقاء (قابلة للتعطيل)", "Candid friend prompts (optional)", "local_fire_department", "#DC2626", true)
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

    fun nextUniqueQuestion(
        categoryId: String,
        difficulty: String,
        isTieBreaker: Boolean,
        usedInMatchIds: MutableSet<String>
    ): LocalQuestion {
        val targetDiff = if (isTieBreaker) {
            if (difficulty == "easy") "medium" else "very_hard"
        } else difficulty

        val allInCategory = loadCategoryAsset(categoryId)
        val seenAcrossSessions = session.getSeenLocalQuestionIds()

        // 1. Unseen across ALL previous sessions in exact category + target difficulty
        val freshExact = allInCategory.filter { q ->
            q.difficulty == targetDiff &&
                !usedInMatchIds.contains(q.id) &&
                !seenAcrossSessions.contains(q.id) &&
                (!isTieBreaker || q.questionType == "objective")
        }
        if (freshExact.isNotEmpty()) {
            return pickAndRemember(freshExact, usedInMatchIds)
        }

        // 2. Unseen across ALL previous sessions in same category (any difficulty — strictly same specialty!)
        val freshSameCat = allInCategory.filter { q ->
            !usedInMatchIds.contains(q.id) &&
                !seenAcrossSessions.contains(q.id) &&
                (!isTieBreaker || q.questionType == "objective")
        }
        if (freshSameCat.isNotEmpty()) {
            return pickAndRemember(freshSameCat, usedInMatchIds)
        }

        // 3. For logic_puzzles ONLY: generate an algorithmic brain-teaser sequence (strictly math/logic!)
        if (categoryId == "logic_puzzles") {
            val generated = generateLogicSequence(targetDiff)
            usedInMatchIds.add(generated.id)
            return generated
        }

        // 4. All unique questions in this specialty were completed -> reset persistent seen history for THIS category only
        // while still strictly preventing repeats within the current match!
        session.clearSeenLocalQuestionsForCategory(categoryId)
        val unusedInMatch = allInCategory.filter { q ->
            !usedInMatchIds.contains(q.id) && (!isTieBreaker || q.questionType == "objective")
        }
        if (unusedInMatch.isNotEmpty()) {
            val preferDiff = unusedInMatch.filter { it.difficulty == targetDiff }
            return pickAndRemember(preferDiff.ifEmpty { unusedInMatch }, usedInMatchIds)
        }

        // 5. Fallback if a single marathon session exceeded every question in the asset
        return allInCategory.randomOrNull() ?: generateLogicSequence(targetDiff)
    }

    private fun pickAndRemember(pool: List<LocalQuestion>, usedInMatchIds: MutableSet<String>): LocalQuestion {
        val chosen = pool[Random.nextInt(pool.size)]
        usedInMatchIds.add(chosen.id)
        session.markLocalQuestionSeen(chosen.id)
        return chosen
    }

    private fun generateLogicSequence(difficulty: String): LocalQuestion {
        val start = Random.nextInt(3, if (difficulty == "easy") 18 else 48)
        val step = Random.nextInt(3, if (difficulty == "very_hard") 19 else 11)
        val accel = when (difficulty) {
            "easy" -> 0
            "medium" -> Random.nextInt(1, 3)
            else -> Random.nextInt(2, 6)
        }
        val seq = mutableListOf(start)
        var d = step
        repeat(4) {
            seq.add(seq.last() + d)
            d += accel
        }
        val ans = seq.last() + d
        val opts = linkedSetOf(ans.toString(), (ans + 2).toString(), (ans - 3).toString(), (ans + d).toString()).toList().shuffled()
        return LocalQuestion(
            id = "logic_seq_${System.nanoTime()}",
            categoryId = "logic_puzzles",
            difficulty = difficulty,
            questionType = "objective",
            textAr = "ما العدد التالي في المتتالية المنطقية: (${seq.joinToString(" ، ")} ، ...)؟",
            textEn = "What is the next number in the sequence: (${seq.joinToString(", ")}, ...)?",
            optionsAr = opts,
            optionsEn = opts,
            correctIndex = opts.indexOf(ans.toString()),
            explanationAr = "الزيادة التالية هي (+$d) ليكون الناتج $ans.",
            explanationEn = "The next increment is +$d, giving $ans."
        )
    }
}
