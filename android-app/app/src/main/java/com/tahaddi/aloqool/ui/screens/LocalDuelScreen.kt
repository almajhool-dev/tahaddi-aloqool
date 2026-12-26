package com.tahaddi.aloqool.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.data.local.LocalQuestion
import com.tahaddi.aloqool.data.local.LocalUnlimitedQuestionEngine
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Instant Play Unlimited Duel / Endless Solo Mode — works immediately upon installing the APK
 * with zero server wait, unlimited non-repeating questions (∞), alternating 2-player turns,
 * mandatory Sudden-Death Tie-Breaker (no ties ever!), and sound effects.
 */
@Composable
fun LocalDuelScreen(
    language: String,
    vm: GameViewModel,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val engine = remember { LocalUnlimitedQuestionEngine(context, vm.session) }

    var stage by remember { mutableStateOf("SETUP") } // SETUP | PLAYING | RESULT
    var isSoloEndless by remember { mutableStateOf(false) }
    var player1Name by remember { mutableStateOf(tr(language, "اللاعب 1", "Player 1")) }
    var player2Name by remember { mutableStateOf(tr(language, "اللاعب 2", "Player 2")) }
    var selectedCategory by remember { mutableStateOf("football") }
    var difficulty by remember { mutableStateOf(vm.session.preferredDifficulty) }
    var roundsPerPlayer by remember { mutableStateOf(5) }
    var timeLimitSec by remember { mutableStateOf(25) }
    var allowEmbarrassing by remember { mutableStateOf(false) }

    // Match runtime state
    val usedIds = remember { mutableSetOf<String>() }
    var currentQuestion by remember { mutableStateOf<LocalQuestion?>(null) }
    var exhaustedNotice by remember { mutableStateOf<String?>(null) }
    var currentPlayerIndex by remember { mutableStateOf(0) } // 0 = P1, 1 = P2
    var turnCount by remember { mutableStateOf(0) }
    var p1Score by remember { mutableStateOf(0) }
    var p2Score by remember { mutableStateOf(0) }
    var p1Correct by remember { mutableStateOf(0) }
    var p2Correct by remember { mutableStateOf(0) }
    var isTieBreaker by remember { mutableStateOf(false) }
    var tieBreakerRound by remember { mutableStateOf(0) }
    var secondsLeft by remember { mutableStateOf(25) }
    var answeredThisTurn by remember { mutableStateOf(false) }
    var feedbackText by remember { mutableStateOf<String?>(null) }
    var feedbackPositive by remember { mutableStateOf(true) }
    var openAnswerDraft by remember { mutableStateOf("") }
    var openRatingMode by remember { mutableStateOf(false) }
    var openStars by remember { mutableStateOf(4) }

    fun basePoints(diff: String): Int = com.tahaddi.aloqool.data.local.ScoringEngine.basePoints(diff)

    fun loadNextQuestion() {
        when (val res = engine.drawStrictUniqueQuestion(
            categoryId = selectedCategory,
            difficulty = difficulty,
            isTieBreaker = isTieBreaker,
            usedInMatchIds = usedIds
        )) {
            is com.tahaddi.aloqool.data.local.QuestionDrawResult.Found -> {
                exhaustedNotice = null
                currentQuestion = res.question
                secondsLeft = timeLimitSec
                answeredThisTurn = false
                feedbackText = null
                openAnswerDraft = ""
                openRatingMode = false
                openStars = 4
            }
            is com.tahaddi.aloqool.data.local.QuestionDrawResult.Exhausted -> {
                currentQuestion = null
                exhaustedNotice = if (language == "en") res.messageEn else res.messageAr
            }
        }
    }

    fun startDuel() {
        usedIds.clear()
        exhaustedNotice = null
        currentPlayerIndex = 0
        turnCount = 0
        p1Score = 0
        p2Score = 0
        p1Correct = 0
        p2Correct = 0
        isTieBreaker = false
        tieBreakerRound = 0
        stage = "PLAYING"
        vm.sounds.playJoin()
        vm.speakDialectFeedback("match_start")
        loadNextQuestion()
    }

    fun advanceTurn() {
        if (isSoloEndless) {
            turnCount += 1
            loadNextQuestion()
            return
        }

        turnCount += 1
        val totalRegularTurns = roundsPerPlayer * 2

        if (!isTieBreaker) {
            if (turnCount < totalRegularTurns) {
                currentPlayerIndex = turnCount % 2
                loadNextQuestion()
            } else if (p1Score == p2Score) {
                isTieBreaker = true
                tieBreakerRound = 1
                currentPlayerIndex = 0
                vm.sounds.playJoin()
                loadNextQuestion()
            } else {
                stage = "RESULT"
                vm.sounds.playWin()
                val winner = if (p1Score > p2Score) player1Name else player2Name
                vm.speakWinnerName(winner)
            }
        } else {
            val tbOffset = turnCount - totalRegularTurns
            if (tbOffset % 2 == 1) {
                currentPlayerIndex = 1
                loadNextQuestion()
            } else {
                if (p1Score == p2Score) {
                    tieBreakerRound += 1
                    currentPlayerIndex = 0
                    loadNextQuestion()
                } else {
                    stage = "RESULT"
                    vm.sounds.playWin()
                    val winner = if (p1Score > p2Score) player1Name else player2Name
                    vm.speakWinnerName(winner)
                }
            }
        }
    }

    fun recordOutcome(isCorrect: Boolean, deltaPts: Int, explanation: String) {
        if (answeredThisTurn) return
        answeredThisTurn = true
        feedbackPositive = isCorrect
        val qNow = currentQuestion
        if (qNow != null) {
            vm.recordQuestionOutcome(qNow, isCorrect)
        }
        val sourceLine = qNow?.source?.takeIf { it.isNotBlank() }?.let { "\nالمصدر: $it" } ?: ""
        if (isCorrect) {
            vm.sounds.playCorrect()
            vm.speakDialectFeedback("correct")
            if (currentPlayerIndex == 0 || isSoloEndless) {
                p1Score = com.tahaddi.aloqool.data.local.ScoringEngine.applyScoreDelta(p1Score, deltaPts)
                p1Correct += 1
            } else {
                p2Score = com.tahaddi.aloqool.data.local.ScoringEngine.applyScoreDelta(p2Score, deltaPts)
                p2Correct += 1
            }
            feedbackText = tr(language, "✔ إجابة صحيحة! (+$deltaPts نقطة)\n$explanation$sourceLine", "✔ Correct! (+$deltaPts pts)\n$explanation$sourceLine")
        } else {
            vm.sounds.playWrong()
            vm.speakDialectFeedback("wrong")
            val penalty = if (deltaPts < 0) deltaPts else -com.tahaddi.aloqool.data.local.ScoringEngine.wrongAnswerPenalty(qNow?.difficulty ?: difficulty)
            if (currentPlayerIndex == 0 || isSoloEndless) {
                p1Score = com.tahaddi.aloqool.data.local.ScoringEngine.applyScoreDelta(p1Score, penalty)
            } else {
                p2Score = com.tahaddi.aloqool.data.local.ScoringEngine.applyScoreDelta(p2Score, penalty)
            }
            feedbackText = tr(language, "✖ إجابة خاطئة ($penalty نقطة)\n$explanation$sourceLine", "✖ Wrong ($penalty pts)\n$explanation$sourceLine")
        }
    }

    // Countdown timer during active turn
    LaunchedEffect(stage, currentQuestion?.id, answeredThisTurn, openRatingMode) {
        if (stage != "PLAYING" || currentQuestion == null || answeredThisTurn || openRatingMode) return@LaunchedEffect
        while (secondsLeft > 0) {
            delay(1000)
            secondsLeft -= 1
            if (secondsLeft in 1..5) vm.sounds.playTick()
        }
        if (!answeredThisTurn) {
            val exp = if (language == "en") currentQuestion?.explanationEn.orEmpty() else currentQuestion?.explanationAr.orEmpty()
            val pen = -com.tahaddi.aloqool.data.local.ScoringEngine.wrongAnswerPenalty(currentQuestion?.difficulty ?: difficulty)
            recordOutcome(false, pen, exp)
        }
    }

    if (stage == "SETUP") {
        val visibleCats = engine.categories.filter { allowEmbarrassing || !it.isSensitive }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onExit) { Icon(Icons.Default.ArrowBack, contentDescription = null) }
                    Column {
                        Text(tr(language, "تحدّي الأسئلة غير المحدودة ∞", "Unlimited Questions Arena ∞"), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                        Text(tr(language, "محرك الذكاء: 20 قسماً • 6 مستويات صعوبة • منع تكرار دلالي", "AI Smart Engine: 20 Specialties • 6 Difficulty Tiers • Semantic Zero-Repeat"), fontSize = 12.sp, color = RoyalGold)
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = !isSoloEndless,
                        onClick = { isSoloEndless = false },
                        label = { Text(tr(language, "مواجهة لاعبين (بلا تعادل)", "2-Player Duel (No Ties)")) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = isSoloEndless,
                        onClick = { isSoloEndless = true },
                        label = { Text(tr(language, "تحدّي فردي لا نهائي ∞", "Solo Endless ∞")) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (!isSoloEndless) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = player1Name,
                            onValueChange = { player1Name = it },
                            label = { Text(tr(language, "اللاعب الأول", "Player 1")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = player2Name,
                            onValueChange = { player2Name = it },
                            label = { Text(tr(language, "اللاعب الثاني", "Player 2")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(language, "تضمين الأسئلة المحرجة", "Include Embarrassing Prompts"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Switch(checked = allowEmbarrassing, onCheckedChange = { allowEmbarrassing = it })
                }
            }

            item {
                Text(tr(language, "اختر القسم (كل قسم غير محدود ∞):", "Select Category (All Unlimited ∞):"), fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Box(modifier = Modifier.height(270.dp)) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(visibleCats) { cat ->
                            val selected = selectedCategory == cat.id
                            val accent = runCatching { Color(android.graphics.Color.parseColor(cat.colorHex)) }.getOrDefault(RoyalBlue)
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(if (selected) 2.5.dp else 1.dp, if (selected) RoyalGold else accent.copy(alpha = 0.4f)),
                                colors = CardDefaults.cardColors(containerColor = if (selected) RoyalGold.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier
                                    .height(82.dp)
                                    .clickable { selectedCategory = cat.id }
                            ) {
                                Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
                                        Text("∞", color = RoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                    }
                                    Text(
                                        if (language == "en") cat.nameEn else cat.nameAr,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(tr(language, "مستوى الصعوبة (3 مستويات معايرة):", "Difficulty (3 Calibrated Tiers):"), fontWeight = FontWeight.Bold)
                val normDiff = com.tahaddi.aloqool.data.local.QuestionEngineLogic.normalizeThreeTier(difficulty)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    val tiers = listOf(
                        "easy" to tr(language, "سهل", "Easy"),
                        "medium" to tr(language, "متوسط", "Medium"),
                        "hard" to tr(language, "صعب", "Hard")
                    )
                    tiers.forEach { (k, label) ->
                        FilterChip(
                            selected = normDiff == k,
                            onClick = {
                                difficulty = k
                                vm.session.preferredDifficulty = k
                            },
                            label = { Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (!isSoloEndless) {
                item {
                    Text("${tr(language, "عدد الجولات لكل لاعب", "Rounds per player")}: $roundsPerPlayer", fontWeight = FontWeight.Bold)
                    Slider(value = roundsPerPlayer.toFloat(), onValueChange = { roundsPerPlayer = it.roundToInt() }, valueRange = 2f..15f)
                }
            }

            item {
                Text("${tr(language, "وقت الإجابة", "Time limit")}: ${timeLimitSec}s", fontWeight = FontWeight.Bold)
                Slider(value = timeLimitSec.toFloat(), onValueChange = { timeLimitSec = it.roundToInt() }, valueRange = 15f..60f)
            }

            item {
                GameButton3D(
                    text = tr(language, "ابدأ التحدّي الآن!", "Start Challenge Now!"),
                    icon = Icons.Default.PlayArrow,
                    topColor = Color(0xFFFBBF24),
                    bottomColor = Color(0xFFD97706),
                    lipColor = Color(0xFF92400E),
                    textColor = Color(0xFF111827),
                    onClick = { startDuel() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        return
    }

    if (stage == "RESULT") {
        val winner = if (p1Score > p2Score) player1Name else player2Name
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(88.dp))
            Spacer(Modifier.height(12.dp))
            Text(tr(language, "الفائز: $winner!", "Winner: $winner!"), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = RoyalGold)
            if (tieBreakerRound > 0) {
                Text(tr(language, "حُسمت عبر $tieBreakerRound جولة كسر تعادل!", "Decided after $tieBreakerRound tie-breaker round(s)!"), color = RoyalEmerald, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(18.dp))
            Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("$player1Name: $p1Score pts ($p1Correct ✓)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("$player2Name: $p2Score pts ($p2Correct ✓)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { startDuel() }, modifier = Modifier.weight(1f).height(50.dp)) {
                    Text(tr(language, "مباراة جديدة (أسئلة جديدة)", "New Match"))
                }
                OutlinedButton(onClick = { stage = "SETUP" }, modifier = Modifier.weight(1f).height(50.dp)) {
                    Text(tr(language, "تغيير القسم", "Change Setup"))
                }
            }
        }
        return
    }

    // Honest Exhaustion Card (NEVER silently repeats previously seen questions!)
    if (exhaustedNotice != null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Verified, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(10.dp))
                Text(tr(language, "أنهيت جميع الأسئلة الجديدة في هذا المستوى!", "All Unseen Questions Completed!"), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = RoyalGold)
                Spacer(Modifier.height(8.dp))
                val noticeStr = exhaustedNotice
                if (noticeStr != null) {
                    Text(noticeStr, fontSize = 14.sp, lineHeight = 22.sp)
                }
                Spacer(Modifier.height(16.dp))
                GameButton3D(
                    text = tr(language, "اختيار قسم أو مستوى صعوبة آخر", "Choose Another Category or Tier"),
                    icon = Icons.Default.Tune,
                    onClick = {
                        exhaustedNotice = null
                        stage = "SETUP"
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        return
    }

    // PLAYING STAGE
    val q = currentQuestion ?: return
    val activePlayerName = if (isSoloEndless) tr(language, "وضع لا نهائي ∞", "Endless Solo ∞")
    else if (currentPlayerIndex == 0) player1Name else player2Name
    var isFavQ by remember(q.id) { mutableStateOf(vm.session.getFavoriteQuestionIds().contains(q.id)) }

    val duelChatMessages = remember { mutableStateListOf<com.tahaddi.aloqool.data.model.RoomChatMessage>() }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 72.dp)
        ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { stage = "SETUP" }) { Text(tr(language, "إنهاء", "Exit")) }
                Text("${DesignStudioCatalog.arabicDifficultyName(q.difficulty)} • #${turnCount + 1}", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { isFavQ = vm.session.toggleFavoriteQuestion(q.id).contains(q.id) }) {
                        Icon(if (isFavQ) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, contentDescription = null, tint = RoyalGold)
                    }
                    Text("⏱ ${secondsLeft}s", fontWeight = FontWeight.ExtraBold, color = if (secondsLeft <= 5) RoyalCrimson else RoyalEmerald)
                }
            }
        }

        if (isTieBreaker) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = RoyalCrimson), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        tr(language, "⚡ جولة كسر التعادل #$tieBreakerRound — أسئلة عباقرة، لا تعادل!", "⚡ Tie-Breaker #$tieBreakerRound — Genius Questions!"),
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(10.dp)
                    )
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (isSoloEndless) tr(language, "النقاط", "Score") else player1Name, fontWeight = FontWeight.Bold)
                        Text("$p1Score", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = RoyalGold)
                    }
                    if (!isSoloEndless) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(player2Name, fontWeight = FontWeight.Bold)
                            Text("$p2Score", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = RoyalBlue)
                        }
                    }
                }
            }
        }

        item {
            GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                Text(tr(language, "الدور الآن: $activePlayerName", "Turn: $activePlayerName"), color = RoyalGold, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(10.dp))
                Text(if (language == "en") q.textEn else q.textAr, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (q.questionType == "objective") {
            val opts = (if (language == "en") q.optionsEn else q.optionsAr) ?: emptyList()
            val prefixes = listOf("أ", "ب", "ج", "د")
            items(opts.size) { idx ->
                val isCorrectChoice = answeredThisTurn && idx == q.correctIndex
                GameButton3D(
                    text = "${prefixes.getOrElse(idx) { "${idx + 1}" }}.  ${opts[idx]}",
                    topColor = if (isCorrectChoice) Color(0xFF34D399) else Color(0xFF253463),
                    bottomColor = if (isCorrectChoice) Color(0xFF059669) else Color(0xFF182246),
                    lipColor = if (isCorrectChoice) Color(0xFF065F46) else Color(0xFF0D142E),
                    textColor = Color.White,
                    enabled = !answeredThisTurn,
                    onClick = {
                        val right = idx == q.correctIndex
                        val delta = com.tahaddi.aloqool.data.local.ScoringEngine.computeTurnDelta(
                            difficulty = q.difficulty,
                            isCorrect = right,
                            remainingSec = secondsLeft,
                            timeLimitSec = timeLimitSec,
                            isTieBreaker = isTieBreaker
                        )
                        val exp = if (language == "en") q.explanationEn else q.explanationAr
                        recordOutcome(right, delta, exp)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            item {
                if (!openRatingMode && !answeredThisTurn) {
                    OutlinedTextField(
                        value = openAnswerDraft,
                        onValueChange = { openAnswerDraft = it },
                        label = { Text(tr(language, "اكتب إجابتك أو أجب شفهياً ثم اضغط للتقييم...", "Write or speak your answer, then rate...")) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { openRatingMode = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(tr(language, "الانتقال لتقييم الإجابة", "Proceed to Rating"), fontWeight = FontWeight.Bold)
                    }
                } else if (openRatingMode && !answeredThisTurn) {
                    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(tr(language, "تقييم الإجابة (الوضوح، العمق، الإقناع):", "Rate Answer (Clarity, Depth, Persuasion):"), fontWeight = FontWeight.Bold)
                            Row {
                                (1..5).forEach { s ->
                                    IconButton(onClick = { openStars = s }) {
                                        Icon(Icons.Default.Star, contentDescription = null, tint = if (s <= openStars) RoyalGold else Color.Gray)
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    val pts = ((basePoints(q.difficulty) * openStars) / 5.0).roundToInt()
                                    val exp = if (language == "en") q.explanationEn else q.explanationAr
                                    recordOutcome(openStars >= 3, pts, exp)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(tr(language, "اعتماد النقاط ($openStars/5)", "Confirm Score ($openStars/5)"))
                            }
                        }
                    }
                }
            }
        }

        if (feedbackText != null) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = if (feedbackPositive) RoyalEmerald.copy(alpha = 0.2f) else RoyalCrimson.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(feedbackText.orEmpty(), fontWeight = FontWeight.Bold)
                        Button(
                            onClick = { advanceTurn() },
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color(0xFF111827)),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text(tr(language, "السؤال التالي ➔", "Next Question ➔"), fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
        }

        InMatchChatOverlay(
            messages = duelChatMessages,
            myUserId = "local_p1",
            language = language,
            onSendMessage = { txt, rep, stId ->
                duelChatMessages.add(
                    com.tahaddi.aloqool.data.model.RoomChatMessage(
                        id = "duel_${System.currentTimeMillis()}",
                        userId = "local_p1",
                        displayName = activePlayerName,
                        message = txt,
                        replyToId = rep?.id,
                        replyToName = rep?.displayName,
                        replyToText = rep?.message,
                        stickerId = stId
                    )
                )
            },
            bottomPaddingDp = 10
        )
    }
}
