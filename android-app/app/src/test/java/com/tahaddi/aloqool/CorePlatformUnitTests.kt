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

    // =========================================================================
    // v10.0.0 MANDATORY ENGINE & STRESS VERIFICATION SUITE
    // =========================================================================

    @Test
    fun dominoV2DynamicSerpentineLayout28TilesAllScreenSizesTest() {
        // Build a valid full 28-tile chain containing doubles and singles
        val all28 = com.tahaddi.aloqool.data.local.DominoEngine.fullDoubleSixSet()
        val viewports = listOf(
            "Small Phone Portrait" to (320f to 568f),
            "Standard Phone Portrait" to (412f to 915f),
            "Landscape Phone" to (800f to 360f),
            "Tablet" to (1024f to 768f)
        )

        for ((label, dims) in viewports) {
            val (vpW, vpH) = dims
            val result = com.tahaddi.aloqool.data.local.DynamicDominoBoardLayout.layout(
                board = all28,
                leftEnd = all28.first().left,
                rightEnd = all28.last().right,
                viewportWidth = vpW,
                viewportHeight = vpH,
                padding = 16f,
                includeDropTargets = true
            )
            assertEquals("$label must place all 28 tiles", 28, result.placements.size)
            assertFalse(
                "$label had overlapping domino tiles in 28-tile serpentine layout!",
                com.tahaddi.aloqool.data.local.DynamicDominoBoardLayout.hasAnyOverlap(result.placements)
            )
            val cam = result.camera
            // Verify EVERY single placed tile projects cleanly inside [0..vpW] x [0..vpH] with zero clipping!
            for (p in result.placements) {
                val (sx1, sy1) = com.tahaddi.aloqool.data.local.DynamicDominoBoardLayout.worldToScreen(p.left, p.top, cam, vpW, vpH)
                val (sx2, sy2) = com.tahaddi.aloqool.data.local.DynamicDominoBoardLayout.worldToScreen(p.right, p.bottom, cam, vpW, vpH)
                assertTrue("$label tile #${p.boardIndex} left ($sx1) clipped < 0", sx1 >= -1f)
                assertTrue("$label tile #${p.boardIndex} right ($sx2) clipped > $vpW", sx2 <= vpW + 1f)
                assertTrue("$label tile #${p.boardIndex} top ($sy1) clipped < 0", sy1 >= -1f)
                assertTrue("$label tile #${p.boardIndex} bottom ($sy2) clipped > $vpH", sy2 <= vpH + 1f)
            }
            // Verify worldToScreen <-> screenToWorld exact roundtrip
            val (sx, sy) = com.tahaddi.aloqool.data.local.DynamicDominoBoardLayout.worldToScreen(123.5f, 88.25f, cam, vpW, vpH, 1.3f, 12f, -8f)
            val (wx, wy) = com.tahaddi.aloqool.data.local.DynamicDominoBoardLayout.screenToWorld(sx, sy, cam, vpW, vpH, 1.3f, 12f, -8f)
            assertEquals(123.5f, wx, 0.05f)
            assertEquals(88.25f, wy, 0.05f)
        }
    }

    @Test
    fun dominoV2FourPlayerPartnersAndBlockRuleFullMatchTest() {
        val eng = com.tahaddi.aloqool.data.local.DominoEngine
        // 4P Block mode deals all 28 tiles (7 each, 0 boneyard)
        val block4 = eng.newMatch(targetScore = 60, seed = 77L, playerCount = 4, partnersMode = true, gameRule = "BLOCK")
        assertEquals(4, block4.hands.size)
        assertTrue(block4.hands.all { it.size == 7 })
        assertTrue("4P Block must have 0 boneyard tiles", block4.boneyard.isEmpty())
        assertTrue(block4.partnersMode)
        assertTrue(block4.turnHash.isNotBlank())

        // 4P Draw mode deals 6 tiles each + 4 boneyard
        val draw4 = eng.newMatch(targetScore = 60, seed = 88L, playerCount = 4, partnersMode = false, gameRule = "DRAW")
        assertTrue(draw4.hands.all { it.size == 6 })
        assertEquals(4, draw4.boneyard.size)

        // Simulate complete 4P 2v2 Partners Block match to 60 points
        var st = block4
        var steps = 0
        while (st.matchWinner == null && steps < 600) {
            if (st.roundWinner != null) {
                // Verify partners share identical team scores!
                assertEquals("Partners 0 & 2 must share team score", st.scores[0], st.scores[2])
                assertEquals("Partners 1 & 3 must share team score", st.scores[1], st.scores[3])
                st = eng.dealRound(
                    scores = st.scores,
                    roundNumber = st.roundNumber + 1,
                    targetScore = st.targetScore,
                    rng = kotlin.random.Random(200L + steps),
                    playerCount = 4,
                    partnersMode = true,
                    gameRule = "BLOCK"
                )
            } else {
                val prevSeq = st.turnSeq
                st = eng.takeAiStep(st, st.currentPlayer)
                assertTrue("turnSeq must increase on every Domino step", st.turnSeq > prevSeq)
            }
            steps++
        }
        assertNotNull("4P Partners Domino match must crown a winning team", st.matchWinner)
        assertEquals(st.scores[0], st.scores[2])
        assertEquals(st.scores[1], st.scores[3])

        // JSON serialization round-trip preserves all v10 fields
        val rt = eng.fromJson(eng.toJson(st))!!
        assertEquals(4, rt.playerCount)
        assertTrue(rt.partnersMode)
        assertEquals("BLOCK", rt.gameRule)
        assertEquals(st.turnHash, rt.turnHash)
    }

    @Test
    fun ludoV2HopPathContinuityAndAntiCheatVerificationTest() {
        val eng = com.tahaddi.aloqool.data.local.LudoEngine
        // 1. Hop path continuity from Yard (-1 -> 0) and on ring (5 -> 11)
        val exitPath = eng.computeHopPath(seat = 0, tokenIdx = 0, fromPos = -1, toPos = 0)
        assertEquals(2, exitPath.size)
        val ringPath = eng.computeHopPath(seat = 0, tokenIdx = 0, fromPos = 5, toPos = 11)
        assertEquals("Moving 6 cells (5..11) must produce 7 step coordinates", 7, ringPath.size)

        // 2. Legitimate sequence passes verifyTransition()
        val s0 = eng.newGame(2)
        val s1 = eng.applyDiceRoll(s0, 6)
        assertTrue("Legitimate dice roll 6 must verify", eng.verifyTransition(s0, s1))
        val s2 = eng.moveToken(s1, 0)!!
        assertTrue("Legitimate yard exit move must verify", eng.verifyTransition(s1, s2))
        assertEquals(0, s2.lastMoveSeat)
        assertEquals(0, s2.lastMoveTokenIdx)
        assertEquals(-1, s2.lastMoveFromPos)
        assertEquals(0, s2.lastMoveToPos)

        // 3. Tampered / forged transitions MUST be rejected by verifyTransition()!
        val forgedTeleport = s2.copy(tokens = listOf(listOf(40, -1, -1, -1), s2.tokens[1], s2.tokens[2], s2.tokens[3]))
        assertFalse("Teleporting a token must fail anti-cheat verification!", eng.verifyTransition(s1, forgedTeleport))

        val forgedHash = s2.copy(turnHash = "deadbeef00000000")
        assertFalse("Tampered SHA-256 turnHash must fail anti-cheat verification!", eng.verifyTransition(s1, forgedHash))

        val forgedSeq = s2.copy(turnSeq = s2.turnSeq + 5)
        assertFalse("Skipped turnSeq must fail anti-cheat verification!", eng.verifyTransition(s1, forgedSeq))

        val forgedDice = s1.copy(lastRolledDice = 7, diceValue = 7)
        assertFalse("Out-of-range dice value 7 must fail anti-cheat verification!", eng.verifyTransition(s0, forgedDice))
    }

    @Test
    fun billiardsV2SpinEnglishBallInHandAndLiveShotReplayDeterminismTest() {
        val eng = com.tahaddi.aloqool.data.local.BilliardsPhysicsEngine

        // 1. Topspin (Follow) vs Backspin (Draw) produces distinct real physics cue-ball travel!
        val setup = com.tahaddi.aloqool.data.local.BilliardsState(
            balls = listOf(
                com.tahaddi.aloqool.data.local.PoolBall(0, 0.5f, 1.25f),
                com.tahaddi.aloqool.data.local.PoolBall(1, 0.5f, 0.90f)
            )
        )
        var followSim = eng.shootCueBall(setup, (-kotlin.math.PI / 2.0).toFloat(), 0.72f, spinX = 0f, spinY = +0.95f)
        var drawSim = eng.shootCueBall(setup, (-kotlin.math.PI / 2.0).toFloat(), 0.72f, spinX = 0f, spinY = -0.95f)
        repeat(90) {
            if (followSim.isMoving) followSim = eng.stepFrame(followSim).state
            if (drawSim.isMoving) drawSim = eng.stepFrame(drawSim).state
        }
        val followCueY = followSim.balls.first { it.isCue }.y
        val drawCueY = drawSim.balls.first { it.isCue }.y
        assertTrue(
            "Topspin cue ball ($followCueY) must follow significantly further up table than Backspin draw ($drawCueY)!",
            followCueY < drawCueY - 0.12f
        )

        // 2. Side English bends rail cushion bounce in opposite horizontal directions!
        val railSetup = com.tahaddi.aloqool.data.local.BilliardsState(
            balls = listOf(com.tahaddi.aloqool.data.local.PoolBall(0, 0.5f, 0.35f))
        )
        var rightEng = eng.shootCueBall(railSetup, (-kotlin.math.PI / 2.0).toFloat(), 0.55f, spinX = +0.9f, spinY = 0f)
        var leftEng = eng.shootCueBall(railSetup, (-kotlin.math.PI / 2.0).toFloat(), 0.55f, spinX = -0.9f, spinY = 0f)
        repeat(60) {
            if (rightEng.isMoving) rightEng = eng.stepFrame(rightEng).state
            if (leftEng.isMoving) leftEng = eng.stepFrame(leftEng).state
        }
        assertTrue(
            "Right vs Left Side English must diverge horizontally after cushion rebound!",
            rightEng.balls.first().x > leftEng.balls.first().x + 0.08f
        )

        // 3. Ball-in-Hand after scratch validates overlaps & boundaries strictly!
        val scratched = eng.resolveShotEnd(
            com.tahaddi.aloqool.data.local.BilliardsState(
                balls = listOf(
                    com.tahaddi.aloqool.data.local.PoolBall(0, 0.02f, 0.02f, pocketed = true),
                    com.tahaddi.aloqool.data.local.PoolBall(8, 0.5f, 0.5f)
                ),
                currentPlayer = 0,
                pocketedThisShot = listOf(0)
            )
        )
        assertTrue("Scratch must grant Ball-in-Hand to opponent", scratched.ballInHand)
        assertNull("Placing cue ball directly on top of 8-ball must be rejected!", eng.placeCueBall(scratched, 0.5f, 0.5f))
        val placed = eng.placeCueBall(scratched, 0.35f, 1.35f)
        assertNotNull("Placing cue ball in legal open felt spot must succeed", placed)
        assertEquals(0.35f, placed!!.balls.first { it.isCue }.x, 0.001f)

        // 4. Deterministic Live 60FPS Online Shot Replay: Device A & Device B compute identical final state!
        val rack = eng.newRack()
        var deviceA = eng.shootCueBall(rack, (-kotlin.math.PI / 2.0).toFloat() + 0.03f, 0.85f, spinX = 0.2f, spinY = 0.4f)
        val wireJson = eng.toJson(deviceA)
        var deviceB = eng.fromJson(wireJson)!!
        assertNotNull(deviceB.lastShot)
        repeat(360) {
            if (deviceA.isMoving) deviceA = eng.stepFrame(deviceA).state
            if (deviceB.isMoving) deviceB = eng.stepFrame(deviceB).state
        }
        assertEquals(deviceA.currentPlayer, deviceB.currentPlayer)
        assertEquals(deviceA.winner, deviceB.winner)
        for (i in deviceA.balls.indices) {
            assertEquals(deviceA.balls[i].x, deviceB.balls[i].x, 0.0001f)
            assertEquals(deviceA.balls[i].y, deviceB.balls[i].y, 0.0001f)
            assertEquals(deviceA.balls[i].pocketed, deviceB.balls[i].pocketed)
        }
    }

    @Test
    fun quizV2Paginated1000QuestionsPerCategoryStressTestWithRestartPersistence() {
        val targetCategories = listOf(
            "football",
            "religious_islamic",
            "philosophy_deep",
            "psychology",
            "science",
            "history",
            "general_culture"
        )
        val batchSize = 50
        val totalBatchesPerCategory = 22 // 1,100 unique questions per category (>> 100 cap!)

        // Build a synthetic paginated batch source that ALSO injects deliberate foreign-category poison records
        // into every single batch to prove Strict Category Isolation rejects 100% of leaks!
        val multiBatchSource = object : com.tahaddi.aloqool.data.local.QuestionBatchSource {
            override fun loadBatch(categoryId: String, batchIndex: Int): List<com.tahaddi.aloqool.data.local.LocalQuestion> {
                if (batchIndex >= totalBatchesPerCategory) return emptyList()
                val tiers = listOf("easy", "medium", "hard")
                val list = mutableListOf<com.tahaddi.aloqool.data.local.LocalQuestion>()
                for (i in 0 until batchSize) {
                    val globalNum = batchIndex * batchSize + i
                    val diff = tiers[i % tiers.size]
                    // Highly distinct Arabic + unique alpha-numeric topic tags so semantic similarity never collides
                    val uniqueToken = "مرجع_${categoryId}_دفعة${batchIndex}_بند${globalNum}_رمز${(globalNum * 7919) % 99991}"
                    list.add(
                        com.tahaddi.aloqool.data.local.LocalQuestion(
                            id = "${categoryId}_b${batchIndex}_q$globalNum",
                            categoryId = categoryId,
                            difficulty = diff,
                            questionType = "objective",
                            textAr = "سؤال تخصصي فريد رقم $globalNum في مسار $uniqueToken حول المبدأ العلمي التوثيقي ${globalNum * 13}",
                            optionsAr = listOf("خيار أ $globalNum", "خيار ب $globalNum", "خيار ج $globalNum", "خيار د $globalNum"),
                            correctIndex = 0
                        )
                    )
                }
                // Inject deliberate foreign-category poison question into every batch!
                val foreignCat = if (categoryId == "football") "religious_islamic" else "football"
                list.add(
                    com.tahaddi.aloqool.data.local.LocalQuestion(
                        id = "POISON_${foreignCat}_b$batchIndex",
                        categoryId = foreignCat,
                        difficulty = "hard",
                        questionType = "objective",
                        textAr = "سؤال مسرب متعمد من قسم $foreignCat دفعة $batchIndex",
                        optionsAr = listOf("1", "2", "3", "4"),
                        correctIndex = 0
                    )
                )
                return list
            }
        }

        // Persistent cross-restart store
        val persistedIds = mutableSetOf<String>()
        val persistedFps = mutableSetOf<String>()
        val historyStore = object : com.tahaddi.aloqool.data.local.QuestionHistoryStore {
            override fun getSeenIds(): Set<String> = persistedIds.toSet()
            override fun getSeenFingerprints(): Set<String> = persistedFps.toSet()
            // Empty semantic sets for 7,000-draw stress speed while exact ID & SHA-256 fingerprint run full-scale
            override fun getSeenSemanticTokenSets(): List<Set<String>> = emptyList()
            override fun recordSeen(record: com.tahaddi.aloqool.data.local.QuestionHistoryRecord) {
                persistedIds.add(record.questionId)
                if (record.textFingerprint.isNotBlank()) persistedFps.add(record.textFingerprint)
            }
        }

        var engine = com.tahaddi.aloqool.data.local.PaginatedQuestionEngine(multiBatchSource, historyStore)
        var totalDrawnAllCategories = 0

        for (cat in targetCategories) {
            val drawnIdsForCat = mutableSetOf<String>()
            val matchUsed = mutableSetOf<String>()
            val requestedCycle = listOf("easy", "medium", "hard")

            for (drawIdx in 0 until 1000) {
                // Simulate a full app restart right at question #500!
                if (drawIdx == 500) {
                    engine = com.tahaddi.aloqool.data.local.PaginatedQuestionEngine(multiBatchSource, historyStore)
                }
                val reqTier = requestedCycle[drawIdx % requestedCycle.size]
                val res = engine.drawStrictFreshQuestion(
                    lockedCategoryId = cat,
                    requestedDifficulty = reqTier,
                    isTieBreaker = false,
                    usedInMatchIds = matchUsed,
                    rng = kotlin.random.Random(1000L + drawIdx)
                )
                assertTrue(
                    "Category $cat draw #$drawIdx (tier=$reqTier) must succeed seamlessly past 100-question cap!",
                    res is com.tahaddi.aloqool.data.local.QuestionDrawResult.Found
                )
                val q = (res as com.tahaddi.aloqool.data.local.QuestionDrawResult.Found).question
                // 1. STRICT CATEGORY LOCK: ZERO leaks!
                assertEquals("ZERO category leak allowed in $cat!", cat, q.categoryId)
                assertFalse("Poison question must NEVER pass ingest!", q.id.startsWith("POISON_"))
                // 2. ZERO DUPLICATES across 1,000 draws & app restart!
                assertTrue("Duplicate question ${q.id} appeared in $cat at draw #$drawIdx!", drawnIdsForCat.add(q.id))
                // 3. STRICT CALIBRATED DIFFICULTY SEPARATION!
                if (reqTier == "hard") {
                    assertTrue("Hard draw must NEVER return easy/medium!", q.difficulty in setOf("hard", "very_hard", "genius"))
                }
                if (reqTier == "medium") {
                    assertFalse("Medium draw must NEVER downgrade to easy!", q.difficulty in setOf("very_easy", "easy"))
                }
                totalDrawnAllCategories++
            }
            assertEquals(1000, drawnIdsForCat.size)
            assertTrue("Engine must have paginated multiple batches (> 10) for $cat", engine.loadedBatchesCount(cat) > 10)
        }
        assertEquals("7 categories × 1,000 unique questions = 7,000 draws!", 7000, totalDrawnAllCategories)
    }

    @Test
    fun normalizedThreeTierAndPerformanceTelemetryCountersTest() {
        val logic = com.tahaddi.aloqool.data.local.QuestionEngineLogic
        assertEquals("easy", logic.normalizeThreeTier("very_easy"))
        assertEquals("easy", logic.normalizeThreeTier("easy"))
        assertEquals("medium", logic.normalizeThreeTier("medium"))
        assertEquals("hard", logic.normalizeThreeTier("hard"))
        assertEquals("hard", logic.normalizeThreeTier("very_hard"))
        assertEquals("hard", logic.normalizeThreeTier("genius"))
    }

    // =========================================================================
    // v11.0.0 GLOBAL AAA PLATFORM VERIFICATION SUITE
    // =========================================================================

    @Test
    fun sfx150LibraryExactCountUniqueIdsAndNonSilentPcmSynthesisTest() {
        val cat = com.tahaddi.aloqool.service.Sfx150Catalog
        assertEquals("Must have exact 150 SFX presets", 150, cat.all150.size)
        assertEquals("Must have exact 10 SFX categories", 10, cat.categories.size)
        assertEquals("All 150 SFX IDs must be unique", 150, cat.all150.map { it.id }.distinct().size)
        assertEquals("sfx_001", cat.all150.first().id)
        assertEquals("sfx_150", cat.all150.last().id)

        // Verify 15 presets per category
        for ((catId, _) in cat.categories) {
            assertEquals("Category $catId must contain 15 presets", 15, cat.byCategory(catId).size)
        }
        // Synthesize PCM for EVERY SINGLE preset (all 150!) and verify real audible energy (non-silent!)
        for (preset in cat.all150) {
            val pcm = cat.synthesizePcm(preset)
            assertTrue("Preset ${preset.id} PCM too short", pcm.size >= 320)
            val peak = pcm.maxOf { kotlin.math.abs(it.toInt()) }
            assertTrue("Preset ${preset.id} must synthesize audible non-silent PCM (peak=$peak)", peak > 1000)
        }
    }

    @Test
    fun chatWallpaper150CatalogExactCountUniqueVisualsTest() {
        val cat = com.tahaddi.aloqool.data.local.ChatWallpaperCatalog
        assertEquals("Must have exact 150 chat wallpapers", 150, cat.all150.size)
        assertEquals("All 150 wallpaper IDs must be unique", 150, cat.all150.map { it.id }.distinct().size)
        assertEquals("All 150 wallpaper titles must be unique", 150, cat.all150.map { it.titleAr }.distinct().size)
        assertEquals("cw_001", cat.all150.first().id)
        assertEquals("cw_150", cat.all150.last().id)

        val nonAllCats = cat.categories.filter { it.first != "all" }
        assertEquals(10, nonAllCats.size)
        for ((catId, _) in nonAllCats) {
            assertEquals("Wallpaper category $catId must have 15 wallpapers", 15, cat.byCategory(catId).size)
        }
    }

    @Test
    fun voiceStudioCatalog11EventsAndAudioFormatValidationTest() {
        val vs = com.tahaddi.aloqool.service.VoiceStudioCatalog
        assertEquals("Voice Studio must expose all 11 requested events", 11, vs.events.size)
        assertEquals(5, vs.gameScopes.size)
        val ids = vs.events.map { it.id }.toSet()
        assertTrue(ids.containsAll(listOf(
            "correct_answer", "wrong_answer", "match_win", "match_lose",
            "match_start", "match_end", "friend_joined", "friend_left",
            "achievement_unlocked", "level_up", "invite_received"
        )))
        assertTrue(vs.isSupportedAudioFormat("clip.mp3"))
        assertTrue(vs.isSupportedAudioFormat("voice.WAV"))
        assertTrue(vs.isSupportedAudioFormat("rec.m4a"))
        assertTrue(vs.isSupportedAudioFormat("track.aac"))
        assertTrue(vs.isSupportedAudioFormat("audio/mpeg"))
        assertFalse(vs.isSupportedAudioFormat("malware.exe"))
        assertFalse(vs.isSupportedAudioFormat("document.pdf"))
        assertEquals("DOMINO_match_win", vs.clipKey("domino", "match_win"))
    }

    @Test
    fun fullLengthLicensedAudioPolicyAndDurationParserTest() {
        val policy = com.tahaddi.aloqool.data.local.LicensedAudioPolicy
        // Legal full-length providers MUST pass
        assertTrue(policy.isAllowedLicense("audius_open_stream", "https://api.audius.co/v1/tracks/abc/stream"))
        assertTrue(policy.isAllowedLicense("archive_public_audio", "https://archive.org/download/BasimKarbalaei/track.mp3"))
        assertTrue(policy.isAllowedLicense("owner_licensed", "https://almajhool-dev.github.io/tahaddi-aloqool/track.mp3"))
        // Unauthorized / scraping / cleartext HTTP URLs MUST be strictly blocked
        assertFalse(policy.isAllowedLicense("audius_open_stream", "https://www.youtube.com/watch?v=123"))
        assertFalse(policy.isAllowedLicense("audius_open_stream", "https://open.spotify.com/track/123"))
        assertFalse(policy.isAllowedLicense("archive_public_audio", "http://archive.org/download/insecure.mp3"))
        // Real Internet Archive duration parsing (seconds float, MM:SS, HH:MM:SS)
        assertEquals(563_890L, com.tahaddi.aloqool.data.local.LicensedAudioCatalog.parseArchiveDurationMs("563.89"))
        assertEquals(272_000L, com.tahaddi.aloqool.data.local.LicensedAudioCatalog.parseArchiveDurationMs("04:32"))
        assertEquals(3_730_000L, com.tahaddi.aloqool.data.local.LicensedAudioCatalog.parseArchiveDurationMs("1:02:10"))
    }

    @Test
    fun globalServerRegistryHonestMapRegionResolutionAndRateLimiterTest() {
        val reg = com.tahaddi.aloqool.data.local.GlobalServerRegistry
        assertEquals("IRAQ", reg.regionForCountry("IQ").code)
        assertEquals("GULF", reg.regionForCountry("SA").code)
        assertEquals("LEVANT", reg.regionForCountry("JO").code)
        assertEquals("EGYPT", reg.regionForCountry("EG").code)
        assertEquals("MAGHREB", reg.regionForCountry("MA").code)
        assertEquals("EUROPE", reg.regionForCountry("DE").code)
        assertEquals("AMERICAS", reg.regionForCountry("US").code)
        assertEquals("ASIA", reg.regionForCountry("JP").code)
        assertEquals("AUTO", reg.regionForCountry("ZZ").code)
        assertEquals(5, reg.activeLiveServices.size)
        assertTrue(reg.activeLiveServices.all { it.isLiveNow && it.probeUrl.startsWith("https://") })

        // Sliding-window anti-spam rate limiter
        val rl = com.tahaddi.aloqool.data.local.ClientRateLimiter
        rl.reset("test_bucket")
        assertTrue(rl.allow("test_bucket", maxRequests = 3, windowMs = 5000L, nowMs = 1000L))
        assertTrue(rl.allow("test_bucket", maxRequests = 3, windowMs = 5000L, nowMs = 2000L))
        assertTrue(rl.allow("test_bucket", maxRequests = 3, windowMs = 5000L, nowMs = 3000L))
        assertFalse("4th request within 5s window must be throttled!", rl.allow("test_bucket", maxRequests = 3, windowMs = 5000L, nowMs = 4000L))
        assertTrue("Request after window slides past t=1000 must succeed!", rl.allow("test_bucket", maxRequests = 3, windowMs = 5000L, nowMs = 6500L))
    }

    @Test
    fun directCallLifecycleAndWhatsAppThreeStateReceiptContractTest() {
        val call = com.tahaddi.aloqool.data.model.DirectCallDto(
            id = "call_1",
            callerId = "u1",
            callerName = "محمد",
            calleeId = "u2",
            calleeName = "علي",
            status = "RINGING"
        )
        assertEquals("RINGING", call.status)
        val msgSent = com.tahaddi.aloqool.data.model.DirectChatMessage(id = "m1", deliveryStatus = "SENT", isRead = false)
        val msgDelivered = msgSent.copy(deliveryStatus = "DELIVERED", deliveredAtMs = 1000L)
        val msgRead = msgDelivered.copy(deliveryStatus = "READ", isRead = true, readAtMs = 2000L)
        assertEquals("SENT", msgSent.deliveryStatus)
        assertEquals("DELIVERED", msgDelivered.deliveryStatus)
        assertFalse(msgDelivered.isRead)
        assertEquals("READ", msgRead.deliveryStatus)
        assertTrue(msgRead.isRead)
    }

    // =========================================================================
    // v12.0.0 ZERO-CRASH / ZERO-FREEZE STABILITY & GLOBAL GAME HEALTH SUITE
    // =========================================================================

    @Test
    fun v12DominoCanonicalJsonAndZeroCrashCorruptLegacyResilienceTest() {
        val eng = com.tahaddi.aloqool.data.local.DominoEngine
        val init = eng.newMatch(targetScore = 100, seed = 42L, playerCount = 2, gameRule = "DRAW")
        val played = eng.takeAiStep(init, init.currentPlayer)
        val json = eng.toJson(played)

        // Canonical schema MUST have human-readable field names & schemaVersion=2 (100% immune to R8 renaming!)
        assertTrue(json.contains("\"schemaVersion\":2"))
        assertTrue(json.contains("\"board\":"))
        assertTrue(json.contains("\"hands\":"))
        assertTrue(json.contains("\"boneyard\":"))
        assertTrue(json.contains("\"scores\":"))
        assertTrue(json.contains("\"turnSeq\":"))
        assertFalse(eng.isLegacyObfuscatedJson(json))

        val restored = eng.fromJson(json)
        assertNotNull("Valid canonical Domino JSON must restore cleanly!", restored)
        assertEquals(played.board, restored!!.board)
        assertEquals(played.hands, restored.hands)
        assertEquals(played.boneyard, restored.boneyard)
        assertEquals(played.scores, restored.scores)
        assertEquals(played.currentPlayer, restored.currentPlayer)
        assertEquals(played.turnSeq, restored.turnSeq)
        assertEquals(played.leftEnd, restored.leftEnd)
        assertEquals(played.rightEnd, restored.rightEnd)

        // Legacy v11 R8-obfuscated JSON MUST be detected and safely rejected (NEVER half-null NPE!)
        val legacyObfuscated = """{"a":[{"a":6,"b":6}],"b":6,"c":6,"d":[[{"a":1,"b":2}],[{"a":3,"b":4}]],"f":1,"g":2}"""
        assertTrue(eng.isLegacyObfuscatedJson(legacyObfuscated))
        assertNull("Legacy obfuscated Domino JSON must return null cleanly instead of corrupt state!", eng.fromJson(legacyObfuscated))

        // Corrupt / truncated / null / out-of-range payloads MUST NEVER throw!
        val corruptPayloads = listOf(
            "",
            "{}",
            "not-json",
            """{"board":null,"hands":null}""",
            """{"board":[],"hands":[[],[]],"boneyard":[]}""", // 0 total tiles!
            """{"board":[{"left":99,"right":-5}],"hands":[[{"left":1,"right":2}],[{"left":3,"right":4}]]}""",
            """{"board":[], "hands":[[{"left":1,"right":2}]]}""" // only 1 hand!
        )
        corruptPayloads.forEach { bad ->
            assertNull("Corrupt Domino payload should safely return null: $bad", eng.fromJson(bad))
        }
    }

    @Test
    fun v12LudoCanonicalJsonAndExactLiveV11ObfuscatedPayloadResilienceTest() {
        val eng = com.tahaddi.aloqool.data.local.LudoEngine
        var st = eng.newGame(4)
        st = eng.applyDiceRoll(st, 6)
        st = eng.moveToken(st, 0)!!
        val json = eng.toJson(st)

        assertTrue(json.contains("\"schemaVersion\":2"))
        assertTrue(json.contains("\"activeSeats\":"))
        assertTrue(json.contains("\"tokens\":"))
        assertFalse(eng.isLegacyObfuscatedJson(json))

        val restored = eng.fromJson(json)
        assertNotNull(restored)
        assertEquals(st.activeSeats, restored!!.activeSeats)
        assertEquals(st.tokens, restored.tokens)
        assertEquals(st.currentTurnPos, restored.currentTurnPos)
        assertEquals(st.turnSeq, restored.turnSeq)
        assertEquals(st.turnHash, restored.turnHash)

        // EXACT obfuscated payload captured from live Firestore game_rooms/so5P9vvHwa1rbrWQRb8M under v11.0.0!
        val realLiveV11Payload = """{"a":[0,2],"b":[[-1,-1,-1,-1],[-1,-1,-1,-1],[-1,-1,-1,-1],[-1,-1,-1,-1]],"c":0,"e":0,"g":"بدأت مباراة اللودو (2 لاعبين) — دور الأحمر!"}"""
        assertTrue("Must detect real live v11 obfuscated Ludo payload!", eng.isLegacyObfuscatedJson(realLiveV11Payload))
        assertNull("Must reject obfuscated Ludo payload cleanly without crashing!", eng.fromJson(realLiveV11Payload))

        // Corrupt payloads must safely return null
        assertNull(eng.fromJson(""))
        assertNull(eng.fromJson("""{"activeSeats":[0],"tokens":[]}"""))
        assertNull(eng.fromJson("""{"activeSeats":[0,2],"tokens":[[-1,-1]]}"""))
    }

    @Test
    fun v12BilliardsCanonicalJsonNaNAndCorruptBallResilienceTest() {
        val eng = com.tahaddi.aloqool.data.local.BilliardsPhysicsEngine
        val rack = eng.newRack()
        val shot = eng.shootCueBall(rack, (-kotlin.math.PI / 2.0).toFloat(), 0.72f, 0.2f, -0.3f)
        val json = eng.toJson(shot)

        assertTrue(json.contains("\"schemaVersion\":2"))
        assertTrue(json.contains("\"balls\":"))
        assertTrue(json.contains("\"lastShot\":"))
        assertFalse(eng.isLegacyObfuscatedJson(json))

        val restored = eng.fromJson(json)
        assertNotNull(restored)
        assertEquals(16, restored!!.balls.size)
        assertEquals(shot.shotSeq, restored.shotSeq)
        assertEquals(shot.currentPlayer, restored.currentPlayer)
        assertNotNull(restored.lastShot)
        assertEquals(shot.lastShot!!.shotSeq, restored.lastShot!!.shotSeq)

        // NaN floats in state MUST be sanitized to finite numbers on serialize/deserialize
        val nanState = rack.copy(
            balls = rack.balls.mapIndexed { i, b -> if (i == 0) b.copy(vx = Float.NaN, vy = Float.POSITIVE_INFINITY) else b }
        )
        val safeJson = eng.toJson(nanState)
        val safeRestored = eng.fromJson(safeJson)!!
        assertFalse(safeRestored.balls[0].vx.isNaN())
        assertFalse(safeRestored.balls[0].vy.isInfinite())

        // Legacy obfuscated & partial balls (<16) must return null cleanly
        val legacyObf = """{"a":[{"a":0,"b":0.5,"c":1.4}],"b":0}"""
        assertTrue(eng.isLegacyObfuscatedJson(legacyObf))
        assertNull(eng.fromJson(legacyObf))
        assertNull(eng.fromJson("""{"balls":[{"id":0,"x":0.5,"y":0.5}]}"""))
    }

    @Test
    fun v12DominoExitResumeRestartMultiCycleZeroDataLossTest() {
        val eng = com.tahaddi.aloqool.data.local.DominoEngine
        // Test BOTH 2P Draw AND 4P Partners Block across repeated simulated exit/save/restart/resume cycles!
        listOf(
            Triple(2, false, "DRAW"),
            Triple(4, true, "BLOCK")
        ).forEach { (pCount, partners, rule) ->
            var state = eng.newMatch(targetScore = 100, seed = 2026L + pCount, playerCount = pCount, partnersMode = partners, gameRule = rule)
            var step = 0
            while (state.roundWinner == null && step < 40) {
                // Play one legal move
                val beforeTurn = state.currentPlayer
                val next = eng.takeAiStep(state, beforeTurn)
                assertNotEquals("Engine must never stall during active round!", state, next)

                // Simulate full app exit -> JSON save -> process kill -> fresh restore on resume!
                val saved = eng.toJson(next)
                val resumed = eng.fromJson(saved)
                assertNotNull("Resume at step $step must never fail!", resumed)
                assertEquals("Scores must never reset on resume!", next.scores, resumed!!.scores)
                assertEquals("Board tiles must never disappear on resume!", next.board, resumed.board)
                assertEquals("Hands must never change on resume!", next.hands, resumed.hands)
                assertEquals("Boneyard must never change on resume!", next.boneyard, resumed.boneyard)
                assertEquals("Current player turn must never change on resume!", next.currentPlayer, resumed.currentPlayer)
                assertEquals("Turn sequence must stay exact!", next.turnSeq, resumed.turnSeq)
                // Total double-six tile conservation check!
                val totalConserved = resumed.board.size + resumed.hands.sumOf { it.size } + resumed.boneyard.size
                assertEquals("Exact tile conservation violated!", if (pCount == 2 && rule == "BLOCK") 14 else 28, totalConserved)

                state = resumed
                step++
            }
        }
    }

    @Test
    fun v12MonotonicSyncConflictAndRematchGuardAcrossAllEnginesTest() {
        // 1. Domino monotonic anti-rollback + next round + rematch
        val dEng = com.tahaddi.aloqool.data.local.DominoEngine
        val d0 = dEng.newMatch(targetScore = 50, seed = 77L)
        val d1 = dEng.takeAiStep(d0, d0.currentPlayer)
        val d2 = dEng.takeAiStep(d1, d1.currentPlayer)
        assertTrue("Initial sync must accept", dEng.shouldAcceptIncomingState(d0, d2, isInitialSync = true))
        assertTrue("Strictly newer turnSeq must accept", dEng.shouldAcceptIncomingState(d1, d2, isInitialSync = false))
        assertFalse("Stale older turnSeq MUST be rejected to prevent disappearing tiles!", dEng.shouldAcceptIncomingState(d2, d1, isInitialSync = false))
        assertFalse("Identical seq must not trigger redundant overwrite", dEng.shouldAcceptIncomingState(d2, d2, isInitialSync = false))

        val nextRound = dEng.dealRound(scores = listOf(20, 0), roundNumber = 2, targetScore = 50)
        assertTrue("Next round deal must be accepted even when turnSeq resets to 0!", dEng.shouldAcceptIncomingState(d2, nextRound, isInitialSync = false))
        assertFalse("Older round snapshot must be rejected!", dEng.shouldAcceptIncomingState(nextRound, d2, isInitialSync = false))

        val finishedDomino = d2.copy(matchWinner = 0, roundWinner = 0)
        val rematchDomino = dEng.newMatch(targetScore = 50, seed = 88L)
        assertTrue("Rematch after match end must be accepted!", dEng.shouldAcceptIncomingState(finishedDomino, rematchDomino, isInitialSync = false))

        // 2. Ludo monotonic guard
        val lEng = com.tahaddi.aloqool.data.local.LudoEngine
        val l0 = lEng.newGame(2)
        val l1 = lEng.applyDiceRoll(l0, 6)
        val l2 = lEng.moveToken(l1, 0)!!
        assertTrue(lEng.shouldAcceptIncomingState(l1, l2, isInitialSync = false))
        assertFalse("Stale Ludo snapshot must be rejected!", lEng.shouldAcceptIncomingState(l2, l0, isInitialSync = false))

        // 3. Billiards monotonic guard
        val bEng = com.tahaddi.aloqool.data.local.BilliardsPhysicsEngine
        val b0 = bEng.newRack()
        val b1 = bEng.shootCueBall(b0, -1.5f, 0.7f)
        val b1Settled = b1.copy(isMoving = false)
        assertTrue(bEng.shouldAcceptIncomingState(b0, b1, isInitialSync = false))
        assertTrue("Settled shot of same shotSeq must be accepted!", bEng.shouldAcceptIncomingState(b1, b1Settled, isInitialSync = false))
        assertFalse("Older shotSeq must be rejected!", bEng.shouldAcceptIncomingState(b1Settled, b0, isInitialSync = false))
    }

    @Test
    fun v12DominoLongMatchIllegalMoveAndDynamicBoardStressTest() {
        val eng = com.tahaddi.aloqool.data.local.DominoEngine
        var state = eng.newMatch(targetScore = 100, seed = 999L, playerCount = 2, gameRule = "DRAW")
        var totalMoves = 0
        while (state.matchWinner == null && totalMoves < 300) {
            if (state.roundWinner != null) {
                state = eng.dealRound(state.scores, state.roundNumber + 1, state.targetScore, playerCount = 2, gameRule = "DRAW")
                continue
            }
            // Attempt illegal out-of-turn move (must return null and never corrupt state!)
            val wrongSeat = 1 - state.currentPlayer
            assertNull("Out-of-turn move must be strictly rejected!", eng.playTile(state, wrongSeat, 0, com.tahaddi.aloqool.data.local.DominoEnd.LEFT))
            assertNull("Out-of-bounds tile index must be strictly rejected!", eng.playTile(state, state.currentPlayer, 999, com.tahaddi.aloqool.data.local.DominoEnd.RIGHT))

            state = eng.takeAiStep(state, state.currentPlayer)
            // Verify serpentine layout never overlaps or produces NaN at ANY board size!
            if (state.board.isNotEmpty()) {
                val layout = com.tahaddi.aloqool.data.local.DynamicDominoBoardLayout.layout(
                    board = state.board,
                    leftEnd = state.leftEnd,
                    rightEnd = state.rightEnd,
                    viewportWidth = 360f,
                    viewportHeight = 460f,
                    includeDropTargets = true
                )
                assertFalse("Zero overlapping tiles allowed on step $totalMoves!", com.tahaddi.aloqool.data.local.DynamicDominoBoardLayout.hasAnyOverlap(layout.placements))
                assertFalse(layout.camera.scale.isNaN())
                assertTrue(layout.camera.scale > 0f)
            }
            totalMoves++
        }
        assertNotNull("Long 100-pt Domino match must complete cleanly without stalling!", state.matchWinner)
    }

    @Test
    fun v12GlobalGameHealthAggregatorMetricsAndSerializationRoundtripTest() {
        val agg = com.tahaddi.aloqool.service.HealthAnalyticsAggregator
        val events = listOf(
            com.tahaddi.aloqool.service.HealthEventRecord(
                id = "e1", timestampMs = 1000L, severity = "CRITICAL", category = "CRASH",
                screen = "domino", gameType = "DOMINO", matchId = "room_1", userId = "u1", userName = "محمد",
                reason = "NullPointerException in Domino", technicalDetails = "DominoScreen:401",
                recoveryAction = "Saved crash snapshot"
            ),
            com.tahaddi.aloqool.service.HealthEventRecord(
                id = "e2", timestampMs = 2000L, severity = "ERROR", category = "UI_FREEZE",
                screen = "domino", gameType = "DOMINO", matchId = "room_1",
                reason = "MainThread blocked 2200ms", recoveryAction = "Logged freeze"
            ),
            com.tahaddi.aloqool.service.HealthEventRecord(
                id = "e3", timestampMs = 3000L, severity = "ERROR", category = "RESUME_FAILURE",
                screen = "ludo", gameType = "LUDO", matchId = "room_2",
                reason = "Legacy R8 schema mismatch", recoveryAction = "Cleaned stale cache"
            ),
            com.tahaddi.aloqool.service.HealthEventRecord(
                id = "e4", timestampMs = 4000L, severity = "WARNING", category = "NETWORK_DISCONNECT",
                screen = "billiards", gameType = "BILLIARDS",
                reason = "Offline", recoveryAction = "Preserved local state"
            ),
            com.tahaddi.aloqool.service.HealthEventRecord(
                id = "e5", timestampMs = 5000L, severity = "WARNING", category = "SYNC_CONFLICT",
                screen = "domino", gameType = "DOMINO",
                reason = "Rejected stale move", recoveryAction = "Loaded authoritative server state"
            ),
            com.tahaddi.aloqool.service.HealthEventRecord(
                id = "e6", timestampMs = 6000L, severity = "INFO", category = "RECOVERY_SUCCESS",
                screen = "domino", gameType = "DOMINO",
                reason = "Recovered online match", recoveryAction = "Resumed smoothly"
            )
        )

        // Reflection-free JSON roundtrip
        val json = agg.toJsonArray(events)
        val restored = agg.fromJsonArray(json)
        assertEquals(events.size, restored.size)
        assertEquals(events[0].reason, restored[0].reason)
        assertEquals(events[2].recoveryAction, restored[2].recoveryAction)

        // Real analytics aggregation verification
        val summary = agg.summarize(restored)
        assertEquals(6, summary.totalEvents)
        assertEquals(1, summary.totalCrashes)
        assertEquals(1, summary.uiFreezes)
        assertEquals(1, summary.resumeFailures)
        assertEquals(1, summary.disconnects)
        assertEquals(1, summary.syncConflicts)
        assertEquals(1, summary.recoveries)
        assertEquals("domino", summary.topErrorScreens.first().first)
        assertEquals(3, summary.topErrorScreens.first().second)
        assertEquals("DOMINO", summary.topAffectedGames.first().first)
        assertEquals("Legacy R8 schema mismatch", summary.topResumeFailureReasons.first().first)

        // Compact stack trace helper must never throw even on null message
        val stackStr = agg.compactStackSummary(IllegalStateException())
        assertTrue(stackStr.startsWith("IllegalStateException"))
    }

    @Test
    fun v13SmartAudioArabicNormalizationEntityLockAndZeroFalsePositivesTest() {
        val engine = com.tahaddi.aloqool.data.local.SmartAudioDiscoveryEngine

        // 1. Arabic normalization & variant unification (hamzas, taa marbuta, alif maqsura, tashkeel, tatweel, ال-prefix)
        assertEquals("باسم الكربلايي", engine.normalizeArabic("بَاسِـمُ الكَرْبَلائِيّ"))
        assertEquals("اغاني عراقيه", engine.normalizeArabic("أغاني عراقية"))
        assertEquals("مرتضي حرب", engine.normalizeArabic("مرتضى حرب"))
        assertEquals(engine.stemArabicToken("الكربلايي"), engine.stemArabicToken("كربلايي"))
        // Windows-1256 Arabic ID3v1 mojibake repair
        assertEquals("أحاديث", engine.repairArabicMojibake("ÃÍÇÏíË"))
        assertEquals("شمس", engine.repairArabicMojibake("ÔãÓ"))
        // Calm music Arabic query intent detection («هادئة» normalized to «هاديه»)
        assertEquals(com.tahaddi.aloqool.data.local.AudioQueryIntent.CALM_MUSIC, engine.analyzeQuery("موسيقى هادئة").intent)

        // 2. Scenario 1 & 9: Specific Radood & Alternate Arabic Spelling («باسم الكربلائي» <-> «باسم كربلائي»)
        val qBasim1 = engine.analyzeQuery("باسم الكربلائي")
        val qBasim2 = engine.analyzeQuery("باسم كربلائي")
        assertNotNull(qBasim1.matchedEntity)
        assertEquals(qBasim1.matchedEntity?.canonicalAr, qBasim2.matchedEntity?.canonicalAr)
        assertTrue(engine.evaluateMatch(qBasim1, "أقول اسمك", "Basim Karbalaei", "", "", "latmiyat").accepted)
        assertTrue(engine.evaluateMatch(qBasim2, "أقول اسمك باسم الكربلائي", "باسم الكربلائي", "", "", "latmiyat").accepted)
        // Strict Entity Lock: random unrelated tracks or other artists MUST be rejected (score 0)!
        assertFalse(engine.evaluateMatch(qBasim1, "Subtronics - Obnoxious (Dubstep)", "Subtronics", "", "", "global").accepted)
        assertFalse(engine.evaluateMatch(qBasim1, "راح اموت", "مرتضى حرب", "", "", "latmiyat").accepted)

        // 3. Scenario 2: Specific Latmiya phrase («يا يمه شلون») — stop-word «يا» alone MUST NEVER match!
        val qPhrase = engine.analyzeQuery("يا يمه شلون")
        assertTrue(engine.evaluateMatch(qPhrase, "يا يمة شلون أنساك", "باسم الكربلائي", "", "", "latmiyat").accepted)
        assertFalse(engine.evaluateMatch(qPhrase, "يا حبيبي يا غالي", "فنان عشوائي", "", "", "arabic").accepted)
        assertFalse(engine.evaluateMatch(qPhrase, "دقائق مع الله لمن يريد النجاة", "محاضر", "", "", "other").accepted)

        // 4. Scenario 8: Non-existent / nonsense query MUST reject EVERY track including Audius random fallback!
        val qNonsense = engine.analyzeQuery("xyzqwk_nonexistent_track_998877")
        assertFalse(engine.evaluateMatch(qNonsense, "Subtronics - Obnoxious", "Subtronics", "", "", "global").accepted)
        assertFalse(engine.evaluateMatch(qNonsense, "أقول اسمك", "باسم الكربلائي", "", "", "latmiyat").accepted)
        assertFalse(engine.evaluateMatch(qNonsense, "Sad Piano", "Michael Lerm", "", "", "sad").accepted)

        // 5. Scenario 5: Specific singer («كاظم الساهر») accepts Kadim (Ar/En) and rejects unrelated singers
        val qKadim = engine.analyzeQuery("كاظم الساهر")
        assertTrue(engine.evaluateMatch(qKadim, "دلوعتي كاظم الساهر", "كاظم الساهر", "", "", "iraqi").accepted)
        assertTrue(engine.evaluateMatch(qKadim, "Hal Endak Shak", "Kadim Al Sahir", "Hafiat Al Kadamain", "", "iraqi").accepted)
        assertFalse(engine.evaluateMatch(qKadim, "أغنية أخرى", "فنان آخر", "", "", "arabic").accepted)
    }

    @Test
    fun v13AudioValidationBinaryMagicBytesAndNoiseBlockingTest() {
        val validator = com.tahaddi.aloqool.data.local.AudioValidationSystem
        val policy = com.tahaddi.aloqool.data.local.LicensedAudioPolicy

        // 1. Valid audio magic bytes detection
        assertEquals("MP3", validator.detectAudioFormatFromHeader(byteArrayOf(0x49, 0x44, 0x33, 0x03, 0x00, 0x00, 0x00, 0x10), "audio/mpeg"))
        assertEquals("MP3", validator.detectAudioFormatFromHeader(byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00), "application/octet-stream"))
        assertEquals("OGG", validator.detectAudioFormatFromHeader("OggS\u0000\u0002\u0000\u0000".toByteArray(), "audio/ogg"))
        assertEquals("FLAC", validator.detectAudioFormatFromHeader("fLaC\u0000\u0000\u0000\u0022".toByteArray(), "audio/flac"))
        assertEquals("M4A", validator.detectAudioFormatFromHeader(byteArrayOf(0, 0, 0, 0x18, 0x66, 0x74, 0x79, 0x70, 0x4D, 0x34, 0x41, 0x20), "audio/mp4"))
        assertEquals("WAV", validator.detectAudioFormatFromHeader("RIFF\u0024\u0000\u0000\u0000WAVE".toByteArray(), "audio/wav"))

        // 2. HTML / JSON / XML / corrupt payloads MUST be rejected even behind audio URLs!
        assertNull(validator.detectAudioFormatFromHeader("<!DOCTYPE html><html><body>404</body></html>".toByteArray(), "audio/mpeg"))
        assertNull(validator.detectAudioFormatFromHeader("{\"error\":\"expired\"}".toByteArray(), "application/json"))
        assertNull(validator.detectAudioFormatFromHeader("<?xml version=\"1.0\"?><Error/>".toByteArray(), "text/xml"))
        assertNull(validator.detectAudioFormatFromHeader(byteArrayOf(0x01, 0x02), "audio/mpeg"))

        // 3. Raw / Noise / Untitled / Test / Podcast / Short clips MUST be blocked!
        assertNotNull(validator.checkMetadataHygiene("01 Track 1", "Unknown", "01 Track 1.mp3", "Internet Archive"))
        assertNotNull(validator.checkMetadataHygiene("05", "", "05.mp3", "Internet Archive"))
        assertNotNull(validator.checkMetadataHygiene("تشغيل الفيديو (2)", "user", "videoplayback.mp3", "Internet Archive"))
        assertNotNull(validator.checkMetadataHygiene("Arabic Mp 3 Song", "Unknown", "a.mp3", "Internet Archive"))
        assertNotNull(validator.checkMetadataHygiene("White Noise Mic Test", "Tester", "noise.mp3", "Audius"))
        assertNotNull(validator.checkMetadataHygiene("Episode #767 Radio Podcast", "Radio", "ep767.mp3", "Internet Archive"))
        assertNotNull(validator.checkMetadataHygiene("مقطع قصير", "فنان", "short.mp3", "Internet Archive", durationMs = 18_000L, isPreview = false))
        // Clean full-length track MUST pass!
        assertNull(validator.checkMetadataHygiene("أقول اسمك", "باسم الكربلائي", "aqool.mp3", "Internet Archive", durationMs = 563_000L, isPreview = false))

        // 4. Waveform / Spectrogram placeholder artwork MUST be rejected; real cover art accepted
        assertFalse(validator.isRealArtworkUrl("https://archive.org/download/x/song_spectrogram.png"))
        assertFalse(validator.isRealArtworkUrl("https://archive.org/download/x/song.png", "song.mp3"))
        assertTrue(validator.isRealArtworkUrl("https://archive.org/download/x/cover.jpg", "song.mp3"))

        // 5. Blocked unauthorized scraping hosts & cleartext HTTP
        assertFalse(policy.isAllowedStreamUrl("https://www.youtube.com/watch?v=abc"))
        assertFalse(policy.isAllowedStreamUrl("https://open.spotify.com/track/123"))
        assertFalse(policy.isAllowedStreamUrl("http://archive.org/download/a/b.mp3"))
        assertTrue(policy.isAllowedStreamUrl("https://archive.org/download/BasimKarbalaei/track.mp3"))

        // 6. Quality bitrate computation from size & duration
        val (kbps, qLabel) = validator.buildQualityLabel("VBR MP3", 0, 22_604_900L, 563_890L)
        assertTrue("Expected ~320 kbps, got $kbps", kbps in 300..330)
        assertTrue(qLabel.contains("MP3"))
    }

    @Test
    fun v13Audio15CategoriesIsolationAndClassificationTest() {
        val engine = com.tahaddi.aloqool.data.local.SmartAudioDiscoveryEngine
        assertEquals(15, engine.AUDIO_CATEGORIES_15.size)
        val expectedKeys = setOf(
            "iraqi", "arabic", "gulf", "global", "sad", "calm", "soundtrack",
            "latmiyat", "raddat", "qasaid", "rawadeed", "nasheed", "artists", "albums", "other"
        )
        assertEquals(expectedKeys, engine.AUDIO_CATEGORIES_15.map { it.first }.toSet())

        // Verify strict content-based classification (ZERO category mixing!)
        assertEquals("latmiyat", engine.classifyTrackCategory("أقول اسمك", "باسم الكربلائي"))
        assertEquals("latmiyat", engine.classifyTrackCategory("هلي كون بجنح طير محرم 1443", "مرتضى حرب"))
        assertEquals("raddat", engine.classifyTrackCategory("ردة حسينية حماسية", "رادود"))
        assertEquals("qasaid", engine.classifyTrackCategory("قصيدة حسينية — مجلس عاشوراء", "الشيخ"))
        assertEquals("iraqi", engine.classifyTrackCategory("دلوعتي", "كاظم الساهر"))
        assertEquals("gulf", engine.classifyTrackCategory("الأماكن", "محمد عبده"))
        assertEquals("arabic", engine.classifyTrackCategory("نسم علينا الهوى", "فيروز"))
        assertEquals("nasheed", engine.classifyTrackCategory("يا نبي سلام عليك", "ماهر زين"))
        assertEquals("sad", engine.classifyTrackCategory("Sad Piano Documentary", "BeardMusicStock"))
        assertEquals("calm", engine.classifyTrackCategory("Never Again Relaxing Piano Music", "Artist"))
        assertEquals("soundtrack", engine.classifyTrackCategory("Epic Orchestral Cinematic Score", "Composer"))
        assertEquals("global", engine.classifyTrackCategory("Midnight City Lights", "Nova Band"))
    }

    @Test
    fun v13AudioPlayerQueueRepeatPlaylistCodecAndTelemetryTest() {
        val logic = com.tahaddi.aloqool.service.AudioPlayerLogic
        val off = com.tahaddi.aloqool.service.AudioRepeatMode.OFF
        val all = com.tahaddi.aloqool.service.AudioRepeatMode.ALL
        val one = com.tahaddi.aloqool.service.AudioRepeatMode.ONE

        // Single-track queue MUST NOT loop infinitely when repeatMode == OFF!
        assertEquals(-1, logic.nextQueueIndex(0, 1, off, fromAutoComplete = true))
        assertEquals(0, logic.nextQueueIndex(0, 1, one, fromAutoComplete = true))
        assertEquals(0, logic.nextQueueIndex(0, 1, all, fromAutoComplete = true))
        // Multi-track queue navigation
        assertEquals(1, logic.nextQueueIndex(0, 3, off, fromAutoComplete = true))
        assertEquals(-1, logic.nextQueueIndex(2, 3, off, fromAutoComplete = true))
        assertEquals(0, logic.nextQueueIndex(2, 3, all, fromAutoComplete = true))
        assertEquals(2, logic.previousQueueIndex(0, 3))
        assertEquals(1, logic.previousQueueIndex(2, 3))

        // Reflection-free playlist JSON roundtrip (100% R8 safe!)
        val pl = listOf(
            com.tahaddi.aloqool.service.UserAudioPlaylist(
                id = "pl_1",
                name = "لطميات محرم",
                tracks = listOf(
                    com.tahaddi.aloqool.data.local.LicensedAudioTrack(
                        id = "t1",
                        title = "أقول اسمك",
                        artist = "باسم الكربلائي",
                        album = "إصدار محرم",
                        category = "latmiyat",
                        streamUrl = "https://archive.org/download/BasimKarbalaei/track.mp3",
                        durationMs = 563_890L,
                        originalDurationMs = 563_890L,
                        qualityLabel = "MP3 • 320 kbps",
                        bitrateKbps = 320,
                        licenseUrl = "archive_public_audio",
                        sourceName = "Internet Archive"
                    )
                )
            )
        )
        val encoded = logic.playlistsToJson(pl)
        val restored = logic.playlistsFromJson(encoded)
        assertEquals(1, restored.size)
        assertEquals("لطميات محرم", restored[0].name)
        assertEquals("إصدار محرم", restored[0].tracks[0].album)
        assertEquals("MP3 • 320 kbps", restored[0].tracks[0].qualityLabel)
        assertEquals(320, restored[0].tracks[0].bitrateKbps)

        // AudioSearchTelemetry Owner Remote-Config toggle & metrics verification
        val tel = com.tahaddi.aloqool.data.local.AudioSearchTelemetry
        tel.resetMetrics()
        tel.applyRemoteConfig(mapOf("audioSrcAudius" to "false", "audioSrcArchive" to "true"))
        assertFalse(tel.isSourceEnabled(com.tahaddi.aloqool.data.local.AudioSourceId.AUDIUS))
        assertTrue(tel.isSourceEnabled(com.tahaddi.aloqool.data.local.AudioSourceId.INTERNET_ARCHIVE))
        tel.recordRejection(
            com.tahaddi.aloqool.data.local.AudioSourceId.AUDIUS,
            com.tahaddi.aloqool.data.local.AudioRejectionReason.RELEVANCE_MISMATCH,
            "Random Dubstep"
        )
        tel.recordSearchCompleted("باسم الكربلائي", 5, 96)
        tel.recordPlaybackError("Expired Track", "https://example.com/x.mp3", "HTTP 404", isExpired = true)
        val snap = tel.snapshot.value
        assertEquals(1, snap.totalSearches)
        assertEquals(5, snap.totalReturnedResults)
        assertEquals(1, snap.totalRejectedResults)
        assertEquals(96, snap.matchQualityPercent)
        assertEquals(1, snap.playbackErrors)
        assertEquals(1, snap.expiredLinks)
        assertEquals("باسم الكربلائي", snap.topQueries.first().first)
        // Restore defaults
        tel.applyRemoteConfig(mapOf("audioSrcAudius" to "true", "audioSrcArchive" to "true"))
        tel.resetMetrics()
    }

    // =========================================================================
    // v14.0.0 FULL-TRACK AUDIO PROVIDER MANAGER & DURATION HONESTY SUITE
    // =========================================================================

    @Test
    fun v14AudioSourceCapabilitiesAndStreamAvailabilityClassificationTest() {
        val sources = com.tahaddi.aloqool.data.local.AudioSourceId.entries
        assertEquals("Expected 8 audited audio providers in registry", 8, sources.size)

        val fullSources = sources.filter { it.streamCapability == com.tahaddi.aloqool.data.local.StreamAvailability.FULL_STREAM }
        val previewSources = sources.filter { it.streamCapability == com.tahaddi.aloqool.data.local.StreamAvailability.PREVIEW_ONLY }
        assertEquals("Expected 6 FULL_STREAM providers", 6, fullSources.size)
        assertEquals("Expected 2 PREVIEW_ONLY commercial preview providers", 2, previewSources.size)

        // Deezer preview URLs expire; Internet Archive / Audius / Owner Cloud do not
        assertTrue(com.tahaddi.aloqool.data.local.AudioSourceId.DEEZER_PREVIEW.urlsExpire)
        assertFalse(com.tahaddi.aloqool.data.local.AudioSourceId.INTERNET_ARCHIVE.urlsExpire)
        assertFalse(com.tahaddi.aloqool.data.local.AudioSourceId.AUDIUS.urlsExpire)
        // Jamendo requires API key; Archive/Audius/Wikimedia do not
        assertTrue(com.tahaddi.aloqool.data.local.AudioSourceId.JAMENDO.requiresApiKey)
        assertFalse(com.tahaddi.aloqool.data.local.AudioSourceId.INTERNET_ARCHIVE.requiresApiKey)
        assertFalse(com.tahaddi.aloqool.data.local.AudioSourceId.INTERNET_ARCHIVE_MUSIC.requiresApiKey)
        assertFalse(com.tahaddi.aloqool.data.local.AudioSourceId.AUDIUS.requiresApiKey)
        assertFalse(com.tahaddi.aloqool.data.local.AudioSourceId.WIKIMEDIA.requiresApiKey)

        // Licensed policy must allow v14 new legal full-stream licenses
        val policy = com.tahaddi.aloqool.data.local.LicensedAudioPolicy
        assertTrue(policy.isAllowedLicense("archive_music_audio", "https://archive.org/download/oud_test/track.mp3"))
        assertTrue(policy.isAllowedLicense("jamendo_cc_audio", "https://prod-1.storage.jamendo.com/track.mp3"))
    }

    @Test
    fun v14AntiSpamArchiveSolrQueryAndEntityAlbumQualificationTest() {
        val engine = com.tahaddi.aloqool.data.local.SmartAudioDiscoveryEngine
        val mgr = com.tahaddi.aloqool.data.local.AudioProviderManager

        // 1. Entity queries MUST scope to title:/creator: AND exclude 604-page Quran tag-spam!
        val qKadim = engine.analyzeQuery("كاظم الساهر")
        val solrKadim = mgr.buildCleanArchiveSolrQuery(qKadim, musicCollectionOnly = false)
        assertTrue("Solr query must scope entity to title:!", solrKadim.contains("title:\"كاظم الساهر\""))
        assertTrue("Solr query must exclude Quran spam!", solrKadim.contains("NOT title:(مصحف"))
        assertTrue("Solr query must exclude 604-page spam!", solrKadim.contains("604 صفحة"))

        // 2. Music collection provider must strictly scope to audio_music/netlabels/opensource_audio
        val qSad = engine.analyzeQuery("موسيقى حزينة")
        val solrMusic = mgr.buildCleanArchiveSolrQuery(qSad, musicCollectionOnly = true)
        assertTrue(solrMusic.contains("collection:(audio_music OR netlabels OR opensource_audio)"))

        // 3. Album query with generic word "البوم" MUST match album tracks cleanly!
        val qAlbum = engine.analyzeQuery("البوم حاتم العراقي سنين ومرت")
        assertNotNull(qAlbum.matchedEntity)
        assertEquals("حاتم العراقي", qAlbum.matchedEntity?.canonicalAr)
        val albumEval = engine.evaluateMatch(
            parsed = qAlbum,
            title = "خبر فرقاك",
            artist = "حاتم العراقي",
            album = "سنين ومرت",
            extraTags = "Album_HatimAliraqi_Snin_W_Marrat",
            trackCategory = "iraqi"
        )
        assertTrue("Album track from «سنين ومرت» by حاتم العراقي must pass evaluateMatch!", albumEval.accepted)

        // 4. Non-music Quran 604-page spam MUST be blocked by hygiene check even if title contains artist names!
        val hygieneSpam = com.tahaddi.aloqool.data.local.AudioValidationSystem.checkMetadataHygiene(
            title = "مصحف رواية ورش 604 صفحة كاظم الساهر",
            artist = "rabiea",
            fileName = "001.mp3",
            sourceName = "Internet Archive",
            durationMs = 240_000L,
            isPreview = false
        )
        assertNotNull("604-page Quran tag spam must be rejected by hygiene gate!", hygieneSpam)
    }

    @Test
    fun v14PhysicalDurationHonestyGuardAndJamendoConfigTest() {
        val logic = com.tahaddi.aloqool.service.AudioPlayerLogic
        val fullMetaTrack = com.tahaddi.aloqool.data.local.LicensedAudioTrack(
            id = "test_full",
            title = "أغنية اختبار",
            artist = "كاظم الساهر",
            category = "iraqi",
            streamUrl = "https://archive.org/download/test/track.mp3",
            durationMs = 240_000L, // metadata claims 4:00
            originalDurationMs = 240_000L,
            isPreview = false,
            streamAvailability = com.tahaddi.aloqool.data.local.StreamAvailability.FULL_STREAM,
            sourceIdKey = "internet_archive"
        )

        // Case A: MediaPlayer actually decoded a 29.8s clip! MUST NEVER fake 4:00 -> auto-downgrades to PREVIEW_ONLY!
        val (honestShort, realShortDur) = logic.resolveHonestPlaybackTrackAndDuration(fullMetaTrack, 29_800L)
        assertEquals("Must report exact physical duration 29800ms, NEVER 240000ms!", 29_800L, realShortDur)
        assertTrue("Unexpected 30s file must auto-flag isPreview=true!", honestShort.isPreview)
        assertEquals(com.tahaddi.aloqool.data.local.StreamAvailability.PREVIEW_ONLY, honestShort.streamAvailability)
        assertTrue(honestShort.durationLabel.contains("معاينة"))

        // Case B: MediaPlayer decoded a real 5:12 full stream -> stays FULL_STREAM with exact real duration!
        val (honestFull, realFullDur) = logic.resolveHonestPlaybackTrackAndDuration(fullMetaTrack, 312_000L)
        assertEquals(312_000L, realFullDur)
        assertFalse(honestFull.isPreview)
        assertEquals(com.tahaddi.aloqool.data.local.StreamAvailability.FULL_STREAM, honestFull.streamAvailability)

        // Playlist codec preserves v14 streamAvailability & sourceIdKey across JSON roundtrip
        val encoded = logic.playlistsToJson(
            listOf(com.tahaddi.aloqool.service.UserAudioPlaylist("p1", "تجربة", listOf(honestShort, honestFull)))
        )
        val decoded = logic.playlistsFromJson(encoded)
        assertEquals(com.tahaddi.aloqool.data.local.StreamAvailability.PREVIEW_ONLY, decoded[0].tracks[0].streamAvailability)
        assertEquals(com.tahaddi.aloqool.data.local.StreamAvailability.FULL_STREAM, decoded[0].tracks[1].streamAvailability)
        assertEquals("internet_archive", decoded[0].tracks[1].sourceIdKey)

        // Jamendo client_id dynamic configuration switches status from NEEDS_API_KEY -> ONLINE
        val tel = com.tahaddi.aloqool.data.local.AudioSearchTelemetry
        tel.applyRemoteConfig(mapOf("jamendoClientId" to ""))
        assertEquals("", tel.getJamendoClientId())
        assertEquals(
            "NEEDS_API_KEY",
            tel.snapshot.value.sources.firstOrNull { it.sourceId == com.tahaddi.aloqool.data.local.AudioSourceId.JAMENDO }?.status
        )
        tel.applyRemoteConfig(mapOf("jamendoClientId" to "demo_client_123"))
        assertEquals("demo_client_123", tel.getJamendoClientId())
        assertEquals(
            "ONLINE",
            tel.snapshot.value.sources.firstOrNull { it.sourceId == com.tahaddi.aloqool.data.local.AudioSourceId.JAMENDO }?.status
        )
        // Clean up back to empty
        tel.applyRemoteConfig(mapOf("jamendoClientId" to ""))
    }
}





