package com.tahaddi.aloqool.data.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Explicit legal streaming capability classification for every audio provider AND every track.
 * NEVER disguises a 30-second preview as a full stream!
 */
enum class StreamAvailability(val labelAr: String) {
    FULL_STREAM("بث كامل"),
    PREVIEW_ONLY("معاينة 30ث فقط"),
    UNAVAILABLE("غير متاح للتشغيل")
}

/**
 * Complete legal audio source registry with audited API capabilities, key requirements,
 * rate limits, geo restrictions, and URL expiration behavior.
 */
enum class AudioSourceId(
    val key: String,
    val configKey: String,
    val displayNameAr: String,
    val streamCapability: StreamAvailability,
    val supportsSearch: Boolean = true,
    val requiresApiKey: Boolean = false,
    val urlsExpire: Boolean = false,
    val rateLimitNoteAr: String = "مفتوح بدون حدود صارمة",
    val geoNoteAr: String = "عالمي (بلا قيود جغرافية)",
    val defaultEnabled: Boolean = true
) {
    OWNER_CLOUD(
        key = "owner_cloud",
        configKey = "audioSrcOwnerCloud",
        displayNameAr = "مكتبة تحدّي العقول السحابية (كامل)",
        streamCapability = StreamAvailability.FULL_STREAM,
        requiresApiKey = false,
        urlsExpire = false,
        rateLimitNoteAr = "Firebase Spark مجاني",
        geoNoteAr = "عالمي",
        defaultEnabled = true
    ),
    INTERNET_ARCHIVE(
        key = "internet_archive",
        configKey = "audioSrcArchive",
        displayNameAr = "أرشيف الصوتيات العالمي (Internet Archive)",
        streamCapability = StreamAvailability.FULL_STREAM,
        requiresApiKey = false,
        urlsExpire = false,
        rateLimitNoteAr = "مفتوح (استخدام عادل)",
        geoNoteAr = "عالمي",
        defaultEnabled = true
    ),
    INTERNET_ARCHIVE_MUSIC(
        key = "internet_archive_music",
        configKey = "audioSrcArchiveMusic",
        displayNameAr = "مكتبة الموسيقى والألبومات المفتوحة (Archive Music & Netlabels)",
        streamCapability = StreamAvailability.FULL_STREAM,
        requiresApiKey = false,
        urlsExpire = false,
        rateLimitNoteAr = "مفتوح (استخدام عادل)",
        geoNoteAr = "عالمي",
        defaultEnabled = true
    ),
    AUDIUS(
        key = "audius",
        configKey = "audioSrcAudius",
        displayNameAr = "منصة Audius الرسمية (مقاطع كاملة 320kbps)",
        streamCapability = StreamAvailability.FULL_STREAM,
        requiresApiKey = false,
        urlsExpire = false,
        rateLimitNoteAr = "مفتوح عبر app_name رسمي",
        geoNoteAr = "عالمي",
        defaultEnabled = true
    ),
    WIKIMEDIA(
        key = "wikimedia",
        configKey = "audioSrcWikimedia",
        displayNameAr = "ويكيميديا كومنز (معزوفات CC / Public Domain)",
        streamCapability = StreamAvailability.FULL_STREAM,
        requiresApiKey = false,
        urlsExpire = false,
        rateLimitNoteAr = "مفتوح مع User-Agent رسمي",
        geoNoteAr = "عالمي",
        defaultEnabled = true
    ),
    JAMENDO(
        key = "jamendo",
        configKey = "audioSrcJamendo",
        displayNameAr = "منصة Jamendo API v3 (موسيقى CC كاملة)",
        streamCapability = StreamAvailability.FULL_STREAM,
        requiresApiKey = true,
        urlsExpire = false,
        rateLimitNoteAr = "35,000 طلب/شهر (يحتاج Client ID مجاني)",
        geoNoteAr = "عالمي (استخدام غير تجاري مجاني)",
        defaultEnabled = true
    ),
    ITUNES_PREVIEW(
        key = "itunes_preview",
        configKey = "audioSrcItunesPreview",
        displayNameAr = "Apple iTunes API (معاينة رسمية 30ث فقط)",
        streamCapability = StreamAvailability.PREVIEW_ONLY,
        requiresApiKey = false,
        urlsExpire = false,
        rateLimitNoteAr = "~20 طلب/دقيقة",
        geoNoteAr = "عالمي",
        defaultEnabled = true
    ),
    DEEZER_PREVIEW(
        key = "deezer_preview",
        configKey = "audioSrcDeezerPreview",
        displayNameAr = "Deezer API (معاينة 30ث فقط — روابط مؤقتة)",
        streamCapability = StreamAvailability.PREVIEW_ONLY,
        requiresApiKey = false,
        urlsExpire = true,
        rateLimitNoteAr = "50 طلب / 5 ثوانٍ",
        geoNoteAr = "بعض المقاطع مقيّدة إقليمياً",
        defaultEnabled = true
    );

    val isFullLength: Boolean get() = streamCapability == StreamAvailability.FULL_STREAM
}

