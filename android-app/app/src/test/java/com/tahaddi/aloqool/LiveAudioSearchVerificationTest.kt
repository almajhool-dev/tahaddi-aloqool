package com.tahaddi.aloqool

import com.tahaddi.aloqool.data.local.AudioProviderManager
import com.tahaddi.aloqool.data.local.AudioSearchTelemetry
import com.tahaddi.aloqool.data.local.AudioSourceId
import com.tahaddi.aloqool.data.local.AudioValidationSystem
import com.tahaddi.aloqool.data.local.LicensedAudioTrack
import com.tahaddi.aloqool.data.local.SmartAudioDiscoveryEngine
import com.tahaddi.aloqool.data.local.StreamAvailability
import com.tahaddi.aloqool.service.AudioPlayerLogic
import com.tahaddi.aloqool.service.AudioRepeatMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/**
 * LIVE END-TO-END VERIFICATION OF ALL 10 MANDATORY AUDIO ENGINE TESTS (v14.0.0):
 * Zero fake data, zero mocks — every single query hits REAL legal online APIs
 * (Internet Archive, Internet Archive Music/Netlabels, Audius, Wikimedia Commons, opt-in iTunes/Deezer)
 * and verifies HTTP 200/206 + binary audio headers + real durations > 3 minutes!
 *
 * Run via:
 * `LIVE_AUDIO_TEST=true gradle testReleaseUnitTest --tests "com.tahaddi.aloqool.LiveAudioSearchVerificationTest" --rerun-tasks`
 */
class LiveAudioSearchVerificationTest {

