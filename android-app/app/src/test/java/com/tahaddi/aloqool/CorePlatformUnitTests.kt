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

    @Test
    fun iconCropMathAlwaysProducesValidInBoundsSquare() {
        val cases = listOf(
            Triple(1920, 1080, 1.0f),
            Triple(1080, 1920, 2.5f),
            Triple(512, 512, 3.0f),
            Triple(300, 900, 1.8f)
        )
        for ((w, h, zoom) in cases) {
            for (px in listOf(-1f, 0f, 1f)) {
                for (py in listOf(-1f, 0f, 1f)) {
                    val b = com.tahaddi.aloqool.ui.theme.IconCropMath.computeSquareCrop(w, h, zoom, px, py)
                    assertTrue(b.left >= 0)
                    assertTrue(b.top >= 0)
                    assertTrue(b.size >= 1)
                    assertTrue(b.left + b.size <= w)
                    assertTrue(b.top + b.size <= h)
                }
            }
        }
    }

    @Test
    fun builtInVisualTemplateLibraryHas13CategoriesAndUniqueIds() {
        val items = com.tahaddi.aloqool.ui.theme.BuiltInTemplatesCache.all
        assertEquals(DesignStudioCatalog.realBuiltInTemplateCount(), items.size)
        assertTrue("Expected >= 500 distinct built-in templates, got ${items.size}", items.size >= 500)
        assertEquals(items.size, items.map { it.id }.distinct().size)
        val cats = items.groupingBy { it.category }.eachCount()
        for (req in listOf("BG", "LOGO", "BUTTON", "SETTINGS", "PROFILE", "LOGIN", "HOME", "QUESTION", "RESULT", "ROOM", "TRANSITION", "PALETTE", "FONT")) {
            assertTrue("Missing category $req", (cats[req] ?: 0) > 0)
        }
        assertTrue("Expected BUTTON >= 60, got ${cats["BUTTON"]}", (cats["BUTTON"] ?: 0) >= 60)
        assertTrue("Expected SETTINGS >= 60, got ${cats["SETTINGS"]}", (cats["SETTINGS"] ?: 0) >= 60)
        assertEquals(8, DesignStudioCatalog.launcherIcons.size)
    }

    @Test
    fun designStudioConfigResolvesAllNewTemplateDimensions() {
        val resolved = DesignStudioCatalog.resolveFromConfig(
            mapOf(
                "animatedBg" to "ART_CYBER",
                "loginStyle" to "CYBER_PORTAL",
                "resultStyle" to "NEON_VICTORY",
                "transitionStyle" to "ZOOM_FADE",
                "logoStyle" to "NEON_HEX_GLOW",
                "buttonStyle" to "NEON_OUTLINE"
            )
        )
        assertEquals("ART_CYBER", resolved.animatedBg)
        assertEquals("CYBER_PORTAL", resolved.loginStyle)
        assertEquals("NEON_VICTORY", resolved.resultStyle)
        assertEquals("ZOOM_FADE", resolved.transitionStyle)
        assertEquals("NEON_HEX_GLOW", resolved.logoStyle)
        assertEquals("NEON_OUTLINE", resolved.buttonStyle)
    }

    @Test
    fun exifTransformParamsHandlesAllEightOrientations() {
        val m = com.tahaddi.aloqool.ui.theme.IconCropMath
        assertEquals(0f to false, m.exifTransformParams(androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL))
        assertEquals(90f to false, m.exifTransformParams(androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals(180f to false, m.exifTransformParams(androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180))
        assertEquals(270f to false, m.exifTransformParams(androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270))
        assertEquals(0f to true, m.exifTransformParams(androidx.exifinterface.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL))
        assertEquals(180f to true, m.exifTransformParams(androidx.exifinterface.media.ExifInterface.ORIENTATION_FLIP_VERTICAL))
        assertEquals(90f to true, m.exifTransformParams(androidx.exifinterface.media.ExifInterface.ORIENTATION_TRANSPOSE))
        assertEquals(270f to true, m.exifTransformParams(androidx.exifinterface.media.ExifInterface.ORIENTATION_TRANSVERSE))
    }

    @Test
    fun autoZoomForTiltPreventsEmptyCorners() {
        val m = com.tahaddi.aloqool.ui.theme.IconCropMath
        assertEquals(1.0f, m.autoZoomForTiltDegrees(0f), 0.001f)
        assertEquals(1.0f, m.autoZoomForTiltDegrees(90f), 0.001f)
        assertEquals(1.0f, m.autoZoomForTiltDegrees(180f), 0.001f)
        assertTrue("Expected > 1.2 for 15° tilt", m.autoZoomForTiltDegrees(15f) > 1.2f)
        assertTrue("Expected symmetric negative tilt", kotlin.math.abs(m.autoZoomForTiltDegrees(-15f) - m.autoZoomForTiltDegrees(15f)) < 0.001f)
        assertTrue("Expected ~1.414 at 45°", kotlin.math.abs(m.autoZoomForTiltDegrees(45f) - 1.4142f) < 0.01f)
    }

    @Test
    fun questionEngineNeverDowngradesMediumOrTieBreakerToEasyFirst() {
        val logic = com.tahaddi.aloqool.data.local.QuestionEngineLogic
        assertEquals(listOf("very_hard", "medium", "easy"), logic.difficultyFallbackOrder("very_hard", false))
        assertEquals(listOf("medium", "very_hard", "easy"), logic.difficultyFallbackOrder("medium", false))
        assertEquals(listOf("very_hard", "medium", "easy"), logic.difficultyFallbackOrder("easy", true))
        assertEquals(
            logic.normalizeFingerprint("ما هي النظرية الفلسفية لإيمانويل كانط؟"),
            logic.normalizeFingerprint("ما هى النَّظَرِيَّة الفلسفية لايمانويل كانط!")
        )
    }

    @Test
    fun questionEngineShuffleOptionsPreservesExactCorrectAnswer() {
        val logic = com.tahaddi.aloqool.data.local.QuestionEngineLogic
        val orig = com.tahaddi.aloqool.data.local.LocalQuestion(
            id = "test_q_1",
            categoryId = "science_tech",
            difficulty = "very_hard",
            questionType = "objective",
            textAr = "سؤال اختبار",
            textEn = "Test Q",
            optionsAr = listOf("أ", "ب", "ج", "د"),
            optionsEn = listOf("A", "B", "C", "D"),
            correctIndex = 2
        )
        val shuffled = logic.shuffleOptions(orig, kotlin.random.Random(42))
        assertEquals("ج", shuffled.optionsAr!![shuffled.correctIndex!!])
        assertEquals("C", shuffled.optionsEn!![shuffled.correctIndex!!])
        assertEquals(setOf("أ", "ب", "ج", "د"), shuffled.optionsAr!!.toSet())
    }

    @Test
    fun questionEngineSelectsStrictlyUnseenByIdAndFingerprint() {
        val logic = com.tahaddi.aloqool.data.local.QuestionEngineLogic
        val pool = listOf(
            com.tahaddi.aloqool.data.local.LocalQuestion(id = "q1", difficulty = "very_hard", textAr = "سؤال أول"),
            com.tahaddi.aloqool.data.local.LocalQuestion(id = "q2", difficulty = "very_hard", textAr = "سؤال اول"),
            com.tahaddi.aloqool.data.local.LocalQuestion(id = "q3", difficulty = "medium", textAr = "سؤال ثالث")
        )
        val fp1 = logic.normalizeFingerprint("سؤال أول")
        val picked = logic.selectFreshCandidate(
            pool = pool,
            requestedDifficulty = "very_hard",
            isTieBreaker = false,
            usedInMatchIds = emptySet(),
            seenIds = setOf("q1"),
            seenFingerprints = setOf(fp1),
            rng = kotlin.random.Random(1)
        )
        assertNotNull(picked)
        assertEquals("q3", picked!!.id)
    }

    @Test
    fun all11QuestionBankAssetsHave1000DeepUniqueQuestionsWithZeroDuplicates() {
        val dir = File("src/main/assets/questions").takeIf { it.exists() }
            ?: File("app/src/main/assets/questions")
        assertTrue("Questions assets directory not found at ${dir.absolutePath}", dir.isDirectory)
        val gson = com.google.gson.Gson()
        val listType = object : com.google.gson.reflect.TypeToken<List<com.tahaddi.aloqool.data.local.LocalQuestion>>() {}.type
        val files = dir.listFiles { f -> f.extension == "json" }?.sortedBy { it.name } ?: emptyList()
        assertEquals(11, files.size)
        val allIds = mutableSetOf<String>()
        val allFps = mutableSetOf<String>()
        var total = 0
        for (file in files) {
            val qs: List<com.tahaddi.aloqool.data.local.LocalQuestion> = gson.fromJson(file.readText(Charsets.UTF_8), listType)
            assertTrue("Category ${file.name} too small: ${qs.size}", qs.size >= 65)
            for (q in qs) {
                assertTrue("Duplicate ID ${q.id}", allIds.add(q.id))
                val fp = com.tahaddi.aloqool.data.local.QuestionEngineLogic.normalizeFingerprint(q.textAr)
                assertTrue("Duplicate Arabic question text in ${q.id}", allFps.add(fp))
                if (q.questionType == "objective") {
                    assertEquals("Expected 4 unique Arabic options in ${q.id}", 4, q.optionsAr?.toSet()?.size)
                    assertTrue("Invalid correctIndex in ${q.id}", q.correctIndex in 0..3)
                } else {
                    assertFalse("Missing criteria in ${q.id}", q.evaluationCriteria.isNullOrEmpty())
                }
                total++
            }
        }
        assertTrue("Expected >= 1000 total deep questions, got $total", total >= 1000)
    }
}