enum class AudioRejectionReason(val labelAr: String) {
    RELEVANCE_MISMATCH("نتيجة غير مطابقة لعبارة البحث"),
    RAW_OR_NOISE_AUDIO("صوت خام / ضوضاء / تسجيل عشوائي أو مجهول"),
    CATEGORY_MISMATCH("خارج التصنيف المطلوب"),
    BLOCKED_HOST_OR_LICENSE("مصدر غير موثوق أو رابط غير قانوني"),
    UNREACHABLE_OR_EXPIRED("رابط تالف أو منتهي الصلاحية"),
    INVALID_AUDIO_FORMAT("ملف غير صوتي أو ترويسة تالفة"),
    TOO_SHORT_OR_EMPTY("مدة قصيرة جداً أو ملف فارغ"),
    LOW_BITRATE_OR_CORRUPT("جودة تالفة أو معدل بت منخفض جداً"),
    DUPLICATE_RESULT("نتيجة مكررة"),
    SOURCE_DISABLED("مصدر معطّل من لوحة المالك"),
    PREVIEW_UPGRADED_TO_FULL("تمت ترقية المعاينة تلقائياً إلى بث كامل"),
    NEEDS_API_KEY("يتطلب مفتاح API رسمي")
}

data class AudioSourceHealth(
    val sourceId: AudioSourceId,
    val enabled: Boolean = true,
    val status: String = "ONLINE", // ONLINE, DEGRADED, DISABLED, NEEDS_API_KEY
    val lastLatencyMs: Long = 0L,
    val acceptedCount: Int = 0,
    val rejectedCount: Int = 0,
    val errorCount: Int = 0,
    val lastError: String = ""
)

data class AudioSearchTelemetrySnapshot(
    val sources: List<AudioSourceHealth> = AudioSourceId.entries.map {
        AudioSourceHealth(
            sourceId = it,
            enabled = it.defaultEnabled,
            status = if (it.requiresApiKey) "NEEDS_API_KEY" else "ONLINE"
        )
    },
    val totalSearches: Int = 0,
    val totalReturnedResults: Int = 0,
    val totalFullStreamResults: Int = 0,
    val totalPreviewOnlyResults: Int = 0,
    val totalUpgradedFromPreview: Int = 0,
    val totalRejectedResults: Int = 0,
    val rejectionBreakdown: Map<String, Int> = emptyMap(),
    val playbackErrors: Int = 0,
    val expiredLinks: Int = 0,
    val matchQualityPercent: Int = 100,
    val jamendoKeyConfigured: Boolean = false,
    val topQueries: List<Pair<String, Int>> = emptyList(),
    val recentEvents: List<String> = emptyList()
)

/**
 * Thread-safe telemetry & Owner remote-config hub for `AUDIO SEARCH MANAGEMENT`.
 * Tracks every search, FULL_STREAM vs PREVIEW_ONLY ratio, auto-upgrades, rejection reasons,
 * dead/expired links, playback errors, and Owner API keys (e.g. optional Jamendo Client ID).
 */
object AudioSearchTelemetry {
    private val enabledMap = ConcurrentHashMap<AudioSourceId, Boolean>().apply {
        AudioSourceId.entries.forEach { put(it, it.defaultEnabled) }
    }
    private val statusMap = ConcurrentHashMap<AudioSourceId, String>().apply {
        AudioSourceId.entries.forEach { put(it, if (it.requiresApiKey) "NEEDS_API_KEY" else "ONLINE") }
    }
    private val latencyMap = ConcurrentHashMap<AudioSourceId, AtomicLong>().apply {
        AudioSourceId.entries.forEach { put(it, AtomicLong(0L)) }
    }
    private val acceptedMap = ConcurrentHashMap<AudioSourceId, AtomicInteger>().apply {
        AudioSourceId.entries.forEach { put(it, AtomicInteger(0)) }
    }
    private val rejectedMap = ConcurrentHashMap<AudioSourceId, AtomicInteger>().apply {
        AudioSourceId.entries.forEach { put(it, AtomicInteger(0)) }
    }
    private val errorMap = ConcurrentHashMap<AudioSourceId, AtomicInteger>().apply {
        AudioSourceId.entries.forEach { put(it, AtomicInteger(0)) }
    }
    private val lastErrMap = ConcurrentHashMap<AudioSourceId, String>()

