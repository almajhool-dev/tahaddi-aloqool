package com.tahaddi.aloqool.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Complete Modular Design System supporting 1,000 numbered modern templates (#1..#1000)
 * plus per-section independent customization:
 * - Global OS Palette (including authentic iPhone iOS 18 Pro mode!)
 * - Question Card Template (10 styles)
 * - Profile Card Template (8 styles)
 * - Room Lobby Template (8 styles)
 * - Home Screen Layout Style (8 styles)
 * - Typography / Font Style (8 styles)
 * - Animated Live Background (10 styles)
 * - Launcher Icon & App Name Alias (6 presets)
 */
data class DesignThemeConfig(
    val templateNumber: Int = 1,
    val paletteKey: String = "ROYAL_3D",
    val questionStyle: String = "CLASSIC_3D",
    val profileStyle: String = "ROYAL_BANNER",
    val roomStyle: String = "LUDO_ROYAL",
    val homeStyle: String = "ROYAL_GRID",
    val buttonStyle: String = "3D_BEVEL",
    val fontStyle: String = "MODERN_SANS",
    val animatedBg: String = "NONE",
    val launcherIcon: String = "ROYAL_CROWN",
    val cardCornerDp: Dp = 22.dp,
    val isIosMode: Boolean = false
)

data class CosmeticFrame(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val minLevel: Int,
    val ringColor: Color,
    val glowColor: Color
)

data class CosmeticTitle(
    val id: String,
    val labelAr: String,
    val labelEn: String,
    val minWins: Int,
    val badgeColor: Color
)

object DesignStudioCatalog {

    val palettes = listOf(
        Triple("IOS_IPHONE", "نظام الآيفون iOS 18 Pro", Color(0xFF007AFF)),
        Triple("ROYAL_3D", "الملكي 3D الفاخر", Color(0xFFF59E0B)),
        Triple("ESPORTS_PRO", "حلبة البطولات Esports", Color(0xFFF43F5E)),
        Triple("CYBER_VIOLET", "سايبر بنفسجي 3D", Color(0xFFA855F7)),
        Triple("GOLD_MAJLIS", "المجلس الذهبي الزمردي", Color(0xFF10B981)),
        Triple("ULTRA_CLEAN", "ياقوتي فائق السلاسة", Color(0xFF38BDF8)),
        Triple("MIDNIGHT_ROSE", "وردي منتصف الليل", Color(0xFFEC4899)),
        Triple("DESERT_GOLD", "ذهب الصحراء الفاخر", Color(0xFFD97706)),
        Triple("OCEAN_GLASS", "زجاج المحيط العميق", Color(0xFF06B6D4)),
        Triple("NEON_MATRIX", "نيون ماتريكس الحديث", Color(0xFF22C55E)),
        Triple("AMETHYST_LUX", "جمشت ملكي متوهج", Color(0xFF8B5CF6)),
        Triple("OBSIDIAN_PRO", "أوبسيديان داكن فخم", Color(0xFFE4E4E7))
    )

    val buttonStyles = listOf(
        "3D_BEVEL" to "أزرار ألعاب 3D بارزة",
        "IOS_GLASS" to "أزرار iOS ناعمة زجاجية",
        "NEON_OUTLINE" to "أزرار نيون بإطار متوهج",
        "PILL_GRADIENT" to "أزرار كبسولة بتدرج عصري",
        "ESPORTS_SHARP" to "أزرار بطولات حادة Esports",
        "SOFT_FLAT" to "أزرار مريحة مسطحة"
    )

    val questionStyles = listOf(
        "IOS_GLASS" to "بطاقة iOS زجاجية نظيفة",
        "MILLIONAIRE_STAGE" to "منصة من سيربح المليون",
        "CLASSIC_3D" to "بطاقة 3D ملكية بارزة",
        "NEON_BORDER" to "إطار نيون حديث",
        "ESPORTS_HUD" to "واجهة بطولات Esports",
        "ROYAL_FRAME" to "إطار ذهبي فاخر",
        "GRADIENT_POP" to "تدرج لوني عصري",
        "MINIMAL_CARD" to "بسيط فائق الوضوح",
        "GOLD_ELEGANT" to "أنيق بلمسة ذهبية",
        "CLEAN_FOCUS" to "تركيز كامل على السؤال"
    )

    val profileStyles = listOf(
        "IOS_CONTACT" to "ملف iOS العصري",
        "ROYAL_BANNER" to "بانر ملكي فاخر",
        "ESPORTS_CARD" to "بطاقة لاعب Esports",
        "GLASS_HERO" to "زجاج شفاف فخم",
        "MINIMAL_PRO" to "احترافي هادئ",
        "NEON_GAMER" to "نيون اللاعبين",
        "GOLD_VIP" to "بطاقة VIP الذهبية",
        "COMPACT_CLEAN" to "مدمج وسريع"
    )

    val roomStyles = listOf(
        "IOS_SHEET" to "غرف بنظام iOS",
        "LUDO_ROYAL" to "غرف الساحة الملكية",
        "ESPORTS_LOBBY" to "لوبي البطولات",
        "NEON_ARENA" to "ساحة النيون الحية",
        "MAJLIS_GOLD" to "مجلس الأصدقاء الذهبي",
        "CLEAN_MODERN" to "حديث ومرتب جداً",
        "CYBER_DOCK" to "سايبر صوتي متطور",
        "GLASS_LOUNGE" to "صالة زجاجية راقية"
    )

    val homeStyles = listOf(
        "IOS_CLEAN" to "واجهة iOS المرتبة",
        "ROYAL_GRID" to "شبكة 3D الملكية",
        "ESPORTS_DECK" to "لوحة البطولات",
        "COMPACT_FAST" to "مدمج فائق السرعة",
        "GLASS_CARDS" to "بطاقات زجاجية عصرية",
        "LUXURY_GOLD" to "فخامة ذهبية",
        "MINIMAL_FEED" to "تصميم عصري هادئ",
        "STORY_TOP" to "شريط انسيابي حديث"
    )

    val fontStyles = listOf(
        "IOS_SF_CLEAN" to "خط iOS النظيف (SF Style)",
        "MODERN_SANS" to "خط عصري ناعم (Modern)",
        "ROYAL_SERIF" to "خط ملكي كلاسيكي (Serif)",
        "BOLD_GAMING" to "خط ألعاب قوي وعريض",
        "COMPACT_TECH" to "خط تقني دقيق (Mono)",
        "ELEGANT_THIN" to "خط أنيق وخفيف",
        "ROUNDED_SOFT" to "خط دائري مريح للعين",
        "CLASSIC_ARABIC" to "خط عربي متوازن"
    )

    val animatedBgs = listOf(
        "NONE" to "ثابت فائق السرعة (0% بطارية)",
        "IOS_MESH" to "تموّج آيفون iOS الزجاجي",
        "ROYAL_AURORA" to "شفق ملكي متحرك",
        "COSMIC_STARS" to "نجوم ومجرة ثلاثية الأبعاد",
        "GOLDEN_PARTICLES" to "جزيئات ذهبية فاخرة",
        "CYBER_NEON" to "شبكة نيون سايبر",
        "EMERALD_WAVES" to "أمواج زمردية متوهجة",
        "CRIMSON_PULSE" to "نبض الحلبة الناري",
        "SUNSET_GLOW" to "وهج الغروب العصري",
        "ARCTIC_MIST" to "ضباب قطبي هادئ"
    )

    val launcherIcons = listOf(
        Triple("ROYAL_CROWN", "التاج الذهبي (الافتراضي)", "تحدّي العقول"),
        Triple("IOS_MINIMAL", "أيقونة iOS الزجاجية", "تحدّي العقول"),
        Triple("ESPORTS_FIRE", "أيقونة البطولات Esports", "تحدّي العقول"),
        Triple("CYBER_NEON", "أيقونة سايبر نيون", "تحدّي العقول"),
        Triple("EMERALD_PRO", "أيقونة الزمرد الفاخر", "تحدّي العقول"),
        Triple("OBSIDIAN_VIP", "أيقونة VIP الداكنة", "تحدّي العقول")
    )

    val unlockableFrames = listOf(
        CosmeticFrame("classic", "الإطار الملكي", "Royal Ring", 1, Color(0xFFF59E0B), Color(0xFFFDE68A)),
        CosmeticFrame("emerald", "إطار الزمرد", "Emerald Aura", 3, Color(0xFF10B981), Color(0xFF6EE7B7)),
        CosmeticFrame("cyber", "إطار سايبر نيون", "Cyber Neon", 5, Color(0xFF22D3EE), Color(0xFFA855F7)),
        CosmeticFrame("crimson", "إطار بطل الحلبة", "Arena Champion", 10, Color(0xFFF43F5E), Color(0xFFFACC15)),
        CosmeticFrame("legend", "إطار الأسطورة", "Legend Crown", 25, Color(0xFFFBBF24), Color(0xFFEC4899))
    )

    val unlockableTitles = listOf(
        CosmeticTitle("challenger", "متحدّي الساحة", "Arena Challenger", 0, Color(0xFF38BDF8)),
        CosmeticTitle("strategist", "عقل استراتيجي", "Master Strategist", 3, Color(0xFF10B981)),
        CosmeticTitle("knight", "فارس المعرفة", "Knowledge Knight", 10, Color(0xFFF59E0B)),
        CosmeticTitle("grandmaster", "أستاذ العقول", "Mind Grandmaster", 25, Color(0xFFA855F7)),
        CosmeticTitle("legend", "أسطورة تحدّي العقول", "Mind Legend", 50, Color(0xFFF43F5E))
    )

    fun templateByNumber(num: Int): DesignThemeConfig {
        val n = num.coerceIn(1, 1000)
        return when (n) {
            1 -> DesignThemeConfig(1, "IOS_IPHONE", "IOS_GLASS", "IOS_CONTACT", "IOS_SHEET", "IOS_CLEAN", "IOS_GLASS", "IOS_SF_CLEAN", "NONE", "IOS_MINIMAL", 20.dp, true)
            2 -> DesignThemeConfig(2, "ROYAL_3D", "CLASSIC_3D", "ROYAL_BANNER", "LUDO_ROYAL", "ROYAL_GRID", "3D_BEVEL", "MODERN_SANS", "NONE", "ROYAL_CROWN", 24.dp, false)
            3 -> DesignThemeConfig(3, "ESPORTS_PRO", "ESPORTS_HUD", "ESPORTS_CARD", "ESPORTS_LOBBY", "ESPORTS_DECK", "ESPORTS_SHARP", "BOLD_GAMING", "CRIMSON_PULSE", "ESPORTS_FIRE", 18.dp, false)
            4 -> DesignThemeConfig(4, "CYBER_VIOLET", "NEON_BORDER", "NEON_GAMER", "CYBER_DOCK", "GLASS_CARDS", "NEON_OUTLINE", "COMPACT_TECH", "CYBER_NEON", "CYBER_NEON", 20.dp, false)
            5 -> DesignThemeConfig(5, "GOLD_MAJLIS", "ROYAL_FRAME", "GOLD_VIP", "MAJLIS_GOLD", "LUXURY_GOLD", "PILL_GRADIENT", "ROYAL_SERIF", "GOLDEN_PARTICLES", "EMERALD_PRO", 24.dp, false)
            else -> {
                val p = palettes[(n - 1) % palettes.size].first
                val q = questionStyles[((n * 3) + 1) % questionStyles.size].first
                val pr = profileStyles[((n * 5) + 2) % profileStyles.size].first
                val rm = roomStyles[((n * 7) + 3) % roomStyles.size].first
                val hm = homeStyles[((n * 11) + 4) % homeStyles.size].first
                val bt = buttonStyles[((n * 5) + 1) % buttonStyles.size].first
                val fn = fontStyles[((n * 13) + 5) % fontStyles.size].first
                val bg = if (n % 3 == 0) "NONE" else animatedBgs[(n * 2) % animatedBgs.size].first
                val ic = launcherIcons[n % launcherIcons.size].first
                val isIos = p == "IOS_IPHONE" || hm == "IOS_CLEAN"
                DesignThemeConfig(
                    templateNumber = n,
                    paletteKey = p,
                    questionStyle = q,
                    profileStyle = pr,
                    roomStyle = rm,
                    homeStyle = hm,
                    buttonStyle = bt,
                    fontStyle = fn,
                    animatedBg = bg,
                    launcherIcon = ic,
                    cardCornerDp = if (isIos) 20.dp else (16 + (n % 5) * 2).dp,
                    isIosMode = isIos
                )
            }
        }
    }

    fun resolveFromConfig(cfg: Map<String, String>): DesignThemeConfig {
        val presetNum = cfg["designPresetNumber"]?.toIntOrNull()
        val base = if (presetNum != null) templateByNumber(presetNum) else DesignThemeConfig()
        val palette = cfg["uiTemplate"]?.takeIf { it.isNotBlank() } ?: base.paletteKey
        val home = cfg["homeStyle"]?.takeIf { it.isNotBlank() } ?: base.homeStyle
        val isIos = palette == "IOS_IPHONE" || home == "IOS_CLEAN" || cfg["iosMode"] == "true"
        return base.copy(
            paletteKey = palette,
            questionStyle = cfg["questionTemplate"]?.takeIf { it.isNotBlank() } ?: base.questionStyle,
            profileStyle = cfg["profileTemplate"]?.takeIf { it.isNotBlank() } ?: base.profileStyle,
            roomStyle = cfg["roomTemplate"]?.takeIf { it.isNotBlank() } ?: base.roomStyle,
            homeStyle = home,
            buttonStyle = cfg["buttonStyle"]?.takeIf { it.isNotBlank() } ?: base.buttonStyle,
            fontStyle = cfg["fontStyle"]?.takeIf { it.isNotBlank() } ?: base.fontStyle,
            animatedBg = cfg["animatedBg"]?.takeIf { it.isNotBlank() } ?: base.animatedBg,
            launcherIcon = cfg["launcherIcon"]?.takeIf { it.isNotBlank() } ?: base.launcherIcon,
            cardCornerDp = if (isIos) 20.dp else base.cardCornerDp,
            isIosMode = isIos
        )
    }

    fun fontFamilyFor(fontStyle: String): FontFamily = when (fontStyle) {
        "ROYAL_SERIF", "CLASSIC_ARABIC" -> FontFamily.Serif
        "COMPACT_TECH" -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }

    fun arabicCategoryName(catId: String?): String = when (catId) {
        "general_culture" -> "ثقافة عامة"
        "religious_islamic" -> "دينية وإسلامية"
        "sports_football" -> "الرياضة وكرة القدم"
        "philosophy_deep" -> "الفلسفة والتفكير"
        "psychology" -> "علم النفس"
        "personal_life" -> "الحياة والتجارب"
        "logic_puzzles" -> "الذكاء والألغاز"
        "science_tech" -> "العلوم والتكنولوجيا"
        "history_geo" -> "التاريخ والجغرافيا"
        "open_ended" -> "أسئلة مفتوحة"
        "embarrassing_debate" -> "نقاش وأسئلة جريئة"
        else -> "عامة"
    }

    fun arabicDifficultyName(diff: String?): String = when (diff) {
        "easy" -> "سهل"
        "very_hard" -> "صعب جداً"
        else -> "متوسط"
    }
}
