package com.tahaddi.aloqool.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.data.local.*
import com.tahaddi.aloqool.data.model.RoomChatMessage
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.*

/**
 * Real Playable «BILLIARDS PRO — 8-BALL POOL» v2 (v10.0.0 — Numbered Balls + Pull-Back Cue + Spin + Live Replay).
 *
 * Key upgrades over v9:
 * - Crisp rendered numbers (`1`–`15`) directly on every 3D-shaded pool ball + Pocketed Ball Rack Trays HUD!
 * - Vertical Direct Pull-Back Cue Power Gauge beside the table (pull down & release to fire!) +
 *   Spin / English Mini Cue-Ball Control (Topspin/Backspin/Left-Right English)!
 * - Real Ball-in-Hand drag placement after opponent scratch!
 * - Authentic procedural phenolic ball clicks, cushion thuds, cue strikes & deep pocket drops (`vm.gameAudio`)!
 * - Live 60FPS Online Opponent Shot Replay (`lastShot` deterministic simulation) + Persistent Session Recovery
 *   (navigating away NEVER kills the room!) + Live Presence Dot + Friend Invite Dialog!
 */
@Composable
fun BilliardsScreen(
    state: UiState,
    vm: GameViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lang = state.language
    val myUid = state.user?.id.orEmpty()
    val myName = state.user?.displayName ?: "أنت"
    val onlineRoom = state.activeGameRoom?.takeIf { it.gameType == "BILLIARDS" }
    val perf by com.tahaddi.aloqool.service.PerformanceMonitor.snapshot.collectAsState()

    val initialSavedMode = remember { vm.gameSessions.loadEngineMode("BILLIARDS") }
    val initialSavedRoomId = remember { vm.gameSessions.loadEngineRoomId("BILLIARDS") }
    val initialSavedState = remember {
        onlineRoom?.stateJson?.let { BilliardsPhysicsEngine.fromJson(it) }
            ?: vm.gameSessions.loadEngineStateJson("BILLIARDS")?.let { BilliardsPhysicsEngine.fromJson(it) }
    }

    var mode by remember {
        mutableStateOf(
            when {
                onlineRoom != null -> "ONLINE"
                initialSavedMode == "ONLINE" && !initialSavedRoomId.isNullOrBlank() -> "ONLINE"
                initialSavedMode == "AI" && initialSavedState != null && initialSavedState.winner == null -> "AI"
                else -> "MENU"
            }
        )
    }
    var selectedTheme by remember { mutableStateOf(BilliardsPhysicsEngine.tableThemes.first()) }
    var poolState by remember { mutableStateOf(initialSavedState ?: BilliardsPhysicsEngine.newRack()) }
    var syncedRoomId by remember { mutableStateOf<String?>(null) }
    var aimAngle by remember { mutableFloatStateOf((-PI / 2.0).toFloat()) }
    var pullPower by remember { mutableFloatStateOf(0f) } // 0..1 active pullback while dragging power gauge
    var isPullingCue by remember { mutableStateOf(false) }
    var spinX by remember { mutableFloatStateOf(0f) }
    var spinY by remember { mutableFloatStateOf(0f) }
    var placingBallInHand by remember { mutableStateOf(false) }
    var lastReplayedShotSeq by remember { mutableIntStateOf(poolState.shotSeq) }

    var joinCodeInput by remember { mutableStateOf("") }
    var showJoinDialog by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var recordedMatchEnd by remember { mutableStateOf(false) }
    val localChatMessages = remember { mutableStateListOf<RoomChatMessage>() }

    LaunchedEffect(mode, onlineRoom?.id) {
        com.tahaddi.aloqool.service.GlobalGameHealthEngine.updateScreenContext(
            screen = "billiards",
            gameType = "BILLIARDS",
            matchId = onlineRoom?.id ?: if (mode == "AI") "local_ai" else ""
        )
    }

    val myOnlineSeat = remember(onlineRoom, myUid) {
        if (onlineRoom == null) 0 else onlineRoom.playerIds.indexOf(myUid).coerceAtLeast(0)
    }

    // Attempt automatic recovery of saved online room on launch
    LaunchedEffect(Unit) {
        if (onlineRoom == null && vm.gameSessions.loadEngineMode("BILLIARDS") == "ONLINE") {
            vm.recoverOnlineMiniGameRoom("BILLIARDS")
        }
    }

    // Live heartbeat every 15s while online
    LaunchedEffect(mode, onlineRoom?.id) {
        while (mode == "ONLINE" && onlineRoom != null) {
            vm.pingMiniGameRoomHeartbeat(onlineRoom.id)
            delay(15_000L)
        }
    }

    // Auto-enable Ball-in-Hand placement drag mode whenever it becomes our turn with ballInHand
    LaunchedEffect(poolState.ballInHand, poolState.currentPlayer, mode) {
        val mySeat = if (mode == "ONLINE") myOnlineSeat else 0
        placingBallInHand = poolState.ballInHand && poolState.currentPlayer == mySeat && !poolState.isMoving
    }

    // Sync online Firestore room state + Live 60FPS Opponent Shot Replay with monotonic guard!
    LaunchedEffect(onlineRoom?.id, onlineRoom?.stateVersion, onlineRoom?.stateJson, onlineRoom?.status) {
        if (onlineRoom != null) {
            mode = "ONLINE"
            val isFirstSync = syncedRoomId != onlineRoom.id
            val parsed = BilliardsPhysicsEngine.fromJson(onlineRoom.stateJson)
            if (parsed != null && BilliardsPhysicsEngine.shouldAcceptIncomingState(poolState, parsed, isInitialSync = isFirstSync)) {
                val incomingShot = parsed.lastShot
                if (!isFirstSync && parsed.isMoving && incomingShot != null && incomingShot.shotSeq > lastReplayedShotSeq && incomingShot.shooterSeat != myOnlineSeat) {
                    // Replay opponent's EXACT deterministic 60FPS shot live on our table!
                    lastReplayedShotSeq = incomingShot.shotSeq
                    aimAngle = incomingShot.angleRad
                    vm.gameAudio.playPoolCueStrike(incomingShot.power)
                    poolState = parsed
                } else if (!parsed.isMoving && (!poolState.isMoving || isFirstSync)) {
                    lastReplayedShotSeq = maxOf(lastReplayedShotSeq, parsed.shotSeq)
                    poolState = parsed
                }
                syncedRoomId = onlineRoom.id
            }
        }
    }

    LaunchedEffect(poolState.winner) {
        val w = poolState.winner
        if (w != null && !recordedMatchEnd) {
            recordedMatchEnd = true
            val mySeat = if (mode == "ONLINE") myOnlineSeat else 0
            val won = w == mySeat
            vm.recordMiniGameResult("BILLIARDS", won = won)
            if (mode == "AI") vm.gameSessions.clearEngineState("BILLIARDS")
            if (won) vm.sounds.playWin() else vm.sounds.playLose()
        }
    }

    fun fireShot(angle: Float, power: Float, sX: Float, sY: Float) {
        if (mode == "ONLINE" && onlineRoom == null) {
            vm.recoverOnlineMiniGameRoom("BILLIARDS", forceServerLookup = true)
            return
        }
        val clampedPower = power.coerceIn(0.14f, 1.0f)
        placingBallInHand = false
        val shotState = BilliardsPhysicsEngine.shootCueBall(poolState, angle, clampedPower, sX, sY)
        lastReplayedShotSeq = shotState.shotSeq
        vm.gameAudio.playPoolCueStrike(clampedPower)
        poolState = shotState
        // Immediately broadcast the live moving shot so remote opponent replays it at 60FPS!
        if (mode == "ONLINE" && onlineRoom != null) {
            vm.pushOnlineMiniGameState(
                roomId = onlineRoom.id,
                stateJson = BilliardsPhysicsEngine.toJson(shotState),
                status = "PLAYING",
                winnerId = null
            )
        }
        // Reset spin smoothly after shooting
        spinX = 0f
        spinY = 0f
    }

    // Real 60Hz Sub-Stepped Physics Simulation Loop with Finite-Step Anti-Freeze Cap!
    LaunchedEffect(poolState.isMoving) {
        if (!poolState.isMoving) return@LaunchedEffect
        var lastBallClickMs = 0L
        var lastRailThudMs = 0L
        var frames = 0
        while (poolState.isMoving && frames < 1500) {
            frames++
            val res = BilliardsPhysicsEngine.stepFrame(poolState, 1f / 60f)
            val now = System.currentTimeMillis()
            val intensity = (res.maxImpactSpeed / BilliardsPhysicsEngine.MAX_SHOT_SPEED).coerceIn(0.15f, 1f)
            if (res.newlyPocketedIds.isNotEmpty()) {
                vm.gameAudio.playPoolPocketDrop()
                lastBallClickMs = now
            } else if (res.ballCollisionCount > 0 && now - lastBallClickMs > 55L) {
                vm.gameAudio.playPoolBallHit(intensity)
                lastBallClickMs = now
            } else if (res.railBounceCount > 0 && now - lastRailThudMs > 75L) {
                vm.gameAudio.playPoolRailBounce(intensity)
                lastRailThudMs = now
            }
            poolState = res.state
            if (!res.state.isMoving) {
                val settledJson = BilliardsPhysicsEngine.toJson(res.state)
                if (mode == "ONLINE" && onlineRoom != null) {
                    val shooterWasMe = res.state.lastShot?.shooterSeat == myOnlineSeat
                    if (shooterWasMe) {
                        val winUid = res.state.winner?.let { idx -> onlineRoom.playerIds.getOrNull(idx) }
                        vm.pushOnlineMiniGameState(
                            roomId = onlineRoom.id,
                            stateJson = settledJson,
                            status = if (res.state.winner != null) "FINISHED" else "PLAYING",
                            winnerId = winUid
                        )
                    }
                } else if (mode == "AI") {
                    if (res.state.winner != null) vm.gameSessions.clearEngineState("BILLIARDS")
                    else vm.gameSessions.saveEngineState("BILLIARDS", "AI", settledJson)
                }
                break
            }
            delay(16L)
        }
        // Safety cap: if balls somehow kept oscillating past 25s, force clean settle
        if (poolState.isMoving) {
            val settled = poolState.copy(
                balls = poolState.balls.map { it.copy(vx = 0f, vy = 0f) },
                isMoving = false
            )
            poolState = settled
        }
    }

    // Smart AI Shot Execution in AI Mode
    LaunchedEffect(mode, poolState.currentPlayer, poolState.isMoving, poolState.winner) {
        if (mode == "AI" && !poolState.isMoving && poolState.winner == null && poolState.currentPlayer == 1) {
            delay(780)
            val (aiAngle, aiPower) = BilliardsPhysicsEngine.computeAiShot(poolState, aiPlayer = 1)
            aimAngle = aiAngle
            fireShot(aiAngle, aiPower, 0f, 0.15f)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF070D1A), Color(0xFF0A1D29), Color(0xFF060B16))))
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
                        Text("البليارد الملكي — 8-BALL PRO", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = RoyalGold)
                        Text("فيزياء 60FPS + دوران Spin + كرة باليد + إعادة ضربة الخصم مباشرة", fontSize = 11.sp, color = Color(0xFF94A3B8))
                    }
                }

                MiniGameConnectionBanner(isOnline = perf.isNetworkOnline, networkType = perf.networkType)

                // Resume saved match banner
                if (vm.gameSessions.hasActiveSavedMatch("BILLIARDS")) {
                    GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PlayCircle, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("لديك مباراة بليارد محفوظة!", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 14.sp)
                                Text("أكمل من نفس توزيع الكرات دون إعادة الطاولة", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                            }
                            Button(
                                onClick = {
                                    val m = vm.gameSessions.loadEngineMode("BILLIARDS")
                                    val savedParsed = vm.gameSessions.loadEngineStateJson("BILLIARDS")?.let { BilliardsPhysicsEngine.fromJson(it) }
                                    if (savedParsed != null) poolState = savedParsed
                                    if (m == "ONLINE") {
                                        mode = "ONLINE"
                                        vm.recoverOnlineMiniGameRoom("BILLIARDS", forceServerLookup = true)
                                    } else if (savedParsed != null && savedParsed.winner == null) {
                                        mode = "AI"
                                    } else {
                                        vm.gameSessions.clearEngineState("BILLIARDS")
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color.Black)
                            ) { Text("استئناف", fontWeight = FontWeight.ExtraBold) }
                        }
                    }
                }

                GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                    Text("اختر تصميم الطاولة والعصا", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(BilliardsPhysicsEngine.tableThemes, key = { it.id }) { theme ->
                            FilterChip(
                                selected = selectedTheme.id == theme.id,
                                onClick = { selectedTheme = theme },
                                label = { Text(theme.nameAr, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }
                }

                GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                    GameButton3D(
                        text = "لعب فوري ضد الذكاء الاصطناعي (8-Ball Pro AI)",
                        icon = Icons.Default.SmartToy,
                        onClick = {
                            recordedMatchEnd = false
                            val init = BilliardsPhysicsEngine.newRack()
                            poolState = init
                            aimAngle = (-PI / 2.0).toFloat()
                            spinX = 0f; spinY = 0f
                            vm.gameSessions.saveEngineState("BILLIARDS", "AI", BilliardsPhysicsEngine.toJson(init))
                            mode = "AI"
                            vm.sounds.playJoin()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        height = 52.dp
                    )
                    Spacer(Modifier.height(10.dp))
                    GameButton3D(
                        text = if (state.miniGameBusy) "جاري إنشاء الغرفة..." else "إنشاء غرفة بليارد خاصة بكود مع صديق",
                        icon = Icons.Default.GroupAdd,
                        enabled = !state.miniGameBusy && perf.isNetworkOnline,
                        topColor = Color(0xFF34D399),
                        bottomColor = Color(0xFF059669),
                        lipColor = Color(0xFF065F46),
                        textColor = Color.White,
                        onClick = {
                            recordedMatchEnd = false
                            syncedRoomId = null
                            val init = BilliardsPhysicsEngine.newRack()
                            poolState = init
                            vm.createOnlineMiniGameRoom("BILLIARDS", "PRIVATE", 2, BilliardsPhysicsEngine.toJson(init))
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
                                val init = BilliardsPhysicsEngine.newRack()
                                poolState = init
                                vm.findRandomOnlineMiniGameRoom("BILLIARDS", 2, BilliardsPhysicsEngine.toJson(init))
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
                    gameNameAr = "البليارد",
                    status = state.miniGameRecoveryStatus,
                    message = state.miniGameRecoveryMessage,
                    onRetry = { vm.recoverOnlineMiniGameRoom("BILLIARDS", forceServerLookup = true) },
                    onBackToMenu = {
                        vm.clearMiniGameRecoveryStatus()
                        mode = "MENU"
                    }
                )
            }
        } else {
            val mySeat = if (mode == "ONLINE") myOnlineSeat else 0
            val oppSeat = 1 - mySeat
            val waitingOnline = mode == "ONLINE" && (onlineRoom?.playerIds?.size ?: 0) < 2
            val isMyTurn = !waitingOnline && !poolState.isMoving && poolState.winner == null && poolState.currentPlayer == mySeat
            val myGroup = poolState.playerGroups.getOrElse(mySeat) { "OPEN" }
            val myGroupAr = when (myGroup) {
                "SOLIDS" -> "كاملة (1–7)"
                "STRIPES" -> "مخططة (9–15)"
                else -> "مفتوحة"
            }
            val oppUid = onlineRoom?.playerIds?.getOrNull(oppSeat)
            val oppHb = oppUid?.let { onlineRoom.lastHeartbeats[it] ?: 0L } ?: 0L
            val oppName = if (mode == "ONLINE" && onlineRoom != null) {
                onlineRoom.playerNames[oppUid] ?: "منافس"
            } else "الذكاء الاصطناعي"
            val aimGuide = remember(poolState, aimAngle, isMyTurn, placingBallInHand) {
                if (isMyTurn && !placingBallInHand) BilliardsPhysicsEngine.computeAimPreview(poolState, aimAngle) else null
            }

            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (mode == "ONLINE") {
                    MiniGameConnectionBanner(isOnline = perf.isNetworkOnline, networkType = perf.networkType)
                }
                // Header: Back (preserves match!), Group, Invite Friend, Copy Code, End Match
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("8-BALL • $myGroupAr", color = RoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            if (mode == "ONLINE" && oppUid != null) {
                                OnlinePresenceDot(oppHb)
                                Text(oppName, color = Color(0xFF94A3B8), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Text(poolState.statusAr, color = Color(0xFFCBD5E1), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (onlineRoom != null) {
                        IconButton(onClick = { showInviteDialog = true }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.PersonAdd, contentDescription = "دعوة", tint = RoyalEmerald, modifier = Modifier.size(19.dp))
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = RoyalGold.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, RoyalGold),
                            modifier = Modifier.clickable {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cb.setPrimaryClip(ClipData.newPlainText("Billiards Code", onlineRoom.code))
                            }
                        ) {
                            Text(onlineRoom.code, color = RoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                    IconButton(onClick = { showExitConfirm = true }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "إنهاء", tint = Color(0xFFF87171), modifier = Modifier.size(18.dp))
                    }
                }

                // Top Pocketed & Remaining Ball Rack Trays HUD (Solids 1..7 | 8 | Stripes 9..15)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0E1B2E),
                    border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BallGroupTray(
                            ids = (1..7).toList(),
                            balls = poolState.balls,
                            highlighted = myGroup == "SOLIDS"
                        )
                        BallMiniBadge(id = 8, pocketed = poolState.balls.firstOrNull { it.id == 8 }?.pocketed == true)
                        BallGroupTray(
                            ids = (9..15).toList(),
                            balls = poolState.balls,
                            highlighted = myGroup == "STRIPES"
                        )
                    }
                }

                // Ball-in-Hand Action Banner when active
                if (isMyTurn && poolState.ballInHand) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RoyalEmerald.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, RoyalEmerald),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                if (placingBallInHand) "اسحب الكرة البيضاء للمكان المطلوب على الطاولة" else "تم التثبيت — وجّه العصا واضرب!",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(
                                onClick = { placingBallInHand = !placingBallInHand },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(if (placingBallInHand) "تثبيت والتصويب" else "تحريك الكرة", color = RoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            }
                        }
                    }
                }

                // CENTER STAGE: Interactive 2D Physics Billiards Table + Right-Side Direct Pull-Back Power Cue Bar!
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Pool Table Canvas
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxHeight()
                                .aspectRatio(BilliardsPhysicsEngine.TABLE_W / BilliardsPhysicsEngine.TABLE_H)
                                .clip(RoundedCornerShape(18.dp))
                                .pointerInput(isMyTurn, placingBallInHand, poolState.balls) {
                                    detectTapGestures { tap ->
                                        if (!isMyTurn) return@detectTapGestures
                                        val railPx = size.width * 0.055f
                                        val playW = (size.width - railPx * 2f).coerceAtLeast(1f)
                                        val playH = (size.height - railPx * 2f).coerceAtLeast(1f)
                                        val tx = ((tap.x - railPx) / playW) * BilliardsPhysicsEngine.TABLE_W
                                        val ty = ((tap.y - railPx) / playH) * BilliardsPhysicsEngine.TABLE_H
                                        if (placingBallInHand) {
                                            BilliardsPhysicsEngine.placeCueBall(poolState, tx, ty)?.let { poolState = it }
                                        } else {
                                            val cue = poolState.balls.firstOrNull { it.isCue && !it.pocketed } ?: return@detectTapGestures
                                            aimAngle = atan2(ty - cue.y, tx - cue.x)
                                        }
                                    }
                                }
                                .pointerInput(isMyTurn, placingBallInHand, poolState.balls) {
                                    detectDragGestures { change, _ ->
                                        if (!isMyTurn) return@detectDragGestures
                                        change.consume()
                                        val railPx = size.width * 0.055f
                                        val playW = (size.width - railPx * 2f).coerceAtLeast(1f)
                                        val playH = (size.height - railPx * 2f).coerceAtLeast(1f)
                                        val tx = ((change.position.x - railPx) / playW) * BilliardsPhysicsEngine.TABLE_W
                                        val ty = ((change.position.y - railPx) / playH) * BilliardsPhysicsEngine.TABLE_H
                                        if (placingBallInHand) {
                                            BilliardsPhysicsEngine.placeCueBall(poolState, tx, ty)?.let { poolState = it }
                                        } else {
                                            val cue = poolState.balls.firstOrNull { it.isCue && !it.pocketed } ?: return@detectDragGestures
                                            aimAngle = atan2(ty - cue.y, tx - cue.x)
                                        }
                                    }
                                }
                        ) {
                            val railPx = size.width * 0.055f
                            val playW = size.width - railPx * 2f
                            val playH = size.height - railPx * 2f
                            val sx = playW / BilliardsPhysicsEngine.TABLE_W
                            val sy = playH / BilliardsPhysicsEngine.TABLE_H
                            fun toScreen(x: Float, y: Float) = Offset(railPx + x * sx, railPx + y * sy)

                            // Outer Frame with Brass Diamond Sights
                            drawRoundRect(
                                color = Color(selectedTheme.railHex),
                                topLeft = Offset.Zero,
                                size = size,
                                cornerRadius = CornerRadius(24f, 24f)
                            )
                            // Brass rail diamond sights
                            listOf(0.25f, 0.75f).forEach { frac ->
                                drawCircle(RoyalGold.copy(alpha = 0.7f), 2.5f, Offset(railPx + playW * frac, railPx * 0.5f))
                                drawCircle(RoyalGold.copy(alpha = 0.7f), 2.5f, Offset(railPx + playW * frac, size.height - railPx * 0.5f))
                            }
                            listOf(0.25f, 0.75f).forEach { frac ->
                                drawCircle(RoyalGold.copy(alpha = 0.7f), 2.5f, Offset(railPx * 0.5f, railPx + playH * frac))
                                drawCircle(RoyalGold.copy(alpha = 0.7f), 2.5f, Offset(size.width - railPx * 0.5f, railPx + playH * frac))
                            }

                            // Inner Baize Felt Cloth
                            drawRoundRect(
                                brush = Brush.radialGradient(
                                    listOf(Color(selectedTheme.feltCenterHex), Color(selectedTheme.feltEdgeHex)),
                                    center = Offset(size.width / 2f, size.height / 2f),
                                    radius = size.height * 0.65f
                                ),
                                topLeft = Offset(railPx, railPx),
                                size = Size(playW, playH),
                                cornerRadius = CornerRadius(12f, 12f)
                            )
                            // Head-string line & foot spot
                            drawLine(
                                color = Color.White.copy(alpha = 0.16f),
                                start = toScreen(0.05f, BilliardsPhysicsEngine.TABLE_H * 0.77f),
                                end = toScreen(0.95f, BilliardsPhysicsEngine.TABLE_H * 0.77f),
                                strokeWidth = 1.5f
                            )
                            drawCircle(Color.White.copy(alpha = 0.25f), radius = 4f, center = toScreen(0.5f, BilliardsPhysicsEngine.TABLE_H * 0.28f))

                            // 6 Pockets
                            val pktPx = BilliardsPhysicsEngine.POCKET_RADIUS * sx
                            BilliardsPhysicsEngine.POCKETS.forEach { (px, py) ->
                                val c = toScreen(px, py)
                                drawCircle(Color(0xFF020617), radius = pktPx, center = c)
                                drawCircle(RoyalGold.copy(alpha = 0.55f), radius = pktPx, center = c, style = Stroke(2.2f))
                            }

                            // Aiming Line + Ghost Ball + Deflection Guide + Pull-Back Cue Stick
                            val cue = poolState.balls.firstOrNull { it.isCue && !it.pocketed }
                            if (isMyTurn && !placingBallInHand && cue != null && aimGuide != null) {
                                val cuePt = toScreen(cue.x, cue.y)
                                val hitPt = toScreen(aimGuide.hitX, aimGuide.hitY)
                                drawLine(
                                    color = Color.White.copy(alpha = 0.8f),
                                    start = cuePt,
                                    end = hitPt,
                                    strokeWidth = 2.4f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                                )
                                val rPx = BilliardsPhysicsEngine.BALL_RADIUS * sx
                                drawCircle(Color.White.copy(alpha = 0.52f), radius = rPx, center = hitPt, style = Stroke(2f))
                                if (aimGuide.targetBallId != null) {
                                    val tgtBall = poolState.balls.firstOrNull { it.id == aimGuide.targetBallId }
                                    if (tgtBall != null) {
                                        drawLine(
                                            color = RoyalGold.copy(alpha = 0.9f),
                                            start = toScreen(tgtBall.x, tgtBall.y),
                                            end = toScreen(aimGuide.deflectX, aimGuide.deflectY),
                                            strokeWidth = 3f
                                        )
                                    }
                                }
                                // Pull-back Cue Stick responds in real-time to vertical cue drag!
                                val activePull = if (isPullingCue) pullPower else 0.18f
                                val pullback = (0.055f + activePull * 0.20f) * sx
                                val stickLen = 0.48f * sx
                                val dirX = cos(aimAngle)
                                val dirY = sin(aimAngle)
                                val tip = Offset(cuePt.x - dirX * pullback, cuePt.y - dirY * pullback)
                                val butt = Offset(cuePt.x - dirX * (pullback + stickLen), cuePt.y - dirY * (pullback + stickLen))
                                drawLine(Color.Black.copy(alpha = 0.35f), tip + Offset(3f, 4f), butt + Offset(3f, 4f), strokeWidth = 8f, cap = StrokeCap.Round)
                                drawLine(Color(selectedTheme.cueHex), tip, butt, strokeWidth = 7f, cap = StrokeCap.Round)
                                drawLine(Color(0xFF38BDF8), tip, Offset(tip.x - dirX * 9f, tip.y - dirY * 9f), strokeWidth = 7.5f, cap = StrokeCap.Round)
                            }

                            // Draw all 16 balls with crisp numbers (1..15), stripe bands & 3D specular shading!
                            val ballRadPx = BilliardsPhysicsEngine.BALL_RADIUS * sx
                            val numPaint = android.graphics.Paint().apply {
                                color = android.graphics.Color.BLACK
                                textAlign = android.graphics.Paint.Align.CENTER
                                textSize = (ballRadPx * 0.95f).coerceIn(11f, 26f)
                                isFakeBoldText = true
                                isAntiAlias = true
                            }
                            poolState.balls.forEach { b ->
                                if (b.pocketed) return@forEach
                                val pt = toScreen(b.x, b.y)
                                val col = Color(BilliardsPhysicsEngine.ballColorHex(b.id))

                                // Ball-in-Hand glowing emerald placement halo around cue ball!
                                if (b.isCue && placingBallInHand && isMyTurn) {
                                    drawCircle(RoyalEmerald.copy(alpha = 0.38f), radius = ballRadPx * 1.65f, center = pt)
                                    drawCircle(RoyalEmerald, radius = ballRadPx * 1.45f, center = pt, style = Stroke(2.5f))
                                }

                                // Realistic felt contact shadow
                                drawCircle(Color.Black.copy(alpha = 0.44f), radius = ballRadPx, center = pt + Offset(2.5f, 3f))

                                if (b.isStripe) {
                                    // Authentic Stripe Ball: Ivory body + thick colored equatorial band
                                    drawCircle(Color(0xFFFFFDF7), radius = ballRadPx, center = pt)
                                    drawRoundRect(
                                        color = col,
                                        topLeft = Offset(pt.x - ballRadPx * 0.94f, pt.y - ballRadPx * 0.56f),
                                        size = Size(ballRadPx * 1.88f, ballRadPx * 1.12f),
                                        cornerRadius = CornerRadius(ballRadPx * 0.42f, ballRadPx * 0.42f)
                                    )
                                    drawCircle(Color(0xFFFFFDF7).copy(alpha = 0.35f), radius = ballRadPx, center = pt, style = Stroke(1.2f))
                                } else {
                                    drawCircle(col, radius = ballRadPx, center = pt)
                                }

                                if (!b.isCue) {
                                    // Crisp White Number Medallion + Actual Number ("1".."15")!
                                    drawCircle(Color(0xFFFFFEF8), radius = ballRadPx * 0.48f, center = pt)
                                    drawContext.canvas.nativeCanvas.drawText(
                                        "${b.id}",
                                        pt.x,
                                        pt.y - (numPaint.descent() + numPaint.ascent()) / 2f,
                                        numPaint
                                    )
                                } else if (abs(spinX) > 0.05f || abs(spinY) > 0.05f) {
                                    // Tiny red cue-tip spin dot on cue ball!
                                    drawCircle(
                                        Color(0xFFEF4444),
                                        radius = ballRadPx * 0.22f,
                                        center = pt + Offset(spinX * ballRadPx * 0.55f, -spinY * ballRadPx * 0.55f)
                                    )
                                }

                                // 3D Glossy Specular Highlight
                                drawCircle(
                                    Color.White.copy(alpha = 0.42f),
                                    radius = ballRadPx * 0.27f,
                                    center = pt + Offset(-ballRadPx * 0.30f, -ballRadPx * 0.30f)
                                )
                            }
                        }
                    }

                    // Right-Side Direct Pull-Back Cue Power Gauge (Pull DOWN & Release to Shoot!)
                    Column(
                        modifier = Modifier.width(56.dp).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Interactive Spin / English Mini Cue-Ball Control
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFFFDF7))
                                .border(2.dp, if (abs(spinX) > 0.05f || abs(spinY) > 0.05f) Color(0xFFEF4444) else RoyalGold, CircleShape)
                                .pointerInput(isMyTurn) {
                                    detectTapGestures { tap ->
                                        if (!isMyTurn) return@detectTapGestures
                                        val r = size.width / 2f
                                        val nx = ((tap.x - r) / (r * 0.75f)).coerceIn(-1f, 1f)
                                        val ny = (-((tap.y - r) / (r * 0.75f))).coerceIn(-1f, 1f)
                                        if (hypot(nx, ny) < 0.22f) {
                                            spinX = 0f; spinY = 0f
                                        } else {
                                            spinX = nx; spinY = ny
                                        }
                                    }
                                }
                                .pointerInput(isMyTurn) {
                                    detectDragGestures { change, _ ->
                                        if (!isMyTurn) return@detectDragGestures
                                        change.consume()
                                        val r = size.width / 2f
                                        spinX = ((change.position.x - r) / (r * 0.75f)).coerceIn(-1f, 1f)
                                        spinY = (-((change.position.y - r) / (r * 0.75f))).coerceIn(-1f, 1f)
                                    }
                                }
                        ) {
                            Canvas(Modifier.fillMaxSize()) {
                                val c = Offset(size.width / 2f, size.height / 2f)
                                drawLine(Color(0xFFCBD5E1), Offset(c.x, 6f), Offset(c.x, size.height - 6f), 1.2f)
                                drawLine(Color(0xFFCBD5E1), Offset(6f, c.y), Offset(size.width - 6f, c.y), 1.2f)
                                drawCircle(
                                    color = Color(0xFFEF4444),
                                    radius = 5.5f,
                                    center = Offset(c.x + spinX * size.width * 0.32f, c.y - spinY * size.height * 0.32f)
                                )
                            }
                        }
                        Text("Spin", color = Color(0xFFCBD5E1), fontSize = 9.sp, fontWeight = FontWeight.Bold)

                        // Vertical Pull-Back Cue Power Bar
                        Box(
                            modifier = Modifier
                                .width(44.dp)
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF0E172A))
                                .border(1.5.dp, if (isMyTurn && !placingBallInHand) RoyalGold else Color.Gray.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                .pointerInput(isMyTurn, placingBallInHand, aimAngle, spinX, spinY) {
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            if (!isMyTurn || placingBallInHand) return@detectDragGestures
                                            isPullingCue = true
                                            pullPower = (start.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        },
                                        onDrag = { change, _ ->
                                            if (!isMyTurn || !isPullingCue) return@detectDragGestures
                                            change.consume()
                                            pullPower = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        },
                                        onDragEnd = {
                                            if (isPullingCue && isMyTurn && !placingBallInHand) {
                                                val p = pullPower
                                                isPullingCue = false
                                                pullPower = 0f
                                                if (p >= 0.14f) {
                                                    fireShot(aimAngle, p, spinX, spinY)
                                                }
                                            } else {
                                                isPullingCue = false
                                                pullPower = 0f
                                            }
                                        },
                                        onDragCancel = {
                                            isPullingCue = false
                                            pullPower = 0f
                                        }
                                    )
                                }
                        ) {
                            Canvas(Modifier.fillMaxSize()) {
                                val fillH = size.height * pullPower
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        listOf(Color(0xFF22C55E), Color(0xFFF59E0B), Color(0xFFEF4444))
                                    ),
                                    topLeft = Offset(0f, 0f),
                                    size = Size(size.width, fillH)
                                )
                                // Miniature cue stick handle sliding down as player pulls!
                                val handleY = (fillH.coerceIn(14f, size.height - 14f))
                                drawRoundRect(
                                    color = Color(selectedTheme.cueHex),
                                    topLeft = Offset(size.width * 0.35f, handleY - 12f),
                                    size = Size(size.width * 0.30f, size.height - handleY + 12f),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                                drawRoundRect(
                                    color = Color(0xFF38BDF8),
                                    topLeft = Offset(size.width * 0.32f, handleY - 16f),
                                    size = Size(size.width * 0.36f, 8f),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                            }
                            Text(
                                if (isPullingCue) "${(pullPower * 100).toInt()}%" else "اسحب\nللضرب",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
                            )
                        }
                    }
                }

                // Bottom Fine-Tune Aim + Winner Banner
                if (poolState.winner != null) {
                    GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth().padding(bottom = 50.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                if (poolState.winner == mySeat) "مبارك! فزت بمباراة البليارد 8-Ball!" else "فاز $oppName بمباراة البليارد",
                                color = RoyalGold,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            GameButton3D(
                                text = "مباراة جديدة (رصّ الكرات)",
                                onClick = {
                                    recordedMatchEnd = false
                                    val fresh = BilliardsPhysicsEngine.newRack()
                                    poolState = fresh
                                    lastReplayedShotSeq = 0
                                    if (mode == "ONLINE" && onlineRoom != null) {
                                        vm.pushOnlineMiniGameState(
                                            roomId = onlineRoom.id,
                                            stateJson = BilliardsPhysicsEngine.toJson(fresh),
                                            status = "PLAYING",
                                            winnerId = null,
                                            allowRematchReset = true
                                        )
                                    } else if (mode == "AI") {
                                        vm.gameSessions.saveEngineState("BILLIARDS", "AI", BilliardsPhysicsEngine.toJson(fresh))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                height = 42.dp
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0E172A),
                        border = BorderStroke(1.2.dp, if (isMyTurn) RoyalGold else Color.Gray.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 52.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = { aimAngle -= 0.03f },
                                enabled = isMyTurn && !placingBallInHand,
                                modifier = Modifier.size(34.dp)
                            ) { Icon(Icons.Default.RotateLeft, contentDescription = "يسار", tint = RoyalGold) }
                            IconButton(
                                onClick = { aimAngle += 0.03f },
                                enabled = isMyTurn && !placingBallInHand,
                                modifier = Modifier.size(34.dp)
                            ) { Icon(Icons.Default.RotateRight, contentDescription = "يمين", tint = RoyalGold) }
                            GameButton3D(
                                text = when {
                                    waitingOnline -> "بانتظار صديقك بالكود..."
                                    poolState.isMoving -> "الكرات تتحرك..."
                                    placingBallInHand -> "ثبّت الكرة البيضاء أولاً"
                                    isMyTurn -> "ضربة سريعة (70%)"
                                    else -> "دور $oppName..."
                                },
                                icon = Icons.Default.Sports,
                                enabled = isMyTurn && !placingBallInHand,
                                onClick = { fireShot(aimAngle, 0.72f, spinX, spinY) },
                                modifier = Modifier.weight(1f),
                                height = 40.dp
                            )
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
                                id = "pool_loc_${System.currentTimeMillis()}",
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
            title = { Text("الانضمام لغرفة بليارد بكود", fontWeight = FontWeight.ExtraBold) },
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
                    vm.joinOnlineMiniGameRoomByCode(joinCodeInput, "BILLIARDS")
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
            title = { Text("إنهاء مباراة البليارد؟", fontWeight = FontWeight.ExtraBold) },
            text = { Text("للعودة لاحقاً دون خسارة توزيع الكرات استخدم زر الرجوع فقط. هل تريد إنهاء المباراة نهائياً؟") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    onClick = {
                        showExitConfirm = false
                        if (mode == "ONLINE") vm.leaveOnlineMiniGameRoom("BILLIARDS")
                        else vm.gameSessions.clearEngineState("BILLIARDS")
                        mode = "MENU"
                    }
                ) { Text("إنهاء نهائياً", color = Color.White, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showExitConfirm = false }) { Text("البقاء في اللعب") } }
        )
    }
}

@Composable
private fun BallGroupTray(ids: List<Int>, balls: List<PoolBall>, highlighted: Boolean) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (highlighted) RoyalGold.copy(alpha = 0.16f) else Color.Transparent)
            .border(if (highlighted) 1.dp else 0.dp, if (highlighted) RoyalGold else Color.Transparent, RoundedCornerShape(8.dp))
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ids.forEach { id ->
            val pocketed = balls.firstOrNull { it.id == id }?.pocketed == true
            BallMiniBadge(id = id, pocketed = pocketed)
        }
    }
}

@Composable
private fun BallMiniBadge(id: Int, pocketed: Boolean) {
    val bg = Color(BilliardsPhysicsEngine.ballColorHex(id))
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(if (pocketed) Color(0xFF1E293B) else bg)
            .border(1.dp, if (pocketed) Color(0xFF475569) else Color.White.copy(alpha = 0.8f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$id",
            color = if (pocketed) Color(0xFF64748B) else if (id == 8) Color.White else Color.Black,
            fontSize = 8.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}