    @Volatile
    private var jamendoClientId: String = ""

    private val totalSearches = AtomicInteger(0)
    private val totalReturned = AtomicInteger(0)
    private val totalFullStreams = AtomicInteger(0)
    private val totalPreviewOnly = AtomicInteger(0)
    private val totalUpgraded = AtomicInteger(0)
    private val totalRejected = AtomicInteger(0)
    private val playbackErrors = AtomicInteger(0)
    private val expiredLinks = AtomicInteger(0)
    private val totalMatchScoreSum = AtomicLong(0L)
    private val totalMatchScoreCount = AtomicInteger(0)

    private val rejectionReasons = ConcurrentHashMap<AudioRejectionReason, AtomicInteger>()
    private val queryCounts = ConcurrentHashMap<String, AtomicInteger>()
    private val recentEvents = CopyOnWriteArrayList<String>()

    private val _snapshot = MutableStateFlow(buildSnapshot())
    val snapshot: StateFlow<AudioSearchTelemetrySnapshot> = _snapshot.asStateFlow()

    fun getJamendoClientId(): String = jamendoClientId

    fun applyRemoteConfig(cfg: Map<String, String>) {
        var changed = false
        val newJamendoKey = cfg["jamendoClientId"]?.trim().orEmpty()
        if (newJamendoKey != jamendoClientId) {
            jamendoClientId = newJamendoKey
            changed = true
        }
        AudioSourceId.entries.forEach { src ->
            val raw = cfg[src.configKey]
            val targetEnabled = when (raw?.trim()?.lowercase()) {
                "false", "0", "off" -> false
                "true", "1", "on" -> true
                else -> src.defaultEnabled
            }
            val targetStatus = when {
                !targetEnabled -> "DISABLED"
                src == AudioSourceId.JAMENDO && jamendoClientId.isBlank() -> "NEEDS_API_KEY"
                else -> "ONLINE"
            }
            if (enabledMap[src] != targetEnabled || statusMap[src] != targetStatus) {
                enabledMap[src] = targetEnabled
                statusMap[src] = targetStatus
                changed = true
            }
        }
        if (changed) {
            SmartAudioDiscoveryEngine.clearCache()
            AudioProviderManager.clearCache()
            publish()
        }
    }

    fun isSourceEnabled(sourceId: AudioSourceId): Boolean = enabledMap[sourceId] ?: sourceId.defaultEnabled

    fun setSourceEnabledLocal(sourceId: AudioSourceId, enabled: Boolean) {
        enabledMap[sourceId] = enabled
        statusMap[sourceId] = when {
            !enabled -> "DISABLED"
            sourceId == AudioSourceId.JAMENDO && jamendoClientId.isBlank() -> "NEEDS_API_KEY"
            else -> "ONLINE"
        }
        SmartAudioDiscoveryEngine.clearCache()
        AudioProviderManager.clearCache()
        pushEvent("${if (enabled) "تفعيل" else "تعطيل"} المصدر: ${sourceId.displayNameAr}")
        publish()
    }

    fun recordSourceCall(
        sourceId: AudioSourceId,
        latencyMs: Long,
        accepted: Int,
        rejected: Int,
        errorMsg: String? = null
    ) {
        latencyMap[sourceId]?.set(latencyMs.coerceAtLeast(0L))
        if (accepted > 0) acceptedMap[sourceId]?.addAndGet(accepted)
        if (rejected > 0) rejectedMap[sourceId]?.addAndGet(rejected)
        if (!errorMsg.isNullOrBlank()) {
            errorMap[sourceId]?.incrementAndGet()
            lastErrMap[sourceId] = errorMsg.take(140)
            statusMap[sourceId] = if (!isSourceEnabled(sourceId)) "DISABLED" else if (sourceId == AudioSourceId.JAMENDO && jamendoClientId.isBlank()) "NEEDS_API_KEY" else "DEGRADED"
            pushEvent("خطأ مصدر [${sourceId.key}]: ${errorMsg.take(90)}")
        } else if (isSourceEnabled(sourceId)) {
            statusMap[sourceId] = if (sourceId == AudioSourceId.JAMENDO && jamendoClientId.isBlank()) "NEEDS_API_KEY" else "ONLINE"
        }
        publish()
    }

