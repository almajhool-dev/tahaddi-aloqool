package com.tahaddi.aloqool.data.local

import kotlinx.coroutines.Dispatchers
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
    val category: String = "nasheed", // nasheed, latmiyat, calm, sad, oriental, clips
    val streamUrl: String = "",
    val licenseName: String = "Creative Commons",
    val licenseUrl: String = "",
    val sourceName: String = "Internet Archive (CC/PD)",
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
    val licenseName: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

/**
 * Pure Kotlin Legal Audio Licensing & Consent-Gated Sync Policy (JVM unit-testable).
 * - Strictly blocks YouTube/Spotify/SoundCloud unauthorized scraping URLs.
 * - Requires explicit Creative Commons, Public Domain, or Owner-Licensed audio attribution.
 * - Strictly enforces Friend Consent before synchronized playback can start!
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
            lowLic == "owner_licensed"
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
}

/**
 * Audio-Only Licensed Streaming Catalog powered by Internet Archive Creative Commons / Public Domain API
 * plus Owner-curated licensed Firestore `audio_tracks`.
 * ZERO video streams, ZERO unlicensed scraping, 100% free & legal!
 */
object LicensedAudioCatalog {

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    val categories: List<Pair<String, String>> = listOf(
        "all" to "الكل",
        "nasheed" to "أناشيد مرخّصة",
        "latmiyat" to "لطميات ومقاطع المالك",
        "calm" to "موسيقى هادئة",
        "sad" to "موسيقى حزينة",
        "oriental" to "شرقي وعود",
        "favorites" to "المفضلة",
        "recent" to "سجل الاستماع"
    )

    /**
     * Verified Creative Commons / Public Domain tracks pre-checked against Internet Archive metadata API.
     */
    val curatedTracks: List<LicensedAudioTrack> = listOf(
        LicensedAudioTrack(
            id = "ia_MuhammadNabeena_201508",
            title = "أنشودة محمد نبينا",
            artist = "أبو قاسم",
            category = "nasheed",
            streamUrl = "https://archive.org/download/MuhammadNabeena_201508/Muhammad%20Nabeena.mp3",
            licenseName = "Public Domain Mark 1.0",
            licenseUrl = "https://creativecommons.org/publicdomain/mark/1.0/",
            sourceName = "Internet Archive (Public Domain)",
            durationLabel = "مرخّص عام"
        ),
        LicensedAudioTrack(
            id = "ia_hobaha",
            title = "حبها في قلبي (أنشودة)",
            artist = "جهاد اليافعي",
            category = "nasheed",
            streamUrl = "https://archive.org/download/hobaha/Hobaha.mp3",
            licenseName = "Public Domain Mark 1.0",
            licenseUrl = "https://creativecommons.org/publicdomain/mark/1.0/",
            sourceName = "Internet Archive (Public Domain)",
            durationLabel = "مرخّص عام"
        ),
        LicensedAudioTrack(
            id = "ia_071papaPIANO",
            title = "معزوفة بيانو هادئة للتأمل والدراسة",
            artist = "Salvador Bergoñón Valera",
            category = "calm",
            streamUrl = "https://archive.org/download/071papaPIANOELECTRICO1ORGANODEFUELLE/071papa%20PIANO%20ELECTRICO%201%20-%20ORGANO%20DE%20FUELLE.mp3",
            licenseName = "CC BY-NC-ND 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by-nc-nd/3.0/",
            sourceName = "Internet Archive (CC)",
            durationLabel = "هادئة"
        ),
        LicensedAudioTrack(
            id = "ia_brset050506",
            title = "أجواء هادئة للتركيز — Plane of the Ecliptic",
            artist = "Stuart McDonald",
            category = "calm",
            streamUrl = "https://archive.org/download/brset050506/1_plane-of-the-ecliptic/1_plane-of-the-ecliptic.mp3",
            licenseName = "CC BY-NC-ND 2.0",
            licenseUrl = "https://creativecommons.org/licenses/by-nc-nd/2.0/",
            sourceName = "Internet Archive (CC)",
            durationLabel = "هادئة"
        ),
        LicensedAudioTrack(
            id = "ia_jamendo_592055",
            title = "يوم حزين — موسيقى هادئة (Sad Day)",
            artist = "WigwamStudio",
            category = "sad",
            streamUrl = "https://archive.org/download/jamendo-592055/01-2229560-WigwamStudio-Sad%20Day.mp3",
            licenseName = "CC BY-NC-ND 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by-nc-nd/3.0/",
            sourceName = "Jamendo / Internet Archive (CC)",
            durationLabel = "حزينة"
        ),
        LicensedAudioTrack(
            id = "ia_jamendo_602747",
            title = "فالس الغيتار الحزين (Acoustic Guitar Waltz)",
            artist = "ForestMusic",
            category = "sad",
            streamUrl = "https://archive.org/download/jamendo-602747/01-2252902-ForestMusic-Sad%20Lyrical%20Acoustic%20Guitar%20Waltz.mp3",
            licenseName = "CC BY-NC-ND 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by-nc-nd/3.0/",
            sourceName = "Jamendo / Internet Archive (CC)",
            durationLabel = "حزينة"
        ),
        LicensedAudioTrack(
            id = "ia_jamendo_609986",
            title = "بيانو وتشيلو كلاسيكي شاعري",
            artist = "Michael Lerm",
            category = "sad",
            streamUrl = "https://archive.org/download/jamendo-609986/01-2268404-michael%20lerm-Lyrical%20Wedding%20Piano%20and%20Cello.mp3",
            licenseName = "CC BY-NC-ND 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by-nc-nd/3.0/",
            sourceName = "Jamendo / Internet Archive (CC)",
            durationLabel = "كلاسيكي"
        ),
        LicensedAudioTrack(
            id = "ia_jamendo_611646",
            title = "رحلة شرقية — موسيقى عربية (Eastern Quest)",
            artist = "Music-Panda",
            category = "oriental",
            streamUrl = "https://archive.org/download/jamendo-611646/01-2270284-Music-Panda-Eastern%20Quest.mp3",
            licenseName = "CC BY-NC-ND 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by-nc-nd/3.0/",
            sourceName = "Jamendo / Internet Archive (CC)",
            durationLabel = "شرقي"
        ),
        LicensedAudioTrack(
            id = "ia_jamendo_620750",
            title = "سيف العرب — موسيقى شرقية حماسية",
            artist = "Soundrider (YSG)",
            category = "oriental",
            streamUrl = "https://archive.org/download/jamendo-620750/01-2291962-Soundrider_YSG_-Arab%20Sword.mp3",
            licenseName = "CC BY-ND 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by-nd/3.0/",
            sourceName = "Jamendo / Internet Archive (CC)",
            durationLabel = "شرقي"
        )
    )

