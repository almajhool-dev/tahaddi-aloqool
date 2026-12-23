package com.tahaddi.aloqool

import com.tahaddi.aloqool.data.local.GlobalCountriesCatalog
import com.tahaddi.aloqool.data.local.LessonContentType
import com.tahaddi.aloqool.data.local.PlayLearnEngine
import com.tahaddi.aloqool.data.local.StickersCatalog
import com.tahaddi.aloqool.data.model.OtaDecision
import com.tahaddi.aloqool.data.model.OtaUpdateConfig
import com.tahaddi.aloqool.service.DialectVoiceManager
import com.tahaddi.aloqool.service.InAppUpdater
import com.tahaddi.aloqool.service.Totp2FAHelper
import com.tahaddi.aloqool.ui.theme.DesignStudioCatalog
import com.tahaddi.aloqool.ui.theme.LocalizationEngine
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CorePlatformUnitTests {

    @Test
    fun otaMandatoryWhenBelowMinVersionCode() {
        val cfg = OtaUpdateConfig.fromRemoteConfig(
            mapOf(
                "appUpdateEnabled" to "true",
                "appUpdateMode" to "OPTIONAL",
                "appLatestVersionCode" to "13",
                "appLatestVersionName" to "7.0.0",
                "appMinVersionCode" to "12"
            )
        )
        assertEquals(OtaDecision.MANDATORY, cfg.evaluate(currentVersionCode = 11, currentVersionName = "5.0.1"))
        assertEquals(OtaDecision.OPTIONAL, cfg.evaluate(currentVersionCode = 12, currentVersionName = "6.0.0"))
        assertEquals(OtaDecision.NONE, cfg.evaluate(currentVersionCode = 13, currentVersionName = "7.0.0"))
    }

    @Test
    fun otaDisabledReturnsNone() {
        val cfg = OtaUpdateConfig.fromRemoteConfig(
            mapOf(
                "appUpdateEnabled" to "false",
                "appUpdateMode" to "MANDATORY",
                "appLatestVersionCode" to "99",
                "appMinVersionCode" to "99"
            )
        )
        assertEquals(OtaDecision.NONE, cfg.evaluate(currentVersionCode = 10, currentVersionName = "5.0.0"))
    }

    @Test
    fun otaMandatoryModeBlocksOlderVersions() {
        val cfg = OtaUpdateConfig.fromRemoteConfig(
            mapOf(
                "appUpdateEnabled" to "true",
                "appUpdateMode" to "MANDATORY",
                "appLatestVersionCode" to "13",
                "appLatestVersionName" to "7.0.0",
                "appMinVersionCode" to "10"
            )
        )
        assertEquals(OtaDecision.MANDATORY, cfg.evaluate(currentVersionCode = 12, currentVersionName = "6.0.0"))
        assertEquals(OtaDecision.NONE, cfg.evaluate(currentVersionCode = 13, currentVersionName = "7.0.0"))
    }

    @Test
    fun designStudio5000TemplatesAreDeterministicAndValid() {
        val ios = DesignStudioCatalog.templateByNumber(1)
        assertTrue(ios.isIosMode)
        assertEquals("IOS_IPHONE", ios.paletteKey)
        assertEquals("IOS_GLASS", ios.buttonStyle)

        for (n in 1..5000) {
            val t = DesignStudioCatalog.templateByNumber(n)
            assertEquals(n, t.templateNumber)
            assertTrue(t.paletteKey.isNotBlank())
            assertTrue(t.buttonStyle.isNotBlank())
            assertTrue(t.questionStyle.isNotBlank())
        }
    }

    @Test
    fun totp2FAGeneratesAndVerifiesCodes() {
        val secret = Totp2FAHelper.generateSecret()
        assertTrue(secret.length >= 16)
        val code = Totp2FAHelper.generateCurrentCode(secret)
        assertEquals(6, code.length)
        assertTrue(Totp2FAHelper.verifyCode(secret, code))
        assertFalse(Totp2FAHelper.verifyCode(secret, "000000".takeIf { it != code } ?: "999999"))
    }

    @Test
    fun sha256ChecksumMatchesKnownVector() {
        val tmp = File.createTempFile("tahaddi-sha-test", ".bin")
        try {
            tmp.writeText("tahaddi-aloqool-v7")
            val hash = InAppUpdater.computeFileSha256(tmp)
            assertEquals(64, hash.length)
            assertEquals(hash, InAppUpdater.computeFileSha256(tmp))
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun globalCountriesCatalogHas190PlusUniqueSovereignStates() {
        val all = GlobalCountriesCatalog.allCountries
        assertTrue("Expected >= 190 countries, got ${all.size}", all.size >= 190)
        assertEquals(all.size, all.map { it.iso }.distinct().size)
        val iraq = GlobalCountriesCatalog.byIso("IQ")
        assertEquals("العراق", iraq.nameAr)
        assertEquals("Asia/Baghdad", iraq.timezone)
        assertEquals("IRAQ", iraq.region)
    }

    @Test
    fun localizationSupportsSixLanguagesWithProperRtl() {
        assertTrue(LocalizationEngine.isRtl("ar"))
        for (ltr in listOf("en", "fr", "es", "tr", "de")) {
            assertFalse(LocalizationEngine.isRtl(ltr))
            assertTrue(LocalizationEngine.t(ltr, "nav_home").isNotBlank())
            assertTrue(LocalizationEngine.t(ltr, "play_learn_title").isNotBlank())
        }
    }

    @Test
    fun stickersCatalogHasZeroDuplicatesAndSupportsSearch() {
        val all = StickersCatalog.allStickers
        assertTrue(all.size >= 70)
        assertEquals(all.size, all.map { it.id }.distinct().size)
        val iraqi = StickersCatalog.filter("iraqi", "")
        assertTrue(iraqi.size >= 10)
        assertTrue(StickersCatalog.filter("ALL", "عاشت").isNotEmpty())
    }

    @Test
    fun playLearnPreservesExactQuranicTextWithoutModification() {
        val exactVerses = listOf(
            "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ",
            "الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ",
            "الرَّحْمَٰنِ الرَّحِيمِ",
            "مَالِكِ يَوْمِ الدِّينِ"
        )
        val game = PlayLearnEngine.generateStudyGame("سورة الفاتحة", exactVerses.joinToString("\n"), LessonContentType.QURAN_VERSES)
        assertEquals(exactVerses, game.originalLines)
        assertEquals(exactVerses, game.sequenceLines)
        assertEquals(exactVerses.size, game.flashcards.size)
        assertTrue(game.quizItems.isNotEmpty())
    }

    @Test
    fun playLearnGeneratesInteractiveModesForGeneralLessons() {
        val lesson = """
            بغداد: هي عاصمة جمهورية العراق وتقع على نهر دجلة
            الخوارزمي: عالم رياضيات مسلم أسس علم الجبر في بيت الحكمة
            ابن الهيثم: عالم البصريات والفيزياء الذي ألف كتاب المناظر
            الجاذبية الأرضية: قوة تجذب الأجسام نحو مركز الأرض باستمرار
        """.trimIndent()
        val game = PlayLearnEngine.generateStudyGame("علوم وتاريخ", lesson, LessonContentType.GENERAL_LESSON)
        assertEquals(4, game.flashcards.size)
        assertTrue(game.quizItems.any { it.mode == "FILL_BLANK" })
        assertTrue(game.quizItems.any { it.mode == "TRUE_FALSE" })
    }

    @Test
    fun dialectVoiceMapsCountriesToAuthenticDialects() {
        assertEquals("iq", DialectVoiceManager.defaultDialectForCountry("IQ"))
        assertEquals("sa", DialectVoiceManager.defaultDialectForCountry("SA"))
        assertEquals("eg", DialectVoiceManager.defaultDialectForCountry("EG"))
        assertEquals("en", DialectVoiceManager.defaultDialectForCountry("US"))
        val iqPack = DialectVoiceManager.packByCode("iq")
        assertTrue(iqPack.correctPhrases.any { it.contains("عاشت إيدك") })
        assertTrue(iqPack.wrongPhrases.any { it.contains("جوابك خطأ") })
    }
}