    fun recordRejection(sourceId: AudioSourceId, reason: AudioRejectionReason, detail: String = "") {
        totalRejected.incrementAndGet()
        rejectedMap[sourceId]?.incrementAndGet()
        rejectionReasons.computeIfAbsent(reason) { AtomicInteger(0) }.incrementAndGet()
        if (reason == AudioRejectionReason.UNREACHABLE_OR_EXPIRED) {
            expiredLinks.incrementAndGet()
        }
        if (reason == AudioRejectionReason.PREVIEW_UPGRADED_TO_FULL) {
            totalUpgraded.incrementAndGet()
        }
        if (detail.isNotBlank()) {
            pushEvent("رفض [${sourceId.key}] (${reason.labelAr}): ${detail.take(70)}")
        }
    }

    fun recordSearchCompleted(
        query: String,
        returnedCount: Int,
        avgMatchScore: Int,
        fullCount: Int = returnedCount,
        previewCount: Int = 0
    ) {
        totalSearches.incrementAndGet()
        totalReturned.addAndGet(returnedCount.coerceAtLeast(0))
        totalFullStreams.addAndGet(fullCount.coerceAtLeast(0))
        totalPreviewOnly.addAndGet(previewCount.coerceAtLeast(0))
        if (returnedCount > 0 && avgMatchScore > 0) {
            totalMatchScoreSum.addAndGet(avgMatchScore.toLong() * returnedCount)
            totalMatchScoreCount.addAndGet(returnedCount)
        }
        val cleanQ = query.trim().take(60)
        if (cleanQ.isNotBlank()) {
            queryCounts.computeIfAbsent(cleanQ) { AtomicInteger(0) }.incrementAndGet()
            pushEvent("بحث «$cleanQ» -> $fullCount كامل + $previewCount معاينة (دقة $avgMatchScore%)")
        }
        publish()
    }

    fun recordPlaybackError(trackTitle: String, streamUrl: String, reason: String, isExpired: Boolean = false) {
        playbackErrors.incrementAndGet()
        if (isExpired) expiredLinks.incrementAndGet()
        pushEvent("خطأ تشغيل «${trackTitle.take(36)}»: ${reason.take(80)}")
        publish()
    }

    fun resetMetrics() {
        totalSearches.set(0)
        totalReturned.set(0)
        totalFullStreams.set(0)
        totalPreviewOnly.set(0)
        totalUpgraded.set(0)
        totalRejected.set(0)
        playbackErrors.set(0)
        expiredLinks.set(0)
        totalMatchScoreSum.set(0L)
        totalMatchScoreCount.set(0)
        rejectionReasons.clear()
        queryCounts.clear()
        recentEvents.clear()
        AudioSourceId.entries.forEach { src ->
            acceptedMap[src]?.set(0)
            rejectedMap[src]?.set(0)
            errorMap[src]?.set(0)
            latencyMap[src]?.set(0L)
            lastErrMap.remove(src)
            statusMap[src] = when {
                !isSourceEnabled(src) -> "DISABLED"
                src == AudioSourceId.JAMENDO && jamendoClientId.isBlank() -> "NEEDS_API_KEY"
                else -> "ONLINE"
            }
        }
        SmartAudioDiscoveryEngine.clearCache()
        AudioProviderManager.clearCache()
        publish()
    }

    private fun pushEvent(msg: String) {
        recentEvents.add(0, msg)
        while (recentEvents.size > 40) {
            recentEvents.removeAt(recentEvents.lastIndex)
        }
    }

    private fun publish() {
        _snapshot.value = buildSnapshot()
    }

