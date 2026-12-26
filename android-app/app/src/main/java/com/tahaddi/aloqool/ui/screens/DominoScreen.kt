package com.tahaddi.aloqool.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.data.local.*
import com.tahaddi.aloqool.data.model.RoomChatMessage
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * Real Playable «DOMINO» v2 (v10.0.0 — Dynamic Serpentine Table + 2P/4P + Draw/Block + Persistence).
 *
 * Key upgrades over v9:
 * - Dynamic Multi-Row Serpentine Auto-Wrapping Canvas Board (`DynamicDominoBoardLayout`):
 *   tiles automatically bend 90° around table corners, auto-fit into any portrait/landscape/tablet screen,
 *   support smooth Pinch-Zoom + Pan + 1-tap Recenter, and NEVER exit the felt bounds or overlap!
 * - Direct interactive glowing Drop Zones right on the Left & Right ends of the chain + smooth landing animation.
 * - Full 2P & 4P (Free-For-All & 2v2 Partners) + Draw & Block rules.
 * - Procedural ivory-on-wood clack SFX (`vm.gameAudio.playDominoClack()`).
 * - Persistent session recovery via `vm.gameSessions` (navigating away NEVER drops the match!) + Friend Invite Dialog.
 */
@Composable
fun DominoScreen(
    state: UiState,
    vm: GameViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lang = state.language
    val myUid = state.user?.id.orEmpty()
    val myName = state.user?.displayName ?: "أنت"
    val onlineRoom = state.activeGameRoom?.takeIf { it.gameType == "DOMINO" }
    val perf by com.tahaddi.aloqool.service.PerformanceMonitor.snapshot.collectAsState()

    // Initial restoration from hardened persistent session vault (never crashes on legacy/corrupt blobs!)
    val initialSavedMode = remember { vm.gameSessions.loadEngineMode("DOMINO") }
    val initialSavedRoomId = remember { vm.gameSessions.loadEngineRoomId("DOMINO") }
    val initialSavedState = remember {
        onlineRoom?.stateJson?.let { DominoEngine.fromJson(it) }
            ?: vm.gameSessions.loadEngineStateJson("DOMINO")?.let { DominoEngine.fromJson(it) }
    }

    var mode by remember {
        mutableStateOf(
            when {
                onlineRoom != null -> "ONLINE"
                initialSavedMode == "ONLINE" && !initialSavedRoomId.isNullOrBlank() -> "ONLINE"
                initialSavedMode == "AI" && initialSavedState != null && initialSavedState.matchWinner == null -> "AI"
                else -> "MENU"
            }
        )
    }
    var dominoState by remember {
        mutableStateOf(initialSavedState ?: DominoEngine.newMatch(targetScore = 100))
    }
    var syncedRoomId by remember { mutableStateOf<String?>(null) }
    var lastSubmittedKey by remember { mutableStateOf("") }

    // Menu configuration options
    var configPlayerMode by remember { mutableStateOf("2P") } // "2P" | "4P_FFA" | "4P_TEAM"
    var configRule by remember { mutableStateOf("DRAW") } // "DRAW" | "BLOCK"
    var configTargetScore by remember { mutableIntStateOf(100) }

    var selectedTileIdx by remember { mutableStateOf<Int?>(null) }
    var joinCodeInput by remember { mutableStateOf("") }
    var showJoinDialog by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var recordedMatchEnd by remember { mutableStateOf(false) }
    val localChatMessages = remember { mutableStateListOf<RoomChatMessage>() }

    // Interactive camera pan/zoom overrides (auto-reset smoothly when user clicks Recenter)
    var userZoom by remember { mutableFloatStateOf(1f) }
    var userPanX by remember { mutableFloatStateOf(0f) }
    var userPanY by remember { mutableFloatStateOf(0f) }

    // Update Global Health context with exact screen & matchId
    LaunchedEffect(mode, onlineRoom?.id) {
        com.tahaddi.aloqool.service.GlobalGameHealthEngine.updateScreenContext(
            screen = "domino",
            gameType = "DOMINO",
            matchId = onlineRoom?.id ?: if (mode == "AI") "local_ai" else ""
        )
    }

    // Smooth glide animation for each newly placed tile
    val landingAnim = remember { Animatable(1f) }
    LaunchedEffect(dominoState.turnSeq, dominoState.board.size) {
        if (dominoState.board.isNotEmpty() && dominoState.lastPlacedIndex >= 0) {
            landingAnim.snapTo(0f)
            landingAnim.animateTo(1f, tween(durationMillis = 240, easing = FastOutSlowInEasing))
        }
    }

    // Pulse animation for active Left/Right drop targets
    val pulseTransition = rememberInfiniteTransition(label = "dropPulse")
    val dropPulse by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "dropPulseVal"
    )

    // Attempt automatic server-first recovery when opening saved ONLINE session
    LaunchedEffect(Unit) {
        if (onlineRoom == null && vm.gameSessions.loadEngineMode("DOMINO") == "ONLINE") {
            vm.recoverOnlineMiniGameRoom("DOMINO")
        }
    }

    // Live online heartbeat while in an online room
    LaunchedEffect(mode, onlineRoom?.id) {
        while (mode == "ONLINE" && onlineRoom != null) {
            vm.pingMiniGameRoomHeartbeat(onlineRoom.id)
            delay(15_000L)
        }
    }

    // Sync Firestore room state into local DominoState with monotonic anti-rollback protection
    val myOnlineSeat = remember(onlineRoom, myUid) {
        if (onlineRoom == null) 0 else onlineRoom.playerIds.indexOf(myUid).coerceAtLeast(0)
    }
    LaunchedEffect(onlineRoom?.id, onlineRoom?.stateVersion, onlineRoom?.stateJson, onlineRoom?.status) {
        if (onlineRoom != null) {
            mode = "ONLINE"
            val isFirstSyncForRoom = syncedRoomId != onlineRoom.id
            val parsed = DominoEngine.fromJson(onlineRoom.stateJson)
            if (parsed != null) {
                if (DominoEngine.shouldAcceptIncomingState(dominoState, parsed, isInitialSync = isFirstSyncForRoom)) {
                    if (!isFirstSyncForRoom && parsed.turnSeq > dominoState.turnSeq && parsed.board.size > dominoState.board.size) {
                        vm.gameAudio.playDominoClack()
                    }
                    dominoState = parsed
                    syncedRoomId = onlineRoom.id
                    lastSubmittedKey = ""
                }
            } else if (onlineRoom.stateJson.isNotBlank()) {
                com.tahaddi.aloqool.service.GlobalGameHealthEngine.recordEngineError(
                    gameType = "DOMINO",
                    matchId = onlineRoom.id,
                    reason = "تعذّر قراءة حالة طاولة الدومنة الواردة من السيرفر",
                    recoveryAction = "الاحتفاظ بآخر حالة صالحة على الطاولة ومنع الخروج المفاجئ"
                )
            }
        }
    }

    // Record XP & Domino Leaderboard once per finished match
    LaunchedEffect(dominoState.matchWinner) {
        val mw = dominoState.matchWinner
        if (mw != null && !recordedMatchEnd) {
            recordedMatchEnd = true
            val mySeat = if (mode == "ONLINE") myOnlineSeat else 0
            val won = DominoEngine.isSameTeam(mw, mySeat, dominoState)
            vm.recordMiniGameResult("DOMINO", won = won)
            if (mode == "AI") vm.gameSessions.clearEngineState("DOMINO")
            if (won) vm.sounds.playWin() else vm.sounds.playLose()
        }
    }

    // Strategic AI Turn loop with Anti-Freeze Stall Recovery (handles ALL AI seats in 2P & 4P!)
    LaunchedEffect(mode, dominoState.currentPlayer, dominoState.turnSeq, dominoState.roundWinner) {
        if (mode == "AI" && dominoState.roundWinner == null && dominoState.matchWinner == null && dominoState.currentPlayer != 0) {
            delay(620)
            val prevBoardSize = dominoState.board.size
            val prevYardSize = dominoState.boneyard.size
            val next = runCatching { DominoEngine.takeAiStep(dominoState, dominoState.currentPlayer) }.getOrElse { err ->
                com.tahaddi.aloqool.service.GlobalGameHealthEngine.recordEngineError(
                    gameType = "DOMINO",
                    matchId = "local_ai",
                    reason = "خطأ في دور الذكاء الاصطناعي في الدومنة",
                    throwable = err,
                    recoveryAction = "تمرير الدور تلقائياً لمنع تجمّد الطاولة"
                )
                DominoEngine.passTurn(dominoState, dominoState.currentPlayer) ?: dominoState
            }
            if (next != dominoState) {
                when {
                    next.board.size > prevBoardSize -> vm.gameAudio.playDominoClack()
                    next.boneyard.size < prevYardSize -> vm.gameAudio.playDominoDraw()
                    else -> vm.sounds.playTick()
                }
                dominoState = next
                if (next.matchWinner != null) vm.gameSessions.clearEngineState("DOMINO")
                else vm.gameSessions.saveEngineState("DOMINO", "AI", DominoEngine.toJson(next))
            } else {
                // Stall safeguard: never leave AI frozen on its turn
                val forced = DominoEngine.passTurn(dominoState, dominoState.currentPlayer)
                if (forced != null) {
                    dominoState = forced
                    vm.gameSessions.saveEngineState("DOMINO", "AI", DominoEngine.toJson(forced))
                }
            }
        }
    }

    fun applyMyMove(next: DominoState, isDraw: Boolean = false, allowRematchReset: Boolean = false) {
        val moveKey = "${next.roundNumber}:${next.turnSeq}:${next.turnHash}:$allowRematchReset"
        if (moveKey == lastSubmittedKey && !allowRematchReset) return
        if (mode == "ONLINE" && onlineRoom == null) {
            com.tahaddi.aloqool.service.GlobalGameHealthEngine.recordSyncConflict(
                gameType = "DOMINO",
                matchId = "",
                reason = "محاولة تنفيذ حركة قبل اكتمال استعادة الغرفة الأونلاين",
                recoveryAction = "حماية جلسة الأونلاين من التحول إلى AI وإعادة طلب المزامنة"
            )
            vm.recoverOnlineMiniGameRoom("DOMINO", forceServerLookup = true)
            return
        }
        lastSubmittedKey = moveKey
        if (isDraw) vm.gameAudio.playDominoDraw() else vm.gameAudio.playDominoClack()
        selectedTileIdx = null
        dominoState = next
        val json = DominoEngine.toJson(next)
        if (mode == "ONLINE" && onlineRoom != null) {
            val winnerUid = next.matchWinner?.let { idx -> onlineRoom.playerIds.getOrNull(idx) }
            vm.pushOnlineMiniGameState(
                roomId = onlineRoom.id,
                stateJson = json,
                status = if (next.matchWinner != null) "FINISHED" else "PLAYING",
                winnerId = winnerUid,
                allowRematchReset = allowRematchReset
            )
        } else if (mode == "AI") {
            if (next.matchWinner != null) vm.gameSessions.clearEngineState("DOMINO")
            else vm.gameSessions.saveEngineState("DOMINO", "AI", json)
        }
    }

    fun buildConfiguredMatch(): DominoState {
        val pCount = if (configPlayerMode == "2P") 2 else 4
        val partners = configPlayerMode == "4P_TEAM"
        return DominoEngine.newMatch(
            targetScore = configTargetScore,
            playerCount = pCount,
            partnersMode = partners,
            gameRule = configRule
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF07131E), Color(0xFF0A241B), Color(0xFF061118))))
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
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("الدومنة الملكية — DOMINO PRO", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = RoyalGold)
                        Text("طاولة ديناميكية ذكية • 2 أو 4 لاعبين • سحب أو مغلقة • حفظ تلقائي", fontSize = 11.sp, color = Color(0xFF94A3B8))
                    }
                }

                MiniGameConnectionBanner(isOnline = perf.isNetworkOnline, networkType = perf.networkType)

                // Resume saved match banner if a valid non-finished match exists
                if (vm.gameSessions.hasActiveSavedMatch("DOMINO")) {
                    GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PlayCircle, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("لديك مباراة دومنة محفوظة!", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 14.sp)
                                Text("أكمل من نفس اللحظة دون فقدان أي قطعة أو نقطة", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                            }
                            Button(
                                onClick = {
                                    val m = vm.gameSessions.loadEngineMode("DOMINO")
                                    val savedParsed = vm.gameSessions.loadEngineStateJson("DOMINO")?.let { DominoEngine.fromJson(it) }
                                    if (savedParsed != null) dominoState = savedParsed
                                    if (m == "ONLINE") {
                                        mode = "ONLINE"
                                        vm.recoverOnlineMiniGameRoom("DOMINO", forceServerLookup = true)
                                    } else if (savedParsed != null && savedParsed.matchWinner == null) {
                                        mode = "AI"
                                    } else {
                                        vm.gameSessions.clearEngineState("DOMINO")
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color.Black)
                            ) { Text("استئناف", fontWeight = FontWeight.ExtraBold) }
                        }
                    }
                }

                // Configuration Card
                GameCard3D(accent = Color(0xFF38BDF8), modifier = Modifier.fillMaxWidth()) {
                    Text("إعدادات المباراة", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RoyalGold)
                    Spacer(Modifier.height(8.dp))
                    Text("عدد اللاعبين:", fontSize = 12.sp, color = Color(0xFFCBD5E1), fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("2P" to "لاعبان (1v1)", "4P_FFA" to "4 فردي", "4P_TEAM" to "4 فرق (2v2)").forEach { (k, label) ->
                            val sel = configPlayerMode == k
                            FilterChip(
                                selected = sel,
                                onClick = {
                                    configPlayerMode = k
                                    if (k != "2P") configRule = "BLOCK"
                                },
                                label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("نظام القواعد:", fontSize = 12.sp, color = Color(0xFFCBD5E1), fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("DRAW" to "سحب من السوق (Draw)", "BLOCK" to "مغلقة (Block)").forEach { (k, label) ->
                            FilterChip(
                                selected = configRule == k,
                                onClick = { configRule = k },
                                label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("نقاط الفوز بالمباراة:", fontSize = 12.sp, color = Color(0xFFCBD5E1), fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(50, 100, 150).forEach { pts ->
                            FilterChip(
                                selected = configTargetScore == pts,
                                onClick = { configTargetScore = pts },
                                label = { Text("$pts نقطة", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Launch Actions Card
                GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                    Text("ابدأ اللعب الآن", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RoyalGold)
                    Spacer(Modifier.height(10.dp))
                    GameButton3D(
                        text = "لعب فوري ضد الذكاء الاصطناعي (AI)",
                        icon = Icons.Default.SmartToy,
                        onClick = {
                            recordedMatchEnd = false
                            lastSubmittedKey = ""
                            val init = buildConfiguredMatch()
                            dominoState = init
                            selectedTileIdx = null
                            userZoom = 1f; userPanX = 0f; userPanY = 0f
                            vm.gameSessions.saveEngineState("DOMINO", "AI", DominoEngine.toJson(init))
                            mode = "AI"
                            vm.sounds.playJoin()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        height = 52.dp
                    )
                    Spacer(Modifier.height(10.dp))
                    GameButton3D(
                        text = if (state.miniGameBusy) "جاري إنشاء الغرفة..." else "إنشاء غرفة خاصة مع أصدقاء (أونلاين)",
                        icon = Icons.Default.GroupAdd,
                        enabled = !state.miniGameBusy && perf.isNetworkOnline,
                        topColor = Color(0xFF34D399),
                        bottomColor = Color(0xFF059669),
                        lipColor = Color(0xFF065F46),
                        textColor = Color.White,
                        onClick = {
                            recordedMatchEnd = false
                            lastSubmittedKey = ""
                            syncedRoomId = null
                            val init = buildConfiguredMatch()
                            dominoState = init
                            userZoom = 1f; userPanX = 0f; userPanY = 0f
                            vm.createOnlineMiniGameRoom("DOMINO", "PRIVATE", init.playerCount, DominoEngine.toJson(init))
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
                        ) {
                            Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("انضمام بكود", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            enabled = !state.miniGameBusy && perf.isNetworkOnline,
                            onClick = {
                                recordedMatchEnd = false
                                lastSubmittedKey = ""
                                syncedRoomId = null
                                val init = buildConfiguredMatch()
                                dominoState = init
                                userZoom = 1f; userPanX = 0f; userPanY = 0f
                                vm.findRandomOnlineMiniGameRoom("DOMINO", init.playerCount, DominoEngine.toJson(init))
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("منافس عشوائي", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        } else if (mode == "ONLINE" && onlineRoom == null) {
            // Safe Online Recovery Screen (NEVER freezes on null room or overwrites with AI!)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                MiniGameRecoveryOverlay(
                    gameNameAr = "الدومنة",
                    status = state.miniGameRecoveryStatus,
                    message = state.miniGameRecoveryMessage,
                    onRetry = { vm.recoverOnlineMiniGameRoom("DOMINO", forceServerLookup = true) },
                    onBackToMenu = {
                        vm.clearMiniGameRecoveryStatus()
                        mode = "MENU"
                    }
                )
            }
        } else {
            val mySeat = if (mode == "ONLINE") myOnlineSeat else 0
            val pCount = dominoState.hands.size.coerceAtLeast(2)
            val myHand = dominoState.hands.getOrElse(mySeat) { emptyList() }
            val waitingOnlineGuest = mode == "ONLINE" && (onlineRoom?.playerIds?.size ?: 0) < dominoState.playerCount
            val isMyTurn = !waitingOnlineGuest && dominoState.roundWinner == null && dominoState.matchWinner == null && dominoState.currentPlayer == mySeat
            val myLegalMoves = remember(dominoState, mySeat) { DominoEngine.legalMoves(dominoState, mySeat) }
            val playableIndices = remember(myLegalMoves) { myLegalMoves.map { it.tileIndex }.toSet() }
            val selIdx = selectedTileIdx?.takeIf { it in myHand.indices }
            val selTile = selIdx?.let { myHand[it] }
            val canPlaceSelLeft = isMyTurn && selTile != null && DominoEngine.canPlaceOnEnd(dominoState, selTile, DominoEnd.LEFT)
            val canPlaceSelRight = isMyTurn && selTile != null && DominoEngine.canPlaceOnEnd(dominoState, selTile, DominoEnd.RIGHT)

            fun seatDisplayName(seat: Int): String {
                if (seat == mySeat) return myName
                if (mode == "ONLINE" && onlineRoom != null) {
                    val uid = onlineRoom.playerIds.getOrNull(seat)
                    if (uid != null) return onlineRoom.playerNames[uid] ?: "منافس"
                    return "بانتظار لاعب..."
                }
                return DominoEngine.seatLabel(seat, pCount, dominoState.partnersMode)
            }

            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (mode == "ONLINE") {
                    MiniGameConnectionBanner(isOnline = perf.isNetworkOnline, networkType = perf.networkType)
                }
                // Top Bar: Back (keeps match alive!), Title, Invite Friend, Copy Code, End Match
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        val tag = if (dominoState.partnersMode) "فرق 2v2" else "${pCount}P"
                        Text(
                            "DOMINO $tag • جولة ${dominoState.roundNumber}",
                            color = RoyalGold,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            maxLines = 1
                        )
                        Text(dominoState.lastActionAr, color = Color(0xFFCBD5E1), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                cb.setPrimaryClip(ClipData.newPlainText("Domino Code", onlineRoom.code))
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

                // Multi-Player Scoreboard Strip (handles BOTH 2P & 4P cleanly without crowding!)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0E1D2F),
                    border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Show every seat compactly
                        for (seat in 0 until pCount) {
                            val active = dominoState.currentPlayer == seat && dominoState.roundWinner == null
                            val uid = onlineRoom?.playerIds?.getOrNull(seat)
                            val hb = uid?.let { onlineRoom.lastHeartbeats[it] ?: 0L } ?: 0L
                            val isPartner = dominoState.partnersMode && seat != mySeat && DominoEngine.isSameTeam(seat, mySeat, dominoState)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (active) RoyalGold.copy(alpha = 0.16f) else Color.Transparent)
                                    .border(
                                        width = if (active) 1.dp else 0.dp,
                                        color = if (active) RoyalGold else Color.Transparent,
                                        shape = RoundedCornerShape(9.dp)
                                    )
                                    .padding(horizontal = 5.dp, vertical = 3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    if (mode == "ONLINE" && uid != null) OnlinePresenceDot(hb)
                                    Text(
                                        seatDisplayName(seat),
                                        color = if (active) RoyalGold else if (isPartner) RoyalEmerald else Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    "${dominoState.scores.getOrElse(seat) { 0 }}ن • ${dominoState.hands.getOrElse(seat) { emptyList() }.size}ق",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (dominoState.gameRule == "DRAW") {
                            Surface(shape = RoundedCornerShape(8.dp), color = RoyalGold.copy(alpha = 0.18f)) {
                                Column(
                                    Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("السوق", color = Color(0xFFCBD5E1), fontSize = 8.sp)
                                    Text("${dominoState.boneyard.size}", color = RoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                if (waitingOnlineGuest && onlineRoom != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RoyalGold.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, RoyalGold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "بانتظار انضمام اللاعبين (${onlineRoom.playerIds.size}/${dominoState.playerCount}) — الكود: ${onlineRoom.code}",
                                color = RoyalGold,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { showInviteDialog = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                Text("دعوة صديق", color = RoyalEmerald, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            }
                        }
                    }
                }

                // DYNAMIC SERPENTINE AUTO-FIT DOMINO TABLE CANVAS (Zero Overflow • Zero Overlap • Pinch-Zoom & Pan!)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.radialGradient(listOf(Color(0xFF106546), Color(0xFF0A432E), Color(0xFF052419))))
                        .border(5.dp, Brush.linearGradient(listOf(Color(0xFF8B5232), Color(0xFF4F2B18), Color(0xFF7A4426))), RoundedCornerShape(22.dp))
                ) {
                    val density = LocalDensity.current
                    val vpW = with(density) { maxWidth.toPx() }.coerceAtLeast(120f)
                    val vpH = with(density) { maxHeight.toPx() }.coerceAtLeast(120f)
                    val showTargets = isMyTurn && selTile != null && (canPlaceSelLeft || canPlaceSelRight)

                    val layoutResult = remember(dominoState.board, dominoState.leftEnd, dominoState.rightEnd, vpW, vpH, showTargets) {
                        DynamicDominoBoardLayout.layout(
                            board = dominoState.board,
                            leftEnd = dominoState.leftEnd,
                            rightEnd = dominoState.rightEnd,
                            viewportWidth = vpW,
                            viewportHeight = vpH,
                            padding = 24f,
                            includeDropTargets = showTargets
                        )
                    }

                    // Smoothly animate auto-fit camera scale & center as chain grows
                    val animScale by animateFloatAsState(layoutResult.camera.scale, tween(280), label = "camScale")
                    val animCenterX by animateFloatAsState(layoutResult.camera.worldCenterX, tween(280), label = "camCx")
                    val animCenterY by animateFloatAsState(layoutResult.camera.worldCenterY, tween(280), label = "camCy")
                    val effectiveCamera = layoutResult.camera.copy(
                        scale = animScale,
                        worldCenterX = animCenterX,
                        worldCenterY = animCenterY
                    )

                    if (dominoState.board.isEmpty()) {
                        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.GridView, contentDescription = null, tint = RoyalGold.copy(alpha = 0.85f), modifier = Modifier.size(38.dp))
                            Spacer(Modifier.height(6.dp))
                            Text("طاولة الدومنة جاهزة", color = RoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                            Text("اختر قطعة من يدك لافتتاح الجولة", color = Color(0xFFD1FAE5), fontSize = 12.sp)
                        }
                    } else {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        userZoom = (userZoom * zoom).coerceIn(0.65f, 2.4f)
                                        userPanX = (userPanX + pan.x).coerceIn(-vpW * 0.65f, vpW * 0.65f)
                                        userPanY = (userPanY + pan.y).coerceIn(-vpH * 0.65f, vpH * 0.65f)
                                    }
                                }
                                .pointerInput(dominoState.turnSeq, selectedTileIdx, effectiveCamera, userZoom, userPanX, userPanY) {
                                    detectTapGestures { tap ->
                                        val sIdx = selectedTileIdx ?: return@detectTapGestures
                                        if (!isMyTurn || sIdx !in myHand.indices) return@detectTapGestures
                                        val (wx, wy) = DynamicDominoBoardLayout.screenToWorld(
                                            tap.x, tap.y, effectiveCamera, vpW, vpH, userZoom, userPanX, userPanY
                                        )
                                        val lDrop = layoutResult.leftDropTarget
                                        val rDrop = layoutResult.rightDropTarget
                                        val hitL = canPlaceSelLeft && lDrop != null &&
                                            abs(wx - lDrop.cx) <= lDrop.width * 0.85f && abs(wy - lDrop.cy) <= lDrop.height * 0.95f
                                        val hitR = canPlaceSelRight && rDrop != null &&
                                            abs(wx - rDrop.cx) <= rDrop.width * 0.85f && abs(wy - rDrop.cy) <= rDrop.height * 0.95f
                                        when {
                                            hitL -> DominoEngine.playTile(dominoState, mySeat, sIdx, DominoEnd.LEFT)?.let { applyMyMove(it) }
                                            hitR -> DominoEngine.playTile(dominoState, mySeat, sIdx, DominoEnd.RIGHT)?.let { applyMyMove(it) }
                                        }
                                    }
                                }
                        ) {
                            // Subtle inlaid gold felt border
                            drawRoundRect(
                                color = RoyalGold.copy(alpha = 0.14f),
                                topLeft = Offset(12f, 12f),
                                size = Size(size.width - 24f, size.height - 24f),
                                cornerRadius = CornerRadius(24f, 24f),
                                style = Stroke(width = 1.5f)
                            )

                            val totalScale = effectiveCamera.scale * userZoom

                            // Draw every serpentine-placed domino tile
                            layoutResult.placements.forEach { p ->
                                val isNewest = p.boardIndex == dominoState.lastPlacedIndex
                                val animProg = if (isNewest) landingAnim.value else 1f
                                val slideOffsetY = if (isNewest) (1f - animProg) * 90f else 0f
                                val (sx, sy) = DynamicDominoBoardLayout.worldToScreen(
                                    p.cx, p.cy, effectiveCamera, size.width, size.height, userZoom, userPanX, userPanY
                                )
                                val wPx = p.width * totalScale
                                val hPx = p.height * totalScale
                                drawBoardDominoTile(
                                    firstPip = p.firstPip,
                                    secondPip = p.secondPip,
                                    horizontal = p.isHorizontal,
                                    topLeft = Offset(sx - wPx / 2f, sy - hPx / 2f + slideOffsetY),
                                    tileSize = Size(wPx, hPx),
                                    highlight = isNewest && animProg < 0.98f
                                )
                            }

                            // Draw interactive glowing Left / Right drop targets right on the serpentine ends!
                            if (canPlaceSelLeft && layoutResult.leftDropTarget != null) {
                                drawDropZone(layoutResult.leftDropTarget, effectiveCamera, userZoom, userPanX, userPanY, RoyalGold, dropPulse)
                            }
                            if (canPlaceSelRight && layoutResult.rightDropTarget != null) {
                                drawDropZone(layoutResult.rightDropTarget, effectiveCamera, userZoom, userPanX, userPanY, RoyalEmerald, dropPulse)
                            }
                        }

                        // Compact Top Corner End Badges + Recenter Camera Button
                        Row(
                            Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = 0.5f)) {
                                Text("يسار: ${dominoState.leftEnd}", color = RoyalGold, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                            if (abs(userZoom - 1f) > 0.05f || abs(userPanX) > 6f || abs(userPanY) > 6f) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = RoyalGold.copy(alpha = 0.85f),
                                    modifier = Modifier.clickable { userZoom = 1f; userPanX = 0f; userPanY = 0f }
                                ) {
                                    Text("توسيط الطاولة", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                }
                            } else {
                                Surface(shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = 0.35f)) {
                                    Text("${dominoState.board.size} قطعة", color = Color(0xFFD1FAE5), fontSize = 10.sp, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                                }
                            }
                            Surface(shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = 0.5f)) {
                                Text("يمين: ${dominoState.rightEnd}", color = RoyalEmerald, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                        }

                        // Quick Left/Right End Action Pills when a tile fits BOTH ends (in addition to direct board tap!)
                        if (isMyTurn && selIdx != null && (canPlaceSelLeft || canPlaceSelRight)) {
                            Row(
                                Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (canPlaceSelLeft) {
                                    Button(
                                        onClick = { DominoEngine.playTile(dominoState, mySeat, selIdx, DominoEnd.LEFT)?.let { applyMyMove(it) } },
                                        colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color.Black),
                                        modifier = Modifier.weight(1f).height(38.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) { Text("ضع على اليسار (${dominoState.leftEnd})", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp) }
                                }
                                if (canPlaceSelRight) {
                                    Button(
                                        onClick = { DominoEngine.playTile(dominoState, mySeat, selIdx, DominoEnd.RIGHT)?.let { applyMyMove(it) } },
                                        colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald, contentColor = Color.White),
                                        modifier = Modifier.weight(1f).height(38.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) { Text("ضع على اليمين (${dominoState.rightEnd})", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp) }
                                }
                            }
                        }
                    }
                }

                // Round / Match Finished Banner
                val rw = dominoState.roundWinner
                if (rw != null) {
                    val mw = dominoState.matchWinner
                    GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                when {
                                    mw != null && DominoEngine.isSameTeam(mw, mySeat, dominoState) -> "ألف مبروك! فزت بمباراة الدومنة!"
                                    mw != null -> "انتهت المباراة لصالح ${seatDisplayName(mw)}"
                                    rw == -1 -> "تعادل في قفل الطاولة — إعادة الجولة"
                                    DominoEngine.isSameTeam(rw, mySeat, dominoState) -> "فزت بهذه الجولة!"
                                    else -> "فاز ${seatDisplayName(rw)} بهذه الجولة"
                                },
                                color = RoyalGold,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            GameButton3D(
                                text = if (mw != null) "مباراة جديدة" else "الجولة التالية",
                                onClick = {
                                    userZoom = 1f; userPanX = 0f; userPanY = 0f
                                    if (mw != null) {
                                        recordedMatchEnd = false
                                        applyMyMove(
                                            next = DominoEngine.newMatch(
                                                targetScore = dominoState.targetScore,
                                                playerCount = dominoState.playerCount,
                                                partnersMode = dominoState.partnersMode,
                                                gameRule = dominoState.gameRule
                                            ),
                                            allowRematchReset = true
                                        )
                                    } else {
                                        applyMyMove(
                                            next = DominoEngine.dealRound(
                                                scores = dominoState.scores,
                                                roundNumber = dominoState.roundNumber + 1,
                                                targetScore = dominoState.targetScore,
                                                playerCount = dominoState.playerCount,
                                                partnersMode = dominoState.partnersMode,
                                                gameRule = dominoState.gameRule
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                height = 44.dp
                            )
                        }
                    }
                }

                // Draw / Pass Action Bar when player has no legal move
                if (isMyTurn && myLegalMoves.isEmpty()) {
                    if (dominoState.gameRule == "DRAW" && dominoState.boneyard.isNotEmpty()) {
                        GameButton3D(
                            text = "سحب قطعة من السوق (${dominoState.boneyard.size})",
                            icon = Icons.Default.AddBox,
                            onClick = { DominoEngine.drawFromBoneyard(dominoState, mySeat)?.let { applyMyMove(it, isDraw = true) } },
                            modifier = Modifier.fillMaxWidth(),
                            height = 44.dp
                        )
                    } else {
                        GameButton3D(
                            text = "تمرير الدور (لا توجد قطعة مطابقة)",
                            icon = Icons.Default.SkipNext,
                            topColor = Color(0xFFF87171),
                            bottomColor = Color(0xFFDC2626),
                            lipColor = Color(0xFF7F1D1D),
                            textColor = Color.White,
                            onClick = { DominoEngine.passTurn(dominoState, mySeat)?.let { applyMyMove(it, isDraw = true) } },
                            modifier = Modifier.fillMaxWidth(),
                            height = 44.dp
                        )
                    }
                }

                // Player Hand Tiles Tray
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0C1526),
                    border = BorderStroke(1.3.dp, if (isMyTurn) RoyalGold else Color.Gray.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 52.dp)
                ) {
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(
                            if (isMyTurn) "قطعك (${myHand.size}) — اضغط على قطعة مضيئة لوضعها على الطاولة" else "قطعك (${myHand.size}) — بانتظار دورك...",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isMyTurn) RoyalGold else Color(0xFF94A3B8)
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            myHand.forEachIndexed { idx, tile ->
                                val playable = isMyTurn && idx in playableIndices
                                val isSelected = selectedTileIdx == idx
                                Box(
                                    modifier = Modifier
                                        .offset(y = if (isSelected) (-6).dp else 0.dp)
                                        .clickable(enabled = playable) {
                                            val canL = DominoEngine.canPlaceOnEnd(dominoState, tile, DominoEnd.LEFT)
                                            val canR = DominoEngine.canPlaceOnEnd(dominoState, tile, DominoEnd.RIGHT)
                                            if (dominoState.board.isEmpty() || (canL && !canR)) {
                                                DominoEngine.playTile(dominoState, mySeat, idx, if (canL) DominoEnd.LEFT else DominoEnd.RIGHT)?.let { applyMyMove(it) }
                                            } else if (canR && !canL) {
                                                DominoEngine.playTile(dominoState, mySeat, idx, DominoEnd.RIGHT)?.let { applyMyMove(it) }
                                            } else {
                                                selectedTileIdx = if (isSelected) null else idx
                                            }
                                        }
                                ) {
                                    DominoHandTileGraphic(
                                        tile = tile,
                                        highlight = playable || isSelected,
                                        selected = isSelected,
                                        modifier = Modifier.size(44.dp, 80.dp)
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
                                id = "loc_${System.currentTimeMillis()}",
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
            title = { Text("الانضمام لغرفة دومنة بكود", fontWeight = FontWeight.ExtraBold) },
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
                    vm.joinOnlineMiniGameRoomByCode(joinCodeInput, "DOMINO")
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
            title = { Text("إنهاء مباراة الدومنة؟", fontWeight = FontWeight.ExtraBold) },
            text = { Text("إذا أردت العودة لاحقاً دون إنهاء المباراة استخدم زر الرجوع فقط. هل تريد إنهاء المباراة الحالية نهائياً؟") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    onClick = {
                        showExitConfirm = false
                        if (mode == "ONLINE") vm.leaveOnlineMiniGameRoom("DOMINO")
                        else vm.gameSessions.clearEngineState("DOMINO")
                        mode = "MENU"
                    }
                ) { Text("إنهاء نهائياً", color = Color.White, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showExitConfirm = false }) { Text("البقاء في اللعب") } }
        )
    }
}

private fun DrawScope.drawDropZone(
    target: BoardDropTarget,
    camera: AutoFitCamera,
    userZoom: Float,
    userPanX: Float,
    userPanY: Float,
    accent: Color,
    pulseAlpha: Float
) {
    val totalScale = camera.scale * userZoom
    val (sx, sy) = DynamicDominoBoardLayout.worldToScreen(
        target.cx, target.cy, camera, size.width, size.height, userZoom, userPanX, userPanY
    )
    val w = target.width * totalScale
    val h = target.height * totalScale
    val tl = Offset(sx - w / 2f, sy - h / 2f)
    val cr = CornerRadius(10f * totalScale.coerceAtLeast(0.5f), 10f * totalScale.coerceAtLeast(0.5f))

    drawRoundRect(
        color = accent.copy(alpha = 0.24f * pulseAlpha),
        topLeft = tl,
        size = Size(w, h),
        cornerRadius = cr
    )
    drawRoundRect(
        color = accent.copy(alpha = 0.92f * pulseAlpha),
        topLeft = tl,
        size = Size(w, h),
        cornerRadius = cr,
        style = Stroke(width = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f))
    )
    drawContext.canvas.nativeCanvas.apply {
        val paint = android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = (minOf(w, h) * 0.56f).coerceIn(14f, 34f)
            isFakeBoldText = true
            isAntiAlias = true
        }
        drawText("${target.neededValue}", sx, sy - (paint.descent() + paint.ascent()) / 2f, paint)
    }
}

private fun DrawScope.drawBoardDominoTile(
    firstPip: Int,
    secondPip: Int,
    horizontal: Boolean,
    topLeft: Offset,
    tileSize: Size,
    highlight: Boolean
) {
    val cr = CornerRadius((minOf(tileSize.width, tileSize.height) * 0.18f).coerceAtLeast(4f))
    val shadowOffset = (minOf(tileSize.width, tileSize.height) * 0.08f).coerceAtLeast(2f)

    // Realistic tabletop drop shadow
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.42f),
        topLeft = Offset(topLeft.x + shadowOffset, topLeft.y + shadowOffset * 1.25f),
        size = tileSize,
        cornerRadius = cr
    )
    // 3D Ivory Tile Base
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFFFFFEF9), Color(0xFFF3ECDD), Color(0xFFE5DAC4)),
            startY = topLeft.y,
            endY = topLeft.y + tileSize.height
        ),
        topLeft = topLeft,
        size = tileSize,
        cornerRadius = cr
    )
    // Crisp Bevel Rim
    drawRoundRect(
        color = if (highlight) RoyalGold else Color(0xFFBBA989),
        topLeft = topLeft,
        size = tileSize,
        cornerRadius = cr,
        style = Stroke(width = if (highlight) 3.5f else 1.5f)
    )
    // Divider line + tiny brass spinner pin
    if (horizontal) {
        val midX = topLeft.x + tileSize.width / 2f
        val pad = tileSize.height * 0.14f
        drawLine(Color(0xFF8C7A5B), Offset(midX, topLeft.y + pad), Offset(midX, topLeft.y + tileSize.height - pad), strokeWidth = 1.8f)
        drawCircle(Color(0xFFC5A059), radius = (tileSize.height * 0.06f).coerceAtLeast(1.5f), center = Offset(midX, topLeft.y + tileSize.height / 2f))
        drawPipsAt(firstPip, topLeft, Size(tileSize.width / 2f, tileSize.height))
        drawPipsAt(secondPip, Offset(midX, topLeft.y), Size(tileSize.width / 2f, tileSize.height))
    } else {
        val midY = topLeft.y + tileSize.height / 2f
        val pad = tileSize.width * 0.14f
        drawLine(Color(0xFF8C7A5B), Offset(topLeft.x + pad, midY), Offset(topLeft.x + tileSize.width - pad, midY), strokeWidth = 1.8f)
        drawCircle(Color(0xFFC5A059), radius = (tileSize.width * 0.06f).coerceAtLeast(1.5f), center = Offset(topLeft.x + tileSize.width / 2f, midY))
        drawPipsAt(firstPip, topLeft, Size(tileSize.width, tileSize.height / 2f))
        drawPipsAt(secondPip, Offset(topLeft.x, midY), Size(tileSize.width, tileSize.height / 2f))
    }
}

@Composable
private fun DominoHandTileGraphic(
    tile: DominoTile,
    highlight: Boolean,
    selected: Boolean = false,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        selected -> RoyalEmerald
        highlight -> RoyalGold
        else -> Color(0xFF94A3B8)
    }
    Canvas(modifier = modifier) {
        val r = CornerRadius(12f, 12f)
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.38f),
            topLeft = Offset(3f, 4f),
            size = size,
            cornerRadius = r
        )
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFFFFEF8), Color(0xFFF0E8D5))),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = r
        )
        drawRoundRect(
            color = borderColor,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = r,
            style = Stroke(width = if (highlight || selected) 4.5f else 1.8f)
        )
        val midY = size.height / 2f
        drawLine(Color(0xFF8C7A5B), Offset(7f, midY), Offset(size.width - 7f, midY), strokeWidth = 2.2f)
        drawCircle(Color(0xFFC5A059), radius = 2.4f, center = Offset(size.width / 2f, midY))
        drawPipsAt(tile.left, Offset.Zero, Size(size.width, midY))
        drawPipsAt(tile.right, Offset(0f, midY), Size(size.width, midY))
    }
}

private fun DrawScope.drawPipsAt(value: Int, origin: Offset, box: Size) {
    val cx = origin.x + box.width * 0.5f
    val cy = origin.y + box.height * 0.5f
    val dx = box.width * 0.25f
    val dy = box.height * 0.25f
    val rad = (minOf(box.width, box.height) * 0.105f).coerceAtLeast(1.8f)
    val pipColor = when (value) {
        1 -> Color(0xFFDC2626)
        2 -> Color(0xFF4338CA)
        3 -> Color(0xFF047857)
        4 -> Color(0xFF334155)
        5 -> Color(0xFF1D4ED8)
        6 -> Color(0xFF0F172A)
        else -> Color(0xFF1E293B)
    }
    val pts = when (value) {
        1 -> listOf(Offset(cx, cy))
        2 -> listOf(Offset(cx - dx, cy - dy), Offset(cx + dx, cy + dy))
        3 -> listOf(Offset(cx - dx, cy - dy), Offset(cx, cy), Offset(cx + dx, cy + dy))
        4 -> listOf(Offset(cx - dx, cy - dy), Offset(cx + dx, cy - dy), Offset(cx - dx, cy + dy), Offset(cx + dx, cy + dy))
        5 -> listOf(Offset(cx - dx, cy - dy), Offset(cx + dx, cy - dy), Offset(cx, cy), Offset(cx - dx, cy + dy), Offset(cx + dx, cy + dy))
        6 -> listOf(
            Offset(cx - dx, cy - dy), Offset(cx + dx, cy - dy),
            Offset(cx - dx, cy), Offset(cx + dx, cy),
            Offset(cx - dx, cy + dy), Offset(cx + dx, cy + dy)
        )
        else -> emptyList()
    }
    pts.forEach { p -> drawCircle(color = pipColor, radius = rad, center = p) }
}
