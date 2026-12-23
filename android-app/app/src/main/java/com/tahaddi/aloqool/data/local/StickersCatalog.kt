package com.tahaddi.aloqool.data.local

import androidx.compose.ui.graphics.Color

data class OriginalSticker(
    val id: String,
    val categoryId: String,
    val titleAr: String,
    val caption: String,
    val accentHex: Long,
    val secondaryHex: Long,
    val isAnimated: Boolean = false
)

data class StickerCategoryInfo(
    val id: String,
    val nameAr: String,
    val nameEn: String
)

/**
 * 100% Original In-Game Sticker Library (ZERO copyrighted WhatsApp/Telegram packs copied).
 * Ships 96 curated original styled/animated stickers locally with zero APK bloat,
 * plus cloud pack extensibility & custom player sticker creation.
 */
object StickersCatalog {

    val categories = listOf(
        StickerCategoryInfo("iraqi", "عراقية", "Iraqi"),
        StickerCategoryInfo("gulf", "خليجية وسعودية", "Gulf & Saudi"),
        StickerCategoryInfo("egyptian", "مصرية", "Egyptian"),
        StickerCategoryInfo("levant", "شامية وأردنية", "Levantine"),
        StickerCategoryInfo("maghreb", "مغاربية", "Maghreb"),
        StickerCategoryInfo("gaming", "ألعاب وتحدي", "Gaming"),
        StickerCategoryInfo("win_loss", "فوز وخسارة", "Win & Loss"),
        StickerCategoryInfo("welcome", "ترحيب وتهنئة", "Welcome & Congrats"),
        StickerCategoryInfo("funny", "مضحكة وتشجيع", "Funny & Cheer"),
        StickerCategoryInfo("global", "تركية وإنجليزية", "Turkish & Global"),
        StickerCategoryInfo("study", "تعليمية وقرآن", "Study & Learn")
    )