    private fun buildSnapshot(): AudioSearchTelemetrySnapshot {
        val scoreCnt = totalMatchScoreCount.get()
        val avgQuality = if (scoreCnt > 0) {
            (totalMatchScoreSum.get() / scoreCnt).toInt().coerceIn(0, 100)
        } else 100
        val breakdown = rejectionReasons.entries
            .sortedByDescending { it.value.get() }
            .associate { it.key.labelAr to it.value.get() }
        val topQ = queryCounts.entries
            .sortedByDescending { it.value.get() }
            .take(10)
            .map { it.key to it.value.get() }
        val srcList = AudioSourceId.entries.map { src ->
            val st = when {
                !isSourceEnabled(src) -> "DISABLED"
                src == AudioSourceId.JAMENDO && jamendoClientId.isBlank() -> "NEEDS_API_KEY"
                else -> statusMap[src] ?: "ONLINE"
            }
            AudioSourceHealth(
                sourceId = src,
                enabled = isSourceEnabled(src),
                status = st,
                lastLatencyMs = latencyMap[src]?.get() ?: 0L,
                acceptedCount = acceptedMap[src]?.get() ?: 0,
                rejectedCount = rejectedMap[src]?.get() ?: 0,
                errorCount = errorMap[src]?.get() ?: 0,
                lastError = lastErrMap[src].orEmpty()
            )
        }
        return AudioSearchTelemetrySnapshot(
            sources = srcList,
            totalSearches = totalSearches.get(),
            totalReturnedResults = totalReturned.get(),
            totalFullStreamResults = totalFullStreams.get(),
            totalPreviewOnlyResults = totalPreviewOnly.get(),
            totalUpgradedFromPreview = totalUpgraded.get(),
            totalRejectedResults = totalRejected.get(),
            rejectionBreakdown = breakdown,
            playbackErrors = playbackErrors.get(),
            expiredLinks = expiredLinks.get(),
            matchQualityPercent = avgQuality,
            jamendoKeyConfigured = jamendoClientId.isNotBlank(),
            topQueries = topQ,
            recentEvents = recentEvents.toList()
        )
    }
}

data class AudioStreamValidationResult(
    val valid: Boolean,
    val resolvedUrl: String = "",
    val rejectionReason: AudioRejectionReason? = null,
    val detail: String = "",
    val contentLengthBytes: Long = -1L,
    val detectedFormat: String = "",
    val estimatedBitrateKbps: Int = 0,
    val qualityLabel: String = ""
)

/**
 * AUDIO VALIDATION SYSTEM:
 * Verifies every audio candidate BEFORE showing it to users and BEFORE starting playback:
 * 1. Legal HTTPS stream URL & non-blocked host check.
 * 2. Metadata hygiene check (blocks raw recordings, noise, test/sample clips, podcasts, untitled/numeric files).
 * 3. Real HTTP Range probe (bytes 0..2047) verifying HTTP 200/206, audio MIME, AND real binary audio magic bytes
 *    (ID3/MPEG sync, OggS, fLaC, MP4/M4A ftyp, ADTS AAC, RIFF/WAVE) — rejecting HTML/JSON/XML/corrupt files!
 * 4. Minimum file size & minimum duration guard (blocks empty/silent/corrupted/fragment files).
 */
object AudioValidationSystem {

    const val MIN_FULL_TRACK_DURATION_MS = 45_000L
    const val MIN_FULL_TRACK_BYTES = 80_000L
    const val MIN_PREVIEW_BYTES = 20_000L
    const val MIN_VALID_BITRATE_KBPS = 32

    private val PURE_NUMBER_OR_TRACK_REGEX = Regex(
        """^(?:\d{1,5}|(?:track|audio|file|clip|rec|record|recording|voice|memo|sound|song|untitled|unknown|new\s*recording|whatsapp\s*audio|ptt|aud|vid|img)[\s_\-#]*\d{0,6})$""",
        RegexOption.IGNORE_CASE
    )

    private val NOISE_AND_RAW_KEYWORDS = listOf(
        "white noise", "pink noise", "brown noise", "static noise", "mic test", "microphone test",
        "sound test", "audio test", "test audio", "music test", "test1", "test2", "test3",
        "test tone", "sine wave", "frequency test",
        "beep sound", "alarm sound", "ringtone", "sound effect", "sfx ", " sfx", "foley",
        "voice note", "voice memo", "whatsapp audio", "call recording", "raw recording",
        "sample clip", "demo clip", "teaser", "preview only", "30s preview", "(30s)", "[30s]",
        "videoplayback", "تشغيل الفيديو", "تسجيل صوتي", "اختبار مايك", "اختبار صوت", "ضوضاء",
        "نغمة رنين", "تأثير صوتي", "مؤثر صوتي", "بدون عنوان", "مقطع تجريبي", "صوت خام",
        "arabic mp 3 song", "arabic mp3 song"
    )

