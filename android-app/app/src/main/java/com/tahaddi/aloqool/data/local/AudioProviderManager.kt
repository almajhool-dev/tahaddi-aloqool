package com.tahaddi.aloqool.data.local

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Collections

data class ArtistAlbumGroup(
    val albumTitle: String,
    val coverUrl: String,
    val tracks: List<LicensedAudioTrack>
)

data class ArtistProfileBundle(
    val displayName: String,
    val canonicalEn: String,
    val isRadood: Boolean,
    val categoryId: String,
    val portraitUrl: String,
    val allFullTracks: List<LicensedAudioTrack>,
    val previewOnlyTracks: List<LicensedAudioTrack>,
    val albums: List<ArtistAlbumGroup>,
    val latmiyatTracks: List<LicensedAudioTrack>,
    val qasaidTracks: List<LicensedAudioTrack>,
    val songTracks: List<LicensedAudioTrack>,
    val otherTracks: List<LicensedAudioTrack>,
    val contributingSources: List<String>
)

data class ProviderBatch(
    val sourceId: AudioSourceId,
    val tracks: List<LicensedAudioTrack>,
    val scanned: Int,
    val rejected: Int,
    val succeeded: Boolean = true
)

/**
 * AUDIO PROVIDER MANAGER (v14.0.0 — Full-Track Streaming Orchestrator):
 *
 * Manages ALL legal audio providers in parallel with strict fault-tolerance, explicit
 * `StreamAvailability` classification (`FULL_STREAM` vs `PREVIEW_ONLY` vs `UNAVAILABLE`),
 * automatic preview-to-full upgrading, anti-spam Archive queries (zero 604-page Quran tag spam!),
 * full album & anthology expansion, and dedicated Artist / Radood Profile loading.
 *
 * If ANY provider fails or is disabled, all remaining healthy providers continue uninterrupted!
 */
object AudioProviderManager {

    private const val CACHE_TTL_MS = 10 * 60 * 1000L
    private const val CACHE_MAX_ENTRIES = 64

    private data class SearchCacheEntry(val result: AudioDiscoveryResult, val storedAtMs: Long)
    private data class ArtistCacheEntry(val profile: ArtistProfileBundle, val storedAtMs: Long)

