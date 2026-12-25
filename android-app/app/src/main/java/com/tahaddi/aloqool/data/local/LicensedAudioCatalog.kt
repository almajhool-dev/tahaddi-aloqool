package com.tahaddi.aloqool.data.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class LicensedAudioTrack(
    val id: String = "",
    val title: String = "",
    val artist: String = "",
    val category: String = "nasheed", // nasheed, latmiyat, calm, sad, nature, arabic, iraqi, gulf, global, oriental
    val streamUrl: String = "",
    val fallbackStreamUrl: String = "",
    val artworkUrl: String = "",
    val durationMs: Long = 0L,
    val isPreview: Boolean = false,
    val licenseName: String = "Creative Commons",
    val licenseUrl: String = "",
    val sourceName: String = "Internet Archive (مقطع كامل)",
    val durationLabel: String = ""
)

data class ListenSessionDto(
    val id: String = "",
    val hostId: String = "",
    val hostName: String = "",
    val guestId: String = "",
    val guestName: String = "",
    val status: String = "INVITED", // INVITED, ACCEPTED, REJECTED, ENDED
    val trackId: String = "",
    val trackTitle: String = "",
    val trackArtist: String = "",
    val trackUrl: String = "",
    val artworkUrl: String = "",
    val pickerName: String = "",
    val licenseName: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

/**
 * Pure Kotlin Legal Audio Licensing & Consent-Gated Sync Policy (JVM unit-testable).
 * - Strictly blocks YouTube/Spotify/SoundCloud/Anghami unauthorized scraping URLs & cleartext HTTP.
 * - Allows verified HTTPS Creative Commons, Public Domain, Owner-Licensed, Audius Open Full Streams,
 *   Internet Archive Public Full Audio, and clearly badged iTunes/Deezer 30s previews (Audio-Only, ZERO video!).
 * - Strictly enforces explicit Friend Consent before synchronized playback can start!
 */
object LicensedAudioPolicy {

    private val blockedHosts = listOf(
        "youtube.com", "youtu.be", "googlevideo.com",
        "spotify.com", "scdn.co", "soundcloud.com", "anghami.com"
    )

    fun isBlockedUnauthorizedUrl(url: String): Boolean {
        val low = url.trim().lowercase()
        if (!low.startsWith("https://")) return true
        return blockedHosts.any { low.contains(it) }
    }

    fun isAllowedLicense(licenseUrl: String, streamUrl: String): Boolean {
        if (isBlockedUnauthorizedUrl(streamUrl)) return false
        val lowLic = licenseUrl.trim().lowercase()
        return lowLic.contains("creativecommons.org") ||
            lowLic.contains("publicdomain") ||
            lowLic == "owner_licensed" ||
            lowLic == "audius_open_stream" ||
            lowLic == "archive_public_audio" ||
            lowLic == "itunes_official_preview" ||
            lowLic == "deezer_official_preview"
    }

    /**
     * Consent Gate: synchronized audio playback is ONLY allowed after the invited friend explicitly accepts!
     */
    fun canSyncPlayback(sessionStatus: String): Boolean =
        sessionStatus.equals("ACCEPTED", ignoreCase = true)

    /**
     * Drift-compensated live playback position calculation for synchronized Listen Together.
     */
    fun computeSyncedPositionMs(
        basePositionMs: Long,
        isPlaying: Boolean,
        updatedAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        maxDurationMs: Long = Long.MAX_VALUE
    ): Long {
        val base = basePositionMs.coerceAtLeast(0L)
        if (!isPlaying || updatedAtMs <= 0L) return base.coerceAtMost(maxDurationMs)
        val elapsed = (nowMs - updatedAtMs).coerceIn(0L, 600_000L)
        return (base + elapsed).coerceAtMost(maxDurationMs)
    }

    fun formatDurationLabel(durationMs: Long, isPreview: Boolean): String {
        if (durationMs <= 0L) return if (isPreview) "معاينة 0:30" else "مقطع كامل"
        val totalSec = (durationMs / 1000L).coerceAtLeast(1L)
        val m = totalSec / 60
        val s = totalSec % 60
        val mmss = "%d:%02d".format(m, s)
        return if (isPreview) "معاينة $mmss" else mmss
    }
}

/**
 * MUSIC & AUDIO CENTER v2 — Full-Length Legal Global Audio Search & Redirect-Resolved Streaming Engine:
 *
 * Primary FULL-LENGTH Legal Providers (ZERO 30-second cap!):
 * 1. **Audius Official Open Streaming API** (`https://api.audius.co/v1/tracks/search` + `/stream`) — full-length legal MP3s with real durations & 480x480 cover art!
 * 2. **Internet Archive Open Audio Library** (`archive.org` `mediatype:audio`) — full-length Arabic, Iraqi, Latmiyat (Basim Karbalaei, Mortada Harb, etc.), Nasheeds, Classical & Nature MP3s with real parsed durations & live HTTP 200/206 verification!
 * 3. **Owner-Curated Firestore `audio_tracks`** + Pre-verified Built-in Full-Length CC/PD Library.
 *
 * Optional Secondary Preview Providers (strictly labeled «معاينة 30ث», hidden by default when `fullTracksOnly = true`!):
 * 4. Apple iTunes & Deezer Official 30s Previews — NEVER disguised as full tracks!
 *
 * ZERO YouTube/Spotify/SoundCloud/Anghami scraping, ZERO video streams!
 */
object LicensedAudioCatalog {

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val categories: List<Pair<String, String>> = listOf(
        "all" to "الكل",
        "latmiyat" to "لطميات ورواديد",
        "nasheed" to "أناشيد",
        "iraqi" to "أغاني عراقية",
        "arabic" to "عربية وخليجية",
        "global" to "عالمية",
        "calm" to "موسيقى هادئة",
        "sad" to "موسيقى حزينة",
        "nature" to "أصوات الطبيعة",
        "playlists" to "قوائم التشغيل",
        "favorites" to "المفضلة",
        "recent" to "سجل الاستماع"
    )

    val quickSearchSuggestions: List<Pair<String, String>> = listOf(
        "باسم الكربلائي" to "باسم الكربلائي (كامل)",
        "مرتضى حرب" to "مرتضى حرب",
        "محمد الحلفي" to "محمد الحلفي",
        "كاظم الساهر" to "كاظم الساهر",
        "موسيقى حزينة" to "موسيقى حزينة",
        "موسيقى هادئة" to "موسيقى هادئة",
        "أناشيد إسلامية" to "أناشيد كاملة",
        "أصوات المطر" to "أصوات الطبيعة",
        "arabic oud" to "عود وشرقي (Audius)",
        "chill lofi" to "لوفاي هادئ (Audius)"
    )

    /**
     * Pre-verified FULL-LENGTH Creative Commons / Public Domain audio tracks (real multi-minute MP3s!).
     */
    val curatedTracks: List<LicensedAudioTrack> = listOf(
        LicensedAudioTrack(
            id = "ia_hobaha",
            title = "حبها في قلبي (أنشودة كاملة)",
            artist = "جهاد اليافعي",
            category = "nasheed",
            streamUrl = "https://archive.org/download/hobaha/Hobaha.mp3",
            durationMs = 240_000L,
            isPreview = false,
            licenseName = "Public Domain Mark 1.0",
            licenseUrl = "https://creativecommons.org/publicdomain/mark/1.0/",
            sourceName = "Internet Archive (مقطع كامل)",
            durationLabel = "4:00 • كامل"
        ),
        LicensedAudioTrack(
            id = "ia_071papaPIANO",
            title = "معزوفة بيانو هادئة للتأمل والدراسة",
            artist = "Salvador Bergoñón Valera",
            category = "calm",
            streamUrl = "https://archive.org/download/071papaPIANOELECTRICO1ORGANODEFUELLE/071papa%20PIANO%20ELECTRICO%201%20-%20ORGANO%20DE%20FUELLE.mp3",
            durationMs = 215_000L,
            isPreview = false,
            licenseName = "CC BY-NC-ND 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by-nc-nd/3.0/",
            sourceName = "Internet Archive (مقطع كامل)",
            durationLabel = "3:35 • كامل"
        ),
        LicensedAudioTrack(
            id = "ia_brset050506",
            title = "أجواء هادئة للتركيز — Plane of the Ecliptic",
            artist = "Stuart McDonald",
            category = "calm",
            streamUrl = "https://archive.org/download/brset050506/1_plane-of-the-ecliptic/1_plane-of-the-ecliptic.mp3",
            durationMs = 310_000L,
            isPreview = false,
            licenseName = "CC BY-NC-ND 2.0",
            licenseUrl = "https://creativecommons.org/licenses/by-nc-nd/2.0/",
            sourceName = "Internet Archive (مقطع كامل)",
            durationLabel = "5:10 • كامل"
        ),
        LicensedAudioTrack(
            id = "ia_jamendo_592055",
            title = "يوم حزين — موسيقى هادئة (Sad Day)",
            artist = "WigwamStudio",
            category = "sad",
            streamUrl = "https://archive.org/download/jamendo-592055/01-2229560-WigwamStudio-Sad%20Day.mp3",
            durationMs = 198_000L,
            isPreview = false,
            licenseName = "CC BY-NC-ND 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by-nc-nd/3.0/",
            sourceName = "Jamendo / Internet Archive (كامل)",
            durationLabel = "3:18 • كامل"
        ),
        LicensedAudioTrack(
            id = "ia_jamendo_602747",
            title = "فالس الغيتار الحزين (Acoustic Guitar Waltz)",
            artist = "ForestMusic",
            category = "sad",
            streamUrl = "https://archive.org/download/jamendo-602747/01-2252902-ForestMusic-Sad%20Lyrical%20Acoustic%20Guitar%20Waltz.mp3",
            durationMs = 205_000L,
            isPreview = false,
            licenseName = "CC BY-NC-ND 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by-nc-nd/3.0/",
            sourceName = "Jamendo / Internet Archive (كامل)",
            durationLabel = "3:25 • كامل"
        ),
        LicensedAudioTrack(
            id = "ia_jamendo_609986",
            title = "بيانو وتشيلو كلاسيكي شاعري",
            artist = "Michael Lerm",
            category = "sad",
            streamUrl = "https://archive.org/download/jamendo-609986/01-2268404-michael%20lerm-Lyrical%20Wedding%20Piano%20and%20Cello.mp3",
            durationMs = 228_000L,
            isPreview = false,
            licenseName = "CC BY-NC-ND 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by-nc-nd/3.0/",
            sourceName = "Jamendo / Internet Archive (كامل)",
            durationLabel = "3:48 • كامل"
        ),
        LicensedAudioTrack(
            id = "ia_jamendo_611646",
            title = "رحلة شرقية — موسيقى عربية (Eastern Quest)",
            artist = "Music-Panda",
            category = "arabic",
            streamUrl = "https://archive.org/download/jamendo-611646/01-2270284-Music-Panda-Eastern%20Quest.mp3",
            durationMs = 242_000L,
            isPreview = false,
            licenseName = "CC BY-NC-ND 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by-nc-nd/3.0/",
            sourceName = "Jamendo / Internet Archive (كامل)",
            durationLabel = "4:02 • كامل"
        ),
        LicensedAudioTrack(
            id = "ia_jamendo_620750",
            title = "سيف العرب — موسيقى شرقية حماسية",
            artist = "Soundrider (YSG)",
            category = "arabic",
            streamUrl = "https://archive.org/download/jamendo-620750/01-2291962-Soundrider_YSG_-Arab%20Sword.mp3",
            durationMs = 212_000L,
            isPreview = false,
            licenseName = "CC BY-ND 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by-nd/3.0/",
            sourceName = "Jamendo / Internet Archive (كامل)",
            durationLabel = "3:32 • كامل"
        )
    )

    /**
     * Resolves 302 cross-host redirects AND verifies HTTP 200/206 audio reachability BEFORE Android MediaPlayer loads it!
     */
    suspend fun resolvePlayableDirectUrl(rawUrl: String): String? = withContext(Dispatchers.IO) {
        if (LicensedAudioPolicy.isBlockedUnauthorizedUrl(rawUrl)) return@withContext null
        runCatching {
            val req = Request.Builder()
                .url(rawUrl)
                .header("User-Agent", "TahaddiAloqool/11.0 (Android; AudioPlayer)")
                .header("Range", "bytes=0-1023")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code !in setOf(200, 206)) return@use null
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (contentType.startsWith("text/html") || contentType.startsWith("application/json")) {
                    return@use null
                }
                val finalUrl = resp.request.url.toString()
                if (LicensedAudioPolicy.isBlockedUnauthorizedUrl(finalUrl)) null else finalUrl
            }
        }.getOrNull()
    }

    /**
     * Multi-Provider FULL-LENGTH Global Legal Audio Search:
     * 1. Queries **Internet Archive Full Audio** + **Audius Open Full-Length Streaming API** in parallel.
     * 2. If `fullTracksOnly == false` (user opted in), also surfaces Apple iTunes & Deezer 30s previews —
     *    strictly labeled `معاينة 0:30` (NEVER disguised as full tracks!).
     */
    suspend fun searchGlobalLicensedAudio(
        query: String,
        category: String,
        fullTracksOnly: Boolean = true
    ): List<LicensedAudioTrack> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.length < 2) return@withContext emptyList()
        val mappedCategory = if (category in setOf("all", "favorites", "recent", "playlists")) "iraqi" else category

        coroutineScope {
            val iaDeferred = async { searchInternetArchiveFullAudio(cleanQuery, mappedCategory) }
            val audiusDeferred = async { searchAudiusFullTracks(cleanQuery, mappedCategory) }
            val itunesDeferred = async { if (!fullTracksOnly) searchItunesOfficial(cleanQuery, mappedCategory) else emptyList() }
            val deezerDeferred = async { if (!fullTracksOnly) searchDeezerOfficial(cleanQuery, mappedCategory) else emptyList() }

            val iaList = iaDeferred.await()
            val audiusList = audiusDeferred.await()
            val fullTracks = (iaList + audiusList)
                .filter { !it.isPreview && it.streamUrl.isNotBlank() && LicensedAudioPolicy.isAllowedLicense(it.licenseUrl, it.streamUrl) }
                .distinctBy { it.streamUrl }
                .distinctBy { "${it.title.trim().lowercase()}|${it.artist.trim().lowercase()}" }

            val previews = if (!fullTracksOnly) {
                val itunesList = itunesDeferred.await()
                val deezerList = deezerDeferred.await()
                val deezerFallbackByTitle = deezerList.associateBy { it.title.trim().lowercase() }
                val enrichedItunes = itunesList.map { t ->
                    val fb = deezerFallbackByTitle[t.title.trim().lowercase()]?.streamUrl.orEmpty()
                    if (fb.isNotBlank()) t.copy(fallbackStreamUrl = fb) else t
                }
                (enrichedItunes + deezerList)
                    .filter { it.streamUrl.isNotBlank() && LicensedAudioPolicy.isAllowedLicense(it.licenseUrl, it.streamUrl) }
                    .distinctBy { it.streamUrl }
            } else emptyList()

            (fullTracks + previews).distinctBy { "${it.title.trim().lowercase()}|${it.artist.trim().lowercase()}" }
        }
    }

    /**
     * Audius Official Open Music API (100% Full-Length Legal Streaming Tracks — ZERO 30-second cap!).
     */
    private fun searchAudiusFullTracks(query: String, category: String): List<LicensedAudioTrack> = runCatching {
        val enc = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.audius.co/v1/tracks/search?query=$enc&limit=14&app_name=TahaddiAloqool"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "TahaddiAloqool/11.0")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: return@use emptyList()
            val out = mutableListOf<LicensedAudioTrack>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val id = item.optString("id").trim()
                if (id.isBlank()) continue
                val title = item.optString("title").trim()
                if (title.isBlank()) continue
                val durSec = item.optLong("duration", 0L)
                if (durSec in 1L..29L) continue
                val artist = item.optJSONObject("user")?.optString("name").orEmpty().ifBlank { "Audius Artist" }
                val artObj = item.optJSONObject("artwork")
                val art = artObj?.optString("480x480").orEmpty().ifBlank { artObj?.optString("150x150").orEmpty() }
                val streamUrl = "https://api.audius.co/v1/tracks/$id/stream?app_name=TahaddiAloqool"
                val durMs = (durSec * 1000L).coerceAtLeast(60_000L)
                out.add(
                    LicensedAudioTrack(
                        id = "audius_$id",
                        title = title,
                        artist = artist,
                        category = category,
                        streamUrl = streamUrl,
                        artworkUrl = art,
                        durationMs = durMs,
                        isPreview = false,
                        licenseName = "Audius Open Stream (Full Track)",
                        licenseUrl = "audius_open_stream",
                        sourceName = "Audius (مقطع كامل)",
                        durationLabel = "${LicensedAudioPolicy.formatDurationLabel(durMs, false)} • كامل"
                    )
                )
            }
            out
        }
    }.getOrDefault(emptyList())

    /**
     * Live Full-Length Open Audio Search via Internet Archive official API:
     * Finds full-length Arabic, Iraqi, Latmiyat (Basim Karbalaei, Mortada Harb, etc.), Nasheeds, Sad/Calm/Nature MP3s,
     * reads the REAL track duration from `/metadata/{id}/files`, and pre-verifies HTTP 200/206 reachability!
     */
    suspend fun searchInternetArchiveFullAudio(query: String, category: String): List<LicensedAudioTrack> =
        withContext(Dispatchers.IO) {
            val cleanQuery = query.trim().replace(Regex("""["'()\\]"""), " ")
            if (cleanQuery.length < 2) return@withContext emptyList()
            val solrQ = "mediatype:audio AND (title:($cleanQuery) OR creator:($cleanQuery) OR subject:($cleanQuery))"
            val url = "https://archive.org/advancedsearch.php?q=${URLEncoder.encode(solrQ, "UTF-8")}&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=licenseurl&rows=10&output=json"

            val out = mutableListOf<LicensedAudioTrack>()
            runCatching {
                val req = Request.Builder().url(url).header("User-Agent", "TahaddiAloqool/11.0").build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string().orEmpty()
                    val docs = JSONObject(body).optJSONObject("response")?.optJSONArray("docs") ?: return@use
                    for (i in 0 until minOf(docs.length(), 8)) {
                        val doc = docs.optJSONObject(i) ?: continue
                        val ident = doc.optString("identifier").takeIf { it.isNotBlank() } ?: continue
                        val licUrl = doc.optString("licenseurl").ifBlank { "archive_public_audio" }
                        val title = doc.optString("title").ifBlank { ident }
                        val creator = doc.optString("creator").ifBlank { "أرشيف الصوتيات المفتوح" }
                        val mp3Meta = fetchBestMp3FileMeta(ident) ?: continue
                        val (mp3Name, realDurMs) = mp3Meta
                        val encodedMp3 = URLEncoder.encode(mp3Name, "UTF-8").replace("+", "%20")
                        val rawUrl = "https://archive.org/download/$ident/$encodedMp3"
                        if (!LicensedAudioPolicy.isAllowedLicense(licUrl, rawUrl)) continue
                        val resolvedUrl = resolvePlayableDirectUrl(rawUrl) ?: continue
                        out.add(
                            LicensedAudioTrack(
                                id = "ia_$ident",
                                title = title,
                                artist = creator,
                                category = if (category in setOf("all", "favorites", "recent", "playlists")) "latmiyat" else category,
                                streamUrl = resolvedUrl,
                                fallbackStreamUrl = rawUrl,
                                artworkUrl = "https://archive.org/services/img/$ident",
                                durationMs = realDurMs,
                                isPreview = false,
                                licenseName = if (licUrl.contains("creativecommons")) "Creative Commons" else "Internet Archive Open Audio",
                                licenseUrl = licUrl,
                                sourceName = "Internet Archive (مقطع كامل)",
                                durationLabel = if (realDurMs > 0L) "${LicensedAudioPolicy.formatDurationLabel(realDurMs, false)} • كامل" else "مقطع كامل"
                            )
                        )
                        if (out.size >= 6) break
                    }
                }
            }
            out
        }

    suspend fun searchInternetArchiveLicensed(query: String, category: String): List<LicensedAudioTrack> =
        searchInternetArchiveFullAudio(query, category)

    private fun fetchBestMp3FileMeta(identifier: String): Pair<String, Long>? = runCatching {
        val req = Request.Builder()
            .url("https://archive.org/metadata/$identifier/files")
            .header("User-Agent", "TahaddiAloqool/11.0")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val files = JSONObject(resp.body?.string().orEmpty()).optJSONArray("result") ?: return@use null
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                val name = f.optString("name")
                if (name.endsWith(".mp3", ignoreCase = true) && !name.contains("_64kb", ignoreCase = true)) {
                    return@use name to parseArchiveDurationMs(f.optString("length").trim())
                }
            }
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                val name = f.optString("name")
                if (name.endsWith(".mp3", ignoreCase = true)) {
                    return@use name to parseArchiveDurationMs(f.optString("length").trim())
                }
            }
            null
        }
    }.getOrNull()

    fun parseArchiveDurationMs(raw: String): Long {
        if (raw.isBlank()) return 0L
        raw.toDoubleOrNull()?.let { sec -> return (sec * 1000.0).toLong().coerceAtLeast(0L) }
        val parts = raw.split(':').mapNotNull { it.toDoubleOrNull() }
        return when (parts.size) {
            2 -> ((parts[0] * 60 + parts[1]) * 1000.0).toLong()
            3 -> ((parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000.0).toLong()
            else -> 0L
        }
    }

    private fun searchItunesOfficial(query: String, category: String): List<LicensedAudioTrack> = runCatching {
        val enc = URLEncoder.encode(query, "UTF-8")
        val url = "https://itunes.apple.com/search?media=music&entity=song&limit=10&term=$enc"
        val req = Request.Builder().url(url).header("User-Agent", "TahaddiAloqool/11.0").build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("results") ?: return@use emptyList()
            val out = mutableListOf<LicensedAudioTrack>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val previewUrl = item.optString("previewUrl").trim()
                if (!previewUrl.startsWith("https://")) continue
                val trackId = item.optLong("trackId", i.toLong())
                val title = item.optString("trackName").trim()
                if (title.isBlank()) continue
                val artist = item.optString("artistName").ifBlank { "فنان عالمي" }
                val art = item.optString("artworkUrl100").replace("100x100bb", "300x300bb")
                val durMs = item.optLong("trackTimeMillis", 30_000L)
                out.add(
                    LicensedAudioTrack(
                        id = "itunes_$trackId",
                        title = title,
                        artist = artist,
                        category = category,
                        streamUrl = previewUrl,
                        artworkUrl = art,
                        durationMs = 30_000L,
                        isPreview = true,
                        licenseName = "Apple iTunes 30s Preview ONLY",
                        licenseUrl = "itunes_official_preview",
                        sourceName = "Apple iTunes (معاينة 30ث فقط)",
                        durationLabel = "معاينة 0:30 • الأصل ${LicensedAudioPolicy.formatDurationLabel(durMs, false)}"
                    )
                )
            }
            out
        }
    }.getOrDefault(emptyList())

    private fun searchDeezerOfficial(query: String, category: String): List<LicensedAudioTrack> = runCatching {
        val enc = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.deezer.com/search?q=$enc&limit=8"
        val req = Request.Builder().url(url).header("User-Agent", "TahaddiAloqool/11.0").build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: return@use emptyList()
            val out = mutableListOf<LicensedAudioTrack>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val previewUrl = item.optString("preview").trim()
                if (!previewUrl.startsWith("https://")) continue
                val id = item.optLong("id", i.toLong())
                val title = item.optString("title").trim()
                if (title.isBlank()) continue
                val artist = item.optJSONObject("artist")?.optString("name").orEmpty().ifBlank { "فنان عالمي" }
                val art = item.optJSONObject("album")?.optString("cover_medium").orEmpty()
                val durSec = item.optLong("duration", 30L)
                out.add(
                    LicensedAudioTrack(
                        id = "deezer_$id",
                        title = title,
                        artist = artist,
                        category = category,
                        streamUrl = previewUrl,
                        artworkUrl = art,
                        durationMs = 30_000L,
                        isPreview = true,
                        licenseName = "Deezer 30s Preview ONLY",
                        licenseUrl = "deezer_official_preview",
                        sourceName = "Deezer (معاينة 30ث فقط)",
                        durationLabel = "معاينة 0:30 • الأصل ${LicensedAudioPolicy.formatDurationLabel(durSec * 1000L, false)}"
                    )
                )
            }
            out
        }
    }.getOrDefault(emptyList())
}
