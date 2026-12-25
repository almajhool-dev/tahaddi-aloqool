package com.tahaddi.aloqool.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Complete Modular Design System supporting 520 distinct visual templates across 13 categories
 * (including Buttons, Settings, Backgrounds, Home, Profile, Questions, Rooms, Logos, Login, Results,
 * Transitions, Palettes & Fonts) + 5,000 deterministic modular preset combinations + 8 native 3D launcher icons.
 */
data class DesignThemeConfig(
    val templateNumber: Int = 1,
    val paletteKey: String = "ROYAL_3D",
    val questionStyle: String = "CLASSIC_3D",
    val profileStyle: String = "ROYAL_BANNER",
    val roomStyle: String = "LUDO_ROYAL",
    val homeStyle: String = "ROYAL_GRID",
    val buttonStyle: String = "3D_BEVEL",
    val buttonAccentHex: String = "",
    val settingsStyle: String = "ROYAL_MAJLIS",
    val settingsAccentHex: String = "",
    val fontStyle: String = "MODERN_SANS",
    val animatedBg: String = "ART_ROYAL_PALACE",
    val bgTintHex: String = "",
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
        "BUTTON" to "الأزرار التفاعلية",
        "SETTINGS" to "قوالب الإعدادات",
        "BG" to "الخلفيات المصوّرة",
        "HOME" to "الصفحة الرئيسية",
        "PROFILE" to "الملفات الشخصية",
        "QUESTION" to "بطاقات الأسئلة",
        "ROOM" to "الغرف الصوتية",
        "LOGO" to "شعارات اللعبة",
        "LOGIN" to "صفحات تسجيل الدخول",
        "RESULT" to "صفحات النتائج",
        "PALETTE" to "ألوان الهوية",
        "TRANSITION" to "الانتقالات والحركات",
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
        "3D_BEVEL" to "أزرار ألعاب 3D بارزة",
        "NEON_OUTLINE" to "أزرار نيون متوهجة",
        "PILL_GRADIENT" to "أزرار كبسولة متدرجة",
        "IOS_GLASS" to "أزرار آيفون iOS زجاجية",
        "ESPORTS_SHARP" to "أزرار بطولات حادة",
        "SOFT_FLAT" to "أزرار مسطحة هادئة"
    )

    val settingsStyles = listOf(
        "IOS_GROUPED" to "إعدادات iOS مجمّعة",
        "CYBER_CONSOLE" to "إعدادات سايبر كونسول",
        "ROYAL_MAJLIS" to "إعدادات ملكية فاخرة",
        "GLASS_FROST" to "إعدادات زجاجية شفافة",
        "ESPORTS_TACTICAL" to "إعدادات بطولات احترافية"
    )

    val questionStyles = listOf(
        "MILLIONAIRE_STAGE" to "منصة المليون",
        "CLASSIC_3D" to "بطاقة 3D ملكية",
        "NEON_BORDER" to "إطار نيون سايبر",
        "ESPORTS_HUD" to "واجهة بطولات",
        "IOS_GLASS" to "بطاقة iOS زجاجية",
        "ROYAL_FRAME" to "إطار ذهبي فاخر",
        "GRADIENT_POP" to "تدرج شبابي حديث",
        "MINIMAL_CARD" to "بسيط فائق الوضوح"
    )

    val profileStyles = listOf(
        "ROYAL_BANNER" to "بانر ملكي فاخر",
        "GOLD_VIP" to "بطاقة VIP الذهبية",
        "ESPORTS_CARD" to "بطاقة محترف Esports",
        "NEON_GAMER" to "نيون اللاعبين",
        "IOS_CONTACT" to "ملف iOS العصري",
        "GLASS_HERO" to "زجاج شفاف فخم",
        "MINIMAL_PRO" to "احترافي هادئ",
        "COMPACT_CLEAN" to "مدمج وسريع"
    )

    val roomStyles = listOf(
        "LUDO_ROYAL" to "الساحة الملكية 3D",
        "ESPORTS_LOBBY" to "لوبي البطولات",
        "NEON_ARENA" to "ساحة النيون الحية",
        "MAJLIS_GOLD" to "المجلس الذهبي",
        "IOS_SHEET" to "غرف بنظام iOS",
        "CYBER_DOCK" to "محطة صوتية سايبر",
        "GLASS_LOUNGE" to "صالة زجاجية",
        "CLEAN_MODERN" to "حديث ومرتب"
    )

    val homeStyles = listOf(
        "ROYAL_GRID" to "شبكة 3D الملكية",
        "ESPORTS_DECK" to "لوحة البطولات",
        "IOS_CLEAN" to "واجهة iOS المرتبة",
        "LUXURY_GOLD" to "فخامة القصر الذهبي",
        "GLASS_CARDS" to "بطاقات زجاجية",
        "COMPACT_FAST" to "مدمج فائق السرعة",
        "CYBER_HUB" to "مركز سايبر نيون",
        "COSMIC_STAGE" to "منصة المجرة"
    )

    val loginStyles = listOf(
        "ROYAL_ENTRANCE" to "بوابة القصر الملكي",
        "CYBER_PORTAL" to "بوابة سايبر المستقبل",
        "IOS_MINIMAL" to "تسجيل دخول iOS",
        "ESPORTS_GATE" to "مدخل حلبة البطولات",
        "COSMIC_WELCOME" to "ترحيب المجرة",
        "GOLD_VIP" to "بوابة VIP الذهبية"
    )

    val resultStyles = listOf(
        "TROPHY_GOLD" to "منصة الكأس الذهبي",
        "ESPORTS_PODIUM" to "منصة البطولات",
        "NEON_VICTORY" to "احتفال نيون متوهج",
        "IOS_CLEAN" to "نتائج iOS نظيفة",
        "ROYAL_CROWN" to "تتويج التاج الملكي",
        "MINIMAL_SCORE" to "ملخص نقاط احترافي"
    )

    val transitionStyles = listOf(
        "SMOOTH_SLIDE" to "انزلاق ألعاب سلس 60fps",
        "IOS_SPRING" to "حركة آيفون iOS الانسيابية",
        "ZOOM_FADE" to "تكبير وتلاشي سينمائي",
        "VERTICAL_RISE" to "صعود ناعم للبطاقات",
        "CROSSFADE_PURE" to "تلاشي فوري هادئ",
        "INSTANT_FAST" to "انتقال فوري 0ms (الأسرع)"
    )

    val logoStyles = listOf(
        "ROYAL_GOLD_RING" to "إطار التاج الذهبي",
        "NEON_HEX_GLOW" to "إطار سايبر نيون",
        "IOS_SQUIRCLE" to "مربع مستدير iOS",
        "ESPORTS_SHIELD" to "درع البطولات الناري",
        "EMERALD_CREST" to "شعار الزمرد الملكي",
        "MINIMAL_CLEAN" to "إطار أبيض أنيق"
    )

    val fontStyles = listOf(
        "IOS_SF_CLEAN" to "خط iOS النظيف (SF Style)",
        "MODERN_SANS" to "خط عصري ناعم (Modern)",
        "ROYAL_SERIF" to "خط ملكي كلاسيكي (Serif)",
        "BOLD_GAMING" to "خط ألعاب قوي وعريض",
        "COMPACT_TECH" to "خط تقني دقيق (Mono)",
        "ELEGANT_THIN" to "خط أنيق وخفيف"
    )

    val animatedBgs = listOf(
        "ART_CYBER" to "سايبر هولوجرام",
        "ART_SPACE" to "المجرة والكواكب",
        "ART_ROYAL_PALACE" to "القصر الملكي",
        "ART_GOLDEN_ARENA" to "حلبة البطولات",
        "ART_NEON_CITY" to "مدينة النيون",
        "ART_CRIMSON_DUEL" to "مواجهة النار والجليد",
        "ART_ARCTIC_GLASS" to "القطب الزجاجي",
        "ART_DUEL_SWORDS" to "سيوف التحدي"
    )

    // 8 Real Pre-Packaged High-Res 3D Adaptive Android Home-Screen Launcher Icons (@mipmap/ic_alias_*)
    val launcherIcons = listOf(
        Triple("ROYAL_CROWN", "التاج الذهبي 3D", "تحدّي العقول"),
        Triple("ANON_CODER", "المبرمج المجهول 3D", "تحدّي العقول"),
        Triple("CYBER_NEON", "سايبر نيون 3D", "تحدّي العقول"),
        Triple("ESPORTS_FIRE", "بطولات Esports 3D", "تحدّي العقول"),
        Triple("EMERALD_PRO", "الزمرد الملكي 3D", "تحدّي العقول"),
        Triple("IOS_MINIMAL", "آيفون iOS الياقوتي 3D", "تحدّي العقول"),
        Triple("OBSIDIAN_VIP", "VIP الذهبي الأسود 3D", "تحدّي العقول"),
        Triple("COSMIC_MIND", "المجرة الكونية 3D", "تحدّي العقول")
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

    fun parseHexColor(hex: String?, fallback: Color): Color {
        if (hex.isNullOrBlank()) return fallback
        return runCatching {
            val clean = hex.trim().removePrefix("#")
            val v = when (clean.length) {
                6 -> ("FF$clean").toLong(16)
                8 -> clean.toLong(16)
                else -> return@runCatching fallback
            }
            Color(v)
        }.getOrDefault(fallback)
    }

    /** Exact count of distinct real visual templates in BuiltInTemplatesCache: 520 */
    fun realBuiltInTemplateCount(): Int = 520

    fun templateByNumber(num: Int): DesignThemeConfig {
        val n = num.coerceIn(1, 5000)
        return when (n) {
            1 -> DesignThemeConfig(1, "IOS_IPHONE", "IOS_GLASS", "IOS_CONTACT", "IOS_SHEET", "IOS_CLEAN", "IOS_GLASS", "#0A84FF", "IOS_GROUPED", "#0A84FF", "IOS_SF_CLEAN", "ART_ARCTIC_GLASS", "", "IOS_MINIMAL", "IOS_MINIMAL", "IOS_CLEAN", "IOS_SPRING", "IOS_SQUIRCLE", 20.dp, true)
            2 -> DesignThemeConfig(2, "ROYAL_3D", "CLASSIC_3D", "ROYAL_BANNER", "LUDO_ROYAL", "ROYAL_GRID", "3D_BEVEL", "#F59E0B", "ROYAL_MAJLIS", "#F59E0B", "MODERN_SANS", "ART_ROYAL_PALACE", "", "ROYAL_CROWN", "ROYAL_ENTRANCE", "TROPHY_GOLD", "SMOOTH_SLIDE", "ROYAL_GOLD_RING", 24.dp, false)
            3 -> DesignThemeConfig(3, "ESPORTS_PRO", "ESPORTS_HUD", "ESPORTS_CARD", "ESPORTS_LOBBY", "ESPORTS_DECK", "ESPORTS_SHARP", "#F43F5E", "ESPORTS_TACTICAL", "#F43F5E", "BOLD_GAMING", "ART_CRIMSON_DUEL", "", "ESPORTS_FIRE", "ESPORTS_GATE", "ESPORTS_PODIUM", "ZOOM_FADE", "ESPORTS_SHIELD", 18.dp, false)
            4 -> DesignThemeConfig(4, "CYBER_VIOLET", "NEON_BORDER", "NEON_GAMER", "CYBER_DOCK", "GLASS_CARDS", "NEON_OUTLINE", "#22D3EE", "CYBER_CONSOLE", "#22D3EE", "COMPACT_TECH", "ART_CYBER", "", "CYBER_NEON", "CYBER_PORTAL", "NEON_VICTORY", "SMOOTH_SLIDE", "NEON_HEX_GLOW", 20.dp, false)
            5 -> DesignThemeConfig(5, "GOLD_MAJLIS", "ROYAL_FRAME", "GOLD_VIP", "MAJLIS_GOLD", "LUXURY_GOLD", "PILL_GRADIENT", "#10B981", "ROYAL_MAJLIS", "#10B981", "ROYAL_SERIF", "ART_GOLDEN_ARENA", "", "EMERALD_PRO", "GOLD_VIP", "ROYAL_CROWN", "VERTICAL_RISE", "EMERALD_CREST", 24.dp, false)
            else -> {
                val p = palettes[(n - 1) % palettes.size]
                val q = questionStyles[((n * 3) + 1) % questionStyles.size].first
                val pr = profileStyles[((n * 5) + 2) % profileStyles.size].first
                val rm = roomStyles[((n * 7) + 3) % roomStyles.size].first
                val hm = homeStyles[((n * 11) + 4) % homeStyles.size].first
                val bt = buttonStyles[((n * 5) + 1) % buttonStyles.size].first
                val st = settingsStyles[((n * 3) + 2) % settingsStyles.size].first
                val fn = fontStyles[((n * 13) + 5) % fontStyles.size].first
                val bg = animatedBgs[(n * 2) % animatedBgs.size].first
                val ic = launcherIcons[n % launcherIcons.size].first
                val lg = loginStyles[(n * 3) % loginStyles.size].first
                val rs = resultStyles[(n * 7) % resultStyles.size].first
                val tr = transitionStyles[n % transitionStyles.size].first
                val ls = logoStyles[(n * 2) % logoStyles.size].first
                val isIos = p.first == "IOS_IPHONE" || hm == "IOS_CLEAN"
                DesignThemeConfig(
                    templateNumber = n,
                    paletteKey = p.first,
                    questionStyle = q,
                    profileStyle = pr,
                    roomStyle = rm,
                    homeStyle = hm,
                    buttonStyle = bt,
                    buttonAccentHex = "",
                    settingsStyle = st,
                    settingsAccentHex = "",
                    fontStyle = fn,
                    animatedBg = bg,
                    bgTintHex = "",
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
            buttonAccentHex = cfg["buttonAccentHex"].orEmpty(),
            settingsStyle = cfg["settingsStyle"]?.takeIf { it.isNotBlank() } ?: base.settingsStyle,
            settingsAccentHex = cfg["settingsAccentHex"].orEmpty(),
            fontStyle = cfg["fontStyle"]?.takeIf { it.isNotBlank() } ?: base.fontStyle,
            animatedBg = cfg["animatedBg"]?.takeIf { it.isNotBlank() } ?: base.animatedBg,
            bgTintHex = cfg["bgTintHex"].orEmpty(),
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

    fun arabicCategoryName(catId: String?): String = when (catId?.lowercase()) {
        "football", "sports_football" -> "كرة القدم"
        "world_sports" -> "الرياضة العالمية"
        "religious_islamic" -> "الدين"
        "philosophy_deep" -> "الفلسفة"
        "psychology" -> "علم النفس"
        "personal_life" -> "الأسئلة الشخصية"
        "open_ended" -> "الأسئلة الحرة"
        "general_culture" -> "الثقافة العامة"
        "history", "history_geo" -> "التاريخ"
        "geography" -> "الجغرافيا"
        "science", "science_tech" -> "العلوم"
        "technology" -> "التكنولوجيا"
        "logic_puzzles" -> "الذكاء والألغاز"
        "mathematics" -> "الرياضيات"
        "literature" -> "الأدب"
        "art" -> "الفن"
        "historical_figures" -> "الشخصيات التاريخية"
        "countries_peoples" -> "الدول والشعوب"
        "social_questions", "embarrassing_debate" -> "الأسئلة الاجتماعية"
        "critical_thinking" -> "التفكير والتحليل"
        "domino" -> "الدومنة"
        "ludo" -> "اللودو"
        "billiards" -> "البليارد"
        else -> "الثقافة العامة"
    }

    fun arabicDifficultyName(diff: String?): String = when (diff?.lowercase()) {
        "very_easy" -> "سهل جداً"
        "easy" -> "سهل"
        "medium" -> "متوسط"
        "hard" -> "صعب"
        "very_hard" -> "صعب جداً"
        "genius" -> "مستوى العباقرة"
        else -> "متوسط"
    }
}
