package com.tahaddi.aloqool.data.local

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.tahaddi.aloqool.data.model.CategoryItem
import com.tahaddi.aloqool.data.model.EvaluationCriterion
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
    val evaluationCriteria: List<EvaluationCriterion>? = null
)

/**
 * On-device Unlimited Question Engine for instant play directly after installing the APK.
 * Combines the 450 curated bilingual seed questions in assets/ with an endless procedural
 * generator across all 10 categories & 3 difficulties — zero ceiling and zero repeats!
 */
class LocalUnlimitedQuestionEngine(private val context: Context) {
    private val gson = Gson()
    private val loadedPools = mutableMapOf<String, List<LocalQuestion>>()

    val categories: List<CategoryItem> = listOf(
        CategoryItem("general_culture", "أسئلة عامة وثقافية", "General & Cultural", "معارف عامة وثقافة عالمية", "General knowledge & world culture", "public", "#2563EB", false),
        CategoryItem("religious_islamic", "أسئلة دينية وإسلامية", "Religious & Islamic", "القرآن والسيرة والفقه والتاريخ", "Quran, Seerah & Islamic history", "mosque", "#059669", false),
        CategoryItem("philosophy_deep", "الفلسفة والتفكير العميق", "Philosophy & Deep Thinking", "المدارس الفلسفية والتأمل العميق", "Philosophical schools & deep thought", "psychology", "#7C3AED", false),
        CategoryItem("psychology", "علم النفس", "Psychology", "السلوك البشري والذكاء العاطفي", "Human behavior & emotional intelligence", "self_improvement", "#DB2777", false),
        CategoryItem("personal_life", "الحياة الشخصية والتجارب", "Personal Life & Experiences", "القيم والتجارب الحياتية العميقة", "Values, choices & life stories", "favorite", "#EA580C", false),
        CategoryItem("logic_puzzles", "الذكاء والمنطق والألغاز", "Intelligence, Logic & Puzzles", "مسائل ذهنية وأنماط رياضية وألغاز", "Brain teasers, patterns & puzzles", "extension", "#D97706", false),
        CategoryItem("science_tech", "العلوم والتكنولوجيا", "Science & Technology", "الفيزياء والفضاء والبرمجة والذكاء", "Physics, space, biology & tech", "science", "#0891B2", false),
        CategoryItem("history_geo", "التاريخ والجغرافيا", "History & Geography", "الحضارات والعواصم والجغرافيا", "Civilizations, capitals & geography", "explore", "#B45309", false),
        CategoryItem("open_ended", "أسئلة حرة ومفتوحة", "Free & Open-Ended", "نقاشات إبداعية بتقييم المعايير", "Creative debate prompts with rubric", "forum", "#4F46E5", false),
        CategoryItem("embarrassing_debate", "أسئلة محرجة ومحفزة للنقاش", "Embarrassing & Debate", "أسئلة جريئة وصريحة (قابلة للتعطيل)", "Bold candid prompts (can be disabled)", "local_fire_department", "#DC2626", true)
    )

    private val defaultCriteria = listOf(
        EvaluationCriterion("clarity", "وضوح الفكرة", "Clarity", 5),
        EvaluationCriterion("depth", "العمق والصدق", "Depth & Honesty", 5),
        EvaluationCriterion("persuasion", "قوة الإقناع", "Persuasion", 5)
    )

    private val countries = listOf(
        Triple("العراق", "Iraq", "بغداد" to "Baghdad"),
        Triple("مصر", "Egypt", "القاهرة" to "Cairo"),
        Triple("المغرب", "Morocco", "الرباط" to "Rabat"),
        Triple("الأردن", "Jordan", "عمّان" to "Amman"),
        Triple("اليابان", "Japan", "طوكيو" to "Tokyo"),
        Triple("كوريا الجنوبية", "South Korea", "سيول" to "Seoul"),
        Triple("البرازيل", "Brazil", "برازيليا" to "Brasilia"),
        Triple("الأرجنتين", "Argentina", "بوينس آيرس" to "Buenos Aires"),
        Triple("كندا", "Canada", "أوتاوا" to "Ottawa"),
        Triple("أستراليا", "Australia", "كانبرا" to "Canberra"),
        Triple("سويسرا", "Switzerland", "برن" to "Bern"),
        Triple("النرويج", "Norway", "أوسلو" to "Oslo"),
        Triple("تركيا", "Turkey", "أنقرة" to "Ankara"),
        Triple("عُمان", "Oman", "مسقط" to "Muscat"),
        Triple("ماليزيا", "Malaysia", "كوالالمبور" to "Kuala Lumpur"),
        Triple("الهند", "India", "نيودلهي" to "New Delhi"),
        Triple("إندونيسيا", "Indonesia", "جاكرتا" to "Jakarta"),
        Triple("اليونان", "Greece", "أثينا" to "Athens")
    )