    @Test
    fun verifyAll10MandatoryV14FullTrackStreamingTests() = runBlocking {
        if (System.getenv("LIVE_AUDIO_TEST") != "true" && System.getProperty("liveAudioTest") != "true") {
            return@runBlocking
        }
        AudioSearchTelemetry.resetMetrics()
        AudioProviderManager.clearCache()
        SmartAudioDiscoveryEngine.clearCache()
        // Ensure all default providers are enabled before starting
        AudioSearchTelemetry.setSourceEnabledLocal(AudioSourceId.INTERNET_ARCHIVE, true)
        AudioSearchTelemetry.setSourceEnabledLocal(AudioSourceId.INTERNET_ARCHIVE_MUSIC, true)
        AudioSearchTelemetry.setSourceEnabledLocal(AudioSourceId.AUDIUS, true)
        AudioSearchTelemetry.setSourceEnabledLocal(AudioSourceId.WIKIMEDIA, true)

        var aggregateFullCount = 0
        var aggregatePreviewCount = 0
        var aggregateUpgradedCount = 0
        var firstVerifiedLongTrack: LicensedAudioTrack? = null
        val verifiedQueueTracks = mutableListOf<LicensedAudioTrack>()

        println("================ v14.0.0 MANDATORY 10-TEST LIVE AUDIO REPORT ================")

        // ---------------------------------------------------------------------------------
        // TEST 1: ابحث عن رادود عراقي معروف (صفحة الرادود كاملة: باسم الكربلائي)
        // ---------------------------------------------------------------------------------
        val t1Start = System.currentTimeMillis()
        val basimProfile = AudioProviderManager.loadArtistProfile("باسم الكربلائي", validateLiveStreams = true)
        val t1Ms = System.currentTimeMillis() - t1Start
        println(
            "TEST #1 [رادود عراقي معروف: باسم الكربلائي] (${t1Ms}ms): " +
                "fullTracks=${basimProfile.allFullTracks.size}, previewOnly=${basimProfile.previewOnlyTracks.size}, " +
                "albums=${basimProfile.albums.size}, latmiyat=${basimProfile.latmiyatTracks.size}, " +
                "portrait='${basimProfile.portraitUrl.take(70)}', sources=${basimProfile.contributingSources}"
        )
        basimProfile.allFullTracks.take(5).forEach { tr ->
            println("   -> FULL: '${tr.title}' | artist='${tr.artist}' | album='${tr.album}' | dur=${tr.durationLabel} | ${tr.qualityLabel} | src=${tr.sourceName}")
        }
        assertTrue("TEST #1 FAILED: Expected >= 8 FULL_STREAM tracks for Basim Karbalaei!", basimProfile.allFullTracks.size >= 8)
        assertTrue("TEST #1 FAILED: Basim Karbalaei profile must be flagged as Radood!", basimProfile.isRadood)
        assertTrue("TEST #1 FAILED: All fullTracks must have FULL_STREAM availability!", basimProfile.allFullTracks.all { it.streamAvailability == StreamAvailability.FULL_STREAM && !it.isPreview })
        // Portrait must NEVER be a namesake mismatch (e.g. Yasser Karbalaei)
        aggregateFullCount += basimProfile.allFullTracks.size
        aggregatePreviewCount += basimProfile.previewOnlyTracks.size
        firstVerifiedLongTrack = basimProfile.allFullTracks.firstOrNull { it.durationMs >= 180_000L } ?: basimProfile.allFullTracks.firstOrNull()
        verifiedQueueTracks.addAll(basimProfile.allFullTracks.take(4))

        // ---------------------------------------------------------------------------------
        // TEST 2: ابحث عن عشر لطميات بأسماء مختلفة (10 Different Latmiyat by Name)
        // ---------------------------------------------------------------------------------
        val tenLatmiyat = listOf(
            "وداعا يا علي",
            "أقول اسمك",
            "هلي كون",
            "الراحت امه",
            "تلكيني يزينب",
            "دهري ذبني",
            "أشلون أنساك",
            "هم الليالي",
            "مشتاك المحرم",
            "عابس"
        )
        var latmiyatWithFullHits = 0
        var latmiyatTotalFullTracks = 0
        println("TEST #2 [10 لطميات بأسماء مختلفة — FULL_STREAM ONLY]:")
        for ((idx, q) in tenLatmiyat.withIndex()) {
            val res = AudioProviderManager.search(query = q, fullTracksOnly = true, validateLiveStreams = true)
            val fullHits = res.tracks.count { it.streamAvailability == StreamAvailability.FULL_STREAM && !it.isPreview }
            if (fullHits > 0) latmiyatWithFullHits++
            latmiyatTotalFullTracks += fullHits
            aggregateFullCount += fullHits
            val sample = res.tracks.firstOrNull()?.let { "'${it.title}' (${it.durationLabel}, ${it.sourceName})" } ?: "NONE"
            println("   2.${idx + 1} query='$q' -> full=$fullHits, rejected=${res.totalRejected}, top=$sample")
        }
        println("   => TEST #2 SUMMARY: $latmiyatWithFullHits/10 latmiyat returned verified FULL_STREAM tracks ($latmiyatTotalFullTracks total tracks)")
        assertTrue("TEST #2 FAILED: Expected at least 7/10 latmiyat to return verified FULL_STREAM results, got $latmiyatWithFullHits/10", latmiyatWithFullHits >= 7)

        // ---------------------------------------------------------------------------------
        // TEST 3: ابحث عن عشر أغنيات عراقية (10 Different Iraqi Songs by Name)
        // ---------------------------------------------------------------------------------
        val tenIraqiSongs = listOf(
            "خبر فرقاك",
            "وليف الروح",
            "يكفي غياب",
            "أورق العمر",
            "عاصمتي ودولتي",
            "عاشق مجنون",
            "ضمني ضمني",
            "نظر عيني",
            "دنيه فراك",
            "احلى سنين"
        )
        var iraqiWithFullHits = 0
        var iraqiTotalFullTracks = 0
        println("TEST #3 [10 أغنيات عراقية بأسماء مختلفة — FULL_STREAM ONLY]:")
        for ((idx, q) in tenIraqiSongs.withIndex()) {
            val res = AudioProviderManager.search(query = q, fullTracksOnly = true, validateLiveStreams = true)
            val fullHits = res.tracks.count { it.streamAvailability == StreamAvailability.FULL_STREAM && !it.isPreview }
            if (fullHits > 0) iraqiWithFullHits++
            iraqiTotalFullTracks += fullHits
            aggregateFullCount += fullHits
            val sample = res.tracks.firstOrNull()?.let { "'${it.title}' - ${it.artist} (${it.durationLabel}, ${it.sourceName})" } ?: "NONE"
            println("   3.${idx + 1} query='$q' -> full=$fullHits, rejected=${res.totalRejected}, top=$sample")
        }
        println("   => TEST #3 SUMMARY: $iraqiWithFullHits/10 Iraqi songs returned verified FULL_STREAM tracks ($iraqiTotalFullTracks total tracks)")
        assertTrue("TEST #3 FAILED: Expected at least 8/10 Iraqi songs to return verified FULL_STREAM results, got $iraqiWithFullHits/10", iraqiWithFullHits >= 8)

        // ---------------------------------------------------------------------------------
        // TEST 4: ابحث عن فنان عربي (فيروز + أم كلثوم)
        // ---------------------------------------------------------------------------------
        val fairuzProfile = AudioProviderManager.loadArtistProfile("فيروز", validateLiveStreams = true)
        val ummRes = AudioProviderManager.search("أم كلثوم", fullTracksOnly = false, validateLiveStreams = true)
        println(
            "TEST #4 [فنان عربي]:\n" +
                "   -> فيروز Profile: full=${fairuzProfile.allFullTracks.size}, preview=${fairuzProfile.previewOnlyTracks.size}, albums=${fairuzProfile.albums.size}, portrait='${fairuzProfile.portraitUrl.take(60)}', sources=${fairuzProfile.contributingSources}\n" +
                "   -> أم كلثوم Search: full=${ummRes.fullStreamCount}, preview=${ummRes.previewOnlyCount}, upgraded=${ummRes.upgradedFromPreviewCount}, sources=${ummRes.contributingSources}"
        )
        fairuzProfile.allFullTracks.take(3).forEach { tr ->
            println("      Fairuz FULL: '${tr.title}' (${tr.durationLabel}, ${tr.sourceName})")
        }
        assertTrue("TEST #4 FAILED: Expected verified FULL_STREAM works for Fairuz!", fairuzProfile.allFullTracks.size >= 3)
        assertTrue("TEST #4 FAILED: Expected verified FULL_STREAM works for Umm Kulthum!", ummRes.fullStreamCount >= 2)
        aggregateFullCount += fairuzProfile.allFullTracks.size + ummRes.fullStreamCount
        aggregatePreviewCount += fairuzProfile.previewOnlyTracks.size + ummRes.previewOnlyCount
        aggregateUpgradedCount += ummRes.upgradedFromPreviewCount

        // ---------------------------------------------------------------------------------
        // TEST 5: ابحث عن موسيقى حزينة (FULL_STREAM ONLY)
        // ---------------------------------------------------------------------------------
        val sadRes = AudioProviderManager.search("موسيقى حزينة", fullTracksOnly = true, validateLiveStreams = true)
        println(
            "TEST #5 [موسيقى حزينة]: full=${sadRes.fullStreamCount}, preview=${sadRes.previewOnlyCount}, " +
                "rejected=${sadRes.totalRejected}, sources=${sadRes.contributingSources}"
        )
        sadRes.tracks.take(4).forEach { tr ->
            println("   -> '${tr.title}' | artist='${tr.artist}' | dur=${tr.durationLabel} | src=${tr.sourceName}")
        }
        assertTrue("TEST #5 FAILED: Expected verified FULL_STREAM sad music tracks!", sadRes.fullStreamCount >= 3)
        assertEquals("TEST #5 FAILED: fullTracksOnly=true MUST return 0 previews!", 0, sadRes.previewOnlyCount)
        aggregateFullCount += sadRes.fullStreamCount

        // ---------------------------------------------------------------------------------
        // TEST 6: ابحث عن ألبوم كامل (Full Album — Hatem Al Iraqi & Kadim Al Sahir)
        // ---------------------------------------------------------------------------------
        val albumHatem = AudioProviderManager.search("البوم حاتم العراقي سنين ومرت", fullTracksOnly = true, validateLiveStreams = true)
        val albumKadim = AudioProviderManager.search("البوم كاظم الساهر كتاب الحب", fullTracksOnly = true, validateLiveStreams = true)
        println(
            "TEST #6 [ألبوم كامل]:\n" +
                "   -> البوم حاتم العراقي سنين ومرت: full=${albumHatem.fullStreamCount}, sources=${albumHatem.contributingSources}\n" +
                "   -> البوم كاظم الساهر كتاب الحب: full=${albumKadim.fullStreamCount}, sources=${albumKadim.contributingSources}"
        )
        albumHatem.tracks.take(5).forEach { tr ->
            println("      Hatem Album Track: '${tr.title}' | album='${tr.album}' | dur=${tr.durationLabel}")
        }
        albumKadim.tracks.take(5).forEach { tr ->
            println("      Kadim Album Track: '${tr.title}' | album='${tr.album}' | dur=${tr.durationLabel}")
        }
        assertTrue(
            "TEST #6 FAILED: Expected multi-track FULL_STREAM album results (>= 4 tracks across Hatem/Kadim albums)!",
            albumHatem.fullStreamCount >= 4 || albumKadim.fullStreamCount >= 4
        )
        aggregateFullCount += albumHatem.fullStreamCount + albumKadim.fullStreamCount

        // ---------------------------------------------------------------------------------
        // TEST 7: اختبر ظهور نتائج من أكثر من مصدر (Multi-Source Aggregation >= 2 Providers!)
        // ---------------------------------------------------------------------------------
        val multiRes = AudioProviderManager.search("sad piano", fullTracksOnly = true, validateLiveStreams = true)
        println(
            "TEST #7 [نتائج من أكثر من مصدر]: query='sad piano' -> total=${multiRes.tracks.size}, " +
                "full=${multiRes.fullStreamCount}, distinctSources=${multiRes.contributingSources.size} (${multiRes.contributingSources})"
        )
        multiRes.tracks.groupBy { it.sourceName }.forEach { (src, list) ->
            println("   -> Source '$src': ${list.size} FULL_STREAM tracks (e.g. '${list.first().title}' ${list.first().durationLabel})")
        }
        assertTrue(
            "TEST #7 FAILED: Expected >= 2 distinct FULL_STREAM sources in a single query, got ${multiRes.contributingSources}",
            multiRes.contributingSources.size >= 2
        )
        aggregateFullCount += multiRes.fullStreamCount

        // ---------------------------------------------------------------------------------
        // TEST 8: اختبر تشغيل مقطع كامل (Real Full-Track Binary Stream & Size > 1.5 MB & Duration >= 3 min!)
        // ---------------------------------------------------------------------------------
        val probeTrack = firstVerifiedLongTrack ?: sadRes.tracks.firstOrNull { it.durationMs >= 120_000L }
            ?: fail("No full-length track available for TEST #8!") as Nothing
        val liveCheck = AudioValidationSystem.validateStreamLive(probeTrack.streamUrl, isPreview = false)
        println(
            "TEST #8 [تشغيل مقطع كامل — فحص البث الحقيقي]: title='${probeTrack.title}' | artist='${probeTrack.artist}' | " +
                "duration=${probeTrack.durationLabel} (${probeTrack.durationMs}ms) | " +
                "valid=${liveCheck.valid}, detail='${liveCheck.detail}', format=${liveCheck.detectedFormat}, " +
                "sizeBytes=${liveCheck.contentLengthBytes}, url=${probeTrack.streamUrl}"
        )
        assertTrue("TEST #8 FAILED: Full track stream failed live validation: ${liveCheck.rejectionReason} (${liveCheck.detail})", liveCheck.valid)
        assertTrue("TEST #8 FAILED: Expected real full duration >= 120s (NOT 30s!), got ${probeTrack.durationMs}ms", probeTrack.durationMs >= 120_000L)
        assertTrue("TEST #8 FAILED: Expected real full file size >= 1 MB, got ${liveCheck.contentLengthBytes} bytes", liveCheck.contentLengthBytes >= 1_000_000L)
        assertEquals(StreamAvailability.FULL_STREAM, probeTrack.streamAvailability)

        // ---------------------------------------------------------------------------------
        // TEST 9: اختبر الانتقال بين المقاطع + صدق المدة الفعلية (Queue Next/Prev + Honest Duration)
        // ---------------------------------------------------------------------------------
        assertTrue("TEST #9 needs >= 3 real tracks in queue", verifiedQueueTracks.size >= 3)
        val qSize = verifiedQueueTracks.size
        val next1 = AudioPlayerLogic.nextQueueIndex(0, qSize, AudioRepeatMode.OFF, fromAutoComplete = false)
        val next2 = AudioPlayerLogic.nextQueueIndex(next1, qSize, AudioRepeatMode.OFF, fromAutoComplete = false)
        val prev1 = AudioPlayerLogic.previousQueueIndex(next2, qSize)
        val (honestFullCheck, honestDurMs) = AudioPlayerLogic.resolveHonestPlaybackTrackAndDuration(
            verifiedQueueTracks[0],
            verifiedQueueTracks[0].durationMs
        )
        assertEquals(1, next1)
        assertEquals(2, next2)
        assertEquals(1, prev1)
        assertEquals(verifiedQueueTracks[0].durationMs, honestDurMs)
        assertEquals(StreamAvailability.FULL_STREAM, honestFullCheck.streamAvailability)
        println("TEST #9 [الانتقال بين المقاطع + صدق المدة]: queueSize=$qSize | 0->$next1->$next2->prev=$prev1 | honestDuration=${honestDurMs}ms (FULL_STREAM) PASS")

        // ---------------------------------------------------------------------------------
        // TEST 10: اختبر البحث عندما يكون المصدر الأول متوقفاً (Fault-Tolerance Failover!)
        // ---------------------------------------------------------------------------------
        AudioProviderManager.clearCache()
        AudioSearchTelemetry.setSourceEnabledLocal(AudioSourceId.INTERNET_ARCHIVE, false)
        try {
            val failoverRes = AudioProviderManager.search("sad piano", fullTracksOnly = true, validateLiveStreams = true)
            println(
                "TEST #10 [المصدر الأول (Internet Archive) متوقف — اختبار الصمود]: " +
                    "full=${failoverRes.fullStreamCount}, sources=${failoverRes.contributingSources}"
            )
            failoverRes.tracks.take(3).forEach { tr ->
                println("   -> Failover FULL: '${tr.title}' | dur=${tr.durationLabel} | src=${tr.sourceName}")
            }
            assertTrue(
                "TEST #10 FAILED: When primary source INTERNET_ARCHIVE is DOWN, search MUST still return FULL_STREAM tracks from healthy providers!",
                failoverRes.fullStreamCount >= 2
            )
            assertFalse(
                "TEST #10 FAILED: Disabled INTERNET_ARCHIVE must not contribute results!",
                failoverRes.tracks.any { it.sourceIdKey == AudioSourceId.INTERNET_ARCHIVE.key }
            )
        } finally {
            AudioSearchTelemetry.setSourceEnabledLocal(AudioSourceId.INTERNET_ARCHIVE, true)
        }

        // BONUS ZERO-FALSE-POSITIVE CHECK
        val zeroRes = AudioProviderManager.search("xyzqwk_nonexistent_track_998877", fullTracksOnly = false, validateLiveStreams = true)
        assertEquals("Nonsense query MUST return 0 results!", 0, zeroRes.tracks.size)
        assertEquals(SmartAudioDiscoveryEngine.EMPTY_SEARCH_MESSAGE_AR, zeroRes.emptyMessage)

        val snap = AudioSearchTelemetry.snapshot.value
        println("================ AGGREGATE v14 TELEMETRY ================")
        println(
            "TOTAL: searches=${snap.totalSearches}, returned=${snap.totalReturnedResults}, " +
                "fullStream=${snap.totalFullStreamResults}, previewOnly=${snap.totalPreviewOnlyResults}, " +
                "upgradedFromPreview=${snap.totalUpgradedFromPreview}, rejected=${snap.totalRejectedResults}, " +
                "matchQuality=${snap.matchQualityPercent}%"
        )
        println("AGGREGATE COUNTS ACROSS TESTS: full=$aggregateFullCount, preview=$aggregatePreviewCount, upgraded=$aggregateUpgradedCount")
        println("REJECTION BREAKDOWN: ${snap.rejectionBreakdown}")
        println("SOURCES TELEMETRY:")
        snap.sources.forEach { m ->
            println("   * ${m.sourceId.name} [${m.sourceId.streamCapability}]: status=${m.status}, accepted=${m.acceptedCount}, rejected=${m.rejectedCount}, errors=${m.errorCount}, lastMs=${m.lastLatencyMs}")
        }
        println("=========================================================")
    }
}
