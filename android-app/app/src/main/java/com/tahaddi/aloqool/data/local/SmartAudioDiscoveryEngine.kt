package com.tahaddi.aloqool.data.local

import java.util.Collections

enum class AudioQueryIntent(val labelAr: String) {
    RADOOD_ARTIST("رادود حسيني"),
    LATMIYA("لطمية حسينية"),
    RADDA("ردّة حسينية"),
    QASIDA("قصيدة حسينية"),
    IRAQI_SONG("أغنية عراقية"),
    ARABIC_SONG("أغنية عربية"),
    GULF_SONG("أغنية خليجية"),
    GLOBAL_SONG("أغنية عالمية"),
    SAD_MUSIC("موسيقى حزينة"),
    CALM_MUSIC("موسيقى هادئة"),
    SOUNDTRACK("موسيقى تصويرية"),
    NASHEED("أنشودة دينية"),
    ARTIST("فنان / مطرب"),
    ALBUM("ألبوم / إصدار"),
    GENERAL("بحث صوتي عام")
}

data class KnownAudioEntity(
    val canonicalAr: String,
    val canonicalEn: String,
    val categoryId: String,
    val isRadood: Boolean,
    val aliases: List<String>
)

data class ParsedAudioQuery(
    val rawQuery: String,
    val normalized: String,
    val significantTokens: List<String>,
    val stemTokens: List<String>,
    val intent: AudioQueryIntent,
    val matchedEntity: KnownAudioEntity?,
    val targetCategoryHint: String?,
    val isCategoryBrowseQuery: Boolean
)

data class AudioMatchEvaluation(
    val accepted: Boolean,
    val score: Int,
    val matchType: String // EXACT_PHRASE, ENTITY_EXACT, ALL_TOKENS, CATEGORY_EXACT, REJECTED
)

data class AudioDiscoveryResult(
    val tracks: List<LicensedAudioTrack>,
    val query: String,
    val detectedIntentLabel: String,
    val detectedCategory: String?,
    val totalScanned: Int,
    val totalRejected: Int,
    val fromCache: Boolean,
    val emptyMessage: String? = null,
    val fullStreamCount: Int = tracks.count { it.streamAvailability == StreamAvailability.FULL_STREAM && !it.isPreview },
    val previewOnlyCount: Int = tracks.count { it.streamAvailability == StreamAvailability.PREVIEW_ONLY || it.isPreview },
    val upgradedFromPreviewCount: Int = 0,
    val contributingSources: List<String> = tracks.map { it.sourceName }.distinct()
)

/**
 * SMART AUDIO DISCOVERY ENGINE (v14.0.0 — Full-Track Streaming Edition):
 * - Zero false positives: strict Arabic normalization + entity lock + phrase/token scoring gate.
 * - Zero raw/noise/test audio: metadata hygiene + live binary audio header verification.
 * - Zero category mixing: 15 distinct non-mixed categories with content-based classification.
 * - Delegates multi-source parallel search, preview-to-full auto-upgrade, and fault tolerance
 *   to `AudioProviderManager`.
 */
object SmartAudioDiscoveryEngine {

    const val EMPTY_SEARCH_MESSAGE_AR =
        "لم نعثر على نتائج مطابقة لبحثك، جرّب كتابة اسم الأغنية أو الفنان بطريقة أخرى"

    private const val MIN_ACCEPTANCE_SCORE = 62
    private const val CACHE_TTL_MS = 10 * 60 * 1000L
    private const val CACHE_MAX_ENTRIES = 64

    /**
     * Exact 15 distinct non-mixed audio categories required by the platform specification.
     */
    val AUDIO_CATEGORIES_15: List<Pair<String, String>> = listOf(
        "iraqi" to "الأغاني العراقية",
        "arabic" to "الأغاني العربية",
        "gulf" to "الأغاني الخليجية",
        "global" to "الأغاني العالمية",
        "sad" to "الموسيقى الحزينة",
        "calm" to "الموسيقى الهادئة",
        "soundtrack" to "الموسيقى التصويرية",
        "latmiyat" to "اللطميات الحسينية",
        "raddat" to "الردات الحسينية",
        "qasaid" to "القصائد الحسينية",
        "rawadeed" to "الرواديد",
        "nasheed" to "الأناشيد الدينية",
        "artists" to "الفنانين والمطربين",
        "albums" to "الألبومات والإصدارات",
        "other" to "المقاطع الصوتية الأخرى"
    )

    val CATEGORY_LABEL_MAP: Map<String, String> = AUDIO_CATEGORIES_15.toMap()