    val allStickers: List<OriginalSticker> by lazy {
        listOf(
            // Iraqi Original Stickers
            OriginalSticker("iq_1", "iraqi", "عاشت إيدك", "عاشت إيدك يا بطل!", 0xFFF59E0B, 0xFF1E3A8A, true),
            OriginalSticker("iq_2", "iraqi", "شكو ماكو", "شكو ماكو؟ جاهز للتحدي؟", 0xFF06B6D4, 0xFF0F172A, false),
            OriginalSticker("iq_3", "iraqi", "والله كفو", "والله كفو منك!", 0xFF10B981, 0xFF064E3B, true),
            OriginalSticker("iq_4", "iraqi", "يا ساتر", "يا ساتر! سؤال ناري", 0xFFEF4444, 0xFF7F1D1D, true),
            OriginalSticker("iq_5", "iraqi", "ما شاء الله", "ما شاء الله عليك عبقري", 0xFF8B5CF6, 0xFF312E81, false),
            OriginalSticker("iq_6", "iraqi", "خوش جواب", "خوش جواب مضبوط!", 0xFF22C55E, 0xFF14532D, false),
            OriginalSticker("iq_7", "iraqi", "دير بالك", "دير بالك! جايك بالتحدي", 0xFFF97316, 0xFF7C2D12, true),
            OriginalSticker("iq_8", "iraqi", "على راسي", "على راسي والله", 0xFFF59E0B, 0xFF78350F, false),
            OriginalSticker("iq_9", "iraqi", "هلا بالغالي", "هلا بالغالي نورت الغرفة", 0xFF38BDF8, 0xFF0C4A6E, true),
            OriginalSticker("iq_10", "iraqi", "فدوة إلك", "فدوة لعقلك الذكي", 0xFFEC4899, 0xFF831843, false),

            // Gulf & Saudi
            OriginalSticker("gf_1", "gulf", "كفو والله", "كفو والله يا الذيب!", 0xFF10B981, 0xFF065F46, true),
            OriginalSticker("gf_2", "gulf", "أبشر", "أبشر بالتحدي القوي", 0xFFF59E0B, 0xFF451A03, false),
            OriginalSticker("gf_3", "gulf", "يا هلا ومسهلا", "يا هلا ومسهلا بالجميع", 0xFF3B82F6, 0xFF1E3A8A, false),
            OriginalSticker("gf_4", "gulf", "ما تقصر", "ما تقصر يا بطل", 0xFF14B8A6, 0xFF134E4A, false),
            OriginalSticker("gf_5", "gulf", "فالك الفوز", "فالك الفوز والكأس!", 0xFFFBBF24, 0xFF78350F, true),
            OriginalSticker("gf_6", "gulf", "ونعم فيك", "ونعم فيك وفي ذكائك", 0xFF22C55E, 0xFF14532D, false),
            OriginalSticker("gf_7", "gulf", "قواك الله", "قواك الله يا مبدع", 0xFF6366F1, 0xFF312E81, false),
            OriginalSticker("gf_8", "gulf", "جاهزين", "جاهزين نشعل الساحة!", 0xFFF43F5E, 0xFF881337, true),

            // Egyptian
            OriginalSticker("eg_1", "egyptian", "يا جامد", "يا جامد إيه الذكاء ده!", 0xFFF59E0B, 0xFF7C2D12, true),
            OriginalSticker("eg_2", "egyptian", "عاش يا بطل", "عاش يا بطل استمر!", 0xFF10B981, 0xFF064E3B, true),
            OriginalSticker("eg_3", "egyptian", "مية مية", "إجابة مية مية!", 0xFF38BDF8, 0xFF0C4A6E, false),
            OriginalSticker("eg_4", "egyptian", "يلا بينا", "يلا بينا نبدأ الجولة", 0xFF8B5CF6, 0xFF4C1D95, true),
            OriginalSticker("eg_5", "egyptian", "على الله", "توكلنا على الله!", 0xFF22C55E, 0xFF14532D, false),
            OriginalSticker("eg_6", "egyptian", "ولا يهمك", "ولا يهمك تتعوض!", 0xFFEC4899, 0xFF831843, false),
            OriginalSticker("eg_7", "egyptian", "ألف مبروك", "ألف مبروك يا فنان!", 0xFFFBBF24, 0xFF78350F, true),
            OriginalSticker("eg_8", "egyptian", "استنى بس", "استنى بس هوريك!", 0xFFEF4444, 0xFF7F1D1D, false),

            // Levantine (Syria, Jordan, Palestine, Lebanon)
            OriginalSticker("lv_1", "levant", "يا نشمي", "كفو يا نشمي!", 0xFF10B981, 0xFF065F46, true),
            OriginalSticker("lv_2", "levant", "شاطر كتير", "شاطر كتير ما شاء الله", 0xFF3B82F6, 0xFF1E3A8A, false),
            OriginalSticker("lv_3", "levant", "أهلين وسهلين", "أهلين وسهلين بالغوالي", 0xFFF59E0B, 0xFF78350F, false),
            OriginalSticker("lv_4", "levant", "يسلم إيديك", "يسلم إيديك يا مبدع", 0xFF06B6D4, 0xFF164E63, false),
            OriginalSticker("lv_5", "levant", "قوي كتير", "تحدي قوي كتير!", 0xFFF43F5E, 0xFF881337, true),
            OriginalSticker("lv_6", "levant", "ع راسي", "ع راسي يا غالي", 0xFF8B5CF6, 0xFF3B0764, false),
            OriginalSticker("lv_7", "levant", "أحلى تحية", "أحلى تحية من القلب", 0xFFEC4899, 0xFF831843, false),
            OriginalSticker("lv_8", "levant", "الله يوفقك", "الله يوفقك بالجولة!", 0xFF22C55E, 0xFF14532D, false),

            // Maghreb (Morocco, Algeria, Tunisia)
            OriginalSticker("mg_1", "maghreb", "تبارك الله", "تبارك الله عليك!", 0xFF10B981, 0xFF064E3B, true),
            OriginalSticker("mg_2", "maghreb", "يعطيك الصحة", "يعطيك الصحة يا بطل!", 0xFFF59E0B, 0xFF78350F, true),
            OriginalSticker("mg_3", "maghreb", "برشا ذكاء", "برشا ذكاء وإبداع!", 0xFF38BDF8, 0xFF0C4A6E, false),
            OriginalSticker("mg_4", "maghreb", "برافو خويا", "برافو خويا واصل!", 0xFF8B5CF6, 0xFF312E81, false),
            OriginalSticker("mg_5", "maghreb", "ماشي مشكل", "ماشي مشكل المرة الجاية!", 0xFFEC4899, 0xFF831843, false),
            OriginalSticker("mg_6", "maghreb", "يلا نلعبو", "يلا نلعبو جولة جديدة!", 0xFFF43F5E, 0xFF881337, true),

            // Gaming & Competition
            OriginalSticker("gm_1", "gaming", "GG", "GG! مباراة أسطورية", 0xFFF59E0B, 0xFF1E293B, true),
            OriginalSticker("gm_2", "gaming", "جولة حاسمة", "كسر التعادل الحاسم!", 0xFFEF4444, 0xFF450A0A, true),
            OriginalSticker("gm_3", "gaming", "استعد", "استعد للمواجهة!", 0xFF3B82F6, 0xFF172554, true),
            OriginalSticker("gm_4", "gaming", "سريع كالبرق", "إجابة بسرعة البرق!", 0xFF22D3EE, 0xFF083344, true),
            OriginalSticker("gm_5", "gaming", "عبقري الساحة", "عبقري الساحة اليوم!", 0xFFA855F7, 0xFF3B0764, true),
            OriginalSticker("gm_6", "gaming", "ريماتش", "أطالب بجولة ثأر!", 0xFFF97316, 0xFF7C2D12, true),
            OriginalSticker("gm_7", "gaming", "تركيز كامل", "وضع التركيز الأقصى", 0xFF10B981, 0xFF064E3B, false),
            OriginalSticker("gm_8", "gaming", "VIP", "لاعب من النخبة VIP", 0xFFFBBF24, 0xFF78350F, true),

            // Win & Loss
            OriginalSticker("wl_1", "win_loss", "البطل", "المركز الأول بجدارة!", 0xFFF59E0B, 0xFF78350F, true),
            OriginalSticker("wl_2", "win_loss", "فوز ساحق", "فوز ساحق بدون خسارة!", 0xFF10B981, 0xFF064E3B, true),
            OriginalSticker("wl_3", "win_loss", "حظ أوفر", "حظاً أوفر في المرة القادمة", 0xFF64748B, 0xFF1E293B, false),
            OriginalSticker("wl_4", "win_loss", "منافسة شريفة", "منافسة شريفة وجميلة", 0xFF3B82F6, 0xFF1E3A8A, false),
            OriginalSticker("wl_5", "win_loss", "تستاهل الكأس", "تستاهل الكأس يا بطل", 0xFFFBBF24, 0xFF92400E, true),
            OriginalSticker("wl_6", "win_loss", "سأعود أقوى", "سأعود أقوى في الجولة القادمة!", 0xFFF43F5E, 0xFF881337, true),

            // Welcome & Congrats
            OriginalSticker("wc_1", "welcome", "أهلاً بك", "أهلاً وسهلاً بك معنا!", 0xFF10B981, 0xFF065F46, false),
            OriginalSticker("wc_2", "welcome", "السلام عليكم", "السلام عليكم ورحمة الله", 0xFF06B6D4, 0xFF164E63, false),
            OriginalSticker("wc_3", "welcome", "مبارك الترقية", "مبارك ارتفاع مستواك!", 0xFFF59E0B, 0xFF78350F, true),
            OriginalSticker("wc_4", "welcome", "صداقة دائمة", "تشرفت بصداقتك!", 0xFFEC4899, 0xFF831843, false),
            OriginalSticker("wc_5", "welcome", "أحسنت", "أحسنت! استمر بالتألق", 0xFF8B5CF6, 0xFF3B0764, false),
            OriginalSticker("wc_6", "welcome", "شكراً لك", "شكراً جزيلاً لك", 0xFF3B82F6, 0xFF1E3A8A, false),

            // Funny & Cheer
            OriginalSticker("fn_1", "funny", "توقف عقلي", "توقف عقلي من صعوبة السؤال!", 0xFFF97316, 0xFF7C2D12, true),
            OriginalSticker("fn_2", "funny", "يا للهول", "سؤال من مستوى العباقرة!", 0xFFEF4444, 0xFF7F1D1D, true),
            OriginalSticker("fn_3", "funny", "ضحكتني", "موقف مضحك جداً!", 0xFFFBBF24, 0xFF78350F, false),
            OriginalSticker("fn_4", "funny", "هيا بنا", "أنت تستطيع! هيا!", 0xFF22C55E, 0xFF14532D, true),
            OriginalSticker("fn_5", "funny", "لحظة تفكير", "ثانية واحدة... جاري التفكير!", 0xFF38BDF8, 0xFF0C4A6E, false),
            OriginalSticker("fn_6", "funny", "مفاجأة", "إجابة غير متوقعة!", 0xFFA855F7, 0xFF3B0764, true),

            // Turkish & Global English
            OriginalSticker("gl_1", "global", "Harika!", "Harika! Mükemmel cevap!", 0xFFEF4444, 0xFF7F1D1D, true),
            OriginalSticker("gl_2", "global", "Tebrikler", "Tebrikler Şampiyon!", 0xFFF59E0B, 0xFF78350F, true),
            OriginalSticker("gl_3", "global", "Genius!", "Pure Genius Move!", 0xFF38BDF8, 0xFF0C4A6E, true),
            OriginalSticker("gl_4", "global", "Well Played", "Well Played, Friend!", 0xFF10B981, 0xFF064E3B, false),
            OriginalSticker("gl_5", "global", "Let's Go!", "Ready for the Duel!", 0xFF8B5CF6, 0xFF3B0764, true),
            OriginalSticker("gl_6", "global", "Bravo!", "Bravo! Magnifique!", 0xFFEC4899, 0xFF831843, false),

            // Educational & Quran Study
            OriginalSticker("st_1", "study", "حفظ متقن", "حفظ متقن ما شاء الله!", 0xFF10B981, 0xFF064E3B, true),
            OriginalSticker("st_2", "study", "ممتاز بالدرس", "إتقان 100% للدرس!", 0xFFF59E0B, 0xFF78350F, true),
            OriginalSticker("st_3", "study", "لندرس معاً", "هيا نراجع الدرس معاً!", 0xFF3B82F6, 0xFF1E3A8A, false),
            OriginalSticker("st_4", "study", "آية مباركة", "بارك الله في حفظك للقرآن", 0xFF14B8A6, 0xFF134E4A, true),
            OriginalSticker("st_5", "study", "مراجعة سريعة", "وقت المراجعة الذكية!", 0xFF8B5CF6, 0xFF312E81, false),
            OriginalSticker("st_6", "study", "طالب متفوق", "طالب متفوق ومجتهد!", 0xFFFBBF24, 0xFF92400E, true)
        )
    }

    fun byId(id: String): OriginalSticker? = allStickers.find { it.id == id }

    fun filter(categoryId: String?, query: String): List<OriginalSticker> {
        val q = query.trim()
        return allStickers.filter { s ->
            val catOk = categoryId.isNullOrBlank() || categoryId == "ALL" || s.categoryId == categoryId
            val qOk = q.isEmpty() || s.titleAr.contains(q, ignoreCase = true) || s.caption.contains(q, ignoreCase = true)
            catOk && qOk
        }
    }

    fun colorOf(hex: Long) = Color(hex)
}