    private val NON_MUSIC_SPOKEN_KEYWORDS = listOf(
        "podcast", "episode #", "episode ", "audiobook", "librivox", "radio broadcast",
        "news bulletin", "interview with", "lecture ", "webinar", "بودكاست", "حلقة رقم",
        "نشرة أخبار", "نشرة اخبار", "كتاب صوتي", "مصحف", "رواية ورش", "604 صفحة", "604-part"
    )

    private val PLACEHOLDER_ARTWORK_PATTERNS = listOf(
        "_spectrogram", "spectrogram.png", "waveform.png", "default_cover", "no_cover", "placeholder"
    )

    fun checkMetadataHygiene(
        title: String,
        artist: String,
        fileName: String = "",
        sourceName: String = "",
        durationMs: Long = 0L,
        isPreview: Boolean = false,
        allowSpoken: Boolean = false
    ): AudioRejectionReason? {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.length < 2 || sourceName.isBlank()) {
            return AudioRejectionReason.RAW_OR_NOISE_AUDIO
        }
        if (PURE_NUMBER_OR_TRACK_REGEX.matches(cleanTitle)) {
            return AudioRejectionReason.RAW_OR_NOISE_AUDIO
        }
        val strippedLead = cleanTitle.replace(Regex("""^\d{1,3}[\s._\-]+"""), "").trim()
        if (strippedLead.length < 2 || PURE_NUMBER_OR_TRACK_REGEX.matches(strippedLead)) {
            return AudioRejectionReason.RAW_OR_NOISE_AUDIO
        }
        val letterCount = cleanTitle.count { it.isLetter() }
        if (letterCount < 2) {
            return AudioRejectionReason.RAW_OR_NOISE_AUDIO
        }