    /**
     * Curated Arabic <-> English entity table for Iraqi/Hussaini Rawadeed, Iraqi/Arabic/Gulf Singers,
     * and Nasheed vocalists to support spelling variants & dedicated Artist/Radood Profile Pages
     * while enforcing strict entity matching so zero unrelated artists leak into results!
     */
    val KNOWN_ENTITIES: List<KnownAudioEntity> = listOf(
        // Hussaini Rawadeed
        KnownAudioEntity("باسم الكربلائي", "Basim Karbalaei", "latmiyat", true, listOf("باسم الكربلائي", "باسم كربلائي", "الحاج باسم الكربلائي", "الملا باسم الكربلائي", "basim karbalaei", "bassem karbalaei", "basim al karbalaei")),
        KnownAudioEntity("مرتضى حرب", "Murtada Harb", "latmiyat", true, listOf("مرتضى حرب", "مرتضي حرب", "مرتظى حرب", "murtada harb", "murtadha harb", "mortada harb")),
        KnownAudioEntity("محمد الحلفي", "Mohammed Al Halfi", "latmiyat", true, listOf("محمد الحلفي", "محمد حلفي", "mohammed al halfi", "muhammad al halfi", "mohamed al halfi")),
        KnownAudioEntity("سيد فاقد الموسوي", "Sayed Faqed Al Mousawi", "latmiyat", true, listOf("سيد فاقد الموسوي", "سيد فاقد", "فاقد الموسوي", "السيد فاقد الموسوي", "sayed faqed", "faqed al mousawi")),
        KnownAudioEntity("مسلم الوائلي", "Muslim Al Waeli", "latmiyat", true, listOf("مسلم الوائلي", "مسلم وائلي", "muslim al waeli", "moslem al waeli")),
        KnownAudioEntity("حسين الأكرف", "Hussain Al Akraf", "latmiyat", true, listOf("حسين الأكرف", "حسين الاكرف", "الشيخ حسين الاكرف", "الشيخ حسين الأكرف", "hussain al akraf", "hussein al akraf")),
        KnownAudioEntity("قحطان البديري", "Qahtan Al Budairi", "latmiyat", true, listOf("قحطان البديري", "قحطان بديري", "qahtan al budairi")),
        KnownAudioEntity("حمزة الصغير", "Hamza Al Saghir", "latmiyat", true, listOf("حمزة الصغير", "حمزه الصغير", "الملا حمزة الصغير", "hamza al saghir")),
        KnownAudioEntity("محمد باقر الخاقاني", "Mohammed Baqir Al Khaqani", "latmiyat", true, listOf("محمد باقر الخاقاني", "محمد باقر خاقاني", "باقر الخاقاني", "al khaqani")),
        KnownAudioEntity("محمد بوجبارة", "Mohammed Bujbara", "latmiyat", true, listOf("محمد بوجبارة", "محمد بوجباره", "بوجبارة", "بوجباره")),
        KnownAudioEntity("حيدر البياتي", "Haider Al Bayati", "latmiyat", true, listOf("حيدر البياتي", "حيدر بياتي", "haider al bayati")),
        KnownAudioEntity("أحمد الساعدي", "Ahmed Al Saadi", "latmiyat", true, listOf("أحمد الساعدي", "احمد الساعدي", "ahmed al saadi")),
        KnownAudioEntity("عمار الكناني", "Ammar Al Kinani", "latmiyat", true, listOf("عمار الكناني", "عمار كناني", "ammar al kinani")),
        KnownAudioEntity("مهدي العبودي", "Mahdi Al Aboudi", "latmiyat", true, listOf("مهدي العبودي", "مهدي عبودي", "mahdi al aboudi")),
        KnownAudioEntity("خضر عباس", "Khader Abbas", "latmiyat", true, listOf("خضر عباس", "khader abbas")),
        KnownAudioEntity("مصطفى النائب", "Mustafa Al Naeb", "latmiyat", true, listOf("مصطفى النائب", "مصطفي النايب", "mustafa al naeb")),
        KnownAudioEntity("نزار القطري", "Nizar Al Qatari", "latmiyat", true, listOf("نزار القطري", "نزار قطري", "nizar al qatari")),
        KnownAudioEntity("مرتضى السندي", "Murtada Al Sindi", "latmiyat", true, listOf("مرتضى السندي", "مرتضي السندي", "السيد مرتضى السندي")),
        // Iraqi Singers
        KnownAudioEntity("كاظم الساهر", "Kadim Al Sahir", "iraqi", false, listOf("كاظم الساهر", "كاظم ساهر", "القيصر كاظم الساهر", "kadim al sahir", "kazem el saher", "kadim alsahir")),
        KnownAudioEntity("حاتم العراقي", "Hatem Al Iraqi", "iraqi", false, listOf("حاتم العراقي", "حاتم عراقي", "hatem al iraqi", "hatim al iraqi", "hatimaliraqi")),
        KnownAudioEntity("ماجد المهندس", "Majid Al Mohandis", "iraqi", false, listOf("ماجد المهندس", "ماجد مهندس", "majid al mohandis", "majid almoha")),
        KnownAudioEntity("حسام الرسام", "Hussam Al Rassam", "iraqi", false, listOf("حسام الرسام", "حسام رسام", "hussam al rassam", "hussamalrassam")),
        KnownAudioEntity("سيف نبيل", "Saif Nabeel", "iraqi", false, listOf("سيف نبيل", "saif nabeel")),
        KnownAudioEntity("محمود التركي", "Mahmoud Al Turky", "iraqi", false, listOf("محمود التركي", "محمود تركي", "mahmoud al turky", "mahmoud alturkey")),
        KnownAudioEntity("نور الزين", "Noor Al Zain", "iraqi", false, listOf("نور الزين", "نور زين", "noor al zain")),
        KnownAudioEntity("رحمة رياض", "Rahma Riad", "iraqi", false, listOf("رحمة رياض", "رحمه رياض", "rahma riad")),
        KnownAudioEntity("ناظم الغزالي", "Nazem Al Ghazali", "iraqi", false, listOf("ناظم الغزالي", "ناظم غزالي", "nazem al ghazali", "nazem elghazali")),
        KnownAudioEntity("ياس خضر", "Yas Khidr", "iraqi", false, listOf("ياس خضر", "yas khidr")),
        KnownAudioEntity("سعدون جابر", "Saadon Jaber", "iraqi", false, listOf("سعدون جابر", "saadon jaber", "saadon gaber")),
        KnownAudioEntity("محمد عبدالجبار", "Mohammed Abduljabbar", "iraqi", false, listOf("محمد عبدالجبار", "محمد عبد الجبار")),
        KnownAudioEntity("نصرت البدر", "Nasrat Al Bader", "iraqi", false, listOf("نصرت البدر", "nasrat al bader")),
        KnownAudioEntity("إسراء الأصيل", "Esraa Al Aseel", "iraqi", false, listOf("إسراء الأصيل", "اسراء الاصيل", "esraa al aseel")),
        KnownAudioEntity("إلهام المدفعي", "Ilham Al Madfai", "iraqi", false, listOf("الهام المدفعي", "إلهام المدفعي", "ilham al madfai")),
        KnownAudioEntity("هيثم يوسف", "Haitham Yousif", "iraqi", false, listOf("هيثم يوسف", "haitham yousif")),
        KnownAudioEntity("أصيل هميم", "Aseel Hameem", "iraqi", false, listOf("أصيل هميم", "اصيل هميم", "aseel hameem")),
        // Arabic Singers
        KnownAudioEntity("فيروز", "Fairuz", "arabic", false, listOf("فيروز", "السيدة فيروز", "fairuz", "fayrouz", "feyrouz")),
        KnownAudioEntity("أم كلثوم", "Umm Kulthum", "arabic", false, listOf("أم كلثوم", "ام كلثوم", "umm kulthum", "om kalthoum", "oumkolsoum")),
        KnownAudioEntity("عبدالحليم حافظ", "Abdel Halim Hafez", "arabic", false, listOf("عبدالحليم حافظ", "عبد الحليم حافظ", "abdel halim hafez", "abdel halim")),
        KnownAudioEntity("عمرو دياب", "Amr Diab", "arabic", false, listOf("عمرو دياب", "amr diab", "amrdiab")),
        KnownAudioEntity("تامر حسني", "Tamer Hosny", "arabic", false, listOf("تامر حسني", "tamer hosny")),
        KnownAudioEntity("شيرين عبدالوهاب", "Sherine", "arabic", false, listOf("شيرين", "شيرين عبدالوهاب", "شيرين عبد الوهاب", "sherine")),
        KnownAudioEntity("حمزة نمرة", "Hamza Namira", "arabic", false, listOf("حمزة نمرة", "حمزه نمره", "hamza namira")),
        KnownAudioEntity("أصالة نصري", "Assala", "arabic", false, listOf("أصالة", "اصالة", "أصالة نصري", "assala")),
        KnownAudioEntity("فريد الأطرش", "Farid Al Atrash", "arabic", false, listOf("فريد الأطرش", "فريد الاطرش", "farid al atrash")),
        // Gulf Singers
        KnownAudioEntity("محمد عبده", "Mohammed Abdu", "gulf", false, listOf("محمد عبده", "mohammed abdu")),
        KnownAudioEntity("راشد الماجد", "Rashed Al Majid", "gulf", false, listOf("راشد الماجد", "راشد ماجد", "rashed al majid")),
        KnownAudioEntity("عبدالمجيد عبدالله", "Abdul Majeed Abdullah", "gulf", false, listOf("عبدالمجيد عبدالله", "عبد المجيد عبد الله", "abdul majeed abdullah")),
        KnownAudioEntity("حسين الجسمي", "Hussain Al Jassmi", "gulf", false, listOf("حسين الجسمي", "حسين جسمي", "hussain al jassmi")),
        KnownAudioEntity("أبو بكر سالم", "Abu Bakr Salem", "gulf", false, listOf("أبو بكر سالم", "ابو بكر سالم", "abu bakr salem")),
        // Nasheed Vocalists
        KnownAudioEntity("ماهر زين", "Maher Zain", "nasheed", false, listOf("ماهر زين", "maher zain")),
        KnownAudioEntity("مشاري العفاسي", "Mishary Alafasy", "nasheed", false, listOf("مشاري العفاسي", "العفاسي", "مشاري راشد العفاسي", "mishary alafasy")),
        KnownAudioEntity("سامي يوسف", "Sami Yusuf", "nasheed", false, listOf("سامي يوسف", "sami yusuf"))
    )