    /**
     * Live Audio-Only Creative Commons / Public Domain Search via Internet Archive official API.
     * Every returned item is verified against `LicensedAudioPolicy.isAllowedLicense(...)`.
     */
    suspend fun searchInternetArchiveLicensed(query: String, category: String): List<LicensedAudioTrack> =
        withContext(Dispatchers.IO) {
            val cleanQuery = query.trim().replace(Regex("""["'()\\]"""), " ")
            if (cleanQuery.length < 2) return@withContext emptyList()
            val solrQ = "mediatype:audio AND (licenseurl:*creativecommons* OR licenseurl:*publicdomain*) AND (title:($cleanQuery) OR subject:($cleanQuery) OR creator:($cleanQuery))"
            val url = "https://archive.org/advancedsearch.php?q=${URLEncoder.encode(solrQ, "UTF-8")}&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=licenseurl&rows=6&output=json"

            val out = mutableListOf<LicensedAudioTrack>()
            runCatching {
                val req = Request.Builder().url(url).header("User-Agent", "TahaddiAloqool/8.0").build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string().orEmpty()
                    val docs = JSONObject(body).optJSONObject("response")?.optJSONArray("docs") ?: return@use
                    for (i in 0 until minOf(docs.length(), 5)) {
                        val doc = docs.optJSONObject(i) ?: continue
                        val ident = doc.optString("identifier").takeIf { it.isNotBlank() } ?: continue
                        val licUrl = doc.optString("licenseurl").orEmpty()
                        val title = doc.optString("title").ifBlank { ident }
                        val creator = doc.optString("creator").ifBlank { "Creative Commons Artist" }
                        val mp3Name = fetchFirstMp3Filename(ident) ?: continue
                        val encodedMp3 = URLEncoder.encode(mp3Name, "UTF-8").replace("+", "%20")
                        val streamUrl = "https://archive.org/download/$ident/$encodedMp3"
                        if (LicensedAudioPolicy.isAllowedLicense(licUrl, streamUrl)) {
                            out.add(
                                LicensedAudioTrack(
                                    id = "ia_$ident",
                                    title = title,
                                    artist = creator,
                                    category = if (category in setOf("all", "favorites", "recent")) "nasheed" else category,
                                    streamUrl = streamUrl,
                                    licenseName = licUrl.substringAfter("creativecommons.org/").trimEnd('/').uppercase().ifBlank { "Creative Commons" },
                                    licenseUrl = licUrl,
                                    sourceName = "Internet Archive (CC/PD)"
                                )
                            )
                        }
                    }
                }
            }
            out
        }

    private fun fetchFirstMp3Filename(identifier: String): String? = runCatching {
        val req = Request.Builder()
            .url("https://archive.org/metadata/$identifier/files")
            .header("User-Agent", "TahaddiAloqool/8.0")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("result") ?: return@use null
            for (i in 0 until arr.length()) {
                val f = arr.optJSONObject(i) ?: continue
                val name = f.optString("name")
                if (name.endsWith(".mp3", ignoreCase = true) && !name.contains("_64kb", ignoreCase = true)) {
                    return@use name
                }
            }
            for (i in 0 until arr.length()) {
                val name = arr.optJSONObject(i)?.optString("name").orEmpty()
                if (name.endsWith(".mp3", ignoreCase = true)) return@use name
            }
            null
        }
    }.getOrNull()
}
