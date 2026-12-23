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
    val animatedBg: String = "ART_ROYAL_PALACE",
    val launcherIcon: String = "ROYAL_CROWN",
    val loginStyle: String = "ROYAL_ENTRANCE",
    val resultStyle: String = "TROPHY_GOLD",
    val transitionStyle: String = "SMOOTH_SLIDE",
    val logoStyle: String = "ROYAL_GOLD_RING",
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

    val templateCategories10 = listOf(
        "BG" to "الخلفيات المصوّرة",
        "LOGO" to "شعارات اللعبة",
        "BUTTON" to "الأزرار التفاعلية",
        "PROFILE" to "الملفات الشخصية",
        "LOGIN" to "صفحات تسجيل الدخول",
        "HOME" to "الصفحة الرئيسية",
        "QUESTION" to "بطاقات الأسئلة",
        "RESULT" to "صفحات النتائج",
        "ROOM" to "الغرف الصوتية",
        "TRANSITION" to "الانتقالات والحركات",
        "PALETTE" to "ألوان الهوية",
        "FONT" to "الخطوط العربية"
    )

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
        "3D_BEVEL" to "أزرار ألعاب 3D بارزة بعمق",
        "NEON_OUTLINE" to "أزرار نيون متوهجة بإطار حاد",
        "PILL_GRADIENT" to "أزرار كبسولة دائرية متدرجة",
        "IOS_GLASS" to "أزرار آيفون iOS زجاجية",
        "ESPORTS_SHARP" to "أزرار بطولات حادة Esports",
        "SOFT_FLAT" to "أزرار عصرية مسطحة هادئة"
    )

    val questionStyles = listOf(
        "MILLIONAIRE_STAGE" to "منصة من سيربح المليون",
        "CLASSIC_3D" to "بطاقة 3D ملكية بارزة",
        "NEON_BORDER" to "إطار نيون سايبر متوهج",
        "ESPORTS_HUD" to "واجهة بطولات Esports",
        "IOS_GLASS" to "بطاقة iOS زجاجية نظيفة",
        "ROYAL_FRAME" to "إطار ذهبي ملكي فاخر",
        "GRADIENT_POP" to "تدرج لوني شبابي حديث",
        "MINIMAL_CARD" to "بسيط فائق الوضوح"
    )

    val profileStyles = listOf(
        "ROYAL_BANNER" to "بانر ملكي فاخر بلمعة ذهب",
        "GOLD_VIP" to "بطاقة VIP الذهبية المميزة",
        "ESPORTS_CARD" to "بطاقة محترف Esports",
        "NEON_GAMER" to "نيون سايبر للاعبين",
        "IOS_CONTACT" to "ملف iOS العصري النظيف",
        "GLASS_HERO" to "زجاج شفاف فخم",
        "MINIMAL_PRO" to "احترافي داكن هادئ",
        "COMPACT_CLEAN" to "مدمج وسريع"
    )

    val roomStyles = listOf(
        "LUDO_ROYAL" to "غرف الساحة الملكية 3D",
        "ESPORTS_LOBBY" to "لوبي البطولات الحماسي",
        "NEON_ARENA" to "ساحة النيون الحية",
        "MAJLIS_GOLD" to "مجلس الأصدقاء الذهبي",
        "IOS_SHEET" to "غرف بنظام آيفون iOS",
        "CYBER_DOCK" to "محطة صوتية سايبر",
        "GLASS_LOUNGE" to "صالة زجاجية راقية",
        "CLEAN_MODERN" to "حديث ومرتب"
    )

    val homeStyles = listOf(
        "ROYAL_GRID" to "شبكة 3D الملكية المصوّرة",
        "ESPORTS_DECK" to "لوحة البطولات Esports",
        "IOS_CLEAN" to "واجهة آيفون iOS المرتبة",
        "LUXURY_GOLD" to "فخامة القصر الذهبي",
        "GLASS_CARDS" to "بطاقات زجاجية عصرية",
        "COMPACT_FAST" to "مدمج فائق السرعة"
    )

    val loginStyles = listOf(
        "ROYAL_ENTRANCE" to "بوابة القصر الملكي",
        "CYBER_PORTAL" to "بوابة سايبر المستقبلية",
        "IOS_MINIMAL" to "تسجيل دخول iOS أنيق",
        "ESPORTS_GATE" to "مدخل حلبة البطولات",
        "COSMIC_WELCOME" to "ترحيب المجرة الكونية",
        "GOLD_VIP" to "بوابة VIP الذهبية"
    )

    val resultStyles = listOf(
        "TROPHY_GOLD" to "منصة الكأس الذهبي",
        "ESPORTS_PODIUM" to "منصة تتويج البطولات",
        "NEON_VICTORY" to "احتفال نيون متوهج",
        "IOS_CLEAN" to "بطاقة نتائج iOS نظيفة",
        "ROYAL_CROWN" to "تتويج التاج الملكي",
        "MINIMAL_SCORE" to "ملخص نقاط احترافي"
    )

    val transitionStyles = listOf(
        "SMOOTH_SLIDE" to "انزلاق ألعاب سلس 60fps",
        "IOS_SPRING" to "حركة آيفون iOS الانسيابية",
        "ZOOM_FADE" to "تكبير وتلاشي سينمائي",
        "VERTICAL_RISE" to "صعود ناعم للبطاقات",
        "CROSSFADE_PURE" to "تلاشي هادئ فائق النعومة",
        "INSTANT_FAST" to "انتقال فوري 0ms للأجهزة الضعيفة"
    )

    val logoStyles = listOf(
        "ROYAL_GOLD_RING" to "إطار التاج الذهبي الدائري",
        "NEON_HEX_GLOW" to "إطار سايبر نيون متوهج",
        "IOS_SQUIRCLE" to "مربع مستدير iOS فاخر",
        "ESPORTS_SHIELD" to "درع البطولات الناري",
        "EMERALD_CREST" to "شعار الزمرد الملكي",
        "MINIMAL_CLEAN" to "بسيط بإطار أبيض أنيق"
    )

    val fontStyles = listOf(
        "IOS_SF_CLEAN" to "خط iOS النظيف (SF Style)",
        "MODERN_SANS" to "خط عصري ناعم (Modern)",
        "ROYAL_SERIF" to "خط ملكي كلاسيكي (Serif)",
        "BOLD_GAMING" to "خط ألعاب قوي وعريض",
        "COMPACT_TECH" to "خط تقني دقيق (Mono)",
        "ELEGANT_THIN" to "خط أنيق وخفيف"
    )

    // Real Illustrated High-Art WebP Wallpapers + Hardware-Accelerated Animated Backdrops
    val animatedBgs = listOf(
        "ART_CYBER" to "خلفية سايبر هولوجرام 3D",
        "ART_SPACE" to "خلفية المجرة والكواكب",
        "ART_ROYAL_PALACE" to "خلفية القصر الملكي الذهبي",
        "ART_GOLDEN_ARENA" to "خلفية حلبة البطولات الذهبية",
        "ART_NEON_CITY" to "خلفية مدينة النيون المستقبلية",
        "ART_CRIMSON_DUEL" to "خلفية مواجهة النار والجليد",
        "ART_ARCTIC_GLASS" to "خلفية آيفون القطبية الزجاجية",
        "NONE" to "داكن فائق السرعة (0% بطارية)",
        "COSMIC_STARS" to "نجوم متحركة خفيفة",
        "GOLDEN_PARTICLES" to "جزيئات ذهبية متحركة"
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

    fun realBuiltInTemplateCount(): Int =
        animatedBgs.size + logoStyles.size + buttonStyles.size + profileStyles.size +
            loginStyles.size + homeStyles.size + questionStyles.size + resultStyles.size +
            roomStyles.size + transitionStyles.size + palettes.size + fontStyles.size

    fun templateByNumber(num: Int): DesignThemeConfig {
        val n = num.coerceIn(1, 5000)
        return when (n) {
            1 -> DesignThemeConfig(1, "IOS_IPHONE", "IOS_GLASS", "IOS_CONTACT", "IOS_SHEET", "IOS_CLEAN", "IOS_GLASS", "IOS_SF_CLEAN", "ART_ARCTIC_GLASS", "IOS_MINIMAL", "IOS_MINIMAL", "IOS_CLEAN", "IOS_SPRING", "IOS_SQUIRCLE", 20.dp, true)
            2 -> DesignThemeConfig(2, "ROYAL_3D", "CLASSIC_3D", "ROYAL_BANNER", "LUDO_ROYAL", "ROYAL_GRID", "3D_BEVEL", "MODERN_SANS", "ART_ROYAL_PALACE", "ROYAL_CROWN", "ROYAL_ENTRANCE", "TROPHY_GOLD", "SMOOTH_SLIDE", "ROYAL_GOLD_RING", 24.dp, false)
            3 -> DesignThemeConfig(3, "ESPORTS_PRO", "ESPORTS_HUD", "ESPORTS_CARD", "ESPORTS_LOBBY", "ESPORTS_DECK", "ESPORTS_SHARP", "BOLD_GAMING", "ART_CRIMSON_DUEL", "ESPORTS_FIRE", "ESPORTS_GATE", "ESPORTS_PODIUM", "ZOOM_FADE", "ESPORTS_SHIELD", 18.dp, false)
            4 -> DesignThemeConfig(4, "CYBER_VIOLET", "NEON_BORDER", "NEON_GAMER", "CYBER_DOCK", "GLASS_CARDS", "NEON_OUTLINE", "COMPACT_TECH", "ART_CYBER", "CYBER_NEON", "CYBER_PORTAL", "NEON_VICTORY", "SMOOTH_SLIDE", "NEON_HEX_GLOW", 20.dp, false)
            5 -> DesignThemeConfig(5, "GOLD_MAJLIS", "ROYAL_FRAME", "GOLD_VIP", "MAJLIS_GOLD", "LUXURY_GOLD", "PILL_GRADIENT", "ROYAL_SERIF", "ART_GOLDEN_ARENA", "EMERALD_PRO", "GOLD_VIP", "ROYAL_CROWN", "VERTICAL_RISE", "EMERALD_CREST", 24.dp, false)
            else -> {
                val p = palettes[(n - 1) % palettes.size].first
                val q = questionStyles[((n * 3) + 1) % questionStyles.size].first
                val pr = profileStyles[((n * 5) + 2) % profileStyles.size].first
                val rm = roomStyles[((n * 7) + 3) % roomStyles.size].first
                val hm = homeStyles[((n * 11) + 4) % homeStyles.size].first
                val bt = buttonStyles[((n * 5) + 1) % buttonStyles.size].first
                val fn = fontStyles[((n * 13) + 5) % fontStyles.size].first
                val bg = animatedBgs[(n * 2) % animatedBgs.size].first
                val ic = launcherIcons[n % launcherIcons.size].first
                val lg = loginStyles[(n * 3) % loginStyles.size].first
                val rs = resultStyles[(n * 7) % resultStyles.size].first
                val tr = transitionStyles[n % transitionStyles.size].first
                val ls = logoStyles[(n * 2) % logoStyles.size].first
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
                    loginStyle = lg,
                    resultStyle = rs,
                    transitionStyle = tr,
                    logoStyle = ls,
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
            loginStyle = cfg["loginStyle"]?.takeIf { it.isNotBlank() } ?: base.loginStyle,
            resultStyle = cfg["resultStyle"]?.takeIf { it.isNotBlank() } ?: base.resultStyle,
            transitionStyle = cfg["transitionStyle"]?.takeIf { it.isNotBlank() } ?: base.transitionStyle,
            logoStyle = cfg["logoStyle"]?.takeIf { it.isNotBlank() } ?: base.logoStyle,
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
