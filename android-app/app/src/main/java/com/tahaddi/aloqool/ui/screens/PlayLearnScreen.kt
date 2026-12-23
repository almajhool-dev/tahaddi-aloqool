package com.tahaddi.aloqool.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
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
import com.tahaddi.aloqool.data.local.GeneratedStudyGame
import com.tahaddi.aloqool.data.local.LessonContentType
import com.tahaddi.aloqool.data.local.PlayLearnEngine
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*

/**
 * «العب وتعلّم – PLAY & LEARN» Educational Game Studio.
 * Converts student textbook photos, PDF files, manual notes, Quranic verses (exact text preserved!),
 * and Nasheeds into interactive Flashcards, Quizzes, Fill-in-the-Blank, True/False, Sequence Ordering,
 * and Friend Voice Study Rooms!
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
    var activeGame by remember { mutableStateOf<GeneratedStudyGame?>(null) }
    var activeMode by remember { mutableStateOf("QUIZ") } // FLASHCARDS, QUIZ, SEQUENCE

    // Interactive Quiz State
    var qIndex by remember(activeGame) { mutableIntStateOf(0) }
    var correctCount by remember(activeGame) { mutableIntStateOf(0) }
    var answeredCount by remember(activeGame) { mutableIntStateOf(0) }
    var selectedOpt by remember(qIndex, activeGame) { mutableStateOf<Int?>(null) }
    val wrongQueue = remember(activeGame) { mutableStateListOf<Int>() }

    // Flashcards State
    var fcIndex by remember(activeGame) { mutableIntStateOf(0) }
    var fcFlipped by remember(fcIndex, activeGame) { mutableStateOf(false) }

    // Sequence Ordering State
    val shuffledSeq = remember(activeGame) {
        mutableStateListOf<String>().apply {
            activeGame?.sequenceLines?.shuffled()?.let { addAll(it) }
        }
    }
    val chosenSeq = remember(activeGame) { mutableStateListOf<String>() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(RoyalEmerald, RoyalBlue))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.School, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(LocalizationEngine.t(lang, "play_learn_title", "العب وتعلّم"), fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        tr(lang, "حوّل دروسك أو القرآن أو الأناشيد إلى ألعاب ذكية للحفظ السريع", "Turn textbooks, PDFs, Quran & notes into playable memory games"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (activeGame == null) {
            // Lesson Creation Studio
            item {
                GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                    Text(tr(lang, "1. اختر نوع المحتوى الدراسي", "1. Choose Study Material Type"), fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = contentType == LessonContentType.GENERAL_LESSON,
                            onClick = { contentType = LessonContentType.GENERAL_LESSON },
                            label = { Text("درس دراسي", fontSize = 11.sp) }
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
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "وضع الحفظ القرآني الأمين: يحافظ على النص القرآني حرفياً وترتيب الآيات تماماً دون أي تعديل أو تحريف.",
                            fontSize = 11.sp,
                            color = RoyalEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(tr(lang, "2. ارفع صور الكتاب أو ملف PDF أو اكتب النص", "2. Upload Book Photos, PDF, or Type Lesson"), fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onPickLessonImages,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("صور صفحات الكتاب", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onPickLessonPdf,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("رفع ملف PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (state.playLearnOcrStatus.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(state.playLearnOcrStatus, fontSize = 11.sp, color = RoyalBlue)
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = lessonTitle,
                        onValueChange = { lessonTitle = it },
                        label = { Text("عنوان الدرس أو السورة أو النشيد") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = lessonText,
                        onValueChange = { lessonText = it },
                        label = { Text("نص الدرس (ضع كل معلومة أو آية في سطر مستقل)") },
                        minLines = 5,
                        maxLines = 10,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    GameButton3D(
                        text = tr(lang, "تحويل الدرس إلى لعبة تفاعلية الآن", "Transform Lesson into Game Now"),
                        icon = Icons.Default.AutoAwesome,
                        enabled = lessonText.trim().length >= 12,
                        onClick = {
                            activeGame = PlayLearnEngine.generateStudyGame(lessonTitle, lessonText, contentType)
                            activeMode = "QUIZ"
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Quick Study Together With Friend Card
            item {
                GameCard3D(accent = RoyalBlue, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.Groups, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(28.dp))
                        Column(Modifier.weight(1f)) {
                            Text("الدراسة الجماعية مع صديق بالصوت", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                            Text("أنشئ غرفة تعليمية خاصة وتحدث بالمايكروفون مع صديقك أثناء المراجعة", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { vm.startCreateRoomFlow("PRIVATE") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("إنشاء غرفة دراسة صوتية مع صديق", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            val game = activeGame!!
            val masteryPct = if (answeredCount > 0) (correctCount * 100) / answeredCount else 0

            // Study Session Header & Mode Switcher
            item {
                GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(game.title, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = RoyalGold)
                            Text("نسبة الإتقان والحفظ: $masteryPct% • ${game.originalLines.size} فقرة", fontSize = 12.sp, color = RoyalEmerald, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { activeGame = null }) {
                            Text("درس جديد", color = RoyalCrimson, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (masteryPct / 100f).coerceIn(0f, 1f) },
                        color = RoyalEmerald,
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(selected = activeMode == "QUIZ", onClick = { activeMode = "QUIZ" }, label = { Text("اختبار ذكي", fontSize = 11.sp) })
                        FilterChip(selected = activeMode == "FLASHCARDS", onClick = { activeMode = "FLASHCARDS" }, label = { Text("بطاقات التذكر", fontSize = 11.sp) })
                        FilterChip(selected = activeMode == "SEQUENCE", onClick = { activeMode = "SEQUENCE" }, label = { Text("رتّب التسلسل", fontSize = 11.sp) })
                    }
                }
            }

            // Mode 1: Interactive Quiz (MCQ + Fill-in-Blank + True/False + Smart Retry)
            if (activeMode == "QUIZ") {
                val quiz = game.quizItems
                if (quiz.isEmpty()) {
                    item {
                        GameCard3D(modifier = Modifier.fillMaxWidth()) {
                            Text("أضف سطرين على الأقل لتوليد أسئلة اختيار متعدد.", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        }
                    }
                } else {
                    val safeIdx = qIndex % quiz.size
                    val itemQ = quiz[safeIdx]
                    item {
                        GameCard3D(accent = RoyalBlue, modifier = Modifier.fillMaxWidth()) {
                            Text("سؤال ${safeIdx + 1} من ${quiz.size} (${itemQ.mode})", fontSize = 11.sp, color = RoyalGold, fontWeight = FontWeight.Bold)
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
                                            answeredCount++
                                            if (isCorrect) {
                                                correctCount++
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
                                Text(itemQ.explanation, fontSize = 12.sp, color = RoyalEmerald, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(10.dp))
                                GameButton3D(
                                    text = if (safeIdx + 1 < quiz.size) "السؤال التالي" else "مراجعة الأسئلة الصعبة",
                                    onClick = {
                                        selectedOpt = null
                                        if (safeIdx + 1 < quiz.size) qIndex++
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

            // Mode 2: Interactive Flip Flashcards
            if (activeMode == "FLASHCARDS" && game.flashcards.isNotEmpty()) {
                val card = game.flashcards[fcIndex % game.flashcards.size]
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
                                if (fcFlipped) "الإجابة / النص الكامل" else "بطاقة التذكر (${(fcIndex % game.flashcards.size) + 1}/${game.flashcards.size}) — اضغط للقلب",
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = { fcFlipped = !fcFlipped }, modifier = Modifier.weight(1f)) { Text("قلب البطاقة") }
                            Button(onClick = { fcIndex++; fcFlipped = false }, modifier = Modifier.weight(1f)) { Text("البطاقة التالية") }
                        }
                    }
                }
            }

            // Mode 3: Sequence / Verse Ordering Game
            if (activeMode == "SEQUENCE") {
                val expected = game.sequenceLines
                val isComplete = chosenSeq.size == expected.size
                val isExactMatch = isComplete && chosenSeq.toList() == expected
                item {
                    GameCard3D(accent = if (isExactMatch) RoyalEmerald else RoyalGold, modifier = Modifier.fillMaxWidth()) {
                        Text("رتّب الفقرات أو الآيات بالتسلسل الصحيح من البداية للنهاية:", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = RoyalGold)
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
                                if (isExactMatch) "ممتاز! رتّبت النص بالكامل بدقة 100%!" else "هناك خطأ في الترتيب — اضغط إعادة المحاولة!",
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