    private val STOP_WORDS = setOf(
        "يا", "في", "من", "على", "علي", "عن", "مع", "الى", "الي", "إلى", "هو", "هي", "هذا", "هذه",
        "ان", "إن", "لا", "ما", "لو", "او", "أو", "كل", "بعد", "قبل", "بين", "عند", "كان", "ال",
        "the", "and", "for", "with", "from", "this", "that", "feat", "ft", "official", "audio",
        "music", "song", "songs", "track", "mp3", "m4a", "ogg", "hd", "hq", "kbps", "128k",
        "160k", "192k", "320k", "new", "full", "version", "original", "clip", "video", "حصري",
        "جديد", "كامل", "كاملة", "صوت", "مقطع", "مقاطع"
    )

    private val CATEGORY_BROWSE_TRIGGERS: Map<String, List<String>> = mapOf(
        "latmiyat" to listOf("لطميه", "لطميات", "محرم", "عاشوراء", "عاشورا", "الاربعين", "اربعين", "حسينيه", "فاطميه"),
        "raddat" to listOf("رده", "ردات", "شوره", "هوسه", "ردات حسينيه", "رده حسينيه"),
        "qasaid" to listOf("قصيده", "قصائد", "قصايد", "مجلس حسيني", "نعي", "مرثيه"),
        "rawadeed" to listOf("رادود", "رواديد", "الرواديد", "ملا"),
        "iraqi" to listOf("اغاني عراقيه", "اغنيه عراقيه", "عراقي", "عراقيه", "موال عراقي", "حفلات عراقيه"),
        "arabic" to listOf("اغاني عربيه", "اغنيه عربيه", "طرب عربي", "عربي"),
        "gulf" to listOf("اغاني خليجيه", "اغنيه خليجيه", "خليجي", "خليجيه", "طرب خليجي"),
        "global" to listOf("اغاني عالميه", "اغاني اجنبيه", "اجنبي", "global", "english", "international"),
        "sad" to listOf("موسيقي حزينه", "حزين", "حزينه", "مؤثره", "موثره", "sad", "melancholy", "emotional", "sorrow"),
        "calm" to listOf("موسيقي هاديه", "هادي", "هاديه", "استرخاء", "تركيز", "نوم", "بيانو", "تريح الاعصاب", "calm", "relaxing", "ambient", "sleep", "piano", "chill", "lofi"),
        "soundtrack" to listOf("موسيقي تصويريه", "تصويريه", "سينماييه", "ملحمي", "soundtrack", "cinematic", "epic", "orchestral", "score"),
        "nasheed" to listOf("اناشيد", "انشوده", "نشيد", "اسلاميه", "دينيه", "nasheed", "islamic"),
        "albums" to listOf("البوم", "البومات", "اصدار", "اصدارات", "album")
    )