    private val searchCache: MutableMap<String, SearchCacheEntry> = Collections.synchronizedMap(
        object : LinkedHashMap<String, SearchCacheEntry>(CACHE_MAX_ENTRIES + 1, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SearchCacheEntry>?): Boolean =
                size > CACHE_MAX_ENTRIES
        }
    )

    private val artistCache: MutableMap<String, ArtistCacheEntry> = Collections.synchronizedMap(
        object : LinkedHashMap<String, ArtistCacheEntry>(33, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ArtistCacheEntry>?): Boolean =
                size > 32
        }
    )

    fun clearCache() {
        searchCache.clear()
        artistCache.clear()
    }

    /**
     * Multi-provider parallel search with:
     * 1. Anti-spam clean `title:`/`creator:` full-length Archive + Archive Music + Audius + Wikimedia + Jamendo v3 + Owner Cloud.
     * 2. Fault-tolerant isolation: failure of Provider #1 NEVER halts the search.
     * 3. Automatic Preview-to-Full Upgrade: whenever `PREVIEW_ONLY` candidates exist alongside matching
     *    `FULL_STREAM` tracks, the 30s preview is dropped and upgraded to the verified `FULL_STREAM`!
     * 4. Zero false positives & strict 15-category isolation.
     */
    suspend fun search(
        query: String,
        selectedCategory: String = "all",
        fullTracksOnly: Boolean = true,
        cloudTracks: List<LicensedAudioTrack> = emptyList(),
        localTracks: List<LicensedAudioTrack> = LicensedAudioCatalog.curatedTracks,
        validateLiveStreams: Boolean = true,
        maxResults: Int = 40,
        expandedArtistOrAlbumMode: Boolean = false
    ): AudioDiscoveryResult = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        val parsed = SmartAudioDiscoveryEngine.analyzeQuery(cleanQuery, selectedCategory)
        if (parsed.normalized.length < 2) {
            return@withContext AudioDiscoveryResult(
                tracks = emptyList(),
                query = cleanQuery,
                detectedIntentLabel = parsed.intent.labelAr,
                detectedCategory = parsed.targetCategoryHint,
                totalScanned = 0,
                totalRejected = 0,
                fromCache = false,
                emptyMessage = SmartAudioDiscoveryEngine.EMPTY_SEARCH_MESSAGE_AR
            )
        }

        val expandMode = expandedArtistOrAlbumMode ||
            parsed.intent == AudioQueryIntent.ALBUM ||
            parsed.intent == AudioQueryIntent.RADOOD_ARTIST ||
            parsed.matchedEntity != null

        val cacheKey = "${parsed.normalized}|$selectedCategory|$fullTracksOnly|$expandMode|${cloudTracks.size}"
        val now = System.currentTimeMillis()
        searchCache[cacheKey]?.let { cached ->
            if (now - cached.storedAtMs < CACHE_TTL_MS) {
                return@withContext cached.result.copy(fromCache = true)
            }
        }

        var scannedTotal = 0
        var rejectedTotal = 0
        val fullStreamTracks = Collections.synchronizedList(mutableListOf<LicensedAudioTrack>())
        val previewOnlyTracks = Collections.synchronizedList(mutableListOf<LicensedAudioTrack>())

        // 1. Run ALL enabled FULL_STREAM providers in parallel (isolated with runCatching!)
        coroutineScope {
            val fullJobs = listOf(
                async {
                    runProviderSafe(AudioSourceId.OWNER_CLOUD) {
                        searchOwnerCloudAndLocal(parsed, selectedCategory, fullTracksOnly, cloudTracks, localTracks)
                    }
                },
                async {
                    runProviderSafe(AudioSourceId.INTERNET_ARCHIVE) {
                        searchInternetArchiveProvider(
                            parsed = parsed,
                            selectedCategory = selectedCategory,
                            validateLive = validateLiveStreams,
                            musicCollectionOnly = false,
                            expandMode = expandMode
                        )
                    }
                },
                async {
                    runProviderSafe(AudioSourceId.INTERNET_ARCHIVE_MUSIC) {
                        searchInternetArchiveProvider(
                            parsed = parsed,
                            selectedCategory = selectedCategory,
                            validateLive = validateLiveStreams,
                            musicCollectionOnly = true,
                            expandMode = expandMode
                        )
                    }
                },
                async {
                    runProviderSafe(AudioSourceId.AUDIUS) {
                        searchAudiusProvider(parsed, selectedCategory, validateLiveStreams)
                    }
                },
                async {
                    val wikiRelevant = parsed.intent in setOf(
                        AudioQueryIntent.CALM_MUSIC, AudioQueryIntent.SAD_MUSIC,
                        AudioQueryIntent.SOUNDTRACK, AudioQueryIntent.GLOBAL_SONG,
                        AudioQueryIntent.GENERAL
                    ) && parsed.matchedEntity?.isRadood != true
                    if (wikiRelevant) {
                        runProviderSafe(AudioSourceId.WIKIMEDIA) {
                            searchWikimediaProvider(parsed, selectedCategory, validateLiveStreams)
                        }
                    } else ProviderBatch(AudioSourceId.WIKIMEDIA, emptyList(), 0, 0)
                },
                async {
                    runProviderSafe(AudioSourceId.JAMENDO) {
                        searchJamendoProvider(parsed, selectedCategory, validateLiveStreams)
                    }
                }
            )

            // Secondary PREVIEW_ONLY providers — strictly opt-in when fullTracksOnly == false!
            val previewJobs = if (!fullTracksOnly) {
                listOf(
                    async {
                        runProviderSafe(AudioSourceId.ITUNES_PREVIEW) {
                            searchItunesPreviewProvider(parsed, selectedCategory, validateLiveStreams)
                        }
                    },
                    async {
                        runProviderSafe(AudioSourceId.DEEZER_PREVIEW) {
                            searchDeezerPreviewProvider(parsed, selectedCategory, validateLiveStreams)
                        }
                    }
                )
            } else emptyList()

            for (batch in fullJobs.awaitAll()) {
                scannedTotal += batch.scanned
                rejectedTotal += batch.rejected
                fullStreamTracks.addAll(batch.tracks)
            }
            for (batch in previewJobs.awaitAll()) {
                scannedTotal += batch.scanned
                rejectedTotal += batch.rejected
                previewOnlyTracks.addAll(batch.tracks)
            }
        }

        // 2. AUTO-UPGRADE FROM PREVIEW TO FULL STREAM (Section 5):
        // Never display a 30s preview when a verified FULL_STREAM of the same work already exists!
        val fullKeys = HashSet<String>()
        val fullTitleStems = HashSet<String>()
        for (ft in fullStreamTracks) {
            val nt = SmartAudioDiscoveryEngine.normalizeArabic(ft.title)
            val na = SmartAudioDiscoveryEngine.normalizeArabic(ft.artist)
            fullKeys.add("$nt|$na")
            if (nt.length >= 4) fullTitleStems.add(nt)
        }

        var upgradedCount = 0
        val survivingPreviews = mutableListOf<LicensedAudioTrack>()
        for (pv in previewOnlyTracks) {
            val nt = SmartAudioDiscoveryEngine.normalizeArabic(pv.title)
            val na = SmartAudioDiscoveryEngine.normalizeArabic(pv.artist)
            val hasFullMatch = "$nt|$na" in fullKeys ||
                (nt.length >= 4 && fullTitleStems.any { it == nt || it.contains(nt) || nt.contains(it) })
            if (hasFullMatch) {
                upgradedCount++
                rejectedTotal++
                AudioSearchTelemetry.recordRejection(
                    if (pv.sourceIdKey == AudioSourceId.DEEZER_PREVIEW.key) AudioSourceId.DEEZER_PREVIEW else AudioSourceId.ITUNES_PREVIEW,
                    AudioRejectionReason.PREVIEW_UPGRADED_TO_FULL,
                    pv.title
                )
            } else {
                survivingPreviews.add(pv)
            }
        }

        // 3. Deduplicate & sort strictly: FULL_STREAM ALWAYS first, then relevanceScore, then bitrate, then duration!
        val combined = (fullStreamTracks + survivingPreviews)
            .sortedWith(
                compareBy<LicensedAudioTrack> { it.streamAvailability != StreamAvailability.FULL_STREAM || it.isPreview }
                    .thenByDescending { it.relevanceScore }
                    .thenByDescending { it.bitrateKbps }
                    .thenByDescending { it.durationMs }
            )

        val seenUrls = HashSet<String>()
        val seenKeys = HashSet<String>()
        val deduped = mutableListOf<LicensedAudioTrack>()
        for (tr in combined) {
            val normKey = "${SmartAudioDiscoveryEngine.normalizeArabic(tr.title)}|${SmartAudioDiscoveryEngine.normalizeArabic(tr.artist)}|${tr.streamAvailability.name}"
            if (tr.streamUrl in seenUrls || normKey in seenKeys) {
                rejectedTotal++
                continue
            }
            seenUrls.add(tr.streamUrl)
            seenKeys.add(normKey)
            deduped.add(tr)
            if (deduped.size >= maxResults) break
        }

        val fullCnt = deduped.count { it.streamAvailability == StreamAvailability.FULL_STREAM && !it.isPreview }
        val prevCnt = deduped.size - fullCnt
        val avgScore = if (deduped.isNotEmpty()) deduped.map { it.relevanceScore }.average().toInt() else 0
        AudioSearchTelemetry.recordSearchCompleted(cleanQuery, deduped.size, avgScore, fullCnt, prevCnt)

        val result = AudioDiscoveryResult(
            tracks = deduped,
            query = cleanQuery,
            detectedIntentLabel = parsed.intent.labelAr,
            detectedCategory = parsed.targetCategoryHint,
            totalScanned = scannedTotal,
            totalRejected = rejectedTotal,
            fromCache = false,
            emptyMessage = if (deduped.isEmpty()) SmartAudioDiscoveryEngine.EMPTY_SEARCH_MESSAGE_AR else null,
            fullStreamCount = fullCnt,
            previewOnlyCount = prevCnt,
            upgradedFromPreviewCount = upgradedCount,
            contributingSources = deduped.map { it.sourceName }.distinct()
        )
        searchCache[cacheKey] = SearchCacheEntry(result, now)
        result
    }

    /**
     * Dedicated Artist / Radood Profile Page Loader (Section 4):
     * - Gathers ALL verified FULL_STREAM works across all providers (up to 45+ tracks).
     * - Groups real full albums into `ArtistAlbumGroup`.
     * - Separates Latmiyat, Qasaid, Songs, and Other Audio cleanly.
     * - Fetches verified Official Artist Portrait (NEVER accepting a mismatched namesake!).
     */
    suspend fun loadArtistProfile(
        artistName: String,
        cloudTracks: List<LicensedAudioTrack> = emptyList(),
        validateLiveStreams: Boolean = true
    ): ArtistProfileBundle = withContext(Dispatchers.IO) {
        val cleanName = artistName.trim()
        val norm = SmartAudioDiscoveryEngine.normalizeArabic(cleanName)
        val known = SmartAudioDiscoveryEngine.detectKnownEntity(norm)
        val canonicalAr = known?.canonicalAr ?: cleanName
        val canonicalEn = known?.canonicalEn ?: ""
        val cacheKey = "artist|$norm|${cloudTracks.size}"
        val now = System.currentTimeMillis()
        artistCache[cacheKey]?.let { cached ->
            if (now - cached.storedAtMs < CACHE_TTL_MS) return@withContext cached.profile
        }

        coroutineScope {
            val searchDeferred = async {
                search(
                    query = canonicalAr,
                    selectedCategory = "all",
                    fullTracksOnly = false, // Fetch full streams + strictly separate any preview-only commercial tracks
                    cloudTracks = cloudTracks,
                    validateLiveStreams = validateLiveStreams,
                    maxResults = 48,
                    expandedArtistOrAlbumMode = true
                )
            }
            val portraitDeferred = async {
                fetchVerifiedArtistPortrait(canonicalAr, canonicalEn, known)
            }

            val discovery = searchDeferred.await()
            val fullTracks = discovery.tracks.filter { it.streamAvailability == StreamAvailability.FULL_STREAM && !it.isPreview }
            val previewTracks = discovery.tracks.filter { it.streamAvailability == StreamAvailability.PREVIEW_ONLY || it.isPreview }

            val officialPortrait = portraitDeferred.await()
                .ifBlank { fullTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl.orEmpty() }
                .ifBlank { previewTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl.orEmpty() }

            val albumGroups = fullTracks
                .filter { it.album.isNotBlank() }
                .groupBy { it.album.trim() }
                .entries
                .sortedByDescending { it.value.size }
                .map { (albumName, list) ->
                    ArtistAlbumGroup(
                        albumTitle = albumName,
                        coverUrl = list.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl ?: officialPortrait,
                        tracks = list
                    )
                }

            val latmiyat = fullTracks.filter { it.category in setOf("latmiyat", "raddat", "rawadeed") }
            val qasaid = fullTracks.filter { it.category == "qasaid" }
            val songs = fullTracks.filter { it.category in setOf("iraqi", "arabic", "gulf", "global", "nasheed") }
            val others = fullTracks.filter { it !in latmiyat && it !in qasaid && it !in songs }

            val bundle = ArtistProfileBundle(
                displayName = canonicalAr,
                canonicalEn = canonicalEn,
                isRadood = known?.isRadood == true || latmiyat.size + qasaid.size > songs.size,
                categoryId = known?.categoryId ?: fullTracks.firstOrNull()?.category ?: "artists",
                portraitUrl = officialPortrait,
                allFullTracks = fullTracks,
                previewOnlyTracks = previewTracks,
                albums = albumGroups,
                latmiyatTracks = latmiyat,
                qasaidTracks = qasaid,
                songTracks = songs,
                otherTracks = others,
                contributingSources = discovery.contributingSources
            )
            artistCache[cacheKey] = ArtistCacheEntry(bundle, now)
            bundle
        }
    }

    /**
     * Fetches official artist portrait from Deezer Artist Metadata API with STRICT name verification
     * so a namesake (like «ياسر الكربلائي») can NEVER appear on «باسم الكربلائي»'s page!
     */
    private fun fetchVerifiedArtistPortrait(
        canonicalAr: String,
        canonicalEn: String,
        known: KnownAudioEntity?
    ): String {
        val queries = listOfNotNull(
            canonicalEn.takeIf { it.isNotBlank() },
            canonicalAr.takeIf { it.isNotBlank() }
        )
        val validAliases = (known?.aliases.orEmpty() + listOf(canonicalAr, canonicalEn))
            .map { SmartAudioDiscoveryEngine.normalizeArabic(it) }
            .filter { it.length >= 3 }
            .toSet()

        for (q in queries) {
            val enc = URLEncoder.encode(q, "UTF-8")
            val body = httpGetText("https://api.deezer.com/search/artist?q=$enc&limit=5", timeoutMs = 5000) ?: continue
            val arr = parseJsonObject(body)?.jArr("data") ?: continue
            for (i in 0 until arr.size()) {
                val obj = arr[i]?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val returnedName = SmartAudioDiscoveryEngine.normalizeArabic(obj.jStr("name"))
                val matches = validAliases.any { alias ->
                    returnedName == alias || returnedName.contains(alias) || alias.contains(returnedName)
                }
                if (!matches) continue
                val pic = obj.jStr("picture_big").ifBlank { obj.jStr("picture_medium") }
                if (AudioValidationSystem.isRealArtworkUrl(pic) && !pic.contains("images/artist//")) {
                    return pic
                }
            }
        }
        return ""
    }

    private suspend fun runProviderSafe(
        sourceId: AudioSourceId,
        block: suspend () -> ProviderBatch
    ): ProviderBatch {
        if (!AudioSearchTelemetry.isSourceEnabled(sourceId)) {
            return ProviderBatch(sourceId, emptyList(), 0, 0, succeeded = false)
        }
        return try {
            block()
        } catch (e: Throwable) {
            AudioSearchTelemetry.recordSourceCall(sourceId, 0L, 0, 0, e.message ?: "Provider failed")
            ProviderBatch(sourceId, emptyList(), 0, 0, succeeded = false)
        }
    }

    // ============================================================================================
    // PROVIDER 1: OWNER CLOUD & LOCAL VERIFIED LIBRARY (FULL_STREAM)
    // ============================================================================================
    private fun searchOwnerCloudAndLocal(
        parsed: ParsedAudioQuery,
        selectedCategory: String,
        fullTracksOnly: Boolean,
        cloudTracks: List<LicensedAudioTrack>,
        localTracks: List<LicensedAudioTrack>
    ): ProviderBatch {
        val t0 = System.currentTimeMillis()
        var scanned = 0
        var rejected = 0
        val out = mutableListOf<LicensedAudioTrack>()
        for (tr in (cloudTracks + localTracks)) {
            scanned++
            if (fullTracksOnly && (tr.isPreview || tr.streamAvailability != StreamAvailability.FULL_STREAM)) {
                rejected++; continue
            }
            val hygieneErr = AudioValidationSystem.checkMetadataHygiene(
                title = tr.title, artist = tr.artist, sourceName = tr.sourceName,
                durationMs = tr.durationMs, isPreview = tr.isPreview
            )
            if (hygieneErr != null) {
                AudioSearchTelemetry.recordRejection(AudioSourceId.OWNER_CLOUD, hygieneErr, tr.title)
                rejected++; continue
            }
            val realCat = SmartAudioDiscoveryEngine.classifyTrackCategory(tr.title, tr.artist, tr.album, tr.licenseName, tr.category)
            if (selectedCategory in SmartAudioDiscoveryEngine.CATEGORY_LABEL_MAP && realCat != selectedCategory) {
                rejected++; continue
            }
            val eval = SmartAudioDiscoveryEngine.evaluateMatch(parsed, tr.title, tr.artist, tr.album, tr.sourceName, realCat)
            if (!eval.accepted) {
                rejected++; continue
            }
            out.add(
                tr.copy(
                    category = realCat,
                    streamAvailability = if (tr.isPreview) StreamAvailability.PREVIEW_ONLY else StreamAvailability.FULL_STREAM,
                    sourceIdKey = AudioSourceId.OWNER_CLOUD.key,
                    relevanceScore = eval.score,
                    matchType = eval.matchType,
                    contentValidated = true,
                    qualityLabel = tr.qualityLabel.ifBlank { "MP3 • مرخّص" }
                )
            )
        }
        AudioSearchTelemetry.recordSourceCall(AudioSourceId.OWNER_CLOUD, System.currentTimeMillis() - t0, out.size, rejected)
        return ProviderBatch(AudioSourceId.OWNER_CLOUD, out, scanned, rejected)
    }

    // ============================================================================================
    // PROVIDER 2 & 3: INTERNET ARCHIVE FULL CATALOG + ARCHIVE MUSIC/NETLABELS (FULL_STREAM)
    // ============================================================================================
    internal fun buildCleanArchiveSolrQuery(
        parsed: ParsedAudioQuery,
        musicCollectionOnly: Boolean,
        ignoreExtraWords: Boolean = false
    ): String {
        val excludeNoise = "NOT collection:(librivoxaudio OR podcasts OR radioprograms OR audio_bookspoetry) " +
            "AND NOT title:(مصحف OR تلاوات OR \"رواية ورش\" OR \"604 صفحة\" OR \"604-part\" OR \"قصر المنفصل\")"
        val scopePrefix = if (musicCollectionOnly) {
            "mediatype:audio AND collection:(audio_music OR netlabels OR opensource_audio) AND $excludeNoise"
        } else {
            "mediatype:audio AND $excludeNoise"
        }

        val entity = parsed.matchedEntity
        if (entity != null) {
            // CRITICAL FIX: ALWAYS scope entity aliases to title: OR creator: so Quran tag-spam NEVER hijacks results!
            val aliasParts = entity.aliases.take(5).joinToString(" OR ") { alias ->
                val esc = escapeSolr(alias)
                "title:\"$esc\" OR creator:\"$esc\""
            }
            val entityTokenStems = entity.aliases
                .flatMap { SmartAudioDiscoveryEngine.tokenizeSignificant(it).map { tok -> SmartAudioDiscoveryEngine.stemArabicToken(tok) } }
                .toSet()
            val genericQualifiers = setOf(
                "البوم", "بوم", "البومات", "اصدار", "اصدارات", "اغنيه", "اغاني",
                "لطميه", "لطميات", "قصيده", "قصائد", "قصايد", "رده", "ردات",
                "رادود", "رواديد", "فنان", "موسيقي", "album", "albums"
            )
            val extraWords = if (ignoreExtraWords) emptyList() else {
                parsed.significantTokens.filter { tok ->
                    val st = SmartAudioDiscoveryEngine.stemArabicToken(tok)
                    st !in entityTokenStems && st !in genericQualifiers
                }
            }
            val extraClause = if (extraWords.isNotEmpty()) {
                " AND (" + extraWords.joinToString(" AND ") { tok ->
                    val esc = escapeSolr(tok)
                    val alt = when {
                        esc.endsWith("ه") && esc.length >= 3 -> esc.dropLast(1) + "ة"
                        esc.endsWith("ة") && esc.length >= 3 -> esc.dropLast(1) + "ه"
                        else -> ""
                    }
                    if (alt.isNotBlank()) "(title:$esc OR title:$alt OR description:$esc OR description:$alt)"
                    else "(title:$esc OR description:$esc)"
                } + ")"
            } else ""
            return "$scopePrefix AND ($aliasParts)$extraClause"
        }

        if (parsed.isCategoryBrowseQuery && parsed.targetCategoryHint != null) {
            val browseClause = when (parsed.targetCategoryHint) {
                "latmiyat" -> "(title:\"لطميات حسينية\" OR title:\"لطميات محرم\" OR title:\"باسم الكربلائي\" OR title:\"مرتضى حرب\" OR title:\"سيد فاقد الموسوي\")"
                "raddat" -> "(title:\"ردة حسينية\" OR title:\"ردات حسينية\" OR title:\"شورة حسينية\")"
                "qasaid" -> "(title:\"قصائد حسينية\" OR title:\"قصيدة حسينية\" OR title:\"مجلس حسيني\")"
                "iraqi" -> "(title:\"أغاني عراقية\" OR title:\"اغاني عراقية\" OR title:\"حاتم العراقي\" OR title:\"ماجد المهندس\" OR title:\"حسام الرسام\" OR title:\"كاظم الساهر\" OR title:\"ناظم الغزالي\")"
                "arabic" -> "(title:\"فيروز\" OR title:\"أم كلثوم\" OR title:\"ام كلثوم\" OR title:\"عمرو دياب\" OR title:\"عبد الحليم حافظ\")"
                "sad" -> if (musicCollectionOnly) "(title:sad OR title:melancholy OR title:piano OR title:sorrow)" else "(title:\"موسيقى حزينة\" OR title:\"sad piano\" OR title:\"sad music\" OR title:\"melancholy piano\")"
                "calm" -> if (musicCollectionOnly) "(title:ambient OR title:relaxing OR title:calm OR title:piano OR title:oud)" else "(title:\"موسيقى هادئة\" OR title:\"relaxing piano\" OR title:\"calm ambient\" OR title:\"sleep music\")"
                "soundtrack" -> "(title:\"موسيقى تصويرية\" OR title:\"cinematic soundtrack\" OR title:\"orchestral\" OR title:\"soundtrack\")"
                "nasheed" -> "(title:\"أناشيد إسلامية\" OR title:\"اناشيد اسلامية\" OR title:\"نشيد اسلامي\" OR title:\"ماهر زين\")"
                else -> "title:\"${escapeSolr(parsed.rawQuery)}\""
            }
            return "$scopePrefix AND $browseClause"
        }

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
        val phraseClause = phraseVariants.joinToString(" OR ") { "(title:$it OR creator:$it)" }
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
        return "$scopePrefix AND ($phraseClause$andClause)"
    }

    private suspend fun searchInternetArchiveProvider(
        parsed: ParsedAudioQuery,
        selectedCategory: String,
        validateLive: Boolean,
        musicCollectionOnly: Boolean,
        expandMode: Boolean
    ): ProviderBatch {
        val sourceId = if (musicCollectionOnly) AudioSourceId.INTERNET_ARCHIVE_MUSIC else AudioSourceId.INTERNET_ARCHIVE
        val t0 = System.currentTimeMillis()
        var scanned = 0
        var rejected = 0

        val rowCount = if (expandMode) 18 else 12
        val primaryQuery = buildCleanArchiveSolrQuery(parsed, musicCollectionOnly, ignoreExtraWords = false)
        var body = httpGetText(
            "https://archive.org/advancedsearch.php?q=${URLEncoder.encode(primaryQuery, "UTF-8")}" +
                "&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=subject&fl[]=collection" +
                "&sort[]=downloads+desc&rows=$rowCount&output=json",
            timeoutMs = 8500
        ) ?: run {
            AudioSearchTelemetry.recordSourceCall(sourceId, System.currentTimeMillis() - t0, 0, 0, "No response")
            return ProviderBatch(sourceId, emptyList(), 0, 0, succeeded = false)
        }

        var docs = parseJsonObject(body)?.jObj("response")?.jArr("docs") ?: JsonArray()
        // If user asked for a specific song/album by a known entity and the strict item-title Solr query returned 0 docs
        // (e.g. transliterated Archive album ID while Arabic MP3 titles are inside!), widen Solr to the entity's items
        // while keeping strict per-track evaluateMatch filtering inside inspectArchiveItem!
        if (docs.size() == 0 && parsed.matchedEntity != null) {
            val fallbackQuery = buildCleanArchiveSolrQuery(parsed, musicCollectionOnly, ignoreExtraWords = true)
            if (fallbackQuery != primaryQuery) {
                val fbBody = httpGetText(
                    "https://archive.org/advancedsearch.php?q=${URLEncoder.encode(fallbackQuery, "UTF-8")}" +
                        "&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=subject&fl[]=collection" +
                        "&sort[]=downloads+desc&rows=$rowCount&output=json",
                    timeoutMs = 8500
                )
                if (fbBody != null) {
                    body = fbBody
                    docs = parseJsonObject(body)?.jObj("response")?.jArr("docs") ?: JsonArray()
                }
            }
        }
        val candidateDocs = mutableListOf<JsonObject>()
        for (i in 0 until minOf(docs.size(), if (expandMode) 14 else 9)) {
            val doc = docs[i]?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val ident = doc.jStr("identifier").trim()
            if (ident.isBlank()) continue
            val cols = doc.get("collection")?.toString().orEmpty().lowercase()
            if (cols.contains("librivox") || cols.contains("podcast") || cols.contains("audio_bookspoetry") || cols.contains("radioprograms")) {
                rejected++
                AudioSearchTelemetry.recordRejection(sourceId, AudioRejectionReason.RAW_OR_NOISE_AUDIO, "Excluded collection: $ident")
                continue
            }
            candidateDocs.add(doc)
        }

        val sem = Semaphore(5)
        val maxItemsToInspect = if (expandMode) 12 else 8
        val batches = coroutineScope {
            candidateDocs.take(maxItemsToInspect).map { doc ->
                async(Dispatchers.IO) {
                    sem.withPermit {
                        inspectArchiveItem(doc, parsed, selectedCategory, validateLive, sourceId, expandMode)
                    }
                }
            }.awaitAll()
        }

        val accepted = mutableListOf<LicensedAudioTrack>()
        for (b in batches) {
            scanned += b.scanned
            rejected += b.rejected
            accepted.addAll(b.tracks)
        }
        AudioSearchTelemetry.recordSourceCall(sourceId, System.currentTimeMillis() - t0, accepted.size, rejected)
        return ProviderBatch(sourceId, accepted, scanned, rejected, succeeded = true)
    }

    private suspend fun inspectArchiveItem(
        doc: JsonObject,
        parsed: ParsedAudioQuery,
        selectedCategory: String,
        validateLive: Boolean,
        sourceId: AudioSourceId,
        expandMode: Boolean
    ): ProviderBatch {
        val ident = doc.jStr("identifier").trim()
        val itemTitle = SmartAudioDiscoveryEngine.repairArabicMojibake(doc.jStr("title").ifBlank { ident }.trim())
        val itemCreator = SmartAudioDiscoveryEngine.repairArabicMojibake(doc.jFirstOrStr("creator").trim())
        val itemSubject = doc.get("subject")?.toString().orEmpty()
        val isAlbumItem = itemTitle.contains("البوم") || itemTitle.contains("ألبوم") ||
            itemTitle.contains("Album", ignoreCase = true) || ident.startsWith("Album_", ignoreCase = true)

        val metaBody = httpGetText("https://archive.org/metadata/$ident", timeoutMs = 7500)
            ?: return ProviderBatch(sourceId, emptyList(), 1, 1)

        val root = parseJsonObject(metaBody) ?: return ProviderBatch(sourceId, emptyList(), 1, 1)
        val metaObj = root.jObj("metadata") ?: JsonObject()
        val files = root.jArr("files") ?: return ProviderBatch(sourceId, emptyList(), 1, 1)
        val rawItemAlbum = SmartAudioDiscoveryEngine.repairArabicMojibake(metaObj.jFirstOrStr("album").trim())
        val effectiveItemAlbum = rawItemAlbum.ifBlank {
            if (isAlbumItem) {
                SmartAudioDiscoveryEngine.cleanAudioDisplayTitle(itemTitle, itemTitle)
                    .takeIf { it.length >= 3 && !it.startsWith("@") && !it.contains("http", ignoreCase = true) }
                    .orEmpty()
            } else ""
        }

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

        data class IaCandidate(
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

        val candidates = mutableListOf<IaCandidate>()
        var scanned = 0
        var rejected = 0
        var audioChecked = 0
        val maxAudioScan = if (isAlbumItem || expandMode) 90 else 50

        for (i in 0 until files.size()) {
            if (audioChecked >= maxAudioScan) break
            val f = files[i]?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val fn = f.jStr("name").trim()
            val low = fn.lowercase()
            if (!(low.endsWith(".mp3") || low.endsWith(".m4a") || low.endsWith(".ogg"))) continue
            if (low.contains("_64kb") || low.contains("_sample") || low.contains("preview")) continue
            audioChecked++
            scanned++

            val durMs = SmartAudioDiscoveryEngine.parseArchiveDurationMs(f.jStr("length"))
            val sizeBytes = f.jStr("size").toLongOrNull() ?: 0L
            val declaredBitrate = f.jStr("bitrate").toDoubleOrNull()?.toInt() ?: 0
            val fmt = f.jStr("format").ifBlank { low.substringAfterLast('.').uppercase() }

            val rawTagTitle = SmartAudioDiscoveryEngine.repairArabicMojibake(f.jStr("title").trim())
            val fileTitle = rawTagTitle
                .ifBlank { SmartAudioDiscoveryEngine.cleanAudioDisplayTitle(SmartAudioDiscoveryEngine.repairArabicMojibake(fn), itemTitle) }
                .replace(Regex("""\s*[-–|]\s*YouTube\b.*$""", RegexOption.IGNORE_CASE), "")
                .trim()
            val rawTagArtist = SmartAudioDiscoveryEngine.repairArabicMojibake(f.jStr("artist").trim().ifBlank { itemCreator })
            val fileArtist = SmartAudioDiscoveryEngine.resolveCleanArtist(rawTagArtist, fileTitle, itemTitle)
            val rawAlbum = SmartAudioDiscoveryEngine.repairArabicMojibake(f.jStr("album").trim().ifBlank { effectiveItemAlbum })
            val fileAlbum = if (rawAlbum.startsWith("@") || rawAlbum.contains("http", ignoreCase = true) || rawAlbum.contains(".com", ignoreCase = true)) "" else rawAlbum

            val hygieneErr = AudioValidationSystem.checkMetadataHygiene(
                title = fileTitle,
                artist = fileArtist,
                fileName = fn,
                sourceName = sourceId.displayNameAr,
                durationMs = durMs,
                isPreview = false
            )
            if (hygieneErr != null) {
                rejected++
                AudioSearchTelemetry.recordRejection(sourceId, hygieneErr, fileTitle)
                continue
            }

            if (sizeBytes in 1L until AudioValidationSystem.MIN_FULL_TRACK_BYTES) {
                rejected++
                AudioSearchTelemetry.recordRejection(sourceId, AudioRejectionReason.TOO_SHORT_OR_EMPTY, fileTitle)
                continue
            }
            val (kbps, _) = AudioValidationSystem.buildQualityLabel(fmt, declaredBitrate, sizeBytes, durMs)
            if (kbps in 1 until AudioValidationSystem.MIN_VALID_BITRATE_KBPS) {
                rejected++
                AudioSearchTelemetry.recordRejection(sourceId, AudioRejectionReason.LOW_BITRATE_OR_CORRUPT, fileTitle)
                continue
            }

            val realCat = SmartAudioDiscoveryEngine.classifyTrackCategory(fileTitle, fileArtist, fileAlbum, "$itemTitle $itemSubject", parsed.targetCategoryHint)
            if (selectedCategory in SmartAudioDiscoveryEngine.CATEGORY_LABEL_MAP && realCat != selectedCategory) {
                rejected++
                AudioSearchTelemetry.recordRejection(sourceId, AudioRejectionReason.CATEGORY_MISMATCH, "$fileTitle -> $realCat")
                continue
            }

            val eval = SmartAudioDiscoveryEngine.evaluateMatch(parsed, fileTitle, fileArtist, fileAlbum, "$itemTitle $itemSubject", realCat)
            if (!eval.accepted) {
                rejected++
                AudioSearchTelemetry.recordRejection(sourceId, AudioRejectionReason.RELEVANCE_MISMATCH, fileTitle)
                continue
            }

            candidates.add(
                IaCandidate(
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

        // Expand up to 16 tracks for Full Albums / Radood Collections, 6 for general search!
        val perItemCap = when {
            isAlbumItem -> 16
            expandMode -> 10
            else -> 6
        }

        val bestFiles = candidates
            .groupBy { SmartAudioDiscoveryEngine.normalizeArabic(it.fileName.substringBeforeLast('.')) }
            .values
            .map { group ->
                group.sortedWith(
                    compareBy<IaCandidate> { !it.fileName.endsWith(".mp3", ignoreCase = true) }
                        .thenByDescending { it.bitrateKbps }
                ).first()
            }
            .sortedByDescending { it.score }
            .take(perItemCap)

        // Validate candidate streams IN PARALLEL (bounded Semaphore 6) so a 12-track album validates in <1.5s!
        val valSem = Semaphore(6)
        val validatedTracks = coroutineScope {
            bestFiles.map { cf ->
                async(Dispatchers.IO) {
                    valSem.withPermit {
                        val rawUrl = "https://archive.org/download/$ident/${encodePathSegments(cf.fileName)}"
                        val (finalUrl, qualLabel, finalKbps, contentValid) = if (validateLive) {
                            val vr = AudioValidationSystem.validateStreamLive(
                                rawUrl = rawUrl,
                                isPreview = false,
                                declaredDurationMs = cf.durationMs,
                                declaredBitrateKbps = cf.bitrateKbps
                            )
                            if (!vr.valid) {
                                AudioSearchTelemetry.recordRejection(
                                    sourceId,
                                    vr.rejectionReason ?: AudioRejectionReason.UNREACHABLE_OR_EXPIRED,
                                    "${cf.title} (${vr.detail})"
                                )
                                return@withPermit null
                            }
                            Quad(vr.resolvedUrl.ifBlank { rawUrl }, vr.qualityLabel, vr.estimatedBitrateKbps.coerceAtLeast(cf.bitrateKbps), true)
                        } else {
                            val (k, q) = AudioValidationSystem.buildQualityLabel(cf.format, cf.bitrateKbps, cf.sizeBytes, cf.durationMs)
                            Quad(rawUrl, q, k, false)
                        }

                        val durText = if (cf.durationMs > 0L) SmartAudioDiscoveryEngine.formatDuration(cf.durationMs) else "كامل"
                        LicensedAudioTrack(
                            id = "${sourceId.key}_${ident}_${cf.fileName.hashCode()}",
                            title = cf.title,
                            artist = cf.artist,
                            album = cf.album,
                            category = cf.category,
                            streamUrl = finalUrl,
                            fallbackStreamUrl = rawUrl,
                            artworkUrl = if (AudioValidationSystem.isRealArtworkUrl(realCoverUrl, cf.fileName)) realCoverUrl else "",
                            durationMs = cf.durationMs,
                            originalDurationMs = cf.durationMs,
                            durationLabel = "$durText • بث كامل",
                            qualityLabel = qualLabel,
                            bitrateKbps = finalKbps,
                            isPreview = false,
                            streamAvailability = StreamAvailability.FULL_STREAM,
                            sourceIdKey = sourceId.key,
                            relevanceScore = cf.score,
                            matchType = cf.matchType,
                            contentValidated = contentValid,
                            licenseName = if (sourceId == AudioSourceId.INTERNET_ARCHIVE_MUSIC) "Archive Music Open Collection" else "Internet Archive Open Audio",
                            licenseUrl = if (sourceId == AudioSourceId.INTERNET_ARCHIVE_MUSIC) "archive_music_audio" else "archive_public_audio",
                            sourceName = if (sourceId == AudioSourceId.INTERNET_ARCHIVE_MUSIC) "Archive Music" else "Internet Archive"
                        )
                    }
                }
            }.awaitAll()
        }

        val okTracks = validatedTracks.filterNotNull()
        rejected += (validatedTracks.size - okTracks.size)
        return ProviderBatch(sourceId, okTracks, scanned, rejected)
    }

    // ============================================================================================
    // PROVIDER 4: AUDIUS OFFICIAL OPEN STREAMING API (FULL_STREAM, STRICT RELEVANCE GATE!)
    // ============================================================================================
    private suspend fun searchAudiusProvider(
        parsed: ParsedAudioQuery,
        selectedCategory: String,
        validateLive: Boolean
    ): ProviderBatch {
        val t0 = System.currentTimeMillis()
        var scanned = 0
        var rejected = 0
        val out = mutableListOf<LicensedAudioTrack>()

        val searchTerms = linkedSetOf(parsed.rawQuery)
        parsed.matchedEntity?.canonicalEn?.let { searchTerms.add(it) }
        if (parsed.isCategoryBrowseQuery) {
            when (parsed.targetCategoryHint) {
                "sad" -> searchTerms.add("sad piano")
                "calm" -> searchTerms.add("relaxing ambient piano")
                "soundtrack" -> searchTerms.add("cinematic orchestral soundtrack")
                "arabic" -> searchTerms.add("arabic oud")
                "iraqi" -> searchTerms.add("iraqi oud")
            }
        }

        val seenIds = HashSet<String>()
        for (term in searchTerms.take(2)) {
            val enc = URLEncoder.encode(term, "UTF-8")
            val body = httpGetText(
                "https://api.audius.co/v1/tracks/search?query=$enc&app_name=TahaddiAloqool&limit=12",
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
                val durMs = obj.jLong("duration", 0L) * 1000L

                val hygieneErr = AudioValidationSystem.checkMetadataHygiene(title, artist, "", "Audius", durMs, isPreview = false)
                if (hygieneErr != null) {
                    rejected++
                    AudioSearchTelemetry.recordRejection(AudioSourceId.AUDIUS, hygieneErr, title)
                    continue
                }

                val realCat = SmartAudioDiscoveryEngine.classifyTrackCategory(title, artist, "", "$genre $mood $tags", parsed.targetCategoryHint)
                if (selectedCategory in SmartAudioDiscoveryEngine.CATEGORY_LABEL_MAP && realCat != selectedCategory) {
                    rejected++
                    AudioSearchTelemetry.recordRejection(AudioSourceId.AUDIUS, AudioRejectionReason.CATEGORY_MISMATCH, title)
                    continue
                }

                val eval = SmartAudioDiscoveryEngine.evaluateMatch(parsed, title, artist, "", "$genre $mood $tags", realCat)
                if (!eval.accepted) {
                    rejected++
                    AudioSearchTelemetry.recordRejection(AudioSourceId.AUDIUS, AudioRejectionReason.RELEVANCE_MISMATCH, "$title — $artist")
                    continue
                }

                val artObj = obj.jObj("artwork")
                val art = artObj?.jStr("480x480").orEmpty().ifBlank { artObj?.jStr("150x150").orEmpty() }
                val streamUrl = "https://api.audius.co/v1/tracks/$id/stream?app_name=TahaddiAloqool"

                val (finalUrl, qualLabel, kbps, validContent) = if (validateLive) {
                    val vr = AudioValidationSystem.validateStreamLive(streamUrl, isPreview = false, declaredDurationMs = durMs, declaredBitrateKbps = 320)
                    if (!vr.valid) {
                        rejected++
                        AudioSearchTelemetry.recordRejection(AudioSourceId.AUDIUS, vr.rejectionReason ?: AudioRejectionReason.UNREACHABLE_OR_EXPIRED, "$title (${vr.detail})")
                        continue
                    }
                    Quad(vr.resolvedUrl.ifBlank { streamUrl }, vr.qualityLabel, vr.estimatedBitrateKbps, true)
                } else Quad(streamUrl, "MP3 • 320 kbps", 320, false)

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
                        durationLabel = "${SmartAudioDiscoveryEngine.formatDuration(durMs)} • بث كامل",
                        qualityLabel = qualLabel,
                        bitrateKbps = kbps,
                        isPreview = false,
                        streamAvailability = StreamAvailability.FULL_STREAM,
                        sourceIdKey = AudioSourceId.AUDIUS.key,
                        relevanceScore = eval.score,
                        matchType = eval.matchType,
                        contentValidated = validContent,
                        licenseName = "Audius Open Stream",
                        licenseUrl = "audius_open_stream",
                        sourceName = "Audius"
                    )
                )
                if (out.size >= 10) break
            }
        }
        AudioSearchTelemetry.recordSourceCall(AudioSourceId.AUDIUS, System.currentTimeMillis() - t0, out.size, rejected)
        return ProviderBatch(AudioSourceId.AUDIUS, out, scanned, rejected)
    }

    // ============================================================================================
    // PROVIDER 5: WIKIMEDIA COMMONS OPEN CC/PD AUDIO (FULL_STREAM)
    // ============================================================================================
    private suspend fun searchWikimediaProvider(
        parsed: ParsedAudioQuery,
        selectedCategory: String,
        validateLive: Boolean
    ): ProviderBatch {
        val t0 = System.currentTimeMillis()
        var scanned = 0
        var rejected = 0
        val out = mutableListOf<LicensedAudioTrack>()

        val wikiTerm = when {
            parsed.isCategoryBrowseQuery && parsed.targetCategoryHint == "sad" -> "nocturne sad piano intitle:.ogg"
            parsed.isCategoryBrowseQuery && parsed.targetCategoryHint == "calm" -> "chopin debussy piano intitle:.ogg"
            parsed.isCategoryBrowseQuery && parsed.targetCategoryHint == "soundtrack" -> "symphony orchestra intitle:.ogg"
            else -> "${parsed.rawQuery} intitle:.ogg"
        }
        val enc = URLEncoder.encode(wikiTerm, "UTF-8")
        val body = httpGetText("https://commons.wikimedia.org/w/api.php?action=query&list=search&srnamespace=6&srsearch=$enc&srlimit=6&format=json", timeoutMs = 6500)
            ?: return ProviderBatch(AudioSourceId.WIKIMEDIA, emptyList(), 0, 0, succeeded = false)
        val root = parseJsonObject(body) ?: return ProviderBatch(AudioSourceId.WIKIMEDIA, emptyList(), 0, 0, succeeded = false)
        if (root.has("error")) {
            AudioSearchTelemetry.recordSourceCall(AudioSourceId.WIKIMEDIA, System.currentTimeMillis() - t0, 0, 0, root.jObj("error")?.jStr("code"))
            return ProviderBatch(AudioSourceId.WIKIMEDIA, emptyList(), 0, 0, succeeded = false)
        }
        val hits = root.jObj("query")?.jArr("search") ?: return ProviderBatch(AudioSourceId.WIKIMEDIA, emptyList(), 0, 0)
        if (hits.size() == 0) {
            AudioSearchTelemetry.recordSourceCall(AudioSourceId.WIKIMEDIA, System.currentTimeMillis() - t0, 0, 0)
            return ProviderBatch(AudioSourceId.WIKIMEDIA, emptyList(), 0, 0)
        }
        val titles = (0 until hits.size()).mapNotNull { hits[it]?.takeIf { e -> e.isJsonObject }?.asJsonObject?.jStr("title")?.takeIf { t -> t.isNotBlank() } }
        val infoBody = httpGetText(
            "https://commons.wikimedia.org/w/api.php?action=query&prop=imageinfo&iiprop=url|size|mime|extmetadata&titles=" +
                URLEncoder.encode(titles.joinToString("|"), "UTF-8") + "&format=json",
            timeoutMs = 6500
        ) ?: return ProviderBatch(AudioSourceId.WIKIMEDIA, emptyList(), 0, 0, succeeded = false)
        val pages = parseJsonObject(infoBody)?.jObj("query")?.jObj("pages") ?: return ProviderBatch(AudioSourceId.WIKIMEDIA, emptyList(), 0, 0)

        for (entry in pages.entrySet()) {
            val p = entry.value?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val fileTitleRaw = p.jStr("title").removePrefix("File:")
            val ii = p.jArr("imageinfo")?.let { if (it.size() > 0 && it[0].isJsonObject) it[0].asJsonObject else null } ?: continue
            val url = ii.jStr("url").trim()
            val size = ii.jLong("size", 0L)
            val mime = ii.jStr("mime").lowercase()
            scanned++
            if (!mime.startsWith("audio/") && !mime.contains("ogg")) { rejected++; continue }
            if (size in 1L until AudioValidationSystem.MIN_FULL_TRACK_BYTES) {
                rejected++; AudioSearchTelemetry.recordRejection(AudioSourceId.WIKIMEDIA, AudioRejectionReason.TOO_SHORT_OR_EMPTY, fileTitleRaw); continue
            }
            val cleanTitle = SmartAudioDiscoveryEngine.cleanAudioDisplayTitle(fileTitleRaw, fileTitleRaw)
            val extMeta = ii.jObj("extmetadata")
            val artistRaw = extMeta?.jObj("Artist")?.jStr("value").orEmpty().replace(Regex("<[^>]*>"), "").trim().take(50)
            val licShort = extMeta?.jObj("LicenseShortName")?.jStr("value").orEmpty().ifBlank { "CC / Public Domain" }
            if (AudioValidationSystem.checkMetadataHygiene(cleanTitle, artistRaw, fileTitleRaw, "Wikimedia Commons") != null) { rejected++; continue }
            val realCat = SmartAudioDiscoveryEngine.classifyTrackCategory(cleanTitle, artistRaw, "", "classical $fileTitleRaw", parsed.targetCategoryHint)
            if (selectedCategory in SmartAudioDiscoveryEngine.CATEGORY_LABEL_MAP && realCat != selectedCategory) { rejected++; continue }
            val eval = SmartAudioDiscoveryEngine.evaluateMatch(parsed, cleanTitle, artistRaw, "", fileTitleRaw, realCat)
            if (!eval.accepted) { rejected++; continue }

            val (finalUrl, qualLabel, kbps, validContent) = if (validateLive) {
                val vr = AudioValidationSystem.validateStreamLive(url, isPreview = false)
                if (!vr.valid) { rejected++; continue }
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
                    durationLabel = "بث كامل • $licShort",
                    qualityLabel = qualLabel,
                    bitrateKbps = kbps,
                    isPreview = false,
                    streamAvailability = StreamAvailability.FULL_STREAM,
                    sourceIdKey = AudioSourceId.WIKIMEDIA.key,
                    relevanceScore = eval.score,
                    matchType = eval.matchType,
                    contentValidated = validContent,
                    licenseName = licShort,
                    licenseUrl = "wikimedia_cc_audio",
                    sourceName = "Wikimedia Commons"
                )
            )
        }
        AudioSearchTelemetry.recordSourceCall(AudioSourceId.WIKIMEDIA, System.currentTimeMillis() - t0, out.size, rejected)
        return ProviderBatch(AudioSourceId.WIKIMEDIA, out, scanned, rejected)
    }

    // ============================================================================================
    // PROVIDER 6: JAMENDO OFFICIAL API v3 (FULL_STREAM CC — ACTIVATED WHEN OWNER SETS CLIENT ID!)
    // ============================================================================================
    private suspend fun searchJamendoProvider(
        parsed: ParsedAudioQuery,
        selectedCategory: String,
        validateLive: Boolean
    ): ProviderBatch {
        val clientId = AudioSearchTelemetry.getJamendoClientId()
        if (clientId.isBlank()) {
            return ProviderBatch(AudioSourceId.JAMENDO, emptyList(), 0, 0, succeeded = false)
        }
        val t0 = System.currentTimeMillis()
        var scanned = 0
        var rejected = 0
        val out = mutableListOf<LicensedAudioTrack>()

        val term = parsed.matchedEntity?.canonicalEn ?: parsed.rawQuery
        val enc = URLEncoder.encode(term, "UTF-8")
        val url = "https://api.jamendo.com/v3.0/tracks/?client_id=${URLEncoder.encode(clientId, "UTF-8")}&format=json&limit=12&search=$enc&audioformat=mp32"
        val body = httpGetText(url, timeoutMs = 7000)
            ?: return ProviderBatch(AudioSourceId.JAMENDO, emptyList(), 0, 0, succeeded = false)
        val root = parseJsonObject(body) ?: return ProviderBatch(AudioSourceId.JAMENDO, emptyList(), 0, 0, succeeded = false)
        val arr = root.jArr("results") ?: return ProviderBatch(AudioSourceId.JAMENDO, emptyList(), 0, 0)
        for (i in 0 until arr.size()) {
            val obj = arr[i]?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val audioUrl = obj.jStr("audio").trim()
            if (!LicensedAudioPolicy.isAllowedStreamUrl(audioUrl)) continue
            scanned++
            val title = obj.jStr("name").trim()
            val artist = obj.jStr("artist_name").trim()
            val album = obj.jStr("album_name").trim()
            val art = obj.jStr("album_image").ifBlank { obj.jStr("image") }
            val durMs = obj.jLong("duration", 0L) * 1000L
            if (AudioValidationSystem.checkMetadataHygiene(title, artist, "", "Jamendo", durMs, isPreview = false) != null) { rejected++; continue }
            val realCat = SmartAudioDiscoveryEngine.classifyTrackCategory(title, artist, album, "", parsed.targetCategoryHint)
            if (selectedCategory in SmartAudioDiscoveryEngine.CATEGORY_LABEL_MAP && realCat != selectedCategory) { rejected++; continue }
            val eval = SmartAudioDiscoveryEngine.evaluateMatch(parsed, title, artist, album, "", realCat)
            if (!eval.accepted) { rejected++; continue }
            val (finalUrl, qualLabel, kbps, validContent) = if (validateLive) {
                val vr = AudioValidationSystem.validateStreamLive(audioUrl, isPreview = false, declaredDurationMs = durMs, declaredBitrateKbps = 192)
                if (!vr.valid) { rejected++; continue }
                Quad(vr.resolvedUrl.ifBlank { audioUrl }, vr.qualityLabel, vr.estimatedBitrateKbps, true)
            } else Quad(audioUrl, "MP3 • 192 kbps", 192, false)

            out.add(
                LicensedAudioTrack(
                    id = "jam_${obj.jStr("id")}",
                    title = title,
                    artist = artist,
                    album = album,
                    category = realCat,
                    streamUrl = finalUrl,
                    fallbackStreamUrl = audioUrl,
                    artworkUrl = if (AudioValidationSystem.isRealArtworkUrl(art)) art else "",
                    durationMs = durMs,
                    originalDurationMs = durMs,
                    durationLabel = "${SmartAudioDiscoveryEngine.formatDuration(durMs)} • بث كامل",
                    qualityLabel = qualLabel,
                    bitrateKbps = kbps,
                    isPreview = false,
                    streamAvailability = StreamAvailability.FULL_STREAM,
                    sourceIdKey = AudioSourceId.JAMENDO.key,
                    relevanceScore = eval.score,
                    matchType = eval.matchType,
                    contentValidated = validContent,
                    licenseName = "Jamendo Creative Commons",
                    licenseUrl = "jamendo_cc_audio",
                    sourceName = "Jamendo CC"
                )
            )
        }
        AudioSearchTelemetry.recordSourceCall(AudioSourceId.JAMENDO, System.currentTimeMillis() - t0, out.size, rejected)
        return ProviderBatch(AudioSourceId.JAMENDO, out, scanned, rejected)
    }

    // ============================================================================================
    // PROVIDER 7 & 8: STRICTLY BADGED PREVIEW_ONLY COMMERCIAL METADATA SOURCES (OPT-IN ONLY!)
    // ============================================================================================
    private suspend fun searchItunesPreviewProvider(
        parsed: ParsedAudioQuery,
        selectedCategory: String,
        validateLive: Boolean
    ): ProviderBatch {
        val t0 = System.currentTimeMillis()
        var scanned = 0
        var rejected = 0
        val out = mutableListOf<LicensedAudioTrack>()
        val enc = URLEncoder.encode(parsed.rawQuery, "UTF-8")
        val body = httpGetText("https://itunes.apple.com/search?term=$enc&media=music&entity=song&limit=10", timeoutMs = 7000)
            ?: return ProviderBatch(AudioSourceId.ITUNES_PREVIEW, emptyList(), 0, 0, succeeded = false)
        val arr = parseJsonObject(body)?.jArr("results") ?: return ProviderBatch(AudioSourceId.ITUNES_PREVIEW, emptyList(), 0, 0)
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
            if (AudioValidationSystem.checkMetadataHygiene(title, artist, "", "Apple iTunes", 30_000L, isPreview = true) != null) { rejected++; continue }
            val realCat = SmartAudioDiscoveryEngine.classifyTrackCategory(title, artist, album, genre, parsed.targetCategoryHint)
            if (selectedCategory in SmartAudioDiscoveryEngine.CATEGORY_LABEL_MAP && realCat != selectedCategory) { rejected++; continue }
            val eval = SmartAudioDiscoveryEngine.evaluateMatch(parsed, title, artist, album, genre, realCat)
            if (!eval.accepted) { rejected++; continue }
            if (validateLive) {
                val vr = AudioValidationSystem.validateStreamLive(preview, isPreview = true, declaredDurationMs = 30_000L)
                if (!vr.valid) { rejected++; continue }
            }
            val origText = if (fullDurMs > 0L) " • الأصلي ${SmartAudioDiscoveryEngine.formatDuration(fullDurMs)}" else ""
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
                    durationLabel = "معاينة 0:30 فقط$origText",
                    qualityLabel = "M4A • 256 kbps (معاينة)",
                    bitrateKbps = 256,
                    isPreview = true,
                    streamAvailability = StreamAvailability.PREVIEW_ONLY,
                    sourceIdKey = AudioSourceId.ITUNES_PREVIEW.key,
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
        return ProviderBatch(AudioSourceId.ITUNES_PREVIEW, out, scanned, rejected)
    }

    private suspend fun searchDeezerPreviewProvider(
        parsed: ParsedAudioQuery,
        selectedCategory: String,
        validateLive: Boolean
    ): ProviderBatch {
        val t0 = System.currentTimeMillis()
        var scanned = 0
        var rejected = 0
        val out = mutableListOf<LicensedAudioTrack>()
        val enc = URLEncoder.encode(parsed.rawQuery, "UTF-8")
        val body = httpGetText("https://api.deezer.com/search?q=$enc&limit=10", timeoutMs = 7000)
            ?: return ProviderBatch(AudioSourceId.DEEZER_PREVIEW, emptyList(), 0, 0, succeeded = false)
        val arr = parseJsonObject(body)?.jArr("data") ?: return ProviderBatch(AudioSourceId.DEEZER_PREVIEW, emptyList(), 0, 0)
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
            if (AudioValidationSystem.checkMetadataHygiene(title, artist, "", "Deezer", 30_000L, isPreview = true) != null) { rejected++; continue }
            val realCat = SmartAudioDiscoveryEngine.classifyTrackCategory(title, artist, album, "", parsed.targetCategoryHint)
            if (selectedCategory in SmartAudioDiscoveryEngine.CATEGORY_LABEL_MAP && realCat != selectedCategory) { rejected++; continue }
            val eval = SmartAudioDiscoveryEngine.evaluateMatch(parsed, title, artist, album, "", realCat)
            if (!eval.accepted) { rejected++; continue }
            if (validateLive) {
                val vr = AudioValidationSystem.validateStreamLive(preview, isPreview = true, declaredDurationMs = 30_000L)
                if (!vr.valid) { rejected++; continue }
            }
            val origText = if (fullDurMs > 0L) " • الأصلي ${SmartAudioDiscoveryEngine.formatDuration(fullDurMs)}" else ""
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
                    durationLabel = "معاينة 0:30 فقط$origText",
                    qualityLabel = "MP3 • 128 kbps (معاينة)",
                    bitrateKbps = 128,
                    isPreview = true,
                    streamAvailability = StreamAvailability.PREVIEW_ONLY,
                    sourceIdKey = AudioSourceId.DEEZER_PREVIEW.key,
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
        return ProviderBatch(AudioSourceId.DEEZER_PREVIEW, out, scanned, rejected)
    }

    // ============================================================================================
    // HELPERS
    // ============================================================================================
    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    private fun escapeSolr(input: String): String =
        input.replace("\\", "").replace("\"", "").replace("(", "").replace(")", "").replace(":", " ").trim()

    private fun encodePathSegments(path: String): String =
        path.split("/").joinToString("/") { seg -> URLEncoder.encode(seg, "UTF-8").replace("+", "%20") }

    private fun parseJsonObject(raw: String): JsonObject? = runCatching {
        val el = JsonParser.parseString(raw)
        if (el.isJsonObject) el.asJsonObject else null
    }.getOrNull()

    private fun JsonObject.jObj(key: String): JsonObject? = get(key)?.takeIf { it.isJsonObject }?.asJsonObject
    private fun JsonObject.jArr(key: String): JsonArray? = get(key)?.takeIf { it.isJsonArray }?.asJsonArray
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

    private fun httpGetText(urlStr: String, timeoutMs: Int = 7500): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("User-Agent", "TahaddiAloqool/14.0 (https://almajhool-dev.github.io/tahaddi-aloqool/)")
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
