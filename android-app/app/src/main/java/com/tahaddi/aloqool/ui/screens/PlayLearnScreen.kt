package com.tahaddi.aloqool.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.data.local.*
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import kotlinx.coroutines.delay

/**
 * Revolutionary «العب وتعلّم – PLAY & LEARN» Educational Studio.
 * - Real Offline Arabic + English Tesseract 5 LSTM OCR & PDFBox Digital PDF Extractor (ZERO ML Kit Latin gibberish!)
 * - Strict Language Isolation: Arabic lessons NEVER display stray English tags (no MCQ/FILL_BLANK/TRUE_FALSE!)
 * - Full Stage/Grade/Subject/Country/Curriculum selector + 12 Interactive Study Game Modes
 * - Genuine SM-2 Spaced Repetition & Honest Mastery Tiers (20% / 50% / 80% / 100%)
 * - Private Student Cloud Lessons Library (Owner-only!) + Invite Friend to Play Exact Lesson with Live HD Voice!
 */
@Composable
fun PlayLearnScreen(
    state: UiState,
    vm: GameViewModel,
    onPickLessonImages: () -> Unit,
    onPickLessonPdf: () -> Unit
) {
    val lang = state.language
    var lessonTitle by remember { mutableStateOf("") }
    var lessonText by remember(state.playLearnExtractedText) {
        mutableStateOf(state.playLearnExtractedText)
    }
    var contentType by remember { mutableStateOf(LessonContentType.GENERAL_LESSON) }
    var selectedStage by remember { mutableStateOf(EducationStage.MIDDLE) }
    var gradeText by remember { mutableStateOf("الثاني المتوسط") }
    var subjectText by remember { mutableStateOf("العلوم") }
    var curriculumText by remember { mutableStateOf("المنهج العراقي") }
    var lessonLanguage by remember(state.playLearnLessonLanguage) { mutableStateOf(state.playLearnLessonLanguage) }
    var activeGame by remember { mutableStateOf<GeneratedStudyGame?>(null) }
    var activeMode by remember { mutableStateOf(StudyGameMode.AUTO) }

    // Interactive Quiz / Exam / Timed State
    var qIndex by remember(activeGame, activeMode) { mutableIntStateOf(0) }
    var selectedOpt by remember(qIndex, activeGame, activeMode) { mutableStateOf<Int?>(null) }
    val wrongQueue = remember(activeGame, activeMode) { mutableStateListOf<Int>() }
    val cardProgress = remember(activeGame) { mutableStateMapOf<String, PlayLearnCardProgress>() }
    var finalExamCorrect by remember(activeGame, activeMode) { mutableIntStateOf(0) }
    var finalExamTotal by remember(activeGame, activeMode) { mutableIntStateOf(0) }
    var finalExamScorePct by remember(activeGame) { mutableStateOf<Int?>(null) }
    var speedSecondsLeft by remember(qIndex, activeGame, activeMode) { mutableIntStateOf(15) }

    // Flashcards State (SM-2)
    var fcIndex by remember(activeGame) { mutableIntStateOf(0) }
    var fcFlipped by remember(fcIndex, activeGame) { mutableStateOf(false) }

    // Memorize-Then-Test State
    var memIdx by remember(activeGame) { mutableIntStateOf(0) }
    var memHidden by remember(memIdx, activeGame) { mutableStateOf(false) }

    // Sequence Ordering State
    val shuffledSeq = remember(activeGame) {
        mutableStateListOf<String>().apply { activeGame?.sequenceLines?.shuffled()?.let { addAll(it) } }
    }
    val chosenSeq = remember(activeGame) { mutableStateListOf<String>() }

    // Word Ordering State
    var wordPuzzleIdx by remember(activeGame) { mutableIntStateOf(0) }
    val chosenWords = remember(activeGame, wordPuzzleIdx) { mutableStateListOf<String>() }

    // Term-Definition Matching State
    var selectedTermId by remember(activeGame) { mutableStateOf<String?>(null) }
    val matchedPairIds = remember(activeGame) { mutableStateListOf<String>() }
    var matchFeedback by remember(activeGame) { mutableStateOf("") }

    LaunchedEffect(Unit) {
        vm.refreshSavedLessons()
    }

    // Countdown timer for Speed Challenge mode
    LaunchedEffect(activeGame, activeMode, qIndex, selectedOpt) {
        if (activeGame == null || activeMode != StudyGameMode.SPEED_CHALLENGE || selectedOpt != null) return@LaunchedEffect
        speedSecondsLeft = 15
        while (speedSecondsLeft > 0) {
            delay(1000)
            speedSecondsLeft--
        }
        if (selectedOpt == null) {
            selectedOpt = -1
            vm.speakDialectFeedback("wrong")
        }
    }

    val subjectsList = listOf("العلوم", "التاريخ", "الجغرافيا", "الفيزياء", "الكيمياء", "الأحياء", "التربية الإسلامية", "اللغة العربية", "الرياضيات", "اللغة الإنجليزية", "الحاسوب", "الفلسفة")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(RoyalEmerald, RoyalBlue))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.School, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        tr(lang, "العب وتعلّم — حوّل درسك إلى لعبة", "Play & Learn — Lesson to Game"),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        tr(lang, "قراءة حقيقية للكتب العربية والإنجليزية وPDF (محرك Tesseract 5) • 12 نمط لعب ذكي", "Real Offline Arabic/English OCR + PDF Extractor • 12 Study Game Modes"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        val currentGame = activeGame
        if (currentGame == null) {
            // 1. Setup Student Stage, Grade, Subject, Curriculum & Language
            item {
                GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                    Text("١. بيانات الدرس والمرحلة الدراسية", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))

                    Text("المرحلة الدراسية:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        items(EducationStage.entries) { st ->
                            FilterChip(
                                selected = selectedStage == st,
                                onClick = {
                                    selectedStage = st
                                    gradeText = when (st) {
                                        EducationStage.PRIMARY -> "الرابع الابتدائي"
                                        EducationStage.MIDDLE -> "الثاني المتوسط"
                                        EducationStage.PREPARATORY -> "الخامس الإعدادي"
                                        EducationStage.HIGH_SCHOOL -> "الثالث الثانوي"
                                        EducationStage.UNIVERSITY -> "المرحلة الجامعية"
                                        EducationStage.SELF_STUDY -> "تعلّم ذاتي"
                                    }
                                },
                                label = { Text(st.labelAr, fontSize = 11.sp) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = gradeText,
                            onValueChange = { gradeText = it },
                            label = { Text("الصف الدراسي", fontSize = 11.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = curriculumText,
                            onValueChange = { curriculumText = it },
                            label = { Text("المنهج / الدولة", fontSize = 11.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("المادة الدراسية:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        items(subjectsList) { subj ->
                            FilterChip(
                                selected = subjectText == subj,
                                onClick = {
                                    subjectText = subj
                                    if (subj == "اللغة الإنجليزية") {
                                        lessonLanguage = "en"
                                        vm.setPlayLearnLessonLanguage("en")
                                    }
                                },
                                label = { Text(subj, fontSize = 11.sp) }
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("لغة صفحات الدرس (لمنع تداخل أي كلمات أجنبية في الدروس العربية):", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = RoyalEmerald)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        FilterChip(
                            selected = lessonLanguage == "ar",
                            onClick = { lessonLanguage = "ar"; vm.setPlayLearnLessonLanguage("ar") },
                            label = { Text("عربي فقط", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = lessonLanguage == "en",
                            onClick = { lessonLanguage = "en"; vm.setPlayLearnLessonLanguage("en") },
                            label = { Text("إنجليزي", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = lessonLanguage == "ar_en",
                            onClick = { lessonLanguage = "ar_en"; vm.setPlayLearnLessonLanguage("ar_en") },
                            label = { Text("عربي + معادلات", fontSize = 11.sp) }
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    Text("نوع المحتوى:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        FilterChip(
                            selected = contentType == LessonContentType.GENERAL_LESSON,
                            onClick = { contentType = LessonContentType.GENERAL_LESSON },
                            label = { Text("درس مدرسي", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = contentType == LessonContentType.QURAN_VERSES,
                            onClick = { contentType = LessonContentType.QURAN_VERSES },
                            label = { Text("قرآن كريم", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = contentType == LessonContentType.NASHEED_POEM,
                            onClick = { contentType = LessonContentType.NASHEED_POEM },
                            label = { Text("نشيد / قصيدة", fontSize = 11.sp) }
                        )
                    }
                    if (contentType == LessonContentType.QURAN_VERSES) {
                        Text(
                            "وضع الحفظ القرآني الأمين: يحافظ على النص القرآني حرفياً وترتيب الآيات تماماً دون أي تحريف.",
                            fontSize = 11.sp,
                            color = RoyalEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 2. Upload Textbook Photos / PDF / Manual Text
            item {
                GameCard3D(accent = RoyalBlue, modifier = Modifier.fillMaxWidth()) {
                    Text("٢. ارفع صفحات كتابك أو ملف PDF أو اكتب الدرس", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onPickLessonImages,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("صور الكتاب (عربي/إنجليزي)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onPickLessonPdf,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ملف PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (state.playLearnOcrStatus.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RoyalBlue.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                state.playLearnOcrStatus,
                                fontSize = 11.sp,
                                color = RoyalEmerald,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    if (state.playLearnOcrWarnings.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RoyalCrimson.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, RoyalCrimson.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("تنبيه جودة التصوير (لم يتم اختراع أي نص):", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = RoyalCrimson)
                                state.playLearnOcrWarnings.forEach { w ->
                                    Text("• $w", fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = lessonTitle,
                        onValueChange = { lessonTitle = it },
                        label = { Text("عنوان الدرس (مثال: الجهاز الهضمي / الدولة العباسية)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = lessonText,
                        onValueChange = { lessonText = it },
                        label = { Text("نص الدرس المستخرج (يمكنك مراجعته قبل تحويله إلى لعبة)") },
                        minLines = 5,
                        maxLines = 12,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    GameButton3D(
                        text = "حوّل درسي إلى لعبة الآن",
                        icon = Icons.Default.AutoAwesome,
                        enabled = lessonText.trim().length >= 15,
                        onClick = {
                            val meta = LessonMetadata(
                                stage = selectedStage.name,
                                grade = gradeText.trim(),
                                subject = subjectText.trim(),
                                countryIso = state.countryIso,
                                curriculum = curriculumText.trim(),
                                lessonLanguage = lessonLanguage
                            )
                            val generated = PlayLearnEngine.generateStudyGame(
                                title = lessonTitle,
                                rawText = lessonText,
                                contentType = contentType,
                                metadata = meta
                            )
                            activeGame = generated
                            activeMode = StudyGameMode.AUTO
                            cardProgress.clear()
                            finalExamScorePct = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 3. Private Saved Student Lessons Library (Strictly Owner-Only in Cloud!)
            if (state.savedLessons.isNotEmpty()) {
                item {
                    Text("دروسي الخاصة المحفوظة (${state.savedLessons.size}) — لا يراها أحد غيرك", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = RoyalGold)
                }
                items(state.savedLessons, key = { it.id }) { saved ->
                    GameCard3D(accent = RoyalPurple, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(saved.title, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                Text(
                                    "${saved.metadata.subject} • ${saved.metadata.grade} • إتقان ${saved.masteryPercent}%",
                                    fontSize = 11.sp,
                                    color = RoyalEmerald
                                )
                            }
                            TextButton(onClick = {
                                lessonTitle = saved.title
                                lessonText = saved.rawText
                                val ct = runCatching { LessonContentType.valueOf(saved.contentType) }.getOrDefault(LessonContentType.GENERAL_LESSON)
                                contentType = ct
                                activeGame = PlayLearnEngine.generateStudyGame(
                                    title = saved.title,
                                    rawText = saved.rawText,
                                    contentType = ct,
                                    metadata = saved.metadata,
                                    lessonId = saved.id
                                )
                                activeMode = StudyGameMode.AUTO
                            }) {
                                Text("العب الدرس", fontWeight = FontWeight.Bold, color = RoyalGold)
                            }
                            IconButton(onClick = { vm.deleteStudentLesson(saved.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "حذف الدرس", tint = RoyalCrimson)
                            }
                        }
                    }
                }
            }
        } else {
            val game = currentGame
            val mastery = PlayLearnEngine.evaluateMastery(
                totalItems = game.quizItems.size.coerceAtLeast(1),
                progressMap = cardProgress,
                finalExamScorePct = finalExamScorePct
            )

            // Study Session Header, Lesson Structure Breakdown, Honest Mastery & Friend Voice Room
            item {
                GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(game.title, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = RoyalGold)
                            Text(
                                "${game.metadata.subject} • ${game.metadata.grade} • ${game.structure.paragraphs.size} فقرة • ${game.structure.definitions.size} تعريف • ${game.structure.lawsAndFormulas.size} قانون",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "مستوى الإتقان الحقيقي: ${mastery.percent}% — ${mastery.tierLabelAr}",
                                fontSize = 12.sp,
                                color = if (mastery.percent >= 80) RoyalEmerald else RoyalGold,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        TextButton(onClick = { activeGame = null }) {
                            Text("درس جديد", color = RoyalCrimson, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (mastery.percent / 100f).coerceIn(0f, 1f) },
                        color = if (mastery.percent >= 80) RoyalEmerald else RoyalGold,
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                vm.saveStudentLesson(
                                    SavedStudentLesson(
                                        id = game.lessonId,
                                        title = game.title,
                                        rawText = game.originalLines.joinToString("\n"),
                                        contentType = game.contentType.name,
                                        metadata = game.metadata,
                                        masteryPercent = mastery.percent,
                                        questionCount = game.quizItems.size,
                                        createdAtMs = System.currentTimeMillis(),
                                        updatedAtMs = System.currentTimeMillis()
                                    )
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.BookmarkAdded, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("حفظ الدرس بحسابي", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { vm.createLessonStudyRoom(game) },
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تحدَّ صديقك بنفس الدرس", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text("اختر نمط اللعب الدراسي (١٢ نمطاً):", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = RoyalGold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                        items(StudyGameMode.entries) { mode ->
                            FilterChip(
                                selected = activeMode == mode,
                                onClick = {
                                    activeMode = mode
                                    qIndex = 0
                                    selectedOpt = null
                                    finalExamCorrect = 0
                                    finalExamTotal = 0
                                },
                                label = { Text(mode.labelAr, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }
                }
            }

            // Quiz-based Modes: AUTO, MCQ, FILL_BLANK, TRUE_FALSE, SPEED_CHALLENGE, GRADUATED_EXAM, FINAL_EXAM
            val isQuizMode = activeMode in setOf(
                StudyGameMode.AUTO,
                StudyGameMode.MCQ,
                StudyGameMode.FILL_BLANK,
                StudyGameMode.TRUE_FALSE,
                StudyGameMode.SPEED_CHALLENGE,
                StudyGameMode.GRADUATED_EXAM,
                StudyGameMode.FINAL_EXAM
            )
            if (isQuizMode) {
                val filteredQuiz = when (activeMode) {
                    StudyGameMode.MCQ -> game.quizItems.filter { it.modeKey == StudyGameMode.MCQ.name }.ifEmpty { game.quizItems }
                    StudyGameMode.FILL_BLANK -> game.quizItems.filter { it.modeKey == StudyGameMode.FILL_BLANK.name }.ifEmpty { game.quizItems }
                    StudyGameMode.TRUE_FALSE -> game.quizItems.filter { it.modeKey == StudyGameMode.TRUE_FALSE.name }.ifEmpty { game.quizItems }
                    StudyGameMode.FINAL_EXAM -> game.finalExamItems
                    else -> game.quizItems
                }

                if (filteredQuiz.isEmpty()) {
                    item {
                        GameCard3D(modifier = Modifier.fillMaxWidth()) {
                            Text("أضف فقرتين واضحتين على الأقل من كتابك لتوليد أسئلة هذا النمط.", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        }
                    }
                } else {
                    val safeIdx = qIndex % filteredQuiz.size
                    val itemQ = filteredQuiz[safeIdx]
                    item {
                        GameCard3D(accent = RoyalBlue, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                // Strictly Arabic mode label — NEVER raw English MCQ/FILL_BLANK/TRUE_FALSE!
                                Text(
                                    "سؤال ${safeIdx + 1} من ${filteredQuiz.size} • ${if (game.metadata.lessonLanguage == "en") itemQ.modeLabelEn else itemQ.modeLabelAr}",
                                    fontSize = 11.sp,
                                    color = RoyalGold,
                                    fontWeight = FontWeight.Bold
                                )
                                if (activeMode == StudyGameMode.SPEED_CHALLENGE) {
                                    Text(
                                        "⏱ $speedSecondsLeft ث",
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (speedSecondsLeft <= 5) RoyalCrimson else RoyalEmerald
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(itemQ.prompt, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 25.sp)
                            Spacer(Modifier.height(12.dp))
                            itemQ.options.forEachIndexed { idx, opt ->
                                val isPicked = selectedOpt == idx
                                val isCorrect = idx == itemQ.correctIndex
                                val bg = when {
                                    selectedOpt == null -> MaterialTheme.colorScheme.surfaceVariant
                                    isCorrect -> RoyalEmerald.copy(alpha = 0.28f)
                                    isPicked -> RoyalCrimson.copy(alpha = 0.28f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = bg,
                                    border = BorderStroke(
                                        1.2.dp,
                                        when {
                                            selectedOpt != null && isCorrect -> RoyalEmerald
                                            selectedOpt != null && isPicked -> RoyalCrimson
                                            else -> RoyalGold.copy(alpha = 0.35f)
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clickable(enabled = selectedOpt == null) {
                                            selectedOpt = idx
                                            val prev = cardProgress[itemQ.id] ?: PlayLearnCardProgress(itemId = itemQ.id)
                                            cardProgress[itemQ.id] = PlayLearnEngine.updateSm2Card(prev, if (isCorrect) 4 else 1)
                                            if (activeMode == StudyGameMode.FINAL_EXAM) {
                                                finalExamTotal++
                                                if (isCorrect) finalExamCorrect++
                                                if (finalExamTotal >= filteredQuiz.size) {
                                                    finalExamScorePct = (finalExamCorrect * 100) / filteredQuiz.size.coerceAtLeast(1)
                                                }
                                            }
                                            if (isCorrect) {
                                                vm.speakDialectFeedback("correct")
                                            } else {
                                                wrongQueue.add(safeIdx)
                                                vm.speakDialectFeedback("wrong")
                                            }
                                        }
                                ) {
                                    Text(opt, modifier = Modifier.padding(14.dp), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }

                            if (selectedOpt != null) {
                                Spacer(Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = RoyalEmerald.copy(alpha = 0.14f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(itemQ.explanation, fontSize = 12.sp, color = RoyalEmerald, fontWeight = FontWeight.Bold, modifier = Modifier.padding(10.dp))
                                }
                                val scorePctVal = finalExamScorePct
                                if (activeMode == StudyGameMode.FINAL_EXAM && scorePctVal != null) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "نتيجة الاختبار النهائي: $scorePctVal% ${if (scorePctVal >= 90) "— ممتاز! اجتزت معيار الإتقان الكامل" else "— راجع الفقرات ثم أعد الاختبار للوصول إلى 90%+"}",
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (scorePctVal >= 90) RoyalEmerald else RoyalGold,
                                        fontSize = 12.sp
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                GameButton3D(
                                    text = if (safeIdx + 1 < filteredQuiz.size) "السؤال التالي" else "مراجعة الأسئلة التي أخطأت بها",
                                    onClick = {
                                        selectedOpt = null
                                        if (safeIdx + 1 < filteredQuiz.size) qIndex++
                                        else if (wrongQueue.isNotEmpty()) qIndex = wrongQueue.removeAt(0)
                                        else qIndex = 0
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    height = 48.dp
                                )
                            }
                        }
                    }
                }
            }

            // Mode: SM-2 Spaced Repetition Flashcards
            if (activeMode == StudyGameMode.FLASHCARDS && game.flashcards.isNotEmpty()) {
                val card = game.flashcards[fcIndex % game.flashcards.size]
                val prog = cardProgress[card.id] ?: PlayLearnCardProgress(itemId = card.id)
                item {
                    GameCard3D(accent = RoyalPurple, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 180.dp)
                                .clickable { fcFlipped = !fcFlipped }
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                if (fcFlipped) "النص الدقيق من درسك" else "بطاقة الذاكرة (${(fcIndex % game.flashcards.size) + 1}/${game.flashcards.size}) • تكرار ناجح: ${prog.correctStreak}",
                                fontSize = 11.sp,
                                color = RoyalGold,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(
                                if (fcFlipped) card.back else card.front,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center,
                                lineHeight = 26.sp
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        if (!fcFlipped) {
                            GameButton3D(text = "اكشف الإجابة", onClick = { fcFlipped = true }, modifier = Modifier.fillMaxWidth(), height = 46.dp)
                        } else {
                            Text("قيّم مدى حفظك لجدولة المراجعة الذكية (SM-2):", fontSize = 11.sp, color = RoyalGold)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(onClick = {
                                    cardProgress[card.id] = PlayLearnEngine.updateSm2Card(prog, 1)
                                    fcIndex++; fcFlipped = false
                                }, modifier = Modifier.weight(1f)) { Text("أعدها", fontSize = 11.sp, color = RoyalCrimson) }
                                OutlinedButton(onClick = {
                                    cardProgress[card.id] = PlayLearnEngine.updateSm2Card(prog, 3)
                                    fcIndex++; fcFlipped = false
                                }, modifier = Modifier.weight(1f)) { Text("صعبة", fontSize = 11.sp) }
                                Button(onClick = {
                                    cardProgress[card.id] = PlayLearnEngine.updateSm2Card(prog, 5)
                                    fcIndex++; fcFlipped = false
                                }, colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald), modifier = Modifier.weight(1f)) { Text("حفظتها", fontSize = 11.sp) }
                            }
                        }
                    }
                }
            }

            // Mode: Memorize Then Test (احفظ ثم اختبر نفسك)
            if (activeMode == StudyGameMode.MEMORIZE_THEN_TEST && game.originalLines.isNotEmpty()) {
                val para = game.originalLines[memIdx % game.originalLines.size]
                val matchingQuiz = game.quizItems.firstOrNull { it.originalParagraph == para } ?: game.quizItems.firstOrNull()
                item {
                    GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "الفقرة ${(memIdx % game.originalLines.size) + 1} من ${game.originalLines.size} — احفظ ثم اختبر نفسك",
                            fontWeight = FontWeight.ExtraBold,
                            color = RoyalGold,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        if (!memHidden) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(para, fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp, modifier = Modifier.padding(14.dp))
                            }
                            Spacer(Modifier.height(10.dp))
                            GameButton3D(
                                text = "حفظت الفقرة — أخفِ النص واختبرني الآن!",
                                onClick = { memHidden = true; selectedOpt = null },
                                modifier = Modifier.fillMaxWidth(),
                                height = 46.dp
                            )
                        } else if (matchingQuiz != null) {
                            Text(matchingQuiz.prompt, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                            Spacer(Modifier.height(8.dp))
                            matchingQuiz.options.forEachIndexed { i, opt ->
                                val picked = selectedOpt == i
                                val correct = i == matchingQuiz.correctIndex
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = when {
                                        selectedOpt == null -> MaterialTheme.colorScheme.surfaceVariant
                                        correct -> RoyalEmerald.copy(alpha = 0.25f)
                                        picked -> RoyalCrimson.copy(alpha = 0.25f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    },
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable(enabled = selectedOpt == null) {
                                        selectedOpt = i
                                        val prev = cardProgress[matchingQuiz.id] ?: PlayLearnCardProgress(itemId = matchingQuiz.id)
                                        cardProgress[matchingQuiz.id] = PlayLearnEngine.updateSm2Card(prev, if (correct) 5 else 1)
                                        vm.speakDialectFeedback(if (correct) "correct" else "wrong")
                                    }
                                ) {
                                    Text(opt, modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Bold)
                                }
                            }
                            if (selectedOpt != null) {
                                Spacer(Modifier.height(8.dp))
                                Text(matchingQuiz.explanation, fontSize = 12.sp, color = RoyalEmerald)
                                Spacer(Modifier.height(8.dp))
                                Button(onClick = { memIdx++; memHidden = false; selectedOpt = null }, modifier = Modifier.fillMaxWidth()) {
                                    Text("انتقل للفقرة التالية")
                                }
                            }
                        }
                    }
                }
            }

            // Mode: Term-Definition Matching (اربط المصطلح بتعريفه)
            if (activeMode == StudyGameMode.TERM_MATCH) {
                if (game.termPairs.isEmpty()) {
                    item { GameCard3D(modifier = Modifier.fillMaxWidth()) { Text("أضف تعريفات بصيغة «المصطلح: التعريف» أو فقرات أوضح لبدء لعبة الربط.") } }
                } else {
                    val remaining = game.termPairs.filter { it.id !in matchedPairIds }
                    item {
                        val shuffledDefs = remember(game.lessonId) { game.termPairs.shuffled() }
                        GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                            Text("اربط كل مصطلح بتعريفه الصحيح من درسك (${matchedPairIds.size}/${game.termPairs.size}):", fontWeight = FontWeight.ExtraBold, color = RoyalGold)
                            if (matchFeedback.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(matchFeedback, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = RoyalEmerald)
                            }
                            if (remaining.isEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text("أحسنت! ربطت جميع المصطلحات بتعريفاتها بدقة 100%!", color = RoyalEmerald, fontWeight = FontWeight.ExtraBold)
                                OutlinedButton(onClick = { matchedPairIds.clear(); selectedTermId = null; matchFeedback = "" }) { Text("إعادة لعبة الربط") }
                            } else {
                                Spacer(Modifier.height(8.dp))
                                Text("١. اختر المصطلح:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                                    items(remaining, key = { it.id }) { p ->
                                        FilterChip(
                                            selected = selectedTermId == p.id,
                                            onClick = { selectedTermId = p.id },
                                            label = { Text(p.term, fontWeight = FontWeight.Bold) }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text("٢. اضغط على التعريف المطابق:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                shuffledDefs.filter { it.id !in matchedPairIds }.forEach { defPair ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable(enabled = selectedTermId != null) {
                                            if (selectedTermId == defPair.id) {
                                                matchedPairIds.add(defPair.id)
                                                matchFeedback = "✔ ربط صحيح: ${defPair.term}"
                                                selectedTermId = null
                                                vm.speakDialectFeedback("correct")
                                            } else {
                                                matchFeedback = "✖ هذا التعريف لا يطابق المصطلح المختار، حاول مجدداً!"
                                                vm.speakDialectFeedback("wrong")
                                            }
                                        }
                                    ) {
                                        Text(defPair.definition, modifier = Modifier.padding(10.dp), fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Mode: Word Ordering (رتّب الكلمات)
            if (activeMode == StudyGameMode.WORD_ORDER && game.wordPuzzles.isNotEmpty()) {
                val puzzle = game.wordPuzzles[wordPuzzleIdx % game.wordPuzzles.size]
                val done = chosenWords.size == puzzle.correctWords.size
                val ok = done && chosenWords.toList() == puzzle.correctWords
                item {
                    GameCard3D(accent = if (ok) RoyalEmerald else RoyalBlue, modifier = Modifier.fillMaxWidth()) {
                        Text("${puzzle.promptAr} (${(wordPuzzleIdx % game.wordPuzzles.size) + 1}/${game.wordPuzzles.size})", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                            Text(
                                if (chosenWords.isEmpty()) "اضغط الكلمات بالترتيب الصحيح أدناه..." else chosenWords.joinToString(" "),
                                modifier = Modifier.padding(12.dp),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val remainingWords = puzzle.shuffledWords.toMutableList().apply {
                                chosenWords.forEach { w -> remove(w) }
                            }
                            itemsIndexed(remainingWords) { _, w ->
                                AssistChip(onClick = { chosenWords.add(w) }, label = { Text(w, fontWeight = FontWeight.Bold) })
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        if (done) {
                            Text(
                                if (ok) "ممتاز! رتّبت الجملة بدقة 100%!" else "الترتيب الصحيح: ${puzzle.correctWords.joinToString(" ")}",
                                color = if (ok) RoyalEmerald else RoyalCrimson,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                            OutlinedButton(onClick = { chosenWords.clear() }, modifier = Modifier.weight(1f)) { Text("مسح") }
                            Button(onClick = { wordPuzzleIdx++; chosenWords.clear() }, modifier = Modifier.weight(1f)) { Text("الجملة التالية") }
                        }
                    }
                }
            }

            // Mode: Sequence / Event / Verse Ordering (رتّب الأحداث والفقرات)
            if (activeMode == StudyGameMode.SEQUENCE_ORDER) {
                val expected = game.sequenceLines
                val isComplete = chosenSeq.size == expected.size
                val isExactMatch = isComplete && chosenSeq.toList() == expected
                item {
                    GameCard3D(accent = if (isExactMatch) RoyalEmerald else RoyalGold, modifier = Modifier.fillMaxWidth()) {
                        Text("رتّب الأحداث أو الفقرات أو الآيات بالتسلسل الصحيح:", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = RoyalGold)
                        Spacer(Modifier.height(8.dp))
                        if (chosenSeq.isNotEmpty()) {
                            chosenSeq.forEachIndexed { idx, line ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (expected.getOrNull(idx) == line) RoyalEmerald.copy(alpha = 0.22f) else RoyalCrimson.copy(alpha = 0.22f),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                                ) {
                                    Text("${idx + 1}. $line", fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(8.dp))
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        if (isComplete) {
                            Text(
                                if (isExactMatch) "ممتاز! رتّبت التسلسل بالكامل بدقة 100%!" else "هناك خطأ في الترتيب — اضغط إعادة المحاولة!",
                                color = if (isExactMatch) RoyalEmerald else RoyalCrimson,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    chosenSeq.clear()
                                    shuffledSeq.clear()
                                    shuffledSeq.addAll(expected.shuffled())
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("إعادة الترتيب") }
                        }
                    }
                }
                itemsIndexed(shuffledSeq.filter { it !in chosenSeq }) { _, line ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().clickable { chosenSeq.add(line) }
                    ) {
                        Text(line, modifier = Modifier.padding(12.dp), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