    private data class CacheEntry(
        val result: AudioDiscoveryResult,
        val storedAtMs: Long
    )

    private val searchCache: MutableMap<String, CacheEntry> = Collections.synchronizedMap(
        object : LinkedHashMap<String, CacheEntry>(CACHE_MAX_ENTRIES + 1, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean {
                return size > CACHE_MAX_ENTRIES
            }
        }
    )

    fun clearCache() {
        searchCache.clear()
    }

    /**
     * Repairs common Windows-1256 Arabic ID3v1 tag mojibake (e.g. `ÃÍÇÏíË` -> `أحاديث`, `ÔãÓ` -> `شمس`)
     * found in legacy MP3 metadata on Internet Archive!
     */
    fun repairArabicMojibake(raw: String): String {
        val clean = raw.trim()
        if (clean.isBlank()) return ""
        val hasRealArabic = clean.any { it in '\u0600'..'\u06FF' }
        if (hasRealArabic) return clean
        val latinExtCount = clean.count { it in '\u00C0'..'\u00FF' }
        if (latinExtCount < 2) return clean
        return runCatching {
            val bytes = clean.toByteArray(Charsets.ISO_8859_1)
            val decoded = String(bytes, java.nio.charset.Charset.forName("windows-1256")).trim()
            val decodedArabicCount = decoded.count { it in '\u0600'..'\u06FF' }
            if (decodedArabicCount >= 2) decoded else clean
        }.getOrDefault(clean)
    }

