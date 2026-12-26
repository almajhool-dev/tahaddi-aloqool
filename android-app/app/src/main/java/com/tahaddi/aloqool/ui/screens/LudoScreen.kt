package com.tahaddi.aloqool.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.data.local.LudoEngine
import com.tahaddi.aloqool.data.local.LudoState
import com.tahaddi.aloqool.data.model.RoomChatMessage
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Original Branded «تحدّي العقول — LUDO PRO» v2 (v10.0.0 — Parabolic Hopping + 3D Dice + Persistence).
 *
 * Key upgrades over v9:
 * - Cell-by-cell parabolic pawn hopping animation along `LudoEngine.computeHopPath` (65ms per square,
 *   vertical arc + shrinking ground shadow + wooden hop SFX) — zero instant teleporting!
 * - Dramatic radial Capture Starburst explosion + capture SFX when knocking an opponent back to Yard!
 * - 3D Multi-Face Tumbling Dice (rapid random face cycling + squash-stretch tilt + dice rattle SFX).
 * - Anti-cheat `LudoEngine.verifyTransition` check on sequential online moves + persistent session recovery
 *   (navigating away NEVER kills the room!) + live opponent presence dot & Friend Invite Dialog.
 */
@Composable
fun LudoScreen(
    state: UiState,
    vm: GameViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lang = state.language
    val myUid = state.user?.id.orEmpty()
    val myName = state.user?.displayName ?: "أنت"
    val onlineRoom = state.activeGameRoom?.takeIf { it.gameType == "LUDO" }
    val perf by com.tahaddi.aloqool.service.PerformanceMonitor.snapshot.collectAsState()

    val initialSavedMode = remember { vm.gameSessions.loadEngineMode("LUDO") }
    val initialSavedRoomId = remember { vm.gameSessions.loadEngineRoomId("LUDO") }
    val initialSavedState = remember {
        onlineRoom?.stateJson?.let { LudoEngine.fromJson(it) }
            ?: vm.gameSessions.loadEngineStateJson("LUDO")?.let { LudoEngine.fromJson(it) }
    }

    var mode by remember {
        mutableStateOf(
            when {
                onlineRoom != null -> "ONLINE"
                initialSavedMode == "ONLINE" && !initialSavedRoomId.isNullOrBlank() -> "ONLINE"
                initialSavedMode == "AI" && initialSavedState != null && initialSavedState.winnerSeat == null -> "AI"
                else -> "MENU"
            }
        )
    }
    var selectedPlayerCount by remember { mutableIntStateOf(2) }
    var selectedDiceStyle by remember { mutableStateOf(LudoEngine.diceStyles.first()) }
    var ludoState by remember { mutableStateOf(initialSavedState ?: LudoEngine.newGame(2)) }
    var syncedRoomId by remember { mutableStateOf<String?>(null) }

    // 3D Tumbling Dice animation states
    var isRollingVisual by remember { mutableStateOf(false) }
    var tumblingDiceFace by remember { mutableIntStateOf(6) }
    var diceSpinCounter by remember { mutableIntStateOf(0) }

    // Parabolic step-by-step pawn hopping state
    var animTokenSeat by remember { mutableIntStateOf(-1) }
    var animTokenIdx by remember { mutableIntStateOf(-1) }
    var animTokenX by remember { mutableFloatStateOf(0f) }
    var animTokenY by remember { mutableFloatStateOf(0f) }
    var animHopArc by remember { mutableFloatStateOf(0f) }

    // Capture starburst explosion state
    var burstX by remember { mutableFloatStateOf(-1f) }
    var burstY by remember { mutableFloatStateOf(-1f) }
    val burstAnim = remember { Animatable(0f) }

    var joinCodeInput by remember { mutableStateOf("") }
    var showJoinDialog by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var recordedMatchEnd by remember { mutableStateOf(false) }
    val localChatMessages = remember { mutableStateListOf<RoomChatMessage>() }

    LaunchedEffect(mode, onlineRoom?.id) {
        com.tahaddi.aloqool.service.GlobalGameHealthEngine.updateScreenContext(
            screen = "ludo",
            gameType = "LUDO",
            matchId = onlineRoom?.id ?: if (mode == "AI") "local_ai" else ""
        )
    }

    val seatColors = listOf(
        Color(0xFFEF4444), // 0: Ruby
        Color(0xFF10B981), // 1: Emerald
        Color(0xFFF59E0B), // 2: Royal Gold
        Color(0xFF3B82F6)  // 3: Sapphire
    )

    val pulseTransition = rememberInfiniteTransition(label = "ludoPulse")
    val tokenPulse by pulseTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "tokenPulse"
    )

    val myOnlineSeat = remember(onlineRoom, myUid, ludoState.activeSeats) {
        if (onlineRoom == null) 0
        else {
            val idx = onlineRoom.playerIds.indexOf(myUid).coerceAtLeast(0)
            ludoState.activeSeats.getOrElse(idx) { 0 }
        }
    }

    // Attempt automatic recovery of saved online room on open
    LaunchedEffect(Unit) {
        if (onlineRoom == null && vm.gameSessions.loadEngineMode("LUDO") == "ONLINE") {
            vm.recoverOnlineMiniGameRoom("LUDO")
        }
    }

    // Live online heartbeat every 15s
    LaunchedEffect(mode, onlineRoom?.id) {
        while (mode == "ONLINE" && onlineRoom != null) {
            vm.pingMiniGameRoomHeartbeat(onlineRoom.id)
            delay(15_000L)
        }
    }

    // Trigger step-by-step parabolic hop animation whenever a token moves (local OR online!)
    LaunchedEffect(ludoState.turnSeq) {
        val mSeat = ludoState.lastMoveSeat
        val mIdx = ludoState.lastMoveTokenIdx
        val fromPos = ludoState.lastMoveFromPos
        val toPos = ludoState.lastMoveToPos
        if (mSeat in 0..3 && mIdx in 0..3 && fromPos != toPos && toPos >= 0) {
            val path = LudoEngine.computeHopPath(mSeat, mIdx, fromPos, toPos)
            if (path.size >= 2) {
                animTokenSeat = mSeat
                animTokenIdx = mIdx
                for (step in 0 until path.size - 1) {
                    val (sx, sy) = path[step]
                    val (ex, ey) = path[step + 1]
                    vm.gameAudio.playLudoHop()
                    val subFrames = 4
                    for (f in 1..subFrames) {
                        val t = f.toFloat() / subFrames
                        animTokenX = sx + (ex - sx) * t
                        animTokenY = sy + (ey - sy) * t
                        animHopArc = sin(t * PI).toFloat()
                        delay(16L)
                    }
                }
                animHopArc = 0f
                animTokenSeat = -1
                animTokenIdx = -1

                // Play dramatic Capture Starburst if an opponent pawn was captured on this landing!
                if (ludoState.lastCapturedSeat >= 0) {
                    val (cx, cy) = path.last()
                    burstX = cx
                    burstY = cy
                    vm.gameAudio.playLudoCapture()
                    burstAnim.snapTo(0.05f)
                    burstAnim.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
                    burstX = -1f
                }
            }
        }
    }

    // Sync online Firestore room state with monotonic transition check
    LaunchedEffect(onlineRoom?.id, onlineRoom?.stateVersion, onlineRoom?.stateJson, onlineRoom?.status) {
        if (onlineRoom != null) {
            mode = "ONLINE"
            val isFirstSync = syncedRoomId != onlineRoom.id
            val parsed = LudoEngine.fromJson(onlineRoom.stateJson)
            if (parsed != null && parsed != ludoState) {
                if (LudoEngine.shouldAcceptIncomingState(ludoState, parsed, isInitialSync = isFirstSync)) {
                    if (!isFirstSync && parsed.lastRolledDice in 1..6 && parsed.diceValue != null) {
                        tumblingDiceFace = parsed.lastRolledDice
                        diceSpinCounter++
                        vm.gameAudio.playDiceShake()
                    }
                    ludoState = parsed
                    syncedRoomId = onlineRoom.id
                }
            }
        }
    }

    LaunchedEffect(ludoState.winnerSeat) {
        val w = ludoState.winnerSeat
        if (w != null && !recordedMatchEnd) {
            recordedMatchEnd = true
            val mySeat = if (mode == "ONLINE") myOnlineSeat else ludoState.activeSeats.first()
            val won = w == mySeat
            vm.recordMiniGameResult("LUDO", won = won)
            if (mode == "AI") vm.gameSessions.clearEngineState("LUDO")
            if (won) vm.sounds.playWin() else vm.sounds.playLose()
        }
    }

    fun pushLudoState(next: LudoState, allowRematchReset: Boolean = false) {
        if (mode == "ONLINE" && onlineRoom == null) {
            vm.recoverOnlineMiniGameRoom("LUDO", forceServerLookup = true)
            return
        }
        ludoState = next
        val json = LudoEngine.toJson(next)
        if (mode == "ONLINE" && onlineRoom != null) {
            val winUid = next.winnerSeat?.let { wSeat ->
                val seatPos = next.activeSeats.indexOf(wSeat)
                onlineRoom.playerIds.getOrNull(seatPos)
            }
            vm.pushOnlineMiniGameState(
                roomId = onlineRoom.id,
                stateJson = json,
                status = if (next.winnerSeat != null) "FINISHED" else "PLAYING",
                winnerId = winUid,
                allowRematchReset = allowRematchReset
            )
        } else if (mode == "AI") {
            if (next.winnerSeat != null) vm.gameSessions.clearEngineState("LUDO")
            else vm.gameSessions.saveEngineState("LUDO", "AI", json)
        }
    }

    fun performAnimatedDiceRoll(onFinish: (Int) -> Unit) {
        if (isRollingVisual) return
        scope.launch {
            isRollingVisual = true
            diceSpinCounter++
            vm.gameAudio.playDiceShake()
            val realVal = LudoEngine.rollFairDice()
            repeat(6) {
                tumblingDiceFace = Random.nextInt(1, 7)
                delay(48L)
            }
            tumblingDiceFace = realVal
            isRollingVisual = false
            onFinish(realVal)
        }
    }

    // Strategic AI Turn Loop for non-human seats in AI mode
    LaunchedEffect(mode, ludoState.currentTurnPos, ludoState.diceValue, ludoState.winnerSeat, animTokenSeat, isRollingVisual) {
        if (mode == "AI" &&
            ludoState.winnerSeat == null &&
            ludoState.currentSeat != ludoState.activeSeats.first() &&
            animTokenSeat == -1 &&
            !isRollingVisual
        ) {
            delay(460)
            if (ludoState.diceValue == null) {
                performAnimatedDiceRoll { rolled ->
                    pushLudoState(LudoEngine.applyDiceRoll(ludoState, rolled))
                }
            } else {
                val pick = LudoEngine.chooseBestAiToken(ludoState)
                if (pick != null) {
                    LudoEngine.moveToken(ludoState, pick)?.let { next ->
                        pushLudoState(next)
                    }
                } else {
                    val nextTurnPos = (ludoState.currentTurnPos + 1) % ludoState.activeSeats.size.coerceAtLeast(1)
                    pushLudoState(ludoState.copy(currentTurnPos = nextTurnPos, diceValue = null, turnSeq = ludoState.turnSeq + 1))
                }
            }
        }
    }

    val diceRotation by animateFloatAsState(
        targetValue = diceSpinCounter * 360f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "ludoDiceSpin"
    )
    val diceScale by animateFloatAsState(
        targetValue = if (isRollingVisual) 1.18f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 420f),
        label = "ludoDiceScale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0A1024), Color(0xFF131C3A), Color(0xFF090F20))))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (mode == "MENU") {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White) }
                    Column(Modifier.weight(1f)) {
                        Text("اللودو الملكية — LUDO PRO", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = RoyalGold)
                        Text("قفز خطوة بخطوة • نرد 3D عادل (SecureRandom) • مضاد للتلاعب", fontSize = 11.sp, color = Color(0xFF94A3B8))
                    }
                }

                MiniGameConnectionBanner(isOnline = perf.isNetworkOnline, networkType = perf.networkType)

                // Resume saved Ludo match banner
                if (vm.gameSessions.hasActiveSavedMatch("LUDO")) {
                    GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PlayCircle, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("لديك مباراة لودو جارية!", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 14.sp)
                                Text("أكمل السباق من نفس المربع دون خسارة تقدمك", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                            }
                            Button(
                                onClick = {
                                    val m = vm.gameSessions.loadEngineMode("LUDO")
                                    val savedParsed = vm.gameSessions.loadEngineStateJson("LUDO")?.let { LudoEngine.fromJson(it) }
                                    if (savedParsed != null) ludoState = savedParsed
                                    if (m == "ONLINE") {
                                        mode = "ONLINE"
                                        vm.recoverOnlineMiniGameRoom("LUDO", forceServerLookup = true)
                                    } else if (savedParsed != null && savedParsed.winnerSeat == null) {
                                        mode = "AI"
                                    } else {
                                        vm.gameSessions.clearEngineState("LUDO")
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color.Black)
                            ) { Text("استئناف", fontWeight = FontWeight.ExtraBold) }
                        }
                    }
                }

                GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                    Text("عدد اللاعبين", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(2, 3, 4).forEach { cnt ->
                            FilterChip(
                                selected = selectedPlayerCount == cnt,
                                onClick = { selectedPlayerCount = cnt },
                                label = { Text("$cnt لاعبين", fontWeight = FontWeight.Bold) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("مظهر النرد (تجميلي فقط — العشوائية عادلة تماماً)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFCBD5E1))
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(LudoEngine.diceStyles, key = { it.id }) { style ->
                            FilterChip(
                                selected = selectedDiceStyle.id == style.id,
                                onClick = { selectedDiceStyle = style },
                                label = { Text(style.nameAr, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }
                }

                GameCard3D(accent = RoyalPurple, modifier = Modifier.fillMaxWidth()) {
                    GameButton3D(
                        text = "لعب فوري ضد الذكاء الاصطناعي ($selectedPlayerCount لاعبين)",
                        icon = Icons.Default.SmartToy,
                        onClick = {
                            recordedMatchEnd = false
                            val init = LudoEngine.newGame(selectedPlayerCount)
                            ludoState = init
                            vm.gameSessions.saveEngineState("LUDO", "AI", LudoEngine.toJson(init))
                            mode = "AI"
                            vm.sounds.playJoin()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        height = 52.dp
                    )
                    Spacer(Modifier.height(10.dp))
                    GameButton3D(
                        text = if (state.miniGameBusy) "جاري إنشاء الغرفة..." else "إنشاء غرفة أصدقاء خاصة بكود (أونلاين)",
                        icon = Icons.Default.GroupAdd,
                        enabled = !state.miniGameBusy && perf.isNetworkOnline,
                        topColor = Color(0xFF34D399),
                        bottomColor = Color(0xFF059669),
                        lipColor = Color(0xFF065F46),
                        textColor = Color.White,
                        onClick = {
                            recordedMatchEnd = false
                            syncedRoomId = null
                            val init = LudoEngine.newGame(selectedPlayerCount)
                            ludoState = init
                            vm.createOnlineMiniGameRoom("LUDO", "PRIVATE", selectedPlayerCount, LudoEngine.toJson(init))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        height = 50.dp
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            enabled = !state.miniGameBusy && perf.isNetworkOnline,
                            onClick = { showJoinDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("انضمام بكود", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                        OutlinedButton(
                            enabled = !state.miniGameBusy && perf.isNetworkOnline,
                            onClick = {
                                recordedMatchEnd = false
                                syncedRoomId = null
                                val init = LudoEngine.newGame(2)
                                ludoState = init
                                vm.findRandomOnlineMiniGameRoom("LUDO", 2, LudoEngine.toJson(init))
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("منافس عشوائي", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    }
                }
            }
        } else if (mode == "ONLINE" && onlineRoom == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                MiniGameRecoveryOverlay(
                    gameNameAr = "اللودو",
                    status = state.miniGameRecoveryStatus,
                    message = state.miniGameRecoveryMessage,
                    onRetry = { vm.recoverOnlineMiniGameRoom("LUDO", forceServerLookup = true) },
                    onBackToMenu = {
                        vm.clearMiniGameRecoveryStatus()
                        mode = "MENU"
                    }
                )
            }
        } else {
            val mySeat = if (mode == "ONLINE") myOnlineSeat else ludoState.activeSeats.first()
            val waitingOnline = mode == "ONLINE" && (onlineRoom?.playerIds?.size ?: 0) < 2
            val isMyTurn = !waitingOnline && ludoState.winnerSeat == null && ludoState.currentSeat == mySeat && animTokenSeat == -1 && !isRollingVisual
            val movableTokens = remember(ludoState, isMyTurn) {
                val dv = ludoState.diceValue
                if (isMyTurn && dv != null) {
                    LudoEngine.movableTokenIndices(ludoState, mySeat, dv)
                } else emptyList()
            }

            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (mode == "ONLINE") {
                    MiniGameConnectionBanner(isOnline = perf.isNetworkOnline, networkType = perf.networkType)
                }
                // Header: Back (preserves match!), Status, Invite Friend, Room Code, End Match
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            "LUDO PRO • دور ${LudoEngine.seatNameAr(ludoState.currentSeat)}",
                            color = seatColors[ludoState.currentSeat],
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            maxLines = 1
                        )
                        Text(ludoState.lastEventAr, color = Color(0xFFCBD5E1), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (onlineRoom != null) {
                        IconButton(onClick = { showInviteDialog = true }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.PersonAdd, contentDescription = "دعوة صديق", tint = RoyalEmerald, modifier = Modifier.size(20.dp))
                        }
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = RoyalGold.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, RoyalGold),
                            modifier = Modifier.clickable {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cb.setPrimaryClip(ClipData.newPlainText("Ludo Code", onlineRoom.code))
                            }
                        ) {
                            Text(onlineRoom.code, color = RoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                    IconButton(onClick = { showExitConfirm = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "إنهاء", tint = Color(0xFFF87171), modifier = Modifier.size(19.dp))
                    }
                }

                // Active Players Progress Chips with Live Online Presence Dot
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ludoState.activeSeats.forEachIndexed { seatPos, seatId ->
                        val finished = ludoState.tokens[seatId].count { it == LudoEngine.FINISH_POS }
                        val active = ludoState.currentSeat == seatId
                        val uid = onlineRoom?.playerIds?.getOrNull(seatPos)
                        val hb = uid?.let { onlineRoom.lastHeartbeats[it] ?: 0L } ?: 0L
                        val label = if (mode == "ONLINE" && onlineRoom != null) {
                            onlineRoom.playerNames[uid] ?: LudoEngine.seatNameAr(seatId)
                        } else if (seatId == mySeat) myName else "AI ${LudoEngine.seatNameAr(seatId)}"
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = seatColors[seatId].copy(alpha = if (active) 0.28f else 0.12f),
                            border = BorderStroke(if (active) 2.dp else 1.dp, seatColors[seatId]),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(Modifier.padding(horizontal = 5.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    if (mode == "ONLINE" && uid != null) OnlinePresenceDot(hb)
                                    Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("$finished/4", color = RoyalGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Original 15x15 Interactive Canvas Ludo Board (Step-by-step parabolic hopping + Capture starburst!)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF0E172A))
                        .pointerInput(ludoState, isMyTurn, movableTokens) {
                            detectTapGestures { tapOffset ->
                                if (!isMyTurn || movableTokens.isEmpty()) return@detectTapGestures
                                val cell = size.width / 15f
                                var bestIdx: Int? = null
                                var bestDist = cell * 1.45f
                                for (tIdx in movableTokens) {
                                    val (gx, gy) = LudoEngine.tokenBoardCoords(mySeat, tIdx, ludoState.tokens[mySeat][tIdx])
                                    val d = hypot(tapOffset.x - gx * cell, tapOffset.y - gy * cell)
                                    if (d < bestDist) {
                                        bestDist = d
                                        bestIdx = tIdx
                                    }
                                }
                                if (bestIdx != null) {
                                    LudoEngine.moveToken(ludoState, bestIdx)?.let { next ->
                                        pushLudoState(next)
                                    }
                                }
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cell = size.width / 15f
                        drawRect(Color(0xFF131D36))

                        // 4 corner yards
                        val yardSpecs = listOf(
                            Triple(0, 0, seatColors[0]),
                            Triple(9, 0, seatColors[1]),
                            Triple(9, 9, seatColors[2]),
                            Triple(0, 9, seatColors[3])
                        )
                        yardSpecs.forEach { (cx, cy, col) ->
                            drawRoundRect(
                                color = col.copy(alpha = 0.88f),
                                topLeft = Offset(cx * cell + 2f, cy * cell + 2f),
                                size = Size(6 * cell - 4f, 6 * cell - 4f),
                                cornerRadius = CornerRadius(14f, 14f)
                            )
                            drawRoundRect(
                                color = Color(0xFF0B1120),
                                topLeft = Offset((cx + 0.8f) * cell, (cy + 0.8f) * cell),
                                size = Size(4.4f * cell, 4.4f * cell),
                                cornerRadius = CornerRadius(12f, 12f)
                            )
                        }

                        // 52 main path squares + 8 Safe Star highlights
                        LudoEngine.MAIN_PATH_COORDS.forEachIndexed { idx, (c, r) ->
                            val startSeatColor = when (idx) {
                                0 -> seatColors[0]
                                13 -> seatColors[1]
                                26 -> seatColors[2]
                                39 -> seatColors[3]
                                else -> null
                            }
                            val fill = when {
                                startSeatColor != null -> startSeatColor.copy(alpha = 0.72f)
                                idx in LudoEngine.SAFE_TRACK_INDICES -> RoyalGold.copy(alpha = 0.28f)
                                else -> Color(0xFF1E293B)
                            }
                            drawRect(fill, Offset(c * cell + 1f, r * cell + 1f), Size(cell - 2f, cell - 2f))
                            drawRect(Color(0xFF334155), Offset(c * cell + 1f, r * cell + 1f), Size(cell - 2f, cell - 2f), style = Stroke(1f))
                            if (idx in LudoEngine.SAFE_TRACK_INDICES) {
                                val sc = Offset((c + 0.5f) * cell, (r + 0.5f) * cell)
                                drawCircle(RoyalGold, radius = cell * 0.23f, center = sc, style = Stroke(2f))
                                drawCircle(RoyalGold, radius = cell * 0.09f, center = sc)
                            }
                        }

                        // 4 colored 6-step home columns
                        LudoEngine.HOME_COLUMN_COORDS.forEachIndexed { seat, coords ->
                            coords.forEach { (c, r) ->
                                drawRect(seatColors[seat].copy(alpha = 0.65f), Offset(c * cell + 1f, r * cell + 1f), Size(cell - 2f, cell - 2f))
                                drawRect(Color.White.copy(alpha = 0.25f), Offset(c * cell + 1f, r * cell + 1f), Size(cell - 2f, cell - 2f), style = Stroke(1f))
                            }
                        }

                        // 4-triangle Center Crown Finish Zone
                        val center = Offset(7.5f * cell, 7.5f * cell)
                        val tl = Offset(6f * cell, 6f * cell)
                        val tr = Offset(9f * cell, 6f * cell)
                        val br = Offset(9f * cell, 9f * cell)
                        val bl = Offset(6f * cell, 9f * cell)
                        listOf(
                            Triple(tl, bl, seatColors[0]),
                            Triple(tl, tr, seatColors[1]),
                            Triple(tr, br, seatColors[2]),
                            Triple(bl, br, seatColors[3])
                        ).forEach { (p1, p2, col) ->
                            val path = Path().apply {
                                moveTo(center.x, center.y)
                                lineTo(p1.x, p1.y)
                                lineTo(p2.x, p2.y)
                                close()
                            }
                            drawPath(path, col.copy(alpha = 0.85f))
                        }
                        drawCircle(RoyalGold, radius = cell * 0.55f, center = center)
                        drawCircle(Color(0xFF0F172A), radius = cell * 0.34f, center = center)

                        // Yard token sockets
                        LudoEngine.YARD_TOKEN_COORDS.forEachIndexed { seat, list ->
                            list.forEach { (gx, gy) ->
                                drawCircle(seatColors[seat].copy(alpha = 0.32f), radius = cell * 0.44f, center = Offset(gx * cell, gy * cell))
                            }
                        }

                        // Capture Starburst Explosion Ring
                        if (burstX >= 0f && burstY >= 0f) {
                            val bp = burstAnim.value
                            val bCenter = Offset(burstX * cell, burstY * cell)
                            drawCircle(
                                color = RoyalGold.copy(alpha = (1f - bp).coerceIn(0f, 1f)),
                                radius = cell * (0.35f + bp * 1.4f),
                                center = bCenter,
                                style = Stroke(width = 5f * (1f - bp * 0.6f))
                            )
                            drawCircle(
                                color = Color(0xFFF43F5E).copy(alpha = (1f - bp) * 0.7f),
                                radius = cell * (0.2f + bp * 0.9f),
                                center = bCenter
                            )
                        }

                        // Draw all active pawns (non-animating first, then animating pawn on top with parabolic jump arc!)
                        ludoState.activeSeats.forEach { seat ->
                            for (tIdx in 0..3) {
                                if (seat == animTokenSeat && tIdx == animTokenIdx) continue
                                val pos = ludoState.tokens[seat][tIdx]
                                val (gx, gy) = LudoEngine.tokenBoardCoords(seat, tIdx, pos)
                                val jitterX = ((tIdx % 2) - 0.5f) * (if (pos == LudoEngine.HOME_YARD) 0f else cell * 0.14f)
                                val jitterY = ((tIdx / 2) - 0.5f) * (if (pos == LudoEngine.HOME_YARD) 0f else cell * 0.14f)
                                val pt = Offset(gx * cell + jitterX, gy * cell + jitterY)
                                val isSelectable = isMyTurn && seat == mySeat && tIdx in movableTokens
                                drawLudoPawn(pt, cell, seatColors[seat], isSelectable, tokenPulse, hopLift = 0f)
                            }
                        }
                        if (animTokenSeat in 0..3 && animTokenIdx in 0..3) {
                            val pt = Offset(animTokenX * cell, animTokenY * cell)
                            drawLudoPawn(pt, cell, seatColors[animTokenSeat], false, 1f, hopLift = animHopArc * cell * 0.48f)
                        }
                    }
                }

                // Bottom Dice & Quick Token Controls
                val winnerSeat = ludoState.winnerSeat
                if (winnerSeat != null) {
                    GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth().padding(bottom = 52.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                if (winnerSeat == mySeat) "مبارك! أنت بطل اللودو الملكية!"
                                else "فاز ${LudoEngine.seatNameAr(winnerSeat)} بالمباراة!",
                                color = RoyalGold,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            GameButton3D(
                                text = "مباراة جديدة",
                                onClick = {
                                    recordedMatchEnd = false
                                    pushLudoState(LudoEngine.newGame(ludoState.activeSeats.size), allowRematchReset = true)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                height = 44.dp
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF101B34),
                        border = BorderStroke(1.3.dp, if (isMyTurn) RoyalGold else Color.Gray.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 52.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val shownVal = if (isRollingVisual) tumblingDiceFace else (ludoState.diceValue ?: tumblingDiceFace)
                            val isSixRoll = !isRollingVisual && ludoState.diceValue == 6
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .graphicsLayer {
                                        rotationZ = diceRotation
                                        scaleX = diceScale
                                        scaleY = diceScale
                                    }
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(selectedDiceStyle.bgHex))
                                    .clickable(enabled = isMyTurn && ludoState.diceValue == null) {
                                        performAnimatedDiceRoll { rolled ->
                                            pushLudoState(LudoEngine.applyDiceRoll(ludoState, rolled))
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawRoundRect(
                                        color = if (isSixRoll) RoyalGold else Color(selectedDiceStyle.borderHex),
                                        cornerRadius = CornerRadius(14f, 14f),
                                        style = Stroke(width = if (isSixRoll) 6f else 3f)
                                    )
                                    drawDieFace(shownVal, Color(selectedDiceStyle.pipHex))
                                }
                            }

                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (isMyTurn && ludoState.diceValue == null) {
                                    GameButton3D(
                                        text = "ارمِ النرد الآن",
                                        icon = Icons.Default.Casino,
                                        onClick = {
                                            performAnimatedDiceRoll { rolled ->
                                                pushLudoState(LudoEngine.applyDiceRoll(ludoState, rolled))
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        height = 46.dp
                                    )
                                } else if (isMyTurn && movableTokens.isNotEmpty()) {
                                    Text("اختر القطعة المضيئة على اللوحة أو هنا:", fontSize = 11.sp, color = RoyalGold, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        movableTokens.forEach { tIdx ->
                                            Button(
                                                onClick = {
                                                    LudoEngine.moveToken(ludoState, tIdx)?.let { next ->
                                                        pushLudoState(next)
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = seatColors[mySeat]),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text("قطعة ${tIdx + 1}", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                            }
                                        }
                                    }
                                } else {
                                    Text(
                                        if (waitingOnline) "بانتظار انضمام صديقك بكود الغرفة..." else "دور اللاعب ${LudoEngine.seatNameAr(ludoState.currentSeat)}...",
                                        color = Color(0xFF94A3B8),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Floating Non-Blocking In-Match Live Chat Overlay
            val chatMessages = if (mode == "ONLINE") state.miniGameMessages else localChatMessages
            InMatchChatOverlay(
                messages = chatMessages,
                myUserId = myUid.ifBlank { "local_me" },
                language = lang,
                onSendMessage = { txt, rep, stId ->
                    if (mode == "ONLINE" && onlineRoom != null) {
                        vm.sendOnlineMiniGameChat(onlineRoom.id, txt, rep, stId)
                    } else {
                        localChatMessages.add(
                            RoomChatMessage(
                                id = "ludo_loc_${System.currentTimeMillis()}",
                                userId = myUid.ifBlank { "local_me" },
                                displayName = myName,
                                message = txt,
                                replyToId = rep?.id,
                                replyToName = rep?.displayName,
                                replyToText = rep?.message,
                                stickerId = stId
                            )
                        )
                    }
                },
                onToggleReaction = { msgId, field, active ->
                    if (mode == "ONLINE" && onlineRoom != null) {
                        vm.toggleOnlineMiniGameChatReaction(onlineRoom.id, msgId, field, active)
                    }
                },
                bottomPaddingDp = 6
            )
        }
    }

    if (showJoinDialog) {
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            title = { Text("الانضمام لغرفة لودو بكود", fontWeight = FontWeight.ExtraBold) },
            text = {
                OutlinedTextField(
                    value = joinCodeInput,
                    onValueChange = { joinCodeInput = it.uppercase().take(8) },
                    label = { Text("أدخل كود الغرفة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    showJoinDialog = false
                    recordedMatchEnd = false
                    vm.joinOnlineMiniGameRoomByCode(joinCodeInput, "LUDO")
                }) { Text("انضمام") }
            },
            dismissButton = { TextButton(onClick = { showJoinDialog = false }) { Text("إلغاء") } }
        )
    }

    if (showInviteDialog && onlineRoom != null) {
        MiniGameFriendInviteDialog(
            room = onlineRoom,
            state = state,
            vm = vm,
            onDismiss = { showInviteDialog = false }
        )
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            title = { Text("إنهاء مباراة اللودو؟", fontWeight = FontWeight.ExtraBold) },
            text = { Text("للعودة لاحقاً بدون خسارة المباراة اضغط زر الرجوع فقط. هل تريد إنهاء هذه المباراة نهائياً؟") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    onClick = {
                        showExitConfirm = false
                        if (mode == "ONLINE") vm.leaveOnlineMiniGameRoom("LUDO")
                        else vm.gameSessions.clearEngineState("LUDO")
                        mode = "MENU"
                    }
                ) { Text("إنهاء نهائياً", color = Color.White, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showExitConfirm = false }) { Text("البقاء في اللعب") } }
        )
    }
}

private fun DrawScope.drawLudoPawn(
    groundPt: Offset,
    cell: Float,
    color: Color,
    isSelectable: Boolean,
    pulseScale: Float,
    hopLift: Float
) {
    val liftedPt = Offset(groundPt.x, groundPt.y - hopLift)
    val shadowScale = (1f - (hopLift / (cell * 1.4f))).coerceIn(0.55f, 1f)

    if (isSelectable) {
        drawCircle(RoyalGold.copy(alpha = 0.36f), radius = cell * 0.50f * pulseScale, center = groundPt)
        drawCircle(RoyalGold, radius = cell * 0.44f * pulseScale, center = groundPt, style = Stroke(3f))
    }
    // Ground contact shadow (shrinks subtly while pawn hops in the air!)
    drawCircle(
        color = Color.Black.copy(alpha = 0.42f * shadowScale),
        radius = cell * 0.34f * shadowScale,
        center = groundPt + Offset(2f, 3f)
    )
    // Glossy 3D Pawn Body
    val radius = cell * 0.34f * (1f + (hopLift / (cell * 4f)))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.65f), color, color.copy(alpha = 0.78f)),
            center = liftedPt - Offset(radius * 0.3f, radius * 0.3f),
            radius = radius * 1.45f
        ),
        radius = radius,
        center = liftedPt
    )
    drawCircle(Color.White, radius = radius, center = liftedPt, style = Stroke(2.2f))
    drawCircle(Color.White.copy(alpha = 0.88f), radius = radius * 0.34f, center = liftedPt)
}

private fun DrawScope.drawDieFace(value: Int, pipColor: Color) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val dx = size.width * 0.24f
    val dy = size.height * 0.24f
    val r = size.width * 0.095f
    val pts = when (value) {
        1 -> listOf(Offset(cx, cy))
        2 -> listOf(Offset(cx - dx, cy - dy), Offset(cx + dx, cy + dy))
        3 -> listOf(Offset(cx - dx, cy - dy), Offset(cx, cy), Offset(cx + dx, cy + dy))
        4 -> listOf(Offset(cx - dx, cy - dy), Offset(cx + dx, cy - dy), Offset(cx - dx, cy + dy), Offset(cx + dx, cy + dy))
        5 -> listOf(Offset(cx - dx, cy - dy), Offset(cx + dx, cy - dy), Offset(cx, cy), Offset(cx - dx, cy + dy), Offset(cx + dx, cy + dy))
        else -> listOf(
            Offset(cx - dx, cy - dy), Offset(cx + dx, cy - dy),
            Offset(cx - dx, cy), Offset(cx + dx, cy),
            Offset(cx - dx, cy + dy), Offset(cx + dx, cy + dy)
        )
    }
    pts.forEach { drawCircle(pipColor, radius = r, center = it) }
}
