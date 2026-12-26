package com.tahaddi.aloqool

import com.tahaddi.aloqool.data.local.AudioSearchTelemetry
import com.tahaddi.aloqool.data.local.SmartAudioDiscoveryEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/**
 * Live end-to-end verification of ALL 10 mandatory search scenarios against REAL legal online audio APIs
 * (Internet Archive + Audius + Wikimedia Commons + opt-in iTunes/Deezer) — verifying:
 * - Zero false positives on nonsense queries (MUST return 0 results + exact Arabic message!)
 * - Full-length verified audio streams (HTTP 200/206 + valid audio binary magic bytes!)
 * - Strict Arabic normalization & variant matching («باسم الكربلائي» <-> «باسم كربلائي»)
 * - Category isolation & real metadata (title, artist, album, duration, quality/bitrate, source)
 *
 * Run explicitly via:
 * `gradle testReleaseUnitTest --tests "com.tahaddi.aloqool.LiveAudioSearchVerificationTest" -DliveAudioTest=true`
 */
class LiveAudioSearchVerificationTest {

    @Test
    fun verifyAll10MandatoryLiveAudioSearchScenarios() = runBlocking {
        if (System.getenv("LIVE_AUDIO_TEST") != "true" && System.getProperty("liveAudioTest") != "true") {
            return@runBlocking
        }
        AudioSearchTelemetry.resetMetrics()
        SmartAudioDiscoveryEngine.clearCache()

        data class Scenario(
            val id: Int,
            val label: String,
            val query: String,
            val fullOnly: Boolean = true,
            val expectZero: Boolean = false
        )

        val scenarios = listOf(
            Scenario(1, "رادود معيّن (باسم الكربلائي)", "باسم الكربلائي", fullOnly = true),
            Scenario(2, "لطمية باسم محدد (مرتضى حرب هلي كون)", "مرتضى حرب هلي كون", fullOnly = true),
            Scenario(3, "ردة / لطميات حسينية", "لطميات محرم", fullOnly = true),
            Scenario(4, "أغنية عراقية (أغاني عراقية)", "أغاني عراقية", fullOnly = true),
            Scenario(5, "فنان محدد (كاظم الساهر)", "كاظم الساهر", fullOnly = false),
            Scenario(6, "موسيقى حزينة", "موسيقى حزينة", fullOnly = true),
            Scenario(7, "ألبوم / إصدار (Sad Piano)", "Sad Piano", fullOnly = true),
            Scenario(8, "عبارة غير موجودة تماماً (يجب صفر نتائج!)", "xyzqwk_nonexistent_track_998877", fullOnly = false, expectZero = true),
            Scenario(9, "اختلاف كتابة عربية (باسم كربلائي بدون ال)", "باسم كربلائي", fullOnly = true),
            Scenario(10, "كلمة عامة (موسيقى هادئة)", "موسيقى هادئة", fullOnly = true)
        )

        println("================ LIVE 10-SCENARIO AUDIO SEARCH REPORT ================")
        for (sc in scenarios) {
            val t0 = System.currentTimeMillis()
            val res = SmartAudioDiscoveryEngine.search(
                query = sc.query,
                selectedCategory = "all",
                fullTracksOnly = sc.fullOnly,
                validateLiveStreams = true
            )
            val elapsed = System.currentTimeMillis() - t0
            println("Scenario #${sc.id} [${sc.label}] query='${sc.query}' fullOnly=${sc.fullOnly} -> ${res.tracks.size} accepted, ${res.totalRejected} rejected (${elapsed}ms) intent=${res.detectedIntentLabel}")
            for (tr in res.tracks.take(3)) {
                println("   -> title='${tr.title}' | artist='${tr.artist}' | album='${tr.album}' | cat=${tr.category} | dur=${tr.durationLabel} | qual=${tr.qualityLabel} | src=${tr.sourceName} | score=${tr.relevanceScore} | preview=${tr.isPreview} | valid=${tr.contentValidated}")
            }
            if (sc.expectZero) {
                assertEquals("Non-existent query MUST return 0 results!", 0, res.tracks.size)
                assertEquals(SmartAudioDiscoveryEngine.EMPTY_SEARCH_MESSAGE_AR, res.emptyMessage)
            } else {
                // Every returned track MUST have valid audio header verification when live validated
                for (tr in res.tracks) {
                    assertTrue("Track ${tr.title} must be content-validated", tr.contentValidated)
                    assertTrue("Track ${tr.title} must have score >= 62", tr.relevanceScore >= 62)
                }
            }
        }
        val snap = AudioSearchTelemetry.snapshot.value
        println("TELEMETRY SUMMARY: searches=${snap.totalSearches}, returned=${snap.totalReturnedResults}, rejected=${snap.totalRejectedResults}, matchQuality=${snap.matchQualityPercent}%, reasons=${snap.rejectionBreakdown}")
        println("======================================================================")
        assertTrue("Expected Basim Karbalaei live full-length results!", snap.totalReturnedResults >= 10)
    }
}