    /**
     * Smart Arabic & Latin normalizer:
     * - Removes Arabic diacritics (tashkeel), tatweel, punctuation, brackets, and emojis.
     * - Unifies `أ/إ/آ/ٱ -> ا`, `ة -> ه`, `ى/ئ -> ي`, `ؤ -> و`, `ی -> ي`, `ک/گ -> ك`.
     */
    fun normalizeArabic(input: String): String {
        if (input.isBlank()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u064B'..'\u065F', '\u0670', '\u0640' -> continue // diacritics & tatweel
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ة' -> sb.append('ه')
                'ى', 'ئ', 'ی' -> sb.append('ي')
                'ؤ' -> sb.append('و')
                'ک', 'گ' -> sb.append('ك')
                'پ' -> sb.append('ب')
                'چ' -> sb.append('ج')
                else -> {
                    if (ch.isLetterOrDigit()) {
                        sb.append(ch.lowercaseChar())
                    } else {
                        sb.append(' ')
                    }
                }
            }
        }
        return sb.toString().replace(Regex("""\s+"""), " ").trim()
    }

    /**
     * Strips Arabic definite prefix `ال` on words >= 5 chars so `الكربلائي` <-> `كربلائي`, `الحلفي` <-> `حلفي`.
     */
    fun stemArabicToken(normalizedToken: String): String {
        var t = normalizedToken
        if (t.startsWith("وال") && t.length >= 6) t = t.substring(3)
        else if (t.startsWith("بال") && t.length >= 6) t = t.substring(3)
        else if (t.startsWith("كال") && t.length >= 6) t = t.substring(3)
        else if (t.startsWith("لل") && t.length >= 5) t = t.substring(2)
        else if (t.startsWith("ال") && t.length >= 5) t = t.substring(2)
        return t
    }

    fun tokenizeSignificant(text: String): List<String> {
        val norm = normalizeArabic(text)
        if (norm.isBlank()) return emptyList()
        return norm.split(' ')
            .filter { it.length >= 2 && it !in STOP_WORDS && !it.all { c -> c.isDigit() } }
            .distinct()
    }

    fun detectKnownEntity(normalizedText: String): KnownAudioEntity? {
        if (normalizedText.isBlank()) return null
        val textStems = normalizedText.split(' ').map { stemArabicToken(it) }.joinToString(" ")
        for (entity in KNOWN_ENTITIES) {
            for (alias in entity.aliases) {
                val normAlias = normalizeArabic(alias)
                if (normAlias.length < 3) continue
                val aliasStems = normAlias.split(' ').map { stemArabicToken(it) }.joinToString(" ")
                if (containsWholePhrase(normalizedText, normAlias) || containsWholePhrase(textStems, aliasStems)) {
                    return entity
                }
            }
        }
        return null
    }

    private fun containsWholePhrase(haystack: String, needle: String): Boolean {
        if (needle.isBlank() || haystack.isBlank()) return false
        if (haystack == needle) return true
        val paddedHay = " $haystack "
        val paddedNeedle = " $needle "
        return paddedHay.contains(paddedNeedle)
    }

    /**
     * Parses user search text into a structured semantic intent + entity lock + normalized tokens.
     */
    fun analyzeQuery(rawQuery: String, selectedCategory: String = "all"): ParsedAudioQuery {
        val norm = normalizeArabic(rawQuery)
        val sigTokens = tokenizeSignificant(rawQuery)
        val stemTokens = sigTokens.map { stemArabicToken(it) }.distinct()
        val matchedEntity = detectKnownEntity(norm)

        val hasLatmiyaWord = norm.contains("لطمي") || norm.contains("محرم") || norm.contains("عاشور") || norm.contains("الاربعين") || norm.contains("اربعين") || norm.contains("فاطمي")
        val hasRaddaWord = norm.contains("رده") || norm.contains("ردات") || norm.contains("شوره") || norm.contains("هوسه")
        val hasQasidaWord = norm.contains("قصيد") || norm.contains("قصايد") || norm.contains("مجلس") || norm.contains("نعي")
        val hasRadoodWord = norm.contains("رادود") || norm.contains("رواديد")
        val hasAlbumWord = norm.contains("البوم") || norm.contains("اصدار") || norm.contains("album")
        val hasSadWord = norm.contains("حزين") || norm.contains("موثر") || norm.contains("sad") || norm.contains("melancholy")
        val hasCalmWord = norm.contains("هادي") || norm.contains("استرخاء") || norm.contains("نوم") || norm.contains("تركيز") || norm.contains("calm") || norm.contains("relax") || norm.contains("ambient") || norm.contains("piano")
        val hasSoundtrackWord = norm.contains("تصويري") || norm.contains("سينماي") || norm.contains("ملحم") || norm.contains("soundtrack") || norm.contains("cinematic") || norm.contains("epic")
        val hasNasheedWord = norm.contains("اناشيد") || norm.contains("انشود") || norm.contains("نشيد") || norm.contains("nasheed")
        val hasIraqiWord = norm.contains("عراقي") || norm.contains("موال")
        val hasGulfWord = norm.contains("خليجي")
        val hasArabicWord = norm.contains("عربي") || norm.contains("طرب")
        val hasGlobalWord = norm.contains("عالمي") || norm.contains("اجنبي") || norm.contains("english")

        val intent = when {
            hasAlbumWord -> AudioQueryIntent.ALBUM
            hasRaddaWord -> AudioQueryIntent.RADDA
            hasQasidaWord -> AudioQueryIntent.QASIDA
            matchedEntity != null && matchedEntity.isRadood -> AudioQueryIntent.RADOOD_ARTIST
            hasLatmiyaWord || hasRadoodWord -> AudioQueryIntent.LATMIYA
            hasSadWord -> AudioQueryIntent.SAD_MUSIC
            hasCalmWord -> AudioQueryIntent.CALM_MUSIC
            hasSoundtrackWord -> AudioQueryIntent.SOUNDTRACK
            hasNasheedWord -> AudioQueryIntent.NASHEED
            matchedEntity != null -> when (matchedEntity.categoryId) {
                "iraqi" -> AudioQueryIntent.IRAQI_SONG
                "gulf" -> AudioQueryIntent.GULF_SONG
                "arabic" -> AudioQueryIntent.ARABIC_SONG
                "nasheed" -> AudioQueryIntent.NASHEED
                else -> AudioQueryIntent.ARTIST
            }
            hasIraqiWord -> AudioQueryIntent.IRAQI_SONG
            hasGulfWord -> AudioQueryIntent.GULF_SONG
            hasArabicWord -> AudioQueryIntent.ARABIC_SONG
            hasGlobalWord -> AudioQueryIntent.GLOBAL_SONG
            else -> AudioQueryIntent.GENERAL
        }

        val targetCatHint = when {
            selectedCategory in CATEGORY_LABEL_MAP -> selectedCategory
            intent == AudioQueryIntent.RADDA -> "raddat"
            intent == AudioQueryIntent.QASIDA -> "qasaid"
            intent == AudioQueryIntent.RADOOD_ARTIST -> "latmiyat"
            intent == AudioQueryIntent.LATMIYA -> "latmiyat"
            intent == AudioQueryIntent.SAD_MUSIC -> "sad"
            intent == AudioQueryIntent.CALM_MUSIC -> "calm"
            intent == AudioQueryIntent.SOUNDTRACK -> "soundtrack"
            intent == AudioQueryIntent.NASHEED -> "nasheed"
            intent == AudioQueryIntent.IRAQI_SONG -> "iraqi"
            intent == AudioQueryIntent.GULF_SONG -> "gulf"
            intent == AudioQueryIntent.ARABIC_SONG -> "arabic"
            intent == AudioQueryIntent.GLOBAL_SONG -> "global"
            intent == AudioQueryIntent.ALBUM -> "albums"
            else -> null
        }

        val isBrowse = matchedEntity == null && targetCatHint != null && sigTokens.size <= 3 &&
            (CATEGORY_BROWSE_TRIGGERS[targetCatHint]?.any { trig ->
                val nt = normalizeArabic(trig)
                norm == nt || norm.contains(nt)
            } == true)

        return ParsedAudioQuery(
            rawQuery = rawQuery.trim(),
            normalized = norm,
            significantTokens = sigTokens,
            stemTokens = stemTokens,
            intent = intent,
            matchedEntity = matchedEntity,
            targetCategoryHint = targetCatHint,
            isCategoryBrowseQuery = isBrowse
        )
    }

    /**
     * Accurately classifies every verified audio track into ONE of the 15 separate categories
     * based on its REAL content metadata (NEVER blindly copying the user's selected tab!).
     */
    fun classifyTrackCategory(
        title: String,
        artist: String,
        album: String = "",
        extraTags: String = "",
        fallbackHint: String? = null
    ): String {
        val combined = normalizeArabic("$title $artist $album $extraTags")
        val entity = detectKnownEntity(combined)

        // 1. Hussaini specialized categories (never mixed with pop/music!)
        if (combined.contains("رده حسين") || combined.contains("ردات حسين") || combined.contains("شوره") || combined.contains("هوسه حسين")) {
            return "raddat"
        }
        if (combined.contains("قصيده حسين") || combined.contains("قصائد حسين") || combined.contains("مجلس حسيني") || combined.contains("نعي ") || combined.contains("مرثيه")) {
            return "qasaid"
        }
        if (entity?.isRadood == true ||
            combined.contains("لطمي") ||
            combined.contains("رادود") ||
            combined.contains("عاشور") ||
            combined.contains("ليالي الفاطمي") ||
            combined.contains("محرم 14") ||
            combined.contains("استشهاد الامام") ||
            combined.contains("الامام الحسين") ||
            combined.contains("ابا الفضل") ||
            combined.contains("ام البنين")
        ) {
            return if (fallbackHint == "rawadeed") "rawadeed"
            else if (fallbackHint == "raddat" && combined.contains("رد")) "raddat"
            else if (fallbackHint == "qasaid" && combined.contains("قصيد")) "qasaid"
            else "latmiyat"
        }

        // 2. Religious Nasheed (distinct from Hussaini latmiyat)
        if (entity?.categoryId == "nasheed" ||
            combined.contains("انشود") || combined.contains("اناشيد") || combined.contains("نشيد") ||
            combined.contains("nasheed") || combined.contains("صلوات")
        ) {
            return "nasheed"
        }

        // 3. Regional Songs (Iraqi / Gulf / Arabic)
        if (entity?.categoryId == "iraqi" || combined.contains("عراقي") || combined.contains("موال عراقي") || combined.contains("بغداد")) {
            return "iraqi"
        }
        if (entity?.categoryId == "gulf" || combined.contains("خليجي") || combined.contains("سعودي") || combined.contains("كويتي") || combined.contains("اماراتي")) {
            return "gulf"
        }
        if (entity?.categoryId == "arabic" || combined.contains("عربي") || combined.contains("طرب") || combined.contains("اغنيه")) {
            return "arabic"
        }

        // 4. Instrumental / Mood categories
        if (combined.contains("حزين") || combined.contains("موثر") || combined.contains("sad") || combined.contains("melancholy") || combined.contains("heartbreak") || combined.contains("sorrow") || combined.contains("weep")) {
            return "sad"
        }
        if (combined.contains("تصويري") || combined.contains("سينماي") || combined.contains("ملحم") || combined.contains("soundtrack") || combined.contains("cinematic") || combined.contains("orchestral") || combined.contains("epic") || combined.contains("trailer") || combined.contains("score")) {
            return "soundtrack"
        }
        if (combined.contains("هادي") || combined.contains("استرخاء") || combined.contains("تركيز") || combined.contains("تامل") || combined.contains("تريح الاعصاب") || combined.contains("calm") || combined.contains("relax") || combined.contains("ambient") || combined.contains("sleep") || combined.contains("meditation") || combined.contains("lofi") || combined.contains("lo fi") || combined.contains("nocturne") || combined.contains("piano")) {
            return "calm"
        }

        // 5. Album / Artist / Global / Other
        if (fallbackHint == "albums" && album.isNotBlank()) return "albums"
        if (fallbackHint == "artists" && artist.isNotBlank()) return "artists"
        val hasLatinLetters = title.count { it in 'A'..'Z' || it in 'a'..'z' } >= 4
        if (hasLatinLetters) return "global"
        return fallbackHint?.takeIf { it in CATEGORY_LABEL_MAP } ?: "other"
    }

    /**
     * Strict Relevance Gate:
     * - Enforces Entity Lock when searching for a specific Radood or Singer (0 cross-artist leakage!).
     * - Prioritizes exact phrase match in title/artist/album (95..100).
     * - Requires high significant-token coverage for multi-word titles (blocks accidental single-word overlap!).
     * - Never accepts random unrelated results (e.g. Audius trending dubstep on Arabic/nonsense queries!).
     */
    fun evaluateMatch(
        parsed: ParsedAudioQuery,
        title: String,
        artist: String,
        album: String = "",
        extraTags: String = "",
        trackCategory: String = "other"
    ): AudioMatchEvaluation {
        val qNorm = parsed.normalized
        if (qNorm.length < 2) return AudioMatchEvaluation(false, 0, "REJECTED")

        val titleNorm = normalizeArabic(title)
        val artistNorm = normalizeArabic(artist)
        val albumNorm = normalizeArabic(album)
        val combinedNorm = "$titleNorm $artistNorm $albumNorm".trim()
        val combinedWithTags = "$combinedNorm ${normalizeArabic(extraTags)}".trim()

        val titleStems = titleNorm.split(' ').filter { it.isNotBlank() }.map { stemArabicToken(it) }
        val artistStems = artistNorm.split(' ').filter { it.isNotBlank() }.map { stemArabicToken(it) }
        val albumStems = albumNorm.split(' ').filter { it.isNotBlank() }.map { stemArabicToken(it) }
        val coreStemSet = (titleStems + artistStems + albumStems).toSet()
        val allStemText = (titleStems + artistStems + albumStems).joinToString(" ")

        // 1. ENTITY LOCK: If user searched for a known Radood or Singer, candidate MUST match that entity!
        val entity = parsed.matchedEntity
        if (entity != null) {
            val entityMatched = entity.aliases.any { alias ->
                val na = normalizeArabic(alias)
                val sa = na.split(' ').map { stemArabicToken(it) }.joinToString(" ")
                containsWholePhrase(combinedNorm, na) || containsWholePhrase(allStemText, sa)
            }
            if (!entityMatched) {
                return AudioMatchEvaluation(false, 0, "REJECTED")
            }
            // Check if user ALSO typed extra song/album title tokens alongside the artist name
            val entityTokenStems = entity.aliases
                .flatMap { tokenizeSignificant(it).map { tok -> stemArabicToken(tok) } }
                .toSet()
            val genericMediaQualifiers = setOf(
                "البوم", "بوم", "البومات", "اصدار", "اصدارات", "اغنيه", "اغاني",
                "لطميه", "لطميات", "قصيده", "قصائد", "قصايد", "رده", "ردات",
                "رادود", "رواديد", "فنان", "موسيقي", "album", "albums", "songs", "latmiyat"
            )
            val extraQueryStems = parsed.stemTokens.filter { it !in entityTokenStems && it !in genericMediaQualifiers }
            if (extraQueryStems.isEmpty()) {
                val inArtistOrTitle = entity.aliases.any { alias ->
                    val na = normalizeArabic(alias)
                    containsWholePhrase(artistNorm, na) || containsWholePhrase(titleNorm, na)
                }
                return AudioMatchEvaluation(
                    accepted = true,
                    score = if (inArtistOrTitle) 96 else 86,
                    matchType = "ENTITY_EXACT"
                )
            } else {
                val extraHits = extraQueryStems.count { st -> coreStemSet.any { it == st || (st.length >= 4 && it.contains(st)) } }
                val ratio = extraHits.toFloat() / extraQueryStems.size.toFloat()
                return if (ratio >= 0.6f) {
                    AudioMatchEvaluation(true, (82 + (ratio * 18).toInt()).coerceAtMost(100), "EXACT_PHRASE")
                } else if (extraHits >= 1 && extraQueryStems.size == 1) {
                    AudioMatchEvaluation(true, 88, "ENTITY_EXACT")
                } else {
                    // User asked for a specific song by that artist, don't return unrelated songs if 0 title match!
                    AudioMatchEvaluation(false, 30, "REJECTED")
                }
            }
        }

        // 2. EXACT PHRASE MATCH in title / artist / album
        val qStemPhrase = parsed.stemTokens.joinToString(" ")
        if (containsWholePhrase(titleNorm, qNorm) ||
            containsWholePhrase(artistNorm, qNorm) ||
            (albumNorm.isNotBlank() && containsWholePhrase(albumNorm, qNorm))
        ) {
            val exactBonus = if (titleNorm == qNorm || artistNorm == qNorm) 100 else 95
            return AudioMatchEvaluation(true, exactBonus, "EXACT_PHRASE")
        }
        if (qStemPhrase.length >= 4 && containsWholePhrase(allStemText, qStemPhrase)) {
            return AudioMatchEvaluation(true, 92, "EXACT_PHRASE")
        }

        // 3. CATEGORY / MOOD BROWSE QUERIES (e.g. "لطميات محرم", "موسيقى حزينة", "أغاني عراقية")
        if (parsed.isCategoryBrowseQuery && parsed.targetCategoryHint != null) {
            val catMatches = trackCategory == parsed.targetCategoryHint ||
                (parsed.targetCategoryHint == "latmiyat" && trackCategory in setOf("latmiyat", "raddat", "qasaid", "rawadeed"))
            if (!catMatches) {
                return AudioMatchEvaluation(false, 15, "REJECTED")
            }
            val tagStems = normalizeArabic(combinedWithTags).split(' ').map { stemArabicToken(it) }.toSet()
            val directHits = parsed.stemTokens.count { qSt ->
                tagStems.any { it == qSt || (qSt.length >= 4 && it.contains(qSt)) }
            }
            // Also check English/Arabic synonym match for mood/genre queries (e.g. "موسيقى حزينة" <-> "Sad Piano")
            val synonymTriggers = CATEGORY_BROWSE_TRIGGERS[parsed.targetCategoryHint].orEmpty()
            val synonymMatch = synonymTriggers.any { trig ->
                val nt = normalizeArabic(trig)
                nt.length >= 3 && containsWholePhrase(combinedWithTags, nt)
            }
            val knownEntityMatchesCategory = detectKnownEntity(combinedNorm)?.categoryId == parsed.targetCategoryHint
            return if (directHits >= 1 || synonymMatch || knownEntityMatchesCategory) {
                val sc = (76 + directHits * 7 + if (synonymMatch || knownEntityMatchesCategory) 9 else 0).coerceAtMost(94)
                AudioMatchEvaluation(true, sc, "CATEGORY_EXACT")
            } else {
                AudioMatchEvaluation(false, 25, "REJECTED")
            }
        }

        // 4. SPECIFIC MULTI-WORD OR SINGLE-WORD SONG / ALBUM / ARTIST QUERY
        val qStems = parsed.stemTokens
        if (qStems.isEmpty()) {
            return AudioMatchEvaluation(false, 0, "REJECTED")
        }

        val matchedStems = qStems.count { qSt ->
            coreStemSet.any { cSt ->
                cSt == qSt || (qSt.length >= 4 && cSt.length >= 4 && (cSt.startsWith(qSt) || qSt.startsWith(cSt)))
            }
        }
        val coverage = matchedStems.toFloat() / qStems.size.toFloat()

        val accepted = when {
            qStems.size == 1 -> matchedStems == 1 && qStems[0].length >= 3
            qStems.size == 2 -> matchedStems == 2
            else -> matchedStems >= 2 && coverage >= 0.75f
        }

        if (!accepted) {
            return AudioMatchEvaluation(false, (coverage * 45).toInt(), "REJECTED")
        }

        val score = (68 + (coverage * 24).toInt()).coerceIn(MIN_ACCEPTANCE_SCORE, 93)
        return AudioMatchEvaluation(true, score, "ALL_TOKENS")
    }

    /**
     * Cleans raw Internet Archive filenames & download-site prefixes into crisp, readable song/latmiya titles.
     */
    fun cleanAudioDisplayTitle(rawName: String, fallbackItemTitle: String): String {
        fun scrub(input: String): String = input
            .replace('_', ' ')
            .replace(Regex("""^(?:y[\s\-]*2mate\.com|y[\s\-]*2meta\.app|maxzik\.com|aghani\.club|sm-3na-com)[\s.\-_]*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^\d{1,3}[\s.\-_]+"""), "")
            .replace(Regex("""\(\s*MP\s*3[^)]*\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\[\s*\d{2,3}\s*k\s*\]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\(\s*(?:فيديو\s*كليب|حصريا|حصري|جودة\s*اصلية)[^)]*\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*[-–|]\s*YouTube\b.*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(128k|160k|192k|256k|320k|mp3|vbr|aghani\.club|maxzik\.com|y2mate\.com|official music video)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()

        var s = scrub(rawName.substringAfterLast('/').substringBeforeLast('.'))
        if (s.length < 3 || s.all { it.isDigit() }) {
            s = scrub(fallbackItemTitle.replace(Regex("""\[\s*\d+\s*\]"""), ""))
        }
        return s.take(110)
    }

    /**
     * Resolves a clean Artist/Radood name — replacing random uploader handles with the real known entity.
     */
    fun resolveCleanArtist(rawCreator: String?, title: String, itemTitle: String): String {
        val detected = detectKnownEntity(normalizeArabic("$title $itemTitle ${rawCreator.orEmpty()}"))
        if (detected != null) return detected.canonicalAr
        val clean = rawCreator?.trim().orEmpty()
        if (clean.length in 2..60 &&
            !clean.contains("@") &&
            !clean.contains("http", ignoreCase = true) &&
            !clean.contains(".com", ignoreCase = true) &&
            !clean.all { it.isDigit() }
        ) {
            return clean
        }
        return "مصدر صوتي موثّق"
    }

    /**
     * Delegates search directly to `AudioProviderManager` (parallel fault-tolerant multi-source discovery,
     * full-stream priority, automatic preview-to-full upgrade, and metadata LRU caching).
     */
    suspend fun search(
        query: String,
        selectedCategory: String = "all",
        fullTracksOnly: Boolean = true,
        cloudTracks: List<LicensedAudioTrack> = emptyList(),
        localTracks: List<LicensedAudioTrack> = LicensedAudioCatalog.curatedTracks,
        validateLiveStreams: Boolean = true
    ): AudioDiscoveryResult = AudioProviderManager.search(
        query = query,
        selectedCategory = selectedCategory,
        fullTracksOnly = fullTracksOnly,
        cloudTracks = cloudTracks,
        localTracks = localTracks,
        validateLiveStreams = validateLiveStreams
    )

    fun parseArchiveDurationMs(raw: String): Long {
        val clean = raw.trim()
        if (clean.isBlank()) return 0L
        if (clean.contains(":")) {
            val parts = clean.split(":").mapNotNull { it.toDoubleOrNull()?.toLong() }
            return when (parts.size) {
                2 -> (parts[0] * 60 + parts[1]) * 1000L
                3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000L
                else -> 0L
            }
        }
        return ((clean.toDoubleOrNull() ?: 0.0) * 1000.0).toLong().coerceAtLeast(0L)
    }

    fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) "%d:%02d:%02d".format(hours, mins, secs)
        else "%02d:%02d".format(mins, secs)
    }
}