        val combinedLower = "$cleanTitle $cleanArtist $fileName".lowercase()
        if (NOISE_AND_RAW_KEYWORDS.any { combinedLower.contains(it) }) {
            return AudioRejectionReason.RAW_OR_NOISE_AUDIO
        }
        if (!allowSpoken && NON_MUSIC_SPOKEN_KEYWORDS.any { combinedLower.contains(it) }) {
            return AudioRejectionReason.RAW_OR_NOISE_AUDIO
        }
        if (!isPreview && durationMs in 1L until MIN_FULL_TRACK_DURATION_MS) {
            return AudioRejectionReason.TOO_SHORT_OR_EMPTY
        }
        return null
    }

    fun isRealArtworkUrl(url: String?, audioFileName: String = ""): Boolean {
        val clean = url?.trim().orEmpty()
        if (!clean.startsWith("https://")) return false
        val low = clean.lowercase()
        if (PLACEHOLDER_ARTWORK_PATTERNS.any { low.contains(it) }) return false
        if (audioFileName.isNotBlank()) {
            val base = audioFileName.substringBeforeLast('.').lowercase()
            if (base.length >= 3 && (low.endsWith("/$base.png") || low.contains("${base}_spectrogram"))) {
                return false
            }
        }
        return true
    }

    fun detectAudioFormatFromHeader(headerBytes: ByteArray, contentType: String = ""): String? {
        if (headerBytes.size < 4) return null
        val b0 = headerBytes[0].toInt() and 0xFF
        val b1 = headerBytes[1].toInt() and 0xFF
        val b2 = headerBytes[2].toInt() and 0xFF
        val b3 = headerBytes[3].toInt() and 0xFF

        val asciiPrefix = String(headerBytes, 0, minOf(headerBytes.size, 64), Charsets.ISO_8859_1)
            .trimStart()
            .lowercase()
        if (asciiPrefix.startsWith("<!doctype") ||
            asciiPrefix.startsWith("<html") ||
            asciiPrefix.startsWith("<?xml") ||
            asciiPrefix.startsWith("<error") ||
            asciiPrefix.startsWith("{") ||
            asciiPrefix.startsWith("[")
        ) {
            return null
        }

        val mime = contentType.lowercase()
        if (mime.contains("text/html") ||
            mime.contains("application/json") ||
            mime.contains("application/xml") ||
            mime.contains("text/xml") ||
            mime.contains("text/plain")
        ) {
            return null
        }

        if (b0 == 0x49 && b1 == 0x44 && b2 == 0x33) return "MP3"
        if (b0 == 0xFF && (b1 and 0xE0) == 0xE0 && b1 != 0xFF) {
            if (b1 == 0xF1 || b1 == 0xF9) return "AAC"
            return "MP3"
        }
        if (b0 == 0x4F && b1 == 0x67 && b2 == 0x67 && b3 == 0x53) return "OGG"
        if (b0 == 0x66 && b1 == 0x4C && b2 == 0x61 && b3 == 0x43) return "FLAC"
        if (headerBytes.size >= 8 &&
            headerBytes[4].toInt() == 0x66 &&
            headerBytes[5].toInt() == 0x74 &&
            headerBytes[6].toInt() == 0x79 &&
            headerBytes[7].toInt() == 0x70
        ) {
            return "M4A"
        }
        if (b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46 &&
            headerBytes.size >= 12 &&
            headerBytes[8].toInt() == 0x57 &&
            headerBytes[9].toInt() == 0x41 &&
            headerBytes[10].toInt() == 0x56 &&
            headerBytes[11].toInt() == 0x45
        ) {
            return "WAV"
        }
        var nonZeroIdx = 0
        while (nonZeroIdx < minOf(headerBytes.size - 3, 512) && headerBytes[nonZeroIdx].toInt() == 0) {
            nonZeroIdx++
        }
        if (nonZeroIdx in 1 until headerBytes.size - 3) {
            val z0 = headerBytes[nonZeroIdx].toInt() and 0xFF
            val z1 = headerBytes[nonZeroIdx + 1].toInt() and 0xFF
            val z2 = headerBytes[nonZeroIdx + 2].toInt() and 0xFF
            if ((z0 == 0x49 && z1 == 0x44 && z2 == 0x33) || (z0 == 0xFF && (z1 and 0xE0) == 0xE0 && z1 != 0xFF)) {
                return "MP3"
            }
        }
        if (mime.startsWith("audio/")) {
            return when {
                mime.contains("mpeg") || mime.contains("mp3") -> "MP3"
                mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac") -> "M4A"
                mime.contains("ogg") || mime.contains("opus") -> "OGG"
                mime.contains("flac") -> "FLAC"
                mime.contains("wav") -> "WAV"
                else -> "AUDIO"
            }
        }
        return null
    }

    fun buildQualityLabel(format: String, declaredBitrateKbps: Int, sizeBytes: Long, durationMs: Long): Pair<Int, String> {
        val computedKbps = when {
            declaredBitrateKbps >= MIN_VALID_BITRATE_KBPS -> declaredBitrateKbps
            sizeBytes > 0L && durationMs >= 5_000L -> {
                ((sizeBytes * 8.0) / (durationMs / 1000.0) / 1000.0).toInt().coerceIn(0, 1411)
            }
            else -> 0
        }
        val cleanFmt = format.trim().uppercase().ifBlank { "MP3" }
            .replace("VBR MP3", "MP3")
            .replace("OGG VORBIS", "OGG")
            .take(8)
        val label = if (computedKbps >= MIN_VALID_BITRATE_KBPS) {
            "$cleanFmt • ${computedKbps} kbps"
        } else {
            cleanFmt
        }
        return computedKbps to label
    }

    suspend fun validateStreamLive(
        rawUrl: String,
        isPreview: Boolean = false,
        declaredDurationMs: Long = 0L,
        declaredBitrateKbps: Int = 0,
        timeoutMs: Int = 6500
    ): AudioStreamValidationResult = withContext(Dispatchers.IO) {
        if (!LicensedAudioPolicy.isAllowedStreamUrl(rawUrl)) {
            return@withContext AudioStreamValidationResult(
                valid = false,
                rejectionReason = AudioRejectionReason.BLOCKED_HOST_OR_LICENSE,
                detail = "Host blocked or non-HTTPS: ${rawUrl.take(60)}"
            )
        }
        if (!isPreview && declaredDurationMs in 1L until MIN_FULL_TRACK_DURATION_MS) {
            return@withContext AudioStreamValidationResult(
                valid = false,
                rejectionReason = AudioRejectionReason.TOO_SHORT_OR_EMPTY,
                detail = "Duration ${declaredDurationMs / 1000}s < 45s"
            )
        }

        var current = rawUrl
        repeat(5) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs
                    setRequestProperty("User-Agent", "TahaddiAloqool/14.0 (https://almajhool-dev.github.io/tahaddi-aloqool/)")
                    setRequestProperty("Range", "bytes=0-2047")
                    setRequestProperty("Accept", "audio/*,*/*;q=0.5")
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location").orEmpty().trim()
                    if (loc.isBlank()) {
                        return@withContext AudioStreamValidationResult(
                            valid = false,
                            rejectionReason = AudioRejectionReason.UNREACHABLE_OR_EXPIRED,
                            detail = "Empty redirect ($code)"
                        )
                    }
                    val nextUrl = if (loc.startsWith("http", ignoreCase = true)) loc else URL(URL(current), loc).toString()
                    if (!LicensedAudioPolicy.isAllowedStreamUrl(nextUrl)) {
                        return@withContext AudioStreamValidationResult(
                            valid = false,
                            rejectionReason = AudioRejectionReason.BLOCKED_HOST_OR_LICENSE,
                            detail = "Redirected to blocked host"
                        )
                    }
                    current = nextUrl
                } else if (code in 200..299) {
                    val cType = conn.contentType.orEmpty()
                    val totalSize = parseTotalBytes(
                        contentRange = conn.getHeaderField("Content-Range"),
                        contentLength = conn.contentLengthLong
                    )
                    val buf = ByteArray(2048)
                    val readCount = runCatching {
                        conn.inputStream.use { stream ->
                            var totalRead = 0
                            while (totalRead < buf.size) {
                                val n = stream.read(buf, totalRead, buf.size - totalRead)
                                if (n <= 0) break
                                totalRead += n
                            }
                            totalRead
                        }
                    }.getOrDefault(0)

                    if (readCount < 16) {
                        return@withContext AudioStreamValidationResult(
                            valid = false,
                            rejectionReason = AudioRejectionReason.TOO_SHORT_OR_EMPTY,
                            detail = "Empty stream body ($readCount bytes)"
                        )
                    }
                    val headerSlice = if (readCount == buf.size) buf else buf.copyOf(readCount)
                    val fmt = detectAudioFormatFromHeader(headerSlice, cType)
                        ?: return@withContext AudioStreamValidationResult(
                            valid = false,
                            rejectionReason = AudioRejectionReason.INVALID_AUDIO_FORMAT,
                            detail = "Invalid audio header (mime=$cType)"
                        )

                    val minBytes = if (isPreview) MIN_PREVIEW_BYTES else MIN_FULL_TRACK_BYTES
                    if (totalSize > 0L && totalSize < minBytes) {
                        return@withContext AudioStreamValidationResult(
                            valid = false,
                            rejectionReason = AudioRejectionReason.TOO_SHORT_OR_EMPTY,
                            detail = "File too small (${totalSize / 1024} KB)"
                        )
                    }

                    val (kbps, qualLabel) = buildQualityLabel(fmt, declaredBitrateKbps, totalSize, declaredDurationMs)
                    if (kbps in 1 until MIN_VALID_BITRATE_KBPS) {
                        return@withContext AudioStreamValidationResult(
                            valid = false,
                            rejectionReason = AudioRejectionReason.LOW_BITRATE_OR_CORRUPT,
                            detail = "Bitrate too low (${kbps} kbps)"
                        )
                    }

                    return@withContext AudioStreamValidationResult(
                        valid = true,
                        resolvedUrl = current,
                        contentLengthBytes = totalSize,
                        detectedFormat = fmt,
                        estimatedBitrateKbps = kbps,
                        qualityLabel = qualLabel
                    )
                } else {
                    return@withContext AudioStreamValidationResult(
                        valid = false,
                        rejectionReason = AudioRejectionReason.UNREACHABLE_OR_EXPIRED,
                        detail = "HTTP $code"
                    )
                }
            } catch (e: Throwable) {
                return@withContext AudioStreamValidationResult(
                    valid = false,
                    rejectionReason = AudioRejectionReason.UNREACHABLE_OR_EXPIRED,
                    detail = e.javaClass.simpleName + ": " + (e.message?.take(60) ?: "network error")
                )
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
        AudioStreamValidationResult(
            valid = false,
            rejectionReason = AudioRejectionReason.UNREACHABLE_OR_EXPIRED,
            detail = "Too many redirects"
        )
    }

    internal fun parseTotalBytes(contentRange: String?, contentLength: Long): Long {
        if (!contentRange.isNullOrBlank()) {
            val slashIdx = contentRange.lastIndexOf('/')
            if (slashIdx >= 0 && slashIdx + 1 < contentRange.length) {
                val parsed = contentRange.substring(slashIdx + 1).trim().toLongOrNull()
                if (parsed != null && parsed > 0L) return parsed
            }
        }
        return contentLength
    }
}