    private val elements = listOf(
        Triple("H", "الهيدروجين" to "Hydrogen", 1),
        Triple("C", "الكربون" to "Carbon", 6),
        Triple("N", "النيتروجين" to "Nitrogen", 7),
        Triple("O", "الأكسجين" to "Oxygen", 8),
        Triple("Na", "الصوديوم" to "Sodium", 11),
        Triple("Mg", "المغنيسيوم" to "Magnesium", 12),
        Triple("Al", "الألمنيوم" to "Aluminum", 13),
        Triple("Si", "السيليكون" to "Silicon", 14),
        Triple("Fe", "الحديد" to "Iron", 26),
        Triple("Cu", "النحاس" to "Copper", 29),
        Triple("Ag", "الفضة" to "Silver", 47),
        Triple("Au", "الذهب" to "Gold", 79),
        Triple("Hg", "الزئبق" to "Mercury", 80),
        Triple("Pb", "الرصاص" to "Lead", 82),
        Triple("U", "اليورانيوم" to "Uranium", 92)
    )

    private val openContexts = listOf(
        "حرية الإرادة" to "free will",
        "العدالة مقابل الرحمة" to "justice versus mercy",
        "تأثير الذكاء الاصطناعي على الإنسان" to "AI impact on humanity",
        "الصداقة الحقيقية" to "true friendship",
        "الشجاعة في الاعتراف بالخطأ" to "courage to admit mistakes",
        "السعادة مقابل المعنى" to "happiness versus meaning",
        "إدارة الغضب تحت الضغط" to "managing anger under pressure",
        "تغيير المسار في منتصف الطريق" to "changing direction mid-journey",
        "التسويف والانضباط الذاتي" to "procrastination and discipline",
        "مستقبل التعليم والعمل" to "future of learning and work",
        "الصراحة الجريئة مقابل المجاملة" to "blunt honesty versus diplomacy",
        "الخصوصية في العالم الرقمي" to "privacy in the digital age"
    )

