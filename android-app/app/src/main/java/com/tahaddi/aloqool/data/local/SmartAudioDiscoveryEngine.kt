package com.tahaddi.aloqool.data.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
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
    val emptyMessage: String? = null
)

/**
 * SMART AUDIO DISCOVERY ENGINE (v13.0.0):
 * - Zero false positives: strict Arabic normalization + entity lock + phrase/token scoring gate.
 * - Zero raw/noise/test audio: metadata hygiene + live binary audio header verification.
 * - Zero category mixing: 15 distinct non-mixed categories with content-based classification.
 * - Fast parallel multi-provider search (Owner Cloud + Internet Archive + Audius + Wikimedia Commons
 *   + strictly opt-in 30s official previews from Apple iTunes & Deezer) + 10-minute metadata LRU cache.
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
     * and Nasheed vocalists to support spelling variants (e.g. «باسم الكربلائي» <-> «باسم كربلائي» <-> «Basim Karbalaei»)
     * while enforcing strict entity matching so zero unrelated artists leak into results!
     */
    val KNOWN_ENTITIES: List<KnownAudioEntity> = listOf(
        // Hussaini Rawadeed
        KnownAudioEntity("باسم الكربلائي", "Basim Karbalaei", "latmiyat", true, listOf("باسم الكربلائي", "باسم كربلائي", "الحاج باسم الكربلائي", "الملا باسم الكربلائي", "basim karbalaei", "bassem karbalaei", "basim al karbalaei")),
        KnownAudioEntity("مرتضى حرب", "Murtada Harb", "latmiyat", true, listOf("مرتضى حرب", "مرتضي حرب", "مرتظى حرب", "murtada harb", "murtadha harb")),
        KnownAudioEntity("محمد الحلفي", "Mohammed Al Halfi", "latmiyat", true, listOf("محمد الحلفي", "محمد حلفي", "mohammed al halfi", "muhammad al halfi", "mohamed al halfi")),
        KnownAudioEntity("سيد فاقد الموسوي", "Sayed Faqed Al Mousawi", "latmiyat", true, listOf("سيد فاقد الموسوي", "سيد فاقد", "فاقد الموسوي", "السيد فاقد الموسوي", "sayed faqed", "faqed al mousawi")),
        KnownAudioEntity("مسلم الوائلي", "Muslim Al Waeli", "latmiyat", true, listOf("مسلم الوائلي", "مسلم وائلي", "muslim al waeli", "moslem al waeli")),
        KnownAudioEntity("حسين الأكرف", "Hussain Al Akraf", "latmiyat", true, listOf("حسين الأكرف", "حسين الاكرف", "الشيخ حسين الاكرف", "الشيخ حسين الأكرف", "hussain al akraf", "hussein al akraf")),
        KnownAudioEntity("قحطان البديري", "Qahtan Al Budairi", "latmiyat", true, listOf("قحطان البديري", "قحطان بديري", "qahtan al budairi")),
        KnownAudioEntity("محمد باقر الخاقاني", "Mohammed Baqir Al Khaqani", "latmiyat", true, listOf("محمد باقر الخاقاني", "محمد باقر خاقاني", "باقر الخاقاني", "al khaqani")),
        KnownAudioEntity("محمد بوجبارة", "Mohammed Bujbara", "latmiyat", true, listOf("محمد بوجبارة", "محمد بوجباره", "بوجبارة", "بوجباره")),
        KnownAudioEntity("حيدر البياتي", "Haider Al Bayati", "latmiyat", true, listOf("حيدر البياتي", "حيدر بياتي", "haider al bayati")),
        KnownAudioEntity("أحمد الساعدي", "Ahmed Al Saadi", "latmiyat", true, listOf("أحمد الساعدي", "احمد الساعدي", "ahmed al saadi")),
        KnownAudioEntity("عمار الكناني", "Ammar Al Kinani", "latmiyat", true, listOf("عمار الكناني", "عمار كناني", "ammar al kinani")),
        KnownAudioEntity("مهدي العبودي", "Mahdi Al Aboudi", "latmiyat", true, listOf("مهدي العبودي", "مهدي عبودي", "mahdi al aboudi")),
        KnownAudioEntity("خضر عباس", "Khader Abbas", "latmiyat", true, listOf("خضر عباس", "khader abbas")),
        KnownAudioEntity("نزار القطري", "Nizar Al Qatari", "latmiyat", true, listOf("نزار القطري", "نزار قطري", "nizar al qatari")),
        KnownAudioEntity("مرتضى السندي", "Murtada Al Sindi", "latmiyat", true, listOf("مرتضى السندي", "مرتضي السندي", "السيد مرتضى السندي")),
        // Iraqi Singers
        KnownAudioEntity("كاظم الساهر", "Kadim Al Sahir", "iraqi", false, listOf("كاظم الساهر", "كاظم ساهر", "القيصر كاظم الساهر", "kadim al sahir", "kazem el saher", "kadim alsahir")),
        KnownAudioEntity("ماجد المهندس", "Majid Al Mohandis", "iraqi", false, listOf("ماجد المهندس", "ماجد مهندس", "majid al mohandis", "majid almoha")),
        KnownAudioEntity("حاتم العراقي", "Hatem Al Iraqi", "iraqi", false, listOf("حاتم العراقي", "حاتم عراقي", "hatem al iraqi")),
        KnownAudioEntity("سيف نبيل", "Saif Nabeel", "iraqi", false, listOf("سيف نبيل", "saif nabeel")),
        KnownAudioEntity("رحمة رياض", "Rahma Riad", "iraqi", false, listOf("رحمة رياض", "رحمه رياض", "rahma riad")),
        KnownAudioEntity("حسام الرسام", "Hussam Al Rassam", "iraqi", false, listOf("حسام الرسام", "حسام رسام", "hussam al rassam")),
        KnownAudioEntity("محمود التركي", "Mahmoud Al Turky", "iraqi", false, listOf("محمود التركي", "محمود تركي", "mahmoud al turky")),
        KnownAudioEntity("نور الزين", "Noor Al Zain", "iraqi", false, listOf("نور الزين", "نور زين", "noor al zain")),
        KnownAudioEntity("محمد عبدالجبار", "Mohammed Abduljabbar", "iraqi", false, listOf("محمد عبدالجبار", "محمد عبد الجبار")),
        KnownAudioEntity("ناظم الغزالي", "Nazem Al Ghazali", "iraqi", false, listOf("ناظم الغزالي", "ناظم غزالي", "nazem al ghazali")),
        KnownAudioEntity("إلهام المدفعي", "Ilham Al Madfai", "iraqi", false, listOf("الهام المدفعي", "إلهام المدفعي", "ilham al madfai")),
        KnownAudioEntity("هيثم يوسف", "Haitham Yousif", "iraqi", false, listOf("هيثم يوسف", "haitham yousif")),
        KnownAudioEntity("أصيل هميم", "Aseel Hameem", "iraqi", false, listOf("أصيل هميم", "اصيل هميم", "aseel hameem")),
        // Arabic Singers
        KnownAudioEntity("عمرو دياب", "Amr Diab", "arabic", false, listOf("عمرو دياب", "amr diab")),
        KnownAudioEntity("فيروز", "Fairuz", "arabic", false, listOf("فيروز", "fairuz", "fayrouz")),
        KnownAudioEntity("أم كلثوم", "Umm Kulthum", "arabic", false, listOf("أم كلثوم", "ام كلثوم", "umm kulthum", "om kalthoum")),
        KnownAudioEntity("تامر حسني", "Tamer Hosny", "arabic", false, listOf("تامر حسني", "tamer hosny")),
        KnownAudioEntity("شيرين عبدالوهاب", "Sherine", "arabic", false, listOf("شيرين", "شيرين عبدالوهاب", "شيرين عبد الوهاب", "sherine")),
        KnownAudioEntity("حمزة نمرة", "Hamza Namira", "arabic", false, listOf("حمزة نمرة", "حمزه نمره", "hamza namira")),
        KnownAudioEntity("أصالة نصري", "Assala", "arabic", false, listOf("أصالة", "اصالة", "أصالة نصري", "assala")),
        KnownAudioEntity("عبدالحليم حافظ", "Abdel Halim Hafez", "arabic", false, listOf("عبدالحليم حافظ", "عبد الحليم حافظ", "abdel halim hafez")),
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

    private fun detectKnownEntity(normalizedText: String): KnownAudioEntity? {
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
            // Check if user ALSO typed extra song title tokens alongside the artist name
            val entityTokenStems = entity.aliases
                .flatMap { tokenizeSignificant(it).map { tok -> stemArabicToken(tok) } }
                .toSet()
            val extraQueryStems = parsed.stemTokens.filter { it !in entityTokenStems }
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
            return if (directHits >= 1 || synonymMatch) {
                val sc = (74 + directHits * 8 + if (synonymMatch) 8 else 0).coerceAtMost(94)
                AudioMatchEvaluation(true, sc, "CATEGORY_EXACT")
            } else {
                AudioMatchEvaluation(false, 25, "REJECTED")
            }
        }

        // 4. SPECIFIC MULTI-WORD OR SINGLE-WORD SONG / ALBUM / ARTIST QUERY
        val qStems = parsed.stemTokens
        if (qStems.isEmpty()) {
            // Query contained only stop words; require exact phrase (already failed above)
            return AudioMatchEvaluation(false, 0, "REJECTED")
        }

        val matchedStems = qStems.count { qSt ->
            coreStemSet.any { cSt ->
                cSt == qSt || (qSt.length >= 4 && cSt.length >= 4 && (cSt.startsWith(qSt) || qSt.startsWith(cSt)))
            }
        }
        val coverage = matchedStems.toFloat() / qStems.size.toFloat()

        // Anti-false-positive rules:
        // - If query has >= 2 significant words, require at least 2 words matched AND >= 75% coverage!
        //   (Prevents single-word accidental hits on queries like «يا يمه شلون»!)
        // - If query has 1 significant word, require exact/prefix token match of length >= 3 in title/artist/album!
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
     * Cleans raw Internet Archive filenames into clean, readable song/latmiya titles.
     */
    fun cleanAudioDisplayTitle(rawName: String, fallbackItemTitle: String): String {
        var s = rawName
            .substringAfterLast('/')
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace(Regex("""^\d{1,3}[\s.\-_]+"""), "")
            .replace(Regex("""\(\s*MP\s*3[^)]*\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\[\s*\d{2,3}\s*k\s*\]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(128k|160k|192k|256k|320k|mp3|vbr)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (s.length < 3 || s.all { it.isDigit() }) {
            s = fallbackItemTitle
                .replace(Regex("""\(\s*MP\s*3[^)]*\)""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\[\s*\d+\s*\]"""), "")
                .replace(Regex("""\s+"""), " ")
                .trim()
        }
        return s.take(110)
    }

    /**
     * Resolves a clean Artist/Radood name — replacing random uploader handles (like `"CAKRA"` or `"a"`)
     * with the real known entity when detected inside the track title or item metadata.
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
     * Main entry point for `SMART AUDIO DISCOVERY ENGINE`.
     * Runs all enabled legal sources in parallel, validates every stream & relevance score,
     * deduplicates, caches metadata (10-min TTL), and records real live telemetry.
     */
    suspend fun search(
        query: String,
        selectedCategory: String = "all",
        fullTracksOnly: Boolean = true,
        cloudTracks: List<LicensedAudioTrack> = emptyList(),
        localTracks: List<LicensedAudioTrack> = LicensedAudioCatalog.curatedTracks,
        validateLiveStreams: Boolean = true
    ): AudioDiscoveryResult = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        val parsed = analyzeQuery(cleanQuery, selectedCategory)
        if (parsed.normalized.length < 2) {
            return@withContext AudioDiscoveryResult(
                tracks = emptyList(),
                query = cleanQuery,
                detectedIntentLabel = parsed.intent.labelAr,
                detectedCategory = parsed.targetCategoryHint,
                totalScanned = 0,
                totalRejected = 0,
                fromCache = false,
                emptyMessage = EMPTY_SEARCH_MESSAGE_AR
            )
        }

        val cacheKey = "${parsed.normalized}|$selectedCategory|$fullTracksOnly|${cloudTracks.size}"
        val now = System.currentTimeMillis()
        searchCache[cacheKey]?.let { cached ->
            if (now - cached.storedAtMs < CACHE_TTL_MS) {
                return@withContext cached.result.copy(fromCache = true)
            }
        }

        var scannedTotal = 0
        var rejectedTotal = 0
        val collected = Collections.synchronizedList(mutableListOf<LicensedAudioTrack>())

        // 1. Local + Owner Cloud Library (Instant, 0ms)
        if (AudioSearchTelemetry.isSourceEnabled(AudioSourceId.OWNER_CLOUD)) {
            val t0 = System.currentTimeMillis()
            var acc = 0
            var rej = 0
            for (tr in (cloudTracks + localTracks)) {
                scannedTotal++
                if (fullTracksOnly && tr.isPreview) {
                    rej++; rejectedTotal++; continue
                }
                val hygieneErr = AudioValidationSystem.checkMetadataHygiene(
                    title = tr.title, artist = tr.artist, sourceName = tr.sourceName,
                    durationMs = tr.durationMs, isPreview = tr.isPreview
                )
                if (hygieneErr != null) {
                    AudioSearchTelemetry.recordRejection(AudioSourceId.OWNER_CLOUD, hygieneErr, tr.title)
                    rej++; rejectedTotal++; continue
                }
                val realCat = classifyTrackCategory(tr.title, tr.artist, tr.album, tr.licenseName, tr.category)
                if (selectedCategory in CATEGORY_LABEL_MAP && realCat != selectedCategory) {
                    rej++; rejectedTotal++; continue
                }
                val eval = evaluateMatch(parsed, tr.title, tr.artist, tr.album, tr.sourceName, realCat)
                if (!eval.accepted) {
                    rej++; rejectedTotal++; continue
                }
                collected.add(
                    tr.copy(
                        category = realCat,
                        relevanceScore = eval.score,
                        matchType = eval.matchType,
                        contentValidated = true,
                        qualityLabel = tr.qualityLabel.ifBlank { "MP3 • مرخّص" }
                    )
                )
                acc++
            }
            AudioSearchTelemetry.recordSourceCall(AudioSourceId.OWNER_CLOUD, System.currentTimeMillis() - t0, acc, rej)
        }

        // 2. Parallel Online Legal Providers
        coroutineScope {
            val jobs = mutableListOf(
                async {
                    if (AudioSearchTelemetry.isSourceEnabled(AudioSourceId.INTERNET_ARCHIVE)) {
                        searchInternetArchiveSmart(parsed, selectedCategory, validateLiveStreams)
                    } else ProviderBatch(emptyList(), 0, 0)
                },
                async {
                    if (AudioSearchTelemetry.isSourceEnabled(AudioSourceId.AUDIUS)) {
                        searchAudiusSmart(parsed, selectedCategory, validateLiveStreams)
                    } else ProviderBatch(emptyList(), 0, 0)
                },
                async {
                    val wikimediaHelpful = parsed.intent in setOf(
                        AudioQueryIntent.CALM_MUSIC, AudioQueryIntent.SAD_MUSIC,
                        AudioQueryIntent.SOUNDTRACK, AudioQueryIntent.GLOBAL_SONG,
                        AudioQueryIntent.GENERAL
                    ) && parsed.matchedEntity?.isRadood != true
                    if (wikimediaHelpful && AudioSearchTelemetry.isSourceEnabled(AudioSourceId.WIKIMEDIA)) {
                        searchWikimediaCommonsSmart(parsed, selectedCategory, validateLiveStreams)
                    } else ProviderBatch(emptyList(), 0, 0)
                }
            )

            // Secondary official 30s previews — strictly OPT-IN when fullTracksOnly == false!
            if (!fullTracksOnly) {
                jobs.add(async {
                    if (AudioSearchTelemetry.isSourceEnabled(AudioSourceId.ITUNES_PREVIEW)) {
                        searchItunesOfficialPreviewSmart(parsed, selectedCategory, validateLiveStreams)
                    } else ProviderBatch(emptyList(), 0, 0)
                })
                jobs.add(async {
                    if (AudioSearchTelemetry.isSourceEnabled(AudioSourceId.DEEZER_PREVIEW)) {
                        searchDeezerOfficialPreviewSmart(parsed, selectedCategory, validateLiveStreams)
                    } else ProviderBatch(emptyList(), 0, 0)
                })
            }

            val batches = jobs.awaitAll()
            for (b in batches) {
                scannedTotal += b.scanned
                rejectedTotal += b.rejected
                collected.addAll(b.tracks)
            }
        }

        // 3. Deduplicate strictly by normalized (title + artist) AND streamUrl, preserving highest quality/score
        val deduped = collected
            .sortedWith(
                compareBy<LicensedAudioTrack> { it.isPreview } // Full-length ALWAYS first
                    .thenByDescending { it.relevanceScore }
                    .thenByDescending { it.bitrateKbps }
                    .thenByDescending { it.durationMs }
            )
            .let { sorted ->
                val seenUrls = HashSet<String>()
                val seenKeys = HashSet<String>()
                val out = mutableListOf<LicensedAudioTrack>()
                for (tr in sorted) {
                    val normKey = "${normalizeArabic(tr.title)}|${normalizeArabic(tr.artist)}|${tr.isPreview}"
                    if (tr.streamUrl in seenUrls || normKey in seenKeys) {
                        rejectedTotal++
                        continue
                    }
                    seenUrls.add(tr.streamUrl)
                    seenKeys.add(normKey)
                    out.add(tr)
                }
                out.take(30)
            }

        val avgScore = if (deduped.isNotEmpty()) deduped.map { it.relevanceScore }.average().toInt() else 0
        AudioSearchTelemetry.recordSearchCompleted(cleanQuery, deduped.size, avgScore)

        val result = AudioDiscoveryResult(
            tracks = deduped,
            query = cleanQuery,
            detectedIntentLabel = parsed.intent.labelAr,
            detectedCategory = parsed.targetCategoryHint,
            totalScanned = scannedTotal,
            totalRejected = rejectedTotal,
            fromCache = false,
            emptyMessage = if (deduped.isEmpty()) EMPTY_SEARCH_MESSAGE_AR else null
        )

        searchCache[cacheKey] = CacheEntry(result, now)
        result
    }

    private data class ProviderBatch(
        val tracks: List<LicensedAudioTrack>,
        val scanned: Int,
        val rejected: Int
    )

    // ============================================================================================
    // PROVIDER 1: INTERNET ARCHIVE SMART MULTI-FILE FULL-LENGTH SEARCH
    // ============================================================================================
    private suspend fun searchInternetArchiveSmart(
        parsed: ParsedAudioQuery,
        selectedCategory: String,
        validateLive: Boolean
    ): ProviderBatch {
        val t0 = System.currentTimeMillis()
        var scanned = 0
        var rejected = 0
        return try {
            val solrQuery = buildInternetArchiveSolrQuery(parsed)
            val encoded = URLEncoder.encode(solrQuery, "UTF-8")
            val searchUrl = "https://archive.org/advancedsearch.php?q=$encoded" +
                "&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=subject&fl[]=collection" +
                "&rows=12&output=json"
            val body = httpGetText(searchUrl, timeoutMs = 8500)
                ?: run {
                    AudioSearchTelemetry.recordSourceCall(AudioSourceId.INTERNET_ARCHIVE, System.currentTimeMillis() - t0, 0, 0, "No response")
                    return ProviderBatch(emptyList(), 0, 0)
                }

            val docs = parseJsonObject(body)?.jObj("response")?.jArr("docs") ?: JsonArray()
            val candidateDocs = mutableListOf<JsonObject>()
            for (i in 0 until minOf(docs.size(), 10)) {
                val doc = docs[i]?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val ident = doc.jStr("identifier").trim()
                if (ident.isBlank()) continue
                // Skip podcast/audiobook/librivox collections defensively
                val cols = doc.get("collection")?.toString().orEmpty().lowercase()
                if (cols.contains("librivox") || cols.contains("podcast") || cols.contains("audio_bookspoetry") || cols.contains("radioprograms")) {
                    rejected++
                    AudioSearchTelemetry.recordRejection(AudioSourceId.INTERNET_ARCHIVE, AudioRejectionReason.RAW_OR_NOISE_AUDIO, "Collection excluded: $ident")
                    continue
                }
                candidateDocs.add(doc)
            }

            // Inspect up to 8 Archive items IN PARALLEL (bounded concurrency = 4)
            val sem = Semaphore(4)
            val tracks = coroutineScope {
                candidateDocs.take(8).map { doc ->
                    async(Dispatchers.IO) {
                        sem.withPermit {
                            inspectInternetArchiveItem(doc, parsed, selectedCategory, validateLive)
                        }
                    }
                }.awaitAll()
            }

            val acceptedList = mutableListOf<LicensedAudioTrack>()
            for (b in tracks) {
                scanned += b.scanned
                rejected += b.rejected
                acceptedList.addAll(b.tracks)
            }
            AudioSearchTelemetry.recordSourceCall(
                AudioSourceId.INTERNET_ARCHIVE,
                System.currentTimeMillis() - t0,
                acceptedList.size,
                rejected
            )
            ProviderBatch(acceptedList, scanned, rejected)
        } catch (e: Throwable) {
            AudioSearchTelemetry.recordSourceCall(
                AudioSourceId.INTERNET_ARCHIVE,
                System.currentTimeMillis() - t0,
                0,
                rejected,
                e.message ?: "Internet Archive error"
            )
            ProviderBatch(emptyList(), scanned, rejected)
        }
    }

    internal fun buildInternetArchiveSolrQuery(parsed: ParsedAudioQuery): String {
        val excludeNoise = "NOT collection:(librivoxaudio OR podcasts OR radioprograms OR audio_bookspoetry)"
        val entity = parsed.matchedEntity
        if (entity != null) {
            val aliasParts = entity.aliases.take(4).joinToString(" OR ") { "\"${escapeSolr(it)}\"" }
            val entityTokenStems = entity.aliases
                .flatMap { tokenizeSignificant(it).map { tok -> stemArabicToken(tok) } }
                .toSet()
            val extraWords = parsed.significantTokens.filter { stemArabicToken(it) !in entityTokenStems }
            val extraClause = if (extraWords.isNotEmpty()) {
                " AND (" + extraWords.joinToString(" AND ") { escapeSolr(it) } + ")"
            } else ""
            return "mediatype:audio AND $excludeNoise AND ($aliasParts)$extraClause"
        }

        // Targeted precision queries for mood/genre browse queries
        if (parsed.isCategoryBrowseQuery && parsed.targetCategoryHint != null) {
            val browseClause = when (parsed.targetCategoryHint) {
                "latmiyat" -> "(\"لطميات حسينية\" OR \"لطميات محرم\" OR \"باسم الكربلائي\" OR \"مرتضى حرب\" OR \"سيد فاقد الموسوي\")"
                "raddat" -> "(\"ردة حسينية\" OR \"ردات حسينية\" OR \"شورة حسينية\")"
                "qasaid" -> "(\"قصائد حسينية\" OR \"قصيدة حسينية\" OR \"مجلس حسيني\")"
                "iraqi" -> "(\"أغاني عراقية\" OR \"اغاني عراقية\" OR \"موال عراقي\" OR \"ناظم الغزالي\" OR \"حاتم العراقي\" OR \"كاظم الساهر\")"
                "sad" -> "(\"موسيقى حزينة\" OR \"sad piano\" OR \"sad music\" OR \"melancholy piano\")"
                "calm" -> "(\"موسيقى هادئة\" OR \"relaxing piano\" OR \"calm ambient\" OR \"sleep music\")"
                "soundtrack" -> "(\"موسيقى تصويرية\" OR \"cinematic soundtrack\" OR \"orchestral epic\")"
                "nasheed" -> "(\"أناشيد إسلامية\" OR \"اناشيد اسلامية\" OR \"نشيد اسلامي\" OR \"ماهر زين\")"
                else -> "\"${escapeSolr(parsed.rawQuery)}\""
            }
            return "mediatype:audio AND $excludeNoise AND $browseClause"
        }

        // Exact quoted phrase + normalized Arabic variant OR strict AND across ALL significant tokens (never loose OR!)
        val quoted = "\"${escapeSolr(parsed.rawQuery)}\""
        val normQuoted = "\"${escapeSolr(parsed.normalized)}\""
        val phraseVariants = linkedSetOf(quoted)
        if (normQuoted != quoted && parsed.normalized.length >= 3) {
            phraseVariants.add(normQuoted)
        }
        val taaVariant = parsed.normalized.split(' ').joinToString(" ") { tok ->
            when {
                tok.endsWith("ه") && tok.length >= 3 -> tok.dropLast(1) + "ة"
                tok.endsWith("ي") && tok.length >= 4 -> tok.dropLast(1) + "ى"
                else -> tok
            }
        }
        if (taaVariant != parsed.normalized && taaVariant.length >= 3) {
            phraseVariants.add("\"${escapeSolr(taaVariant)}\"")
        }
        val phraseClause = phraseVariants.joinToString(" OR ") { "(title:($it) OR creator:($it))" }
        val andClause = if (parsed.significantTokens.size >= 2) {
            val joined = parsed.significantTokens.take(5).joinToString(" AND ") { tok ->
                val cleanTok = escapeSolr(tok)
                val altTok = when {
                    cleanTok.endsWith("ه") && cleanTok.length >= 3 -> cleanTok.dropLast(1) + "ة"
                    cleanTok.endsWith("ة") && cleanTok.length >= 3 -> cleanTok.dropLast(1) + "ه"
                    else -> ""
                }
                if (altTok.isNotBlank()) "($cleanTok OR $altTok)" else cleanTok
            }
            " OR (title:($joined))"
        } else ""
        return "mediatype:audio AND $excludeNoise AND ($phraseClause$andClause)"
    }

    private fun escapeSolr(input: String): String =
        input.replace("\\", "").replace("\"", "").replace("(", "").replace(")", "").replace(":", " ").trim()

    private suspend fun inspectInternetArchiveItem(
        doc: JsonObject,
        parsed: ParsedAudioQuery,
        selectedCategory: String,
        validateLive: Boolean
    ): ProviderBatch {
        val ident = doc.jStr("identifier").trim()
        val itemTitle = repairArabicMojibake(doc.jStr("title").ifBlank { ident }.trim())
        val itemCreator = repairArabicMojibake(doc.jFirstOrStr("creator").trim())
        val itemSubject = doc.get("subject")?.toString().orEmpty()

        val metaBody = httpGetText("https://archive.org/metadata/$ident", timeoutMs = 7500)
            ?: return ProviderBatch(emptyList(), 1, 1)

        val root = parseJsonObject(metaBody) ?: return ProviderBatch(emptyList(), 1, 1)
        val metaObj = root.jObj("metadata") ?: JsonObject()
        val itemAlbum = repairArabicMojibake(metaObj.jFirstOrStr("album").trim())
        val files = root.jArr("files") ?: return ProviderBatch(emptyList(), 1, 1)

        // Discover genuine album cover art (skipping waveform/spectrogram PNGs!)
        var realCoverUrl = ""
        val coverLimit = minOf(files.size(), 80)
        for (i in 0 until coverLimit) {
            val f = files[i]?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val fn = f.jStr("name")
            val low = fn.lowercase()
            if ((low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".png")) &&
                !low.contains("spectrogram") &&
                !low.contains("_thumb") &&
                (low.contains("cover") || low.contains("folder") || low.contains("front") || low.contains("album") || low.endsWith(".jpg") || low.endsWith(".jpeg"))
            ) {
                val candArt = "https://archive.org/download/$ident/${encodePathSegments(fn)}"
                if (AudioValidationSystem.isRealArtworkUrl(candArt)) {
                    realCoverUrl = candArt
                    break
                }
            }
        }

        data class IaAudioFile(
            val fileName: String,
            val title: String,
            val artist: String,
            val album: String,
            val durationMs: Long,
            val sizeBytes: Long,
            val bitrateKbps: Int,
            val format: String,
            val score: Int,
            val matchType: String,
            val category: String
        )

        val candidates = mutableListOf<IaAudioFile>()
        var scanned = 0
        var rejected = 0
        var audioFilesChecked = 0

        // Bound scan per item to max 60 audio files so giant 1,300-file compilations stay ultra-fast (<2s)!
        for (i in 0 until files.size()) {
            if (audioFilesChecked >= 60) break
            val f = files[i]?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val fn = f.jStr("name").trim()
            val low = fn.lowercase()
            if (!(low.endsWith(".mp3") || low.endsWith(".m4a") || low.endsWith(".ogg"))) continue
            if (low.contains("_64kb") || low.contains("_sample") || low.contains("preview")) continue
            audioFilesChecked++
            scanned++

            val durMs = parseArchiveDurationMs(f.jStr("length"))
            val sizeBytes = f.jStr("size").toLongOrNull() ?: 0L
            val declaredBitrate = f.jStr("bitrate").toDoubleOrNull()?.toInt() ?: 0
            val fmt = f.jStr("format").ifBlank { low.substringAfterLast('.').uppercase() }

            val rawTagTitle = repairArabicMojibake(f.jStr("title").trim())
            val fileTitle = rawTagTitle
                .ifBlank { cleanAudioDisplayTitle(repairArabicMojibake(fn), itemTitle) }
                .replace(Regex("""\s*[-–|]\s*YouTube\b.*$""", RegexOption.IGNORE_CASE), "")
                .trim()
            val rawTagArtist = repairArabicMojibake(f.jStr("artist").trim().ifBlank { itemCreator })
            val fileArtist = resolveCleanArtist(rawTagArtist, fileTitle, itemTitle)
            val rawAlbum = repairArabicMojibake(f.jStr("album").trim().ifBlank { itemAlbum })
            val fileAlbum = if (rawAlbum.startsWith("@") || rawAlbum.contains("http", ignoreCase = true) || rawAlbum.contains(".com", ignoreCase = true)) "" else rawAlbum

            val hygieneErr = AudioValidationSystem.checkMetadataHygiene(
                title = fileTitle,
                artist = fileArtist,
                fileName = fn,
                sourceName = "Internet Archive",
                durationMs = durMs,
                isPreview = false
            )
            if (hygieneErr != null) {
                rejected++
                AudioSearchTelemetry.recordRejection(AudioSourceId.INTERNET_ARCHIVE, hygieneErr, fileTitle)
                continue
            }

            if (sizeBytes in 1L until AudioValidationSystem.MIN_FULL_TRACK_BYTES) {
                rejected++
                AudioSearchTelemetry.recordRejection(AudioSourceId.INTERNET_ARCHIVE, AudioRejectionReason.TOO_SHORT_OR_EMPTY, fileTitle)
                continue
            }
            val (kbps, _) = AudioValidationSystem.buildQualityLabel(fmt, declaredBitrate, sizeBytes, durMs)
            if (kbps in 1 until AudioValidationSystem.MIN_VALID_BITRATE_KBPS) {
                rejected++
                AudioSearchTelemetry.recordRejection(AudioSourceId.INTERNET_ARCHIVE, AudioRejectionReason.LOW_BITRATE_OR_CORRUPT, fileTitle)
                continue
            }

            val realCat = classifyTrackCategory(fileTitle, fileArtist, fileAlbum, "$itemTitle $itemSubject", parsed.targetCategoryHint)
            if (selectedCategory in CATEGORY_LABEL_MAP && realCat != selectedCategory) {
                rejected++
                AudioSearchTelemetry.recordRejection(AudioSourceId.INTERNET_ARCHIVE, AudioRejectionReason.CATEGORY_MISMATCH, "$fileTitle -> $realCat")
                continue
            }

            val eval = evaluateMatch(parsed, fileTitle, fileArtist, fileAlbum, "$itemTitle $itemSubject", realCat)
            if (!eval.accepted) {
                rejected++
                AudioSearchTelemetry.recordRejection(AudioSourceId.INTERNET_ARCHIVE, AudioRejectionReason.RELEVANCE_MISMATCH, fileTitle)
                continue
            }

            candidates.add(
                IaAudioFile(
                    fileName = fn,
                    title = fileTitle,
                    artist = fileArtist,
                    album = fileAlbum,
                    durationMs = durMs,
                    sizeBytes = sizeBytes,
                    bitrateKbps = kbps,
                    format = fmt,
                    score = eval.score,
                    matchType = eval.matchType,
                    category = realCat
                )
            )
        }

        val bestFiles = candidates
            .groupBy { normalizeArabic(it.fileName.substringBeforeLast('.')) }
            .values
            .map { group ->
                group.sortedWith(
                    compareBy<IaAudioFile> { !it.fileName.endsWith(".mp3", ignoreCase = true) }
                        .thenByDescending { it.bitrateKbps }
                ).first()
            }
            .sortedByDescending { it.score }
            .take(4)

        val verified = mutableListOf<LicensedAudioTrack>()
        for (cf in bestFiles) {
            val rawUrl = "https://archive.org/download/$ident/${encodePathSegments(cf.fileName)}"
            val (finalUrl, qualLabel, finalKbps, contentValid) = if (validateLive) {
                val vr = AudioValidationSystem.validateStreamLive(
                    rawUrl = rawUrl,
                    isPreview = false,
                    declaredDurationMs = cf.durationMs,
                    declaredBitrateKbps = cf.bitrateKbps
                )
                if (!vr.valid) {
                    rejected++
                    AudioSearchTelemetry.recordRejection(
                        AudioSourceId.INTERNET_ARCHIVE,
                        vr.rejectionReason ?: AudioRejectionReason.UNREACHABLE_OR_EXPIRED,
                        "${cf.title} (${vr.detail})"
                    )
                    continue
                }
                Quad(vr.resolvedUrl.ifBlank { rawUrl }, vr.qualityLabel, vr.estimatedBitrateKbps.coerceAtLeast(cf.bitrateKbps), true)
            } else {
                val (k, q) = AudioValidationSystem.buildQualityLabel(cf.format, cf.bitrateKbps, cf.sizeBytes, cf.durationMs)
                Quad(rawUrl, q, k, false)
            }

            val durText = if (cf.durationMs > 0L) formatDuration(cf.durationMs) else "كامل"
            verified.add(
                LicensedAudioTrack(
                    id = "ia_${ident}_${cf.fileName.hashCode()}",
                    title = cf.title,
                    artist = cf.artist,
                    album = cf.album,
                    category = cf.category,
                    streamUrl = finalUrl,
                    fallbackStreamUrl = rawUrl,
                    artworkUrl = if (AudioValidationSystem.isRealArtworkUrl(realCoverUrl, cf.fileName)) realCoverUrl else "",
                    durationMs = cf.durationMs,
                    originalDurationMs = cf.durationMs,
                    durationLabel = "$durText • كامل",
                    qualityLabel = qualLabel,
                    bitrateKbps = finalKbps,
                    isPreview = false,
                    relevanceScore = cf.score,
                    matchType = cf.matchType,
                    contentValidated = contentValid,
                    licenseName = "Internet Archive Open Audio",
                    licenseUrl = "archive_public_audio",
                    sourceName = "Internet Archive"
                )
            )
        }
        return ProviderBatch(verified, scanned, rejected)
    }

    // ============================================================================================
    // PROVIDER 2: AUDIUS OFFICIAL OPEN STREAMING API (STRICT RELEVANCE FILTERED!)
    // ============================================================================================
    private suspend fun searchAudiusSmart(
        parsed: ParsedAudioQuery,
        selectedCategory: String,
        validateLive: Boolean
    ): ProviderBatch {
        val t0 = System.currentTimeMillis()
        var scanned = 0
        var rejected = 0
        val out = mutableListOf<LicensedAudioTrack>()
        return try {
            val searchTerms = linkedSetOf(parsed.rawQuery)
            parsed.matchedEntity?.canonicalEn?.let { searchTerms.add(it) }
            if (parsed.isCategoryBrowseQuery) {
                when (parsed.targetCategoryHint) {
                    "sad" -> searchTerms.add("sad piano")
                    "calm" -> searchTerms.add("relaxing ambient piano")
                    "soundtrack" -> searchTerms.add("cinematic orchestral soundtrack")
                }
            }

            val seenIds = HashSet<String>()
            for (term in searchTerms.take(2)) {
                val enc = URLEncoder.encode(term, "UTF-8")
                val body = httpGetText(
                    "https://api.audius.co/v1/tracks/search?query=$enc&app_name=TahaddiAloqool&limit=10",
                    timeoutMs = 7000
                ) ?: continue
                val arr = parseJsonObject(body)?.jArr("data") ?: continue
                for (i in 0 until arr.size()) {
                    val obj = arr[i]?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                    val id = obj.jStr("id").trim()
                    if (id.isBlank() || id in seenIds) continue
                    seenIds.add(id)
                    scanned++

                    if (!obj.jBool("is_streamable", true)) {
                        rejected++
                        AudioSearchTelemetry.recordRejection(AudioSourceId.AUDIUS, AudioRejectionReason.BLOCKED_HOST_OR_LICENSE, id)
                        continue
                    }

                    val title = obj.jStr("title").trim()
                    val artist = obj.jObj("user")?.jStr("name")?.trim().orEmpty()
                    val genre = obj.jStr("genre").trim()
                    val mood = obj.jStr("mood").trim()
                    val tags = obj.jStr("tags").trim()
                    val durSec = obj.jLong("duration", 0L)
                    val durMs = durSec * 1000L

                    val hygieneErr = AudioValidationSystem.checkMetadataHygiene(
                        title = title,
                        artist = artist,
                        sourceName = "Audius",
                        durationMs = durMs,
                        isPreview = false
                    )
                    if (hygieneErr != null) {
                        rejected++
                        AudioSearchTelemetry.recordRejection(AudioSourceId.AUDIUS, hygieneErr, title)
                        continue
                    }

                    val realCat = classifyTrackCategory(title, artist, "", "$genre $mood $tags", parsed.targetCategoryHint)
                    if (selectedCategory in CATEGORY_LABEL_MAP && realCat != selectedCategory) {
                        rejected++
                        AudioSearchTelemetry.recordRejection(AudioSourceId.AUDIUS, AudioRejectionReason.CATEGORY_MISMATCH, title)
                        continue
                    }

                    val eval = evaluateMatch(parsed, title, artist, "", "$genre $mood $tags", realCat)
                    if (!eval.accepted) {
                        rejected++
                        AudioSearchTelemetry.recordRejection(AudioSourceId.AUDIUS, AudioRejectionReason.RELEVANCE_MISMATCH, "$title — $artist")
                        continue
                    }

                    val artObj = obj.jObj("artwork")
                    val art = artObj?.jStr("480x480").orEmpty()
                        .ifBlank { artObj?.jStr("150x150").orEmpty() }
                    val streamUrl = "https://api.audius.co/v1/tracks/$id/stream?app_name=TahaddiAloqool"

                    val (finalUrl, qualLabel, kbps, validContent) = if (validateLive) {
                        val vr = AudioValidationSystem.validateStreamLive(
                            rawUrl = streamUrl,
                            isPreview = false,
                            declaredDurationMs = durMs,
                            declaredBitrateKbps = 320
                        )
                        if (!vr.valid) {
                            rejected++
                            AudioSearchTelemetry.recordRejection(
                                AudioSourceId.AUDIUS,
                                vr.rejectionReason ?: AudioRejectionReason.UNREACHABLE_OR_EXPIRED,
                                "$title (${vr.detail})"
                            )
                            continue
                        }
                        Quad(vr.resolvedUrl.ifBlank { streamUrl }, vr.qualityLabel, vr.estimatedBitrateKbps, true)
                    } else {
                        Quad(streamUrl, "MP3 • 320 kbps", 320, false)
                    }

                    out.add(
                        LicensedAudioTrack(
                            id = "aud_$id",
                            title = title,
                            artist = artist.ifBlank { "Audius Artist" },
                            album = genre,
                            category = realCat,
                            streamUrl = finalUrl,
                            fallbackStreamUrl = streamUrl,
                            artworkUrl = if (AudioValidationSystem.isRealArtworkUrl(art)) art else "",
                            durationMs = durMs,
                            originalDurationMs = durMs,
                            durationLabel = "${formatDuration(durMs)} • كامل",
                            qualityLabel = qualLabel,
                            bitrateKbps = kbps,
                            isPreview = false,
                            relevanceScore = eval.score,
                            matchType = eval.matchType,
                            contentValidated = validContent,
                            licenseName = "Audius Open Stream",
                            licenseUrl = "audius_open_stream",
                            sourceName = "Audius"
                        )
                    )
                    if (out.size >= 8) break
                }
            }
            AudioSearchTelemetry.recordSourceCall(AudioSourceId.AUDIUS, System.currentTimeMillis() - t0, out.size, rejected)
            ProviderBatch(out, scanned, rejected)
        } catch (e: Throwable) {
            AudioSearchTelemetry.recordSourceCall(AudioSourceId.AUDIUS, System.currentTimeMillis() - t0, out.size, rejected, e.message)
            ProviderBatch(out, scanned, rejected)
        }
    }

    // ============================================================================================
    // PROVIDER 3: WIKIMEDIA COMMONS OPEN CC/PD FULL-LENGTH AUDIO
    // ============================================================================================
    private suspend fun searchWikimediaCommonsSmart(
        parsed: ParsedAudioQuery,
        selectedCategory: String,
        validateLive: Boolean
    ): ProviderBatch {
        val t0 = System.currentTimeMillis()
        var scanned = 0
        var rejected = 0
        val out = mutableListOf<LicensedAudioTrack>()
        return try {
            val wikiTerm = when {
                parsed.isCategoryBrowseQuery && parsed.targetCategoryHint == "sad" -> "nocturne sad piano intitle:.ogg"
                parsed.isCategoryBrowseQuery && parsed.targetCategoryHint == "calm" -> "chopin debussy piano intitle:.ogg"
                parsed.isCategoryBrowseQuery && parsed.targetCategoryHint == "soundtrack" -> "symphony orchestra intitle:.ogg"
                else -> "${parsed.rawQuery} intitle:.ogg"
            }
            val enc = URLEncoder.encode(wikiTerm, "UTF-8")
            val searchUrl = "https://commons.wikimedia.org/w/api.php?action=query&list=search&srnamespace=6&srsearch=$enc&srlimit=6&format=json"
            val body = httpGetText(searchUrl, timeoutMs = 6500) ?: return ProviderBatch(emptyList(), 0, 0)
            val root = parseJsonObject(body) ?: return ProviderBatch(emptyList(), 0, 0)
            if (root.has("error")) {
                AudioSearchTelemetry.recordSourceCall(AudioSourceId.WIKIMEDIA, System.currentTimeMillis() - t0, 0, 0, root.jObj("error")?.jStr("code"))
                return ProviderBatch(emptyList(), 0, 0)
            }
            val hits = root.jObj("query")?.jArr("search") ?: return ProviderBatch(emptyList(), 0, 0)
            if (hits.size() == 0) {
                AudioSearchTelemetry.recordSourceCall(AudioSourceId.WIKIMEDIA, System.currentTimeMillis() - t0, 0, 0)
                return ProviderBatch(emptyList(), 0, 0)
            }
            val titles = (0 until hits.size()).mapNotNull {
                hits[it]?.takeIf { e -> e.isJsonObject }?.asJsonObject?.jStr("title")?.takeIf { t -> t.isNotBlank() }
            }
            val infoUrl = "https://commons.wikimedia.org/w/api.php?action=query&prop=imageinfo&iiprop=url|size|mime|extmetadata&titles=" +
                URLEncoder.encode(titles.joinToString("|"), "UTF-8") + "&format=json"
            val infoBody = httpGetText(infoUrl, timeoutMs = 6500) ?: return ProviderBatch(emptyList(), 0, 0)
            val pages = parseJsonObject(infoBody)?.jObj("query")?.jObj("pages") ?: return ProviderBatch(emptyList(), 0, 0)

            for (entry in pages.entrySet()) {
                val p = entry.value?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val fileTitleRaw = p.jStr("title").removePrefix("File:")
                val ii = p.jArr("imageinfo")?.let { if (it.size() > 0 && it[0].isJsonObject) it[0].asJsonObject else null } ?: continue
                val url = ii.jStr("url").trim()
                val size = ii.jLong("size", 0L)
                val mime = ii.jStr("mime").lowercase()
                scanned++

                if (!mime.startsWith("audio/") && !mime.contains("ogg")) {
                    rejected++; continue
                }
                if (size in 1L until AudioValidationSystem.MIN_FULL_TRACK_BYTES) {
                    rejected++
                    AudioSearchTelemetry.recordRejection(AudioSourceId.WIKIMEDIA, AudioRejectionReason.TOO_SHORT_OR_EMPTY, fileTitleRaw)
                    continue
                }
                val cleanTitle = cleanAudioDisplayTitle(fileTitleRaw, fileTitleRaw)
                val extMeta = ii.jObj("extmetadata")
                val artistRaw = extMeta?.jObj("Artist")?.jStr("value").orEmpty()
                    .replace(Regex("<[^>]*>"), "").trim().take(50)
                val licShort = extMeta?.jObj("LicenseShortName")?.jStr("value").orEmpty().ifBlank { "CC / Public Domain" }

                val hygieneErr = AudioValidationSystem.checkMetadataHygiene(cleanTitle, artistRaw, fileTitleRaw, "Wikimedia Commons")
                if (hygieneErr != null) {
                    rejected++
                    AudioSearchTelemetry.recordRejection(AudioSourceId.WIKIMEDIA, hygieneErr, cleanTitle)
                    continue
                }
                val realCat = classifyTrackCategory(cleanTitle, artistRaw, "", "classical $fileTitleRaw", parsed.targetCategoryHint)
                if (selectedCategory in CATEGORY_LABEL_MAP && realCat != selectedCategory) {
                    rejected++; continue
                }
                val eval = evaluateMatch(parsed, cleanTitle, artistRaw, "", fileTitleRaw, realCat)
                if (!eval.accepted) {
                    rejected++
                    AudioSearchTelemetry.recordRejection(AudioSourceId.WIKIMEDIA, AudioRejectionReason.RELEVANCE_MISMATCH, cleanTitle)
                    continue
                }

                val (finalUrl, qualLabel, kbps, validContent) = if (validateLive) {
                    val vr = AudioValidationSystem.validateStreamLive(url, isPreview = false)
                    if (!vr.valid) {
                        rejected++
                        AudioSearchTelemetry.recordRejection(AudioSourceId.WIKIMEDIA, vr.rejectionReason ?: AudioRejectionReason.UNREACHABLE_OR_EXPIRED, cleanTitle)
                        continue
                    }
                    Quad(vr.resolvedUrl.ifBlank { url }, vr.qualityLabel, vr.estimatedBitrateKbps, true)
                } else Quad(url, "OGG • CC", 128, false)

                out.add(
                    LicensedAudioTrack(
                        id = "wiki_${url.hashCode()}",
                        title = cleanTitle,
                        artist = artistRaw.ifBlank { "Wikimedia Commons Audio" },
                        category = realCat,
                        streamUrl = finalUrl,
                        fallbackStreamUrl = url,
                        durationLabel = "كامل • $licShort",
                        qualityLabel = qualLabel,
                        bitrateKbps = kbps,
                        isPreview = false,
                        relevanceScore = eval.score,
                        matchType = eval.matchType,
                        contentValidated = validContent,
                        licenseName = licShort,
                        licenseUrl = "https://creativecommons.org/licenses/",
                        sourceName = "Wikimedia Commons"
                    )
                )
            }
            AudioSearchTelemetry.recordSourceCall(AudioSourceId.WIKIMEDIA, System.currentTimeMillis() - t0, out.size, rejected)
            ProviderBatch(out, scanned, rejected)
        } catch (e: Throwable) {
            AudioSearchTelemetry.recordSourceCall(AudioSourceId.WIKIMEDIA, System.currentTimeMillis() - t0, out.size, rejected, e.message)
            ProviderBatch(out, scanned, rejected)
        }
    }

    // ============================================================================================
    // SECONDARY OPT-IN PROVIDERS (EXPLICITLY BADGED AS 30s OFFICIAL PREVIEWS ONLY!)
    // ============================================================================================
    private suspend fun searchItunesOfficialPreviewSmart(
        parsed: ParsedAudioQuery,
        selectedCategory: String,
        validateLive: Boolean
    ): ProviderBatch {
        val t0 = System.currentTimeMillis()
        var scanned = 0
        var rejected = 0
        val out = mutableListOf<LicensedAudioTrack>()
        return try {
            val enc = URLEncoder.encode(parsed.rawQuery, "UTF-8")
            val body = httpGetText(
                "https://itunes.apple.com/search?term=$enc&media=music&entity=song&limit=10",
                timeoutMs = 7000
            ) ?: return ProviderBatch(emptyList(), 0, 0)
            val arr = parseJsonObject(body)?.jArr("results") ?: return ProviderBatch(emptyList(), 0, 0)
            for (i in 0 until arr.size()) {
                val obj = arr[i]?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val preview = obj.jStr("previewUrl").trim()
                if (!LicensedAudioPolicy.isAllowedStreamUrl(preview)) continue
                scanned++

                val title = obj.jStr("trackName").trim()
                val artist = obj.jStr("artistName").trim()
                val album = obj.jStr("collectionName").trim()
                val genre = obj.jStr("primaryGenreName").trim()
                val fullDurMs = obj.jLong("trackTimeMillis", 0L)
                val art = obj.jStr("artworkUrl100").replace("100x100", "300x300")

                val hygieneErr = AudioValidationSystem.checkMetadataHygiene(title, artist, "", "Apple iTunes", 30_000L, isPreview = true)
                if (hygieneErr != null) {
                    rejected++; continue
                }
                val realCat = classifyTrackCategory(title, artist, album, genre, parsed.targetCategoryHint)
                if (selectedCategory in CATEGORY_LABEL_MAP && realCat != selectedCategory) {
                    rejected++; continue
                }
                val eval = evaluateMatch(parsed, title, artist, album, genre, realCat)
                if (!eval.accepted) {
                    rejected++
                    AudioSearchTelemetry.recordRejection(AudioSourceId.ITUNES_PREVIEW, AudioRejectionReason.RELEVANCE_MISMATCH, title)
                    continue
                }
                if (validateLive) {
                    val vr = AudioValidationSystem.validateStreamLive(preview, isPreview = true, declaredDurationMs = 30_000L)
                    if (!vr.valid) {
                        rejected++
                        AudioSearchTelemetry.recordRejection(AudioSourceId.ITUNES_PREVIEW, vr.rejectionReason ?: AudioRejectionReason.UNREACHABLE_OR_EXPIRED, title)
                        continue
                    }
                }
                val origText = if (fullDurMs > 0L) " • الأصلي ${formatDuration(fullDurMs)}" else ""
                out.add(
                    LicensedAudioTrack(
                        id = "itunes_${obj.jLong("trackId", i.toLong())}",
                        title = title,
                        artist = artist,
                        album = album,
                        category = realCat,
                        streamUrl = preview,
                        artworkUrl = if (AudioValidationSystem.isRealArtworkUrl(art)) art else "",
                        durationMs = 30_000L,
                        originalDurationMs = fullDurMs,
                        durationLabel = "معاينة رسمية 0:30 فقط$origText",
                        qualityLabel = "M4A • 256 kbps (معاينة)",
                        bitrateKbps = 256,
                        isPreview = true,
                        relevanceScore = eval.score,
                        matchType = eval.matchType,
                        contentValidated = validateLive,
                        licenseName = "Apple iTunes Official 30s Preview",
                        licenseUrl = "itunes_official_preview",
                        sourceName = "Apple iTunes"
                    )
                )
            }
            AudioSearchTelemetry.recordSourceCall(AudioSourceId.ITUNES_PREVIEW, System.currentTimeMillis() - t0, out.size, rejected)
            ProviderBatch(out, scanned, rejected)
        } catch (e: Throwable) {
            AudioSearchTelemetry.recordSourceCall(AudioSourceId.ITUNES_PREVIEW, System.currentTimeMillis() - t0, out.size, rejected, e.message)
            ProviderBatch(out, scanned, rejected)
        }
    }

    private suspend fun searchDeezerOfficialPreviewSmart(
        parsed: ParsedAudioQuery,
        selectedCategory: String,
        validateLive: Boolean
    ): ProviderBatch {
        val t0 = System.currentTimeMillis()
        var scanned = 0
        var rejected = 0
        val out = mutableListOf<LicensedAudioTrack>()
        return try {
            val enc = URLEncoder.encode(parsed.rawQuery, "UTF-8")
            val body = httpGetText("https://api.deezer.com/search?q=$enc&limit=10", timeoutMs = 7000)
                ?: return ProviderBatch(emptyList(), 0, 0)
            val arr = parseJsonObject(body)?.jArr("data") ?: return ProviderBatch(emptyList(), 0, 0)
            for (i in 0 until arr.size()) {
                val obj = arr[i]?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val preview = obj.jStr("preview").trim()
                if (!LicensedAudioPolicy.isAllowedStreamUrl(preview)) continue
                scanned++

                val title = obj.jStr("title").trim()
                val artist = obj.jObj("artist")?.jStr("name")?.trim().orEmpty()
                val albumObj = obj.jObj("album")
                val album = albumObj?.jStr("title")?.trim().orEmpty()
                val art = albumObj?.jStr("cover_medium").orEmpty().ifBlank { albumObj?.jStr("cover").orEmpty() }
                val fullDurMs = obj.jLong("duration", 0L) * 1000L

                val hygieneErr = AudioValidationSystem.checkMetadataHygiene(title, artist, "", "Deezer", 30_000L, isPreview = true)
                if (hygieneErr != null) {
                    rejected++; continue
                }
                val realCat = classifyTrackCategory(title, artist, album, "", parsed.targetCategoryHint)
                if (selectedCategory in CATEGORY_LABEL_MAP && realCat != selectedCategory) {
                    rejected++; continue
                }
                val eval = evaluateMatch(parsed, title, artist, album, "", realCat)
                if (!eval.accepted) {
                    rejected++
                    AudioSearchTelemetry.recordRejection(AudioSourceId.DEEZER_PREVIEW, AudioRejectionReason.RELEVANCE_MISMATCH, title)
                    continue
                }
                if (validateLive) {
                    val vr = AudioValidationSystem.validateStreamLive(preview, isPreview = true, declaredDurationMs = 30_000L)
                    if (!vr.valid) {
                        rejected++
                        AudioSearchTelemetry.recordRejection(AudioSourceId.DEEZER_PREVIEW, vr.rejectionReason ?: AudioRejectionReason.UNREACHABLE_OR_EXPIRED, title)
                        continue
                    }
                }
                val origText = if (fullDurMs > 0L) " • الأصلي ${formatDuration(fullDurMs)}" else ""
                out.add(
                    LicensedAudioTrack(
                        id = "deezer_${obj.jLong("id", i.toLong())}",
                        title = title,
                        artist = artist,
                        album = album,
                        category = realCat,
                        streamUrl = preview,
                        artworkUrl = if (AudioValidationSystem.isRealArtworkUrl(art)) art else "",
                        durationMs = 30_000L,
                        originalDurationMs = fullDurMs,
                        durationLabel = "معاينة رسمية 0:30 فقط$origText",
                        qualityLabel = "MP3 • 128 kbps (معاينة)",
                        bitrateKbps = 128,
                        isPreview = true,
                        relevanceScore = eval.score,
                        matchType = eval.matchType,
                        contentValidated = validateLive,
                        licenseName = "Deezer Official 30s Preview",
                        licenseUrl = "deezer_official_preview",
                        sourceName = "Deezer"
                    )
                )
            }
            AudioSearchTelemetry.recordSourceCall(AudioSourceId.DEEZER_PREVIEW, System.currentTimeMillis() - t0, out.size, rejected)
            ProviderBatch(out, scanned, rejected)
        } catch (e: Throwable) {
            AudioSearchTelemetry.recordSourceCall(AudioSourceId.DEEZER_PREVIEW, System.currentTimeMillis() - t0, out.size, rejected, e.message)
            ProviderBatch(out, scanned, rejected)
        }
    }

    // ============================================================================================
    // HELPERS (100% Reflection-Free Gson Tree Helpers + Formatting)
    // ============================================================================================
    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    private fun parseJsonObject(raw: String): JsonObject? = runCatching {
        val el = JsonParser.parseString(raw)
        if (el.isJsonObject) el.asJsonObject else null
    }.getOrNull()

    private fun JsonObject.jObj(key: String): JsonObject? =
        get(key)?.takeIf { it.isJsonObject }?.asJsonObject

    private fun JsonObject.jArr(key: String): JsonArray? =
        get(key)?.takeIf { it.isJsonArray }?.asJsonArray

    private fun JsonObject.jStr(key: String, def: String = ""): String =
        get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString ?: def

    private fun JsonObject.jFirstOrStr(key: String): String {
        val el = get(key) ?: return ""
        return when {
            el.isJsonNull -> ""
            el.isJsonPrimitive -> el.asString
            el.isJsonArray && el.asJsonArray.size() > 0 && el.asJsonArray[0].isJsonPrimitive -> el.asJsonArray[0].asString
            else -> ""
        }
    }

    private fun JsonObject.jLong(key: String, def: Long = 0L): Long =
        runCatching { get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asLong }.getOrNull() ?: def

    private fun JsonObject.jBool(key: String, def: Boolean = false): Boolean =
        runCatching { get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asBoolean }.getOrNull() ?: def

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

    private fun encodePathSegments(path: String): String =
        path.split("/").joinToString("/") { seg ->
            URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }

    fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) "%d:%02d:%02d".format(hours, mins, secs)
        else "%02d:%02d".format(mins, secs)
    }

    private fun httpGetText(urlStr: String, timeoutMs: Int = 7500): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("User-Agent", "TahaddiAloqool/13.0 (Smart Legal Audio Discovery)")
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) null
            else conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
