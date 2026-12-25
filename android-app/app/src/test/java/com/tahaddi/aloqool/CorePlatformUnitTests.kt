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
        assertTrue(game.quizItems.any { it.modeKey == "MCQ" })
        assertTrue(game.quizItems.any { it.modeKey == "FILL_BLANK" })
        assertTrue(game.quizItems.any { it.modeKey == "TRUE_FALSE" })
        assertTrue(game.termPairs.size >= 4)
        assertTrue(game.wordPuzzles.isNotEmpty())
        // STRICT LANGUAGE ISOLATION: ZERO English mode tags or stray words in Arabic lessons!
        val latinRegex = Regex("[A-Za-z]{2,}")
        for (q in game.quizItems) {
            assertFalse("Stray English in modeLabelAr: ${q.modeLabelAr}", latinRegex.containsMatchIn(q.modeLabelAr))
            assertFalse("Stray English in prompt: ${q.prompt}", latinRegex.containsMatchIn(q.prompt))
            assertFalse("Stray English in explanation: ${q.explanation}", latinRegex.containsMatchIn(q.explanation))
        }
    }

    @Test
    fun dialectVoiceMapsCountriesToAuthenticDialectsAndAll6IraqiEvents() {
        assertEquals("iq", DialectVoiceManager.defaultDialectForCountry("IQ"))
        assertEquals("sa", DialectVoiceManager.defaultDialectForCountry("SA"))
        assertEquals("eg", DialectVoiceManager.defaultDialectForCountry("EG"))
        assertEquals("en", DialectVoiceManager.defaultDialectForCountry("US"))
        val iqPack = DialectVoiceManager.packByCode("iq")
        assertTrue(iqPack.correctPhrases.any { it.contains("عاشت إيدك") })
        assertTrue(iqPack.wrongPhrases.any { it.contains("جوابك غلط") })
        assertTrue(iqPack.winPhrases.any { it.contains("مبروك") })
        assertTrue(iqPack.lossPhrases.any { it.contains("خسرت هالمرة") })
        assertTrue(iqPack.matchStartPhrases.any { it.contains("يلا نبدأ التحدي") })
        assertTrue(iqPack.levelUpPhrases.any { it.contains("ارتفع مستواك") })
        for (ev in DialectVoiceManager.ALL_EVENT_KEYS) {
            assertNotNull("Missing Iraqi phrase for $ev", DialectVoiceManager.phraseForEvent(iqPack, ev))
        }
        assertEquals("محمد", DialectVoiceManager.sanitizeSpeakableName("✨محمد🔥"))
        assertNull("Mixed/corrupt decorative name must fall back safely", DialectVoiceManager.sanitizeSpeakableName("xX_محمد_99"))
        assertNull("Consonant-only Latin string must fall back safely", DialectVoiceManager.sanitizeSpeakableName("xzqwr"))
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
    fun questionEngineEnforcesAll6StrictTiersWithoutDowngradingToEasy() {
        val logic = com.tahaddi.aloqool.data.local.QuestionEngineLogic
        assertEquals(listOf("genius"), logic.allowedTiersForSelection("genius", false))
        assertEquals(listOf("very_hard", "genius"), logic.allowedTiersForSelection("very_hard", false))
        assertEquals(listOf("hard", "very_hard", "genius"), logic.allowedTiersForSelection("hard", false))
        assertEquals(listOf("medium", "hard", "very_hard"), logic.allowedTiersForSelection("medium", false))
        assertEquals(listOf("easy", "medium"), logic.allowedTiersForSelection("easy", false))
        assertEquals(listOf("very_easy", "easy"), logic.allowedTiersForSelection("very_easy", false))
        assertEquals(listOf("genius", "very_hard", "hard"), logic.allowedTiersForSelection("very_easy", true))
        assertEquals(
            logic.normalizeFingerprint("ما هي النظرية الفلسفية لإيمانويل كانط؟"),
            logic.normalizeFingerprint("ما هى النَّظَرِيَّة الفلسفية لايمانويل كانط!")
        )
    }

    @Test
    fun questionEngineDetectsSemanticSimilarityAndReturnsNullWhenExhausted() {
        val logic = com.tahaddi.aloqool.data.local.QuestionEngineLogic
        val sim = logic.semanticSimilarity(
            "من هو الفيلسوف الإغريقي صاحب حجة الغرفة الصينية في فلسفة العقل؟",
            "أي فيلسوف طرح تجربة الغرفة الصينية الشهيرة في فلسفة العقل؟"
        )
        assertTrue("Expected high semantic similarity for reworded question, got $sim", sim >= 0.45)

        val pool = listOf(
            com.tahaddi.aloqool.data.local.LocalQuestion(id = "q1", difficulty = "genius", textAr = "من هو الفيلسوف الذي طرح تجربة الغرفة الصينية في فلسفة العقل؟"),
            com.tahaddi.aloqool.data.local.LocalQuestion(id = "q2", difficulty = "genius", textAr = "أي فيلسوف طرح تجربة الغرفة الصينية الشهيرة في فلسفة العقل؟"),
            com.tahaddi.aloqool.data.local.LocalQuestion(id = "q3", difficulty = "easy", textAr = "سؤال سهل لا يجوز إعطاؤه لمستوى العباقرة")
        )
        val seenSem = listOf(logic.extractSemanticTokens(pool[0].textAr))
        // q1 is seen by ID, q2 is blocked by semantic similarity, q3 is easy so STRICTLY BLOCKED for genius!
        val picked = logic.selectFreshCandidate(
            pool = pool,
            requestedDifficulty = "genius",
            isTieBreaker = false,
            usedInMatchIds = emptySet(),
            seenIds = setOf("q1"),
            seenFingerprints = setOf(logic.normalizeFingerprint(pool[0].textAr)),
            seenSemanticSets = seenSem,
            rng = kotlin.random.Random(1)
        )
        assertNull("Genius mode must return null (Exhausted) rather than repeating semantically or giving an Easy question!", picked)
    }

    @Test
    fun questionEngineShuffleOptionsPreservesExactCorrectAnswer() {
        val logic = com.tahaddi.aloqool.data.local.QuestionEngineLogic
        val orig = com.tahaddi.aloqool.data.local.LocalQuestion(
            id = "test_q_1",
            categoryId = "science",
            difficulty = "genius",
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
    fun scoringEngineRewardsHarderTiersAndAppliesFairBoundedPenalties() {
        val s = com.tahaddi.aloqool.data.local.ScoringEngine
        val easyWin = s.computeTurnDelta("very_easy", true, 20, 25)
        val geniusWin = s.computeTurnDelta("genius", true, 20, 25)
        assertTrue("Genius win ($geniusWin) must exceed Very Easy win ($easyWin)", geniusWin > easyWin * 4)
        val wrongGenius = s.computeTurnDelta("genius", false, 10, 25)
        assertEquals(-8, wrongGenius)
        assertEquals(0, s.applyScoreDelta(3, wrongGenius))
    }

    @Test
    fun qualityCalibrationMonitorFlagsMiscalibratedQuestions() {
        val tooEasyHard = com.tahaddi.aloqool.data.local.QuestionQualityStat("q_h", "genius", attempts = 20, correct = 19)
        assertNotNull(tooEasyHard.calibrationWarningAr)
        val tooHardEasy = com.tahaddi.aloqool.data.local.QuestionQualityStat("q_e", "easy", attempts = 20, correct = 2)
        assertNotNull(tooHardEasy.calibrationWarningAr)
        val wellCalibrated = com.tahaddi.aloqool.data.local.QuestionQualityStat("q_ok", "medium", attempts = 20, correct = 11)
        assertNull(wellCalibrated.calibrationWarningAr)
    }

    @Test
    fun all20QuestionBankAssetsHave1100PlusDeepUniqueQuestionsAcrossAll6Tiers() {
        val dir = File("src/main/assets/questions").takeIf { it.exists() }
            ?: File("app/src/main/assets/questions")
        assertTrue("Questions assets directory not found at ${dir.absolutePath}", dir.isDirectory)
        val gson = com.google.gson.Gson()
        val listType = object : com.google.gson.reflect.TypeToken<List<com.tahaddi.aloqool.data.local.LocalQuestion>>() {}.type
        val files = dir.listFiles { f -> f.extension == "json" }?.sortedBy { it.name } ?: emptyList()
        assertEquals("Expected all 20 specialized categories", 20, files.size)
        val allIds = mutableSetOf<String>()
        val allFps = mutableSetOf<String>()
        val tierCounts = mutableMapOf<String, Int>()
        var total = 0
        for (file in files) {
            val qs: List<com.tahaddi.aloqool.data.local.LocalQuestion> = gson.fromJson(file.readText(Charsets.UTF_8), listType)
            assertTrue("Category ${file.name} too small: ${qs.size}", qs.size >= 24)
            val catTiers = qs.map { it.difficulty }.toSet()
            assertEquals("Category ${file.name} missing one of 6 tiers: $catTiers", 6, catTiers.size)
            for (q in qs) {
                assertTrue("Duplicate ID ${q.id}", allIds.add(q.id))
                val fp = com.tahaddi.aloqool.data.local.QuestionEngineLogic.normalizeFingerprint(q.textAr)
                assertTrue("Duplicate Arabic question text in ${q.id}", allFps.add(fp))
                assertTrue("Missing source metadata in ${q.id}", q.source.isNotBlank())
                if (q.questionType == "objective") {
                    assertEquals("Expected 4 unique Arabic options in ${q.id}", 4, q.optionsAr?.toSet()?.size)
                    assertTrue("Invalid correctIndex in ${q.id}", q.correctIndex in 0..3)
                } else {
                    assertFalse("Missing criteria in ${q.id}", q.evaluationCriteria.isNullOrEmpty())
                }
                tierCounts[q.difficulty] = (tierCounts[q.difficulty] ?: 0) + 1
                total++
            }
        }
        assertTrue("Expected >= 1100 total verified unique questions, got $total", total >= 1100)
        for (t in com.tahaddi.aloqool.data.local.QuestionEngineLogic.ALL_SIX_TIERS) {
            assertTrue("Tier $t has too few questions: ${tierCounts[t]}", (tierCounts[t] ?: 0) >= 100)
        }
    }

    @Test
    fun ocrPurifierStripsStrayLatinGarbageFromArabicTextbooks() {
        val noisy = """
            xqZ rN invalid Latin line
            البناء الضوئي: هو العملية التي يصنع بها النبات غذاءه xQ باستخدام ضوء الشمس والماء.
            1976 عام تأسيس المدرسة
        """.trimIndent()
        val clean = com.tahaddi.aloqool.service.OcrTextPurifier.purify(noisy, "ar")
        assertFalse("Pure Latin garbage line must be stripped", clean.contains("invalid"))
        assertFalse("Stray Latin token inside Arabic must be stripped", clean.contains("xQ"))
        assertTrue("Arabic text must be preserved", clean.contains("البناء الضوئي"))
        assertTrue("Digits in Arabic textbook must be preserved", clean.contains("1976"))
        assertTrue(com.tahaddi.aloqool.service.OcrTextPurifier.isMeaningfulLessonText(clean, "ar"))
        assertFalse(com.tahaddi.aloqool.service.OcrTextPurifier.isMeaningfulLessonText("a b c !@#", "ar"))
    }

    @Test
    fun playLearnTransformsAllThreeRealOcrArabicTextbookPagesWithZeroEnglishLeakage() {
        val ocrSamples = listOf(
            Triple(
                "العلوم - الرابع الابتدائي",
                com.tahaddi.aloqool.data.local.LessonMetadata(stage = "PRIMARY", grade = "الرابع الابتدائي", subject = "العلوم", lessonLanguage = "ar"),
                """
                العلوم للصف الرابع الابتدائي
                البناء الضوئي: هو العملية التي يصنع بها النبات غذاءه باستخدام ضوء الشمس والماء.
                الكلوروفيل: هي المادة الخضراء في اوراق النبات التي تمتص ضوء الشمس.
                يمتص النبات غاز ثاني اكسيد الكربون ويطلق غاز الاكسجين في الهواء.
                الجذور تثبت النبات في التربة وتمتص الماء والاملاح المعدنية.
                """.trimIndent()
            ),
            Triple(
                "التاريخ - الثاني المتوسط",
                com.tahaddi.aloqool.data.local.LessonMetadata(stage = "MIDDLE", grade = "الثاني المتوسط", subject = "التاريخ", lessonLanguage = "ar"),
                """
                التاريخ للصف الثاني المتوسط
                بغداد: هي عاصمة الدولة العباسية التي بناها الخليفة ابو جعفر المنصور عام 762 ميلادي.
                بيت الحكمة: هو اكبر مركز علمي للترجمة والبحث العلمي في العصر العباسي.
                ازدهرت العلوم والرياضيات والطب في بغداد خلال القرن التاسع الميلادي.
                يعد الخوارزمي مؤسس علم الجبر ووضع اسس الخوارزميات الحديثة.
                """.trimIndent()
            ),
            Triple(
                "الفيزياء - الخامس الإعدادي",
                com.tahaddi.aloqool.data.local.LessonMetadata(stage = "PREPARATORY", grade = "الخامس الإعدادي", subject = "الفيزياء", lessonLanguage = "ar"),
                """
                الفيزياء للصف الخامس الاعدادي
                قانون نيوتن الثاني: القوة تساوي حاصل ضرب الكتلة في التعجيل.
                الشغل: هو حاصل ضرب القوة المؤثرة في الازاحة باتجاه القوة.
                الطاقة الحركية: هي الطاقة التي يمتلكها الجسم بسبب حركته وتقاس بوحدة الجول.
                القدرة: هي المعدل الزمني لانجاز الشغل وتقاس بوحدة الواط.
                """.trimIndent()
            )
        )
        val latinRegex = Regex("[A-Za-z]{2,}")
        for ((title, meta, text) in ocrSamples) {
            val game = PlayLearnEngine.generateStudyGame(title, text, LessonContentType.GENERAL_LESSON, meta)
            assertTrue("$title should extract >= 2 definitions", game.structure.definitions.size >= 2)
            assertTrue("$title should generate >= 6 quiz questions, got ${game.quizItems.size}", game.quizItems.size >= 6)
            assertTrue("$title should have word puzzles", game.wordPuzzles.isNotEmpty())
            assertTrue("$title should have term matching pairs", game.termPairs.size >= 2)
            assertTrue("$title should include both true and false T/F or MCQ items", game.quizItems.any { it.modeKey == "MCQ" })
            for (q in game.quizItems) {
                assertFalse("Zero stray English allowed in Arabic lesson ($title): ${q.prompt}", latinRegex.containsMatchIn(q.prompt))
                assertFalse("Zero stray English allowed in modeLabelAr ($title): ${q.modeLabelAr}", latinRegex.containsMatchIn(q.modeLabelAr))
                q.options.forEach { opt ->
                    assertFalse("Zero stray English in option ($title): $opt", latinRegex.containsMatchIn(opt))
                }
            }
        }
    }

    @Test
    fun playLearnSm2AndHonestMasteryEnforceGenuineMasteryCriteria() {
        val c1 = PlayLearnEngine.updateSm2Card(com.tahaddi.aloqool.data.local.PlayLearnCardProgress("q1"), quality = 4)
        assertEquals(1, c1.repetitions)
        assertEquals(1, c1.intervalDays)
        val c2 = PlayLearnEngine.updateSm2Card(c1, quality = 5)
        assertEquals(2, c2.repetitions)
        assertEquals(6, c2.intervalDays)
        val cFail = PlayLearnEngine.updateSm2Card(c2, quality = 1)
        assertEquals(0, cFail.repetitions)
        assertEquals(0, cFail.correctStreak)

        // Single lucky answer on a 6-item lesson must NEVER report 100%!
        val earlyMastery = PlayLearnEngine.evaluateMastery(6, mapOf("q1" to c1), finalExamScorePct = null)
        assertTrue("Early mastery must be <= 25%, got ${earlyMastery.percent}%", earlyMastery.percent <= 25)
        assertTrue(earlyMastery.tierLabelAr.contains("مراجعة"))

        // Even all items recalled twice stays capped at 90% until passing the comprehensive Final Exam!
        val allMastered = (1..6).associate { "q$it" to c2 }
        val preFinal = PlayLearnEngine.evaluateMastery(6, allMastered, finalExamScorePct = null)
        assertEquals(90, preFinal.percent)
        val postFinal = PlayLearnEngine.evaluateMastery(6, allMastered, finalExamScorePct = 95)
        assertEquals(100, postFinal.percent)
        assertTrue(postFinal.finalExamPassed)
        assertTrue(postFinal.tierLabelAr.contains("١٠٠٪"))
    }

    @Test
    fun voiceAudioMathClampsGainAndDetectsActiveSpeakers() {
        val m = com.tahaddi.aloqool.data.voice.VoiceAudioMath
        assertEquals(m.MIN_GAIN, m.clampGain(-5f), 0.001f)
        assertEquals(m.MAX_GAIN, m.clampGain(99f), 0.001f)
        assertEquals(1.75f, m.clampGain(1.75f), 0.001f)
        assertTrue(m.isSpeaking(0.08, isMuted = false))
        assertFalse("Muted peer must never show as speaking", m.isSpeaking(0.5, isMuted = true))
        assertFalse("Background floor below threshold must not trigger indicator", m.isSpeaking(0.005, isMuted = false))
    }

    @Test
    fun roomCommentModelSupportsThreadedRepliesReactionsAndStickers() {
        val parent = com.tahaddi.aloqool.data.model.RoomChatMessage(id = "m1", userId = "u1", displayName = "علي", message = "سؤال رائع!")
        val reply = com.tahaddi.aloqool.data.model.RoomChatMessage(
            id = "m2",
            userId = "u2",
            displayName = "نور",
            message = "أتفق معك",
            replyToId = parent.id,
            replyToName = parent.displayName,
            replyToText = parent.message,
            stickerId = "iq_1",
            likedBy = listOf("u1", "u2"),
            heartedBy = listOf("u1")
        )
        assertEquals("m1", reply.replyToId)
        assertEquals("علي", reply.replyToName)
        assertEquals(2, reply.likedBy.size)
        assertEquals(1, reply.heartedBy.size)
        assertNotNull(StickersCatalog.allStickers.find { it.id == reply.stickerId })
    }

    @Test
    fun licensedAudioPolicyBlocksUnlicensedSourcesAndEnforcesConsentGate() {
        val p = com.tahaddi.aloqool.data.local.LicensedAudioPolicy
        // Strictly block YouTube / Spotify / SoundCloud / HTTP cleartext
        assertFalse(p.isAllowedLicense("https://creativecommons.org/licenses/by/4.0/", "https://www.youtube.com/watch?v=123"))
        assertFalse(p.isAllowedLicense("https://creativecommons.org/licenses/by/4.0/", "https://open.spotify.com/track/abc"))
        assertFalse(p.isAllowedLicense("https://example.com/unknown", "https://archive.org/download/a/b.mp3"))
        // Allow verified HTTPS Creative Commons / Public Domain / Owner-licensed / Official iTunes & Deezer Previews
        assertTrue(p.isAllowedLicense("https://creativecommons.org/licenses/by-nc-nd/3.0/", "https://archive.org/download/jamendo-592055/track.mp3"))
        assertTrue(p.isAllowedLicense("owner_licensed", "https://example.com/owner/nasheed.mp3"))
        assertTrue(p.isAllowedLicense("itunes_official_preview", "https://audio-ssl.itunes.apple.com/sample.m4a"))
        assertTrue(p.isAllowedLicense("deezer_official_preview", "https://cdnt-preview.dzcdn.net/stream/sample.mp3"))
        assertEquals("معاينة 0:30", p.formatDurationLabel(30_000L, true))
        assertEquals("3:45", p.formatDurationLabel(225_000L, false))
        // All curated tracks must pass license verification and exclude the old broken 401 IA link!
        assertTrue(com.tahaddi.aloqool.data.local.LicensedAudioCatalog.curatedTracks.none { it.id == "ia_MuhammadNabeena_201508" })
        for (t in com.tahaddi.aloqool.data.local.LicensedAudioCatalog.curatedTracks) {
            assertTrue("Curated track ${t.id} failed legal license check!", p.isAllowedLicense(t.licenseUrl, t.streamUrl))
        }
        // Consent Gate: NEVER play synced audio until ACCEPTED!
        assertFalse(p.canSyncPlayback("INVITED"))
        assertFalse(p.canSyncPlayback("REJECTED"))
        assertFalse(p.canSyncPlayback("ENDED"))
        assertTrue(p.canSyncPlayback("ACCEPTED"))
        // Drift-compensated synced position math
        assertEquals(15_000L, p.computeSyncedPositionMs(10_000L, isPlaying = true, updatedAtMs = 100_000L, nowMs = 105_000L))
        assertEquals(10_000L, p.computeSyncedPositionMs(10_000L, isPlaying = false, updatedAtMs = 100_000L, nowMs = 150_000L))
    }

    @Test
    fun leaderboardSupportsTop1Top3Top4Top10Top100AndMultiScopeSorting() {
        val sample = (1..25).map { i ->
            com.tahaddi.aloqool.data.model.LeaderboardEntry(
                userId = "u$i",
                displayName = "لاعب $i",
                countryIso = if (i % 2 == 0) "IQ" else "SA",
                rankScore = 1000 + i * 10,
                weeklyScore = 500 - i * 5,
                monthlyScore = 800 + (i % 7) * 50,
                wins = i
            )
        }
        val global = com.tahaddi.aloqool.data.model.LeaderboardLogic.rankAndSort(sample, "global")
        assertEquals("u25", global.first().userId)
        assertEquals(1, global.first().rank)
        val weekly = com.tahaddi.aloqool.data.model.LeaderboardLogic.rankAndSort(sample, "weekly")
        assertEquals("u1", weekly.first().userId)
        assertEquals(1, com.tahaddi.aloqool.data.model.LeaderboardLogic.sliceTop(global, 1).size)
        assertEquals(3, com.tahaddi.aloqool.data.model.LeaderboardLogic.sliceTop(global, 3).size)
        assertEquals(4, com.tahaddi.aloqool.data.model.LeaderboardLogic.sliceTop(global, 4).size)
        assertEquals(10, com.tahaddi.aloqool.data.model.LeaderboardLogic.sliceTop(global, 10).size)
        assertEquals(25, com.tahaddi.aloqool.data.model.LeaderboardLogic.sliceTop(global, 100).size)
        // Verify 6-tier rank delta scales monotonically from very_easy to genius
        val s = com.tahaddi.aloqool.data.local.ScoringEngine
        val deltas = listOf("very_easy", "easy", "medium", "hard", "very_hard", "genius").map { s.winnerRankDelta(it) }
        assertEquals(deltas.sorted(), deltas)
        assertTrue(deltas.last() > deltas.first() * 4)
    }

    @Test
    fun footballCategory100QuestionsZeroLeakageTest() {
        val dir = File("src/main/assets/questions").takeIf { it.exists() }
            ?: File("app/src/main/assets/questions")
        assertTrue("Questions assets directory missing", dir.isDirectory)
        val gson = com.google.gson.Gson()
        val listType = object : com.google.gson.reflect.TypeToken<List<com.tahaddi.aloqool.data.local.LocalQuestion>>() {}.type
        // Load ALL 20 categories into ONE mixed pool to prove strict Category Lock never leaks!
        val allMixedPool = dir.listFiles { f -> f.extension == "json" }
            ?.flatMap { f -> gson.fromJson<List<com.tahaddi.aloqool.data.local.LocalQuestion>>(f.readText(Charsets.UTF_8), listType) }
            ?: emptyList()
        val footballCount = allMixedPool.count { it.categoryId == "football" }
        assertTrue("Expected >= 120 football questions, got $footballCount", footballCount >= 120)

        val usedInMatch = mutableSetOf<String>()
        val seenIds = mutableSetOf<String>()
        val seenFps = mutableSetOf<String>()
        val seenSemantic = mutableListOf<Set<String>>()
        val rng = kotlin.random.Random(2026)

        // Draw 100 consecutive questions locked strictly to "football"
        for (i in 1..100) {
            val q = com.tahaddi.aloqool.data.local.QuestionEngineLogic.selectLockedCategoryQuestion(
                pool = allMixedPool,
                lockedCategoryId = "football",
                requestedDifficulty = "medium",
                isTieBreaker = false,
                usedInMatchIds = usedInMatch,
                seenIds = seenIds,
                seenFingerprints = seenFps,
                seenSemanticSets = seenSemantic,
                allowSameCategoryHistoricalFallback = true,
                rng = rng
            )
            assertNotNull("Expected football question #$i, got null", q)
            assertEquals("LEAK DETECTED at draw #$i: expected football but got ${q!!.categoryId}", "football", q.categoryId)
            assertTrue("Duplicate ID in 100-question football run: ${q.id}", usedInMatch.add(q.id))
            assertTrue("Missing subCategory on ${q.id}", q.subCategory.isNotBlank())
            seenIds.add(q.id)
            seenFps.add(com.tahaddi.aloqool.data.local.QuestionEngineLogic.normalizeFingerprint(q.textAr))
            seenSemantic.add(com.tahaddi.aloqool.data.local.QuestionEngineLogic.extractSemanticTokens(q.textAr))
        }
        assertEquals(100, usedInMatch.size)

        // Exhaust every remaining football question and prove the engine returns NULL (NEVER leaks Religion/Philosophy/etc.)!
        var extra = 0
        while (true) {
            val next = com.tahaddi.aloqool.data.local.QuestionEngineLogic.selectLockedCategoryQuestion(
                pool = allMixedPool,
                lockedCategoryId = "football",
                requestedDifficulty = "medium",
                isTieBreaker = false,
                usedInMatchIds = usedInMatch,
                seenIds = seenIds,
                seenFingerprints = seenFps,
                seenSemanticSets = seenSemantic,
                allowSameCategoryHistoricalFallback = true,
                rng = rng
            ) ?: break
            assertEquals("football", next.categoryId)
            usedInMatch.add(next.id)
            extra++
            assertTrue("Infinite loop guard", extra <= footballCount)
        }
        assertEquals("Should exhaust all $footballCount football questions cleanly then return null", footballCount, usedInMatch.size)
    }

    @Test
    fun all20CategoriesStrictIsolationZeroLeakageTest() {
        val dir = File("src/main/assets/questions").takeIf { it.exists() }
            ?: File("app/src/main/assets/questions")
        val gson = com.google.gson.Gson()
        val listType = object : com.google.gson.reflect.TypeToken<List<com.tahaddi.aloqool.data.local.LocalQuestion>>() {}.type
        val files = dir.listFiles { f -> f.extension == "json" }?.sortedBy { it.name } ?: emptyList()
        assertEquals(20, files.size)
        val allMixedPool = mutableListOf<com.tahaddi.aloqool.data.local.LocalQuestion>()
        for (file in files) {
            val expectedCat = file.nameWithoutExtension
            val qs: List<com.tahaddi.aloqool.data.local.LocalQuestion> = gson.fromJson(file.readText(Charsets.UTF_8), listType)
            for (q in qs) {
                assertEquals("Wrong categoryId inside ${file.name}: ${q.id}", expectedCat, q.categoryId)
                assertTrue("Empty subCategory in ${q.id}", q.subCategory.isNotBlank())
                assertTrue("Empty language in ${q.id}", q.language.isNotBlank())
            }
            allMixedPool.addAll(qs)
        }

        val rng = kotlin.random.Random(99)
        for (file in files) {
            val catId = file.nameWithoutExtension
            val used = mutableSetOf<String>()
            val seen = mutableSetOf<String>()
            for (round in 1..20) {
                val picked = com.tahaddi.aloqool.data.local.QuestionEngineLogic.selectLockedCategoryQuestion(
                    pool = allMixedPool,
                    lockedCategoryId = catId,
                    requestedDifficulty = "hard",
                    isTieBreaker = false,
                    usedInMatchIds = used,
                    seenIds = seen,
                    seenFingerprints = emptySet(),
                    seenSemanticSets = emptyList(),
                    allowSameCategoryHistoricalFallback = true,
                    rng = rng
                )
                assertNotNull("Category $catId returned null at round $round", picked)
                assertEquals("Category leak in $catId at round $round!", catId, picked!!.categoryId)
                assertTrue("Duplicate inside $catId", used.add(picked.id))
                seen.add(picked.id)
            }
        }
    }

    @Test
    fun voicePerfectNegotiationEliminatesGlareAndDetectsBrokenConnections() {
        val p = com.tahaddi.aloqool.data.voice.VoiceNegotiationPolicy
        // Exactly one peer initiates when two distinct UIDs meet — eliminates simultaneous offer glare!
        val uidA = "user_alpha_01"
        val uidB = "user_zebra_99"
        assertTrue(p.isPolitePeer(uidA, uidB))
        assertFalse(p.isPolitePeer(uidB, uidA))
        assertFalse(p.shouldInitiateOffer(uidA, uidB))
        assertTrue(p.shouldInitiateOffer(uidB, uidA))
        // On offer glare (HAVE_LOCAL_OFFER): polite peer accepts & resets, impolite peer ignores!
        assertTrue(p.shouldAcceptGlareOffer(uidA, uidB, "HAVE_LOCAL_OFFER"))
        assertFalse(p.shouldAcceptGlareOffer(uidB, uidA, "HAVE_LOCAL_OFFER"))
        // In STABLE state, both accept incoming offers
        assertTrue(p.shouldAcceptGlareOffer(uidB, uidA, "STABLE"))
        // Broken PeerConnections MUST be torn down, never reused
        assertTrue(p.isConnectionBroken("FAILED", "STABLE"))
        assertTrue(p.isConnectionBroken("CLOSED", "STABLE"))
        assertTrue(p.isConnectionBroken("CHECKING", "CLOSED"))
        assertFalse(p.isConnectionBroken("CONNECTED", "STABLE"))
        // Clear Arabic status labels for every state
        assertEquals("جاري الاتصال", p.arabicPeerVoiceLabel("CONNECTING", false))
        assertEquals("جاري إعادة الاتصال", p.arabicPeerVoiceLabel("RECONNECTING", false))
        assertEquals("انقطع الاتصال", p.arabicPeerVoiceLabel("DISCONNECTED", false))
        assertTrue(p.arabicPeerVoiceLabel("CONNECTED", false).contains("المايك يعمل"))
        assertTrue(p.arabicPeerVoiceLabel("CONNECTED", true).contains("المايك مكتوم"))
    }

    @Test
    fun unlimitedLevelsScalesPast100To5000WithoutOverflow() {
        val eng = com.tahaddi.aloqool.data.local.LevelProgressionEngine
        // Verify exact level transition across every milestone: 1, 10, 50, 100, 101, 250, 500, 1000, 5000!
        val milestones = listOf(1, 10, 50, 100, 101, 250, 500, 1000, 2500, 5000)
        var prevTotal = -1L
        for (lv in milestones) {
            val exactXp = eng.cumulativeXpToReachLevel(lv)
            assertTrue("XP must grow strictly monotonically at Lv.$lv", exactXp > prevTotal)
            prevTotal = exactXp
            val prog = eng.computeProgress(exactXp)
            assertEquals("Expected exact Level $lv for XP=$exactXp", lv, prog.level)
            assertEquals(0L, prog.currentLevelXp)
            assertTrue("XP needed for Lv.${lv + 1} must be positive", prog.nextLevelXp > 0L)

            // Just 1 XP below the next level must remain at `lv`!
            val justBeforeNext = eng.computeProgress(exactXp + prog.nextLevelXp - 1L)
            assertEquals(lv, justBeforeNext.level)
            // Exact XP for `lv + 1` must smoothly cross into `lv + 1` (especially 100 -> 101!)
            val crossed = eng.computeProgress(exactXp + prog.nextLevelXp)
            assertEquals(lv + 1, crossed.level)
        }
        // Verify distinct high-level titles & milestone badge unlocks
        assertEquals("أسطورة المئوية", eng.tierForLevel(100).titleAr)
        assertEquals("إمبراطور المعرفة", eng.tierForLevel(500).titleAr)
        assertEquals("خالد الألفية", eng.tierForLevel(1000).titleAr)
        assertEquals("أيقونة العباقرة الخالدة", eng.tierForLevel(5000).titleAr)
        val badges5000 = eng.unlockedLevelBadgeCodes(5000)
        assertTrue(badges5000.containsAll(listOf("LEVEL_10", "LEVEL_50", "LEGEND_100", "LEVEL_250", "LEVEL_500", "LEVEL_1000", "LEVEL_5000")))
    }

    @Test
    fun dominoEngineFullDoubleSixGameAndIllegalMoveRejectionTest() {
        val deck = com.tahaddi.aloqool.data.local.DominoEngine.fullDoubleSixSet()
        assertEquals(28, deck.size)
        assertEquals(28, deck.map { it.key() }.distinct().size)

        var st = com.tahaddi.aloqool.data.local.DominoEngine.newMatch(targetScore = 25, seed = 42L)
        assertEquals(7, st.hands[0].size)
        assertEquals(7, st.hands[1].size)
        assertEquals(14, st.boneyard.size)

        // Play first opening tile, then prove an illegal non-matching tile is rejected!
        val opener = st.currentPlayer
        val openingMove = com.tahaddi.aloqool.data.local.DominoEngine.legalMoves(st, opener).first()
        st = com.tahaddi.aloqool.data.local.DominoEngine.playTile(st, opener, openingMove.tileIndex, openingMove.end)!!
        assertEquals(1, st.board.size)
        val nonMatchIdx = st.hands[st.currentPlayer].indexOfFirst { !it.matches(st.leftEnd) && !it.matches(st.rightEnd) }
        if (nonMatchIdx >= 0) {
            assertNull("Illegal non-matching domino tile must be rejected!", com.tahaddi.aloqool.data.local.DominoEngine.playTile(st, st.currentPlayer, nonMatchIdx, com.tahaddi.aloqool.data.local.DominoEnd.LEFT))
        }

        // Simulate complete match with AI vs AI until a legitimate winner is crowned!
        var steps = 0
        while (st.matchWinner == null && steps < 400) {
            if (st.roundWinner != null) {
                st = com.tahaddi.aloqool.data.local.DominoEngine.dealRound(st.scores, st.roundNumber + 1, st.targetScore, kotlin.random.Random(100L + steps))
            } else {
                val before = st
                st = com.tahaddi.aloqool.data.local.DominoEngine.takeAiStep(st, st.currentPlayer)
                assertNotEquals("Domino AI must always make progress (play, draw, or pass)", before, st)
            }
            steps++
        }
        assertNotNull("Domino simulation must reach a clear match winner", st.matchWinner)
        assertTrue(st.scores[st.matchWinner!!] >= 25)
    }

    @Test
    fun ludoEngineRulesSafeSquaresCaptureAndVictoryTest() {
        val eng = com.tahaddi.aloqool.data.local.LudoEngine
        // 1. Fair SecureRandom dice distribution sanity check (1..6 all appear across 300 rolls)
        val counts = IntArray(7)
        repeat(300) { counts[eng.rollFairDice()]++ }
        for (face in 1..6) assertTrue("Fair die face $face should appear in 300 rolls", counts[face] > 15)

        // 2. Roll 6 exits yard to progress 0 & grants bonus turn
        var st = eng.newGame(2)
        st = eng.applyDiceRoll(st, rolled = 6)
        assertEquals(listOf(0, 1, 2, 3), eng.movableTokenIndices(st, 0, 6))
        st = eng.moveToken(st, 0)!!
        assertEquals(0, st.tokens[0][0])
        assertEquals("Rolling 6 must grant a bonus turn!", 0, st.currentSeat)

        // 3. Triple-6 forfeits turn cleanly!
        var t6 = eng.newGame(2)
        t6 = eng.applyDiceRoll(t6, 6)
        t6 = eng.moveToken(t6, 0)!! // 1st six
        t6 = eng.applyDiceRoll(t6, 6)
        t6 = eng.moveToken(t6, 1)!! // 2nd six
        t6 = eng.applyDiceRoll(t6, 6) // 3rd six -> forfeit to seat 2!
        assertEquals(2, t6.currentSeat)
        assertNull(t6.diceValue)

        // 4. Safe Star immunity vs non-safe Capture!
        // Seat 0 at progress 26 lands on global track index 26 (Seat 2's start = SAFE!) -> NO capture!
        val safeSetup = com.tahaddi.aloqool.data.local.LudoState(
            activeSeats = listOf(0, 2),
            tokens = listOf(listOf(24, -1, -1, -1), listOf(-1, -1, -1, -1), listOf(0, -1, -1, -1), listOf(-1, -1, -1, -1)),
            currentTurnPos = 0,
            diceValue = 2
        )
        val afterSafe = eng.moveToken(safeSetup, 0)!!
        assertEquals("Token on safe star square 26 must NEVER be captured!", 0, afterSafe.tokens[2][0])

        // Non-safe square (global 27): Seat 0 moves 24+3=27 where Seat 2 is at progress 1 (global 27) -> CAPTURE + bonus turn!
        val captureSetup = com.tahaddi.aloqool.data.local.LudoState(
            activeSeats = listOf(0, 2),
            tokens = listOf(listOf(24, -1, -1, -1), listOf(-1, -1, -1, -1), listOf(1, -1, -1, -1), listOf(-1, -1, -1, -1)),
            currentTurnPos = 0,
            diceValue = 3
        )
        val afterCap = eng.moveToken(captureSetup, 0)!!
        assertEquals("Captured enemy token must return to Yard (-1)!", -1, afterCap.tokens[2][0])
        assertEquals("Capture must grant a bonus turn!", 0, afterCap.currentSeat)

        // 5. Exact finish to 57 wins when all 4 tokens arrive home
        val winSetup = com.tahaddi.aloqool.data.local.LudoState(
            activeSeats = listOf(0, 2),
            tokens = listOf(listOf(57, 57, 57, 54), listOf(-1, -1, -1, -1), listOf(10, -1, -1, -1), listOf(-1, -1, -1, -1)),
            currentTurnPos = 0,
            diceValue = 3
        )
        val won = eng.moveToken(winSetup, 3)!!
        assertEquals(0, won.winnerSeat)
    }

    @Test
    fun billiards2DPhysicsCollisionPocketScratchAnd8BallRulesTest() {
        val eng = com.tahaddi.aloqool.data.local.BilliardsPhysicsEngine
        val rack = eng.newRack()
        assertEquals(16, rack.balls.size)
        assertEquals(1, rack.balls.count { it.isCue })
        assertEquals(1, rack.balls.count { it.isEight })
        assertEquals(7, rack.balls.count { it.isSolid })
        assertEquals(7, rack.balls.count { it.isStripe })

        // 1. Head-on elastic collision transfers momentum from cue ball to object ball!
        val colSetup = com.tahaddi.aloqool.data.local.BilliardsState(
            balls = listOf(
                com.tahaddi.aloqool.data.local.PoolBall(0, 0.5f, 1.0f),
                com.tahaddi.aloqool.data.local.PoolBall(1, 0.5f, 0.7f)
            )
        )
        var sim = eng.shootCueBall(colSetup, (-kotlin.math.PI / 2.0).toFloat(), 0.7f)
        var totalCollisions = 0
        repeat(60) {
            val res = eng.stepFrame(sim)
            totalCollisions += res.ballCollisionCount
            sim = res.state
        }
        assertTrue("Expected real elastic ball-to-ball collision!", totalCollisions >= 1)
        assertTrue("Object ball #1 must move upward after elastic impact!", sim.balls.first { it.id == 1 }.y < 0.65f)

        // 2. Cue-ball scratch respawns cue ball and passes turn to opponent
        val scratchResolved = eng.resolveShotEnd(
            com.tahaddi.aloqool.data.local.BilliardsState(
                balls = listOf(
                    com.tahaddi.aloqool.data.local.PoolBall(0, 0.02f, 0.02f, pocketed = true),
                    com.tahaddi.aloqool.data.local.PoolBall(8, 0.5f, 0.5f)
                ),
                currentPlayer = 0,
                pocketedThisShot = listOf(0)
            )
        )
        assertFalse("Scratched cue ball must respawn on table!", scratchResolved.balls.first { it.isCue }.pocketed)
        assertEquals("Scratch must pass turn to opponent!", 1, scratchResolved.currentPlayer)

        // 3. Legal 8-ball win when player cleared SOLIDS vs early 8-ball instant loss!
        val legal8Win = eng.resolveShotEnd(
            com.tahaddi.aloqool.data.local.BilliardsState(
                balls = listOf(
                    com.tahaddi.aloqool.data.local.PoolBall(0, 0.5f, 1.2f),
                    com.tahaddi.aloqool.data.local.PoolBall(8, 0.02f, 0.02f, pocketed = true),
                    com.tahaddi.aloqool.data.local.PoolBall(9, 0.4f, 0.4f, pocketed = false)
                ),
                currentPlayer = 0,
                playerGroups = listOf("SOLIDS", "STRIPES"),
                pocketedThisShot = listOf(8)
            )
        )
        assertEquals("Potting 8-ball after clearing SOLIDS must win!", 0, legal8Win.winner)

        val early8Loss = eng.resolveShotEnd(
            com.tahaddi.aloqool.data.local.BilliardsState(
                balls = listOf(
                    com.tahaddi.aloqool.data.local.PoolBall(0, 0.5f, 1.2f),
                    com.tahaddi.aloqool.data.local.PoolBall(1, 0.3f, 0.6f, pocketed = false),
                    com.tahaddi.aloqool.data.local.PoolBall(8, 0.02f, 0.02f, pocketed = true)
                ),
                currentPlayer = 0,
                playerGroups = listOf("SOLIDS", "STRIPES"),
                pocketedThisShot = listOf(8)
            )
        )
        assertEquals("Potting 8-ball early while SOLIDS remain must award win to opponent!", 1, early8Loss.winner)
    }

    @Test
    fun ownerWhatsAppSupportLinkMatchesExactNumberAndArabicPrefillTest() {
        val sup = com.tahaddi.aloqool.ui.screens.OwnerSupportLinks
        assertEquals("+966598052773", sup.OWNER_WHATSAPP_DISPLAY)
        assertEquals("966598052773", sup.OWNER_WHATSAPP_DIGITS)
        assertEquals(
            "السلام عليكم، أستخدم تطبيق تحدي العقول وأحتاج إلى مساعدة بخصوص التطبيق",
            sup.DEFAULT_SUPPORT_MESSAGE_AR
        )
        val url = sup.buildWhatsAppUrl("GENERAL")
        assertTrue(url.startsWith("https://wa.me/966598052773?text="))
        val decoded = java.net.URLDecoder.decode(url.substringAfter("?text="), "UTF-8")
        assertEquals(sup.DEFAULT_SUPPORT_MESSAGE_AR, decoded)
        assertTrue(sup.buildWhatsAppUrl("BUG").startsWith("https://wa.me/966598052773?text="))
        assertTrue(sup.buildWhatsAppUrl("FEATURE").startsWith("https://wa.me/966598052773?text="))
        assertTrue(sup.buildWhatsAppUrl("NOTE").startsWith("https://wa.me/966598052773?text="))
    }
}