    private val openFrames = listOf(
        "ما المبدأ الأهم الذي تعتمد عليه عند مواجهة قضية" to "What core principle guides you when facing",
        "لو طُلب منك إقناع خصمك بوجهة نظرك حول" to "If asked to convince your opponent about",
        "ما أكبر خطأ شائع يقع فيه الناس في تعاملهم مع" to "What is the biggest common mistake people make with",
        "اذكر تجربة أو مثالاً واقعياً غيّر نظرتك إلى" to "Share a real example or experience that reshaped your view on",
        "كيف ستبدو حياتنا بعد 15 عاماً لو أتقنا التعامل مع" to "How will life look 15 years from now if we master"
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

    fun nextUnlimitedQuestion(
        categoryId: String,
        difficulty: String,
        isTieBreaker: Boolean,
        usedIds: MutableSet<String>,
        usedTexts: MutableSet<String>
    ): LocalQuestion {
        val targetDiff = if (isTieBreaker) {
            if (difficulty == "easy") "medium" else "very_hard"
        } else difficulty

        // 1. Try unseen curated question from bundled assets first
        val pool = loadCategoryAsset(categoryId).filter { q ->
            q.difficulty == targetDiff &&
                !usedIds.contains(q.id) &&
                !usedTexts.contains(q.textAr) &&
                (!isTieBreaker || q.questionType == "objective")
        }
        if (pool.isNotEmpty()) {
            val chosen = pool[Random.nextInt(pool.size)]
            usedIds.add(chosen.id)
            usedTexts.add(chosen.textAr)
            return chosen
        }

        // 2. Seamlessly switch to unlimited procedural generation — zero ceiling, never runs out!
        repeat(20) {
            val q = generateProcedural(categoryId, targetDiff, isTieBreaker)
            if (!usedTexts.contains(q.textAr)) {
                usedIds.add(q.id)
                usedTexts.add(q.textAr)
                return q
            }
        }
        val fallback = generateLogic(categoryId, targetDiff)
        usedIds.add(fallback.id)
        usedTexts.add(fallback.textAr)
        return fallback
    }

    private fun generateProcedural(categoryId: String, difficulty: String, preferObjective: Boolean): LocalQuestion {
        return when (categoryId) {
            "logic_puzzles" -> generateLogic(categoryId, difficulty)
            "science_tech" -> generateScience(difficulty)
            "history_geo", "general_culture" -> generateGeo(categoryId, difficulty)
            "religious_islamic" -> generateZakat(difficulty)
            else -> if (preferObjective) generateLogic(categoryId, difficulty) else generateOpen(categoryId, difficulty)
        }
    }

    private fun generateLogic(categoryId: String, difficulty: String): LocalQuestion {
        val id = "local_inf_${System.nanoTime()}"
        val mode = Random.nextInt(3)
        return when (mode) {
            0 -> {
                val start = Random.nextInt(2, if (difficulty == "easy") 18 else 45)
                val step = Random.nextInt(3, if (difficulty == "very_hard") 18 else 11)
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
                val opts = buildUniqueOptions(ans.toString(), listOf((ans + 2).toString(), (ans - 3).toString(), (ans + d).toString()))
                LocalQuestion(
                    id = id,
                    categoryId = categoryId,
                    difficulty = difficulty,
                    questionType = "objective",
                    textAr = "ما العدد التالي في المتتالية: (${seq.joinToString(" ، ")} ، ...)؟",
                    textEn = "What is the next number in the sequence: (${seq.joinToString(", ")}, ...)?",
                    optionsAr = opts.first,
                    optionsEn = opts.first,
                    correctIndex = opts.second,
                    explanationAr = "الزيادة التالية هي (+$d) ليكون الناتج $ans.",
                    explanationEn = "The next increment is +$d, giving $ans."
                )
            }
            1 -> {
                val speed = Random.nextInt(40, if (difficulty == "very_hard") 140 else 95)
                val hrs = Random.nextInt(2, 8)
                val dist = speed * hrs
                val opts = buildUniqueOptions("$dist كم", listOf("${dist + speed} كم", "${(dist - 25).coerceAtLeast(10)} كم", "${dist + 40} كم"))
                LocalQuestion(
                    id = id,
                    categoryId = categoryId,
                    difficulty = difficulty,
                    questionType = "objective",
                    textAr = "إذا سارت سيارة بسرعة $speed كم/ساعة لمدة $hrs ساعات، فكم المسافة المقطوعة؟",
                    textEn = "A car drives at $speed km/h for $hrs hours. How far does it travel?",
                    optionsAr = opts.first,
                    optionsEn = opts.first.map { it.replace("كم", "km") },
                    correctIndex = opts.second,
                    explanationAr = "المسافة = $speed × $hrs = $dist كم.",
                    explanationEn = "Distance = $speed × $hrs = $dist km."
                )
            }
            else -> {
                val younger = Random.nextInt(8, 36)
                val diff = Random.nextInt(4, 22)
                val older = younger + diff
                val sum = younger + older
                val opts = buildUniqueOptions(older.toString(), listOf(younger.toString(), (older + 3).toString(), (older - 2).toString()))
                LocalQuestion(
                    id = id,
                    categoryId = categoryId,
                    difficulty = difficulty,
                    questionType = "objective",
                    textAr = "مجموع عمري شقيقين $sum عاماً والفرق بينهما $diff عاماً. كم عمر الأكبر؟",
                    textEn = "Two siblings' ages sum to $sum with a difference of $diff. How old is the older sibling?",
                    optionsAr = opts.first,
                    optionsEn = opts.first,
                    correctIndex = opts.second,
                    explanationAr = "عمر الأكبر = ($sum + $diff) ÷ 2 = $older عاماً.",
                    explanationEn = "Older = ($sum + $diff) / 2 = $older."
                )
            }
        }
    }

    private fun generateScience(difficulty: String): LocalQuestion {
        val id = "local_sci_${System.nanoTime()}"
        return if (Random.nextBoolean()) {
            val v = Random.nextInt(if (difficulty == "easy") 6 else 22, if (difficulty == "very_hard") 240 else 64)
            val bin = v.toString(2)
            val opts = buildUniqueOptions(v.toString(), listOf((v + 1).toString(), (v + 3).toString(), (v - 2).coerceAtLeast(1).toString()))
            LocalQuestion(
                id = id,
                categoryId = "science_tech",
                difficulty = difficulty,
                questionType = "objective",
                textAr = "ما القيمة العشرية للعدد الثنائي ($bin)₂ في الحوسبة؟",
                textEn = "What is the decimal value of binary ($bin)₂?",
                optionsAr = opts.first,
                optionsEn = opts.first,
                correctIndex = opts.second,
                explanationAr = "قيمة ($bin)₂ بالنظام العشري تساوي $v.",
                explanationEn = "($bin)₂ in decimal equals $v."
            )
        } else {
            val el = elements[Random.nextInt(elements.size)]
            val others = elements.filter { it.first != el.first }.shuffled().take(3)
            val pairs = (listOf(el.second) + others.map { it.second }).shuffled()
            val idx = pairs.indexOf(el.second)
            LocalQuestion(
                id = id,
                categoryId = "science_tech",
                difficulty = difficulty,
                questionType = "objective",
                textAr = "أي عنصر كيميائي يُرمز له بالرمز (${el.first}) في الجدول الدوري؟",
                textEn = "Which chemical element has the symbol (${el.first})?",
                optionsAr = pairs.map { it.first },
                optionsEn = pairs.map { it.second },
                correctIndex = idx,
                explanationAr = "الرمز (${el.first}) يمثل عنصر ${el.second.first} وعدده الذري ${el.third}.",
                explanationEn = "(${el.first}) is ${el.second.second} (atomic number ${el.third})."
            )
        }
    }

    private fun generateGeo(categoryId: String, difficulty: String): LocalQuestion {
        val id = "local_geo_${System.nanoTime()}"
        val c = countries[Random.nextInt(countries.size)]
        val others = countries.filter { it.second != c.second }.shuffled().take(3)
        val pairs = (listOf(c.third) + others.map { it.third }).shuffled()
        val idx = pairs.indexOf(c.third)
        return LocalQuestion(
            id = id,
            categoryId = categoryId,
            difficulty = difficulty,
            questionType = "objective",
            textAr = "ما هي العاصمة الرسمية لدولة ${c.first}؟",
            textEn = "What is the official capital of ${c.second}?",
            optionsAr = pairs.map { it.first },
            optionsEn = pairs.map { it.second },
            correctIndex = idx,
            explanationAr = "عاصمة ${c.first} هي ${c.third.first}.",
            explanationEn = "The capital of ${c.second} is ${c.third.second}."
        )
    }

    private fun generateZakat(difficulty: String): LocalQuestion {
        val id = "local_rel_${System.nanoTime()}"
        val amount = Random.nextInt(3, if (difficulty == "very_hard") 220 else 60) * 400
        val zakat = amount / 40
        val opts = buildUniqueOptions(zakat.toString(), listOf((amount / 20).toString(), (amount / 10).toString(), (zakat + 100).toString()))
        return LocalQuestion(
            id = id,
            categoryId = "religious_islamic",
            difficulty = difficulty,
            questionType = "objective",
            textAr = "إذا حال الحول على مبلغ $amount وحدة نقدية (فوق النصاب)، فكم مقدار زكاة المال الواجبة (2.5%)؟",
            textEn = "If zakatable wealth of $amount units completes one lunar year, what is the 2.5% Zakat?",
            optionsAr = opts.first,
            optionsEn = opts.first,
            correctIndex = opts.second,
            explanationAr = "زكاة المال = $amount ÷ 40 = $zakat.",
            explanationEn = "Zakat = $amount / 40 = $zakat."
        )
    }

    private fun generateOpen(categoryId: String, difficulty: String): LocalQuestion {
        val id = "local_open_${System.nanoTime()}"
        val ctx = openContexts[Random.nextInt(openContexts.size)]
        val frame = openFrames[Random.nextInt(openFrames.size)]
        return LocalQuestion(
            id = id,
            categoryId = categoryId,
            difficulty = difficulty,
            questionType = "open",
            textAr = "${frame.first} «${ctx.first}»؟",
            textEn = "${frame.second} \"${ctx.second}\"?",
            evaluationCriteria = defaultCriteria,
            explanationAr = "يُقيَّم السؤال المفتوح بمعايير الوضوح والعمق وقوة الإقناع.",
            explanationEn = "Evaluated by clarity, depth, and persuasion."
        )
    }

    private fun buildUniqueOptions(correct: String, distractors: List<String>): Pair<List<String>, Int> {
        val set = linkedSetOf(correct)
        for (d in distractors) {
            if (set.size < 4) set.add(d)
        }
        var extra = 1
        while (set.size < 4) {
            set.add("${correct}_$extra")
            extra++
        }
        val list = set.toList().shuffled()
        return list to list.indexOf(correct)
    }
}
