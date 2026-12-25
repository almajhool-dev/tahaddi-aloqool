package com.tahaddi.aloqool.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.data.local.LudoDiceStyle
import com.tahaddi.aloqool.data.local.LudoEngine
import com.tahaddi.aloqool.data.local.LudoState
import com.tahaddi.aloqool.data.model.RoomChatMessage
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.hypot

/**
 * Original Branded «تحدّي العقول — LUDO» (Phase 7 — ZERO copied Ludo King assets!).
 * Features:
 * - High-FPS 15x15 Compose Canvas Royal Ludo Board with 8 star safe squares, 4 colored yards & home columns,
 *   glowing selectable token rings (tap directly on the board OR tap quick buttons!)
 * - 100% Fair SecureRandom Dice + 5 selectable Cosmetic Dice Styles & 6-roll visual halo burst
 * - 2, 3, or 4 Players Solo vs AI + Online Private Friend Rooms by Code + Random Online Matchmaking
 * - XP/Ludo Leaderboard integration + Non-blocking Floating In-Match Live Chat Overlay!
 */
@Composable
fun LudoScreen(
    state: UiState,
    vm: GameViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lang = state.language
    val myUid = state.user?.id.orEmpty()
    val myName = state.user?.displayName ?: "أنت"
    val onlineRoom = state.activeGameRoom?.takeIf { it.gameType == "LUDO" }

    var mode by remember { mutableStateOf("MENU") } // MENU | AI | ONLINE
    var selectedPlayerCount by remember { mutableIntStateOf(2) }
    var selectedDiceStyle by remember { mutableStateOf(LudoEngine.diceStyles.first()) }
    var ludoState by remember { mutableStateOf(LudoEngine.newGame(2)) }
    var diceSpinCounter by remember { mutableIntStateOf(0) }
    var joinCodeInput by remember { mutableStateOf("") }
    var showJoinDialog by remember { mutableStateOf(false) }
    var recordedMatchEnd by remember { mutableStateOf(false) }
    val localChatMessages = remember { mutableStateListOf<RoomChatMessage>() }

    val seatColors = listOf(
        Color(0xFFEF4444), // 0: Ruby
        Color(0xFF10B981), // 1: Emerald
        Color(0xFFF59E0B), // 2: Royal Gold
        Color(0xFF3B82F6)  // 3: Sapphire
    )

    val myOnlineSeat = remember(onlineRoom, myUid, ludoState.activeSeats) {
        if (onlineRoom == null) 0
        else {
            val idx = onlineRoom.playerIds.indexOf(myUid).coerceAtLeast(0)
            ludoState.activeSeats.getOrElse(idx) { 0 }
        }
    }

    LaunchedEffect(onlineRoom?.id, onlineRoom?.stateJson, onlineRoom?.status) {
        if (onlineRoom != null) {
            mode = "ONLINE"
            val parsed = LudoEngine.fromJson(onlineRoom.stateJson)
            if (parsed != null) ludoState = parsed
        }
    }

    LaunchedEffect(ludoState.winnerSeat) {
        val w = ludoState.winnerSeat
        if (w != null && !recordedMatchEnd) {
            recordedMatchEnd = true
            val mySeat = if (mode == "ONLINE") myOnlineSeat else ludoState.activeSeats.first()
            vm.recordMiniGameResult("LUDO", won = w == mySeat)
        }
    }

    // Strategic AI Turn Loop for non-human seats in AI mode
    LaunchedEffect(mode, ludoState.currentTurnPos, ludoState.diceValue, ludoState.winnerSeat) {
        if (mode == "AI" && ludoState.winnerSeat == null && ludoState.currentSeat != ludoState.activeSeats.first()) {
            delay(520)
            if (ludoState.diceValue == null) {
                diceSpinCounter++
                vm.sounds.playTick()
                ludoState = LudoEngine.applyDiceRoll(ludoState, LudoEngine.rollFairDice())
            } else {
                val pick = LudoEngine.chooseBestAiToken(ludoState)
                if (pick != null) {
                    val next = LudoEngine.moveToken(ludoState, pick)
                    if (next != null) {
                        vm.sounds.playCorrect()
                        ludoState = next
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (state.activeGameRoom?.gameType == "LUDO") {
                vm.leaveOnlineMiniGameRoom()
            }
        }
    }

    fun pushLudoState(next: LudoState) {
        ludoState = next
        if (mode == "ONLINE" && onlineRoom != null) {
            val winUid = next.winnerSeat?.let { wSeat ->
                val seatPos = next.activeSeats.indexOf(wSeat)
                onlineRoom.playerIds.getOrNull(seatPos)
            }
            vm.pushOnlineMiniGameState(
                roomId = onlineRoom.id,
                stateJson = LudoEngine.toJson(next),
                status = if (next.winnerSeat != null) "FINISHED" else "PLAYING",
                winnerId = winUid
            )
        }
    }

    val diceRotation by animateFloatAsState(
        targetValue = diceSpinCounter * 360f,
        animationSpec = tween(durationMillis = 280),
        label = "ludoDiceSpin"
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
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White) }
                    Column(Modifier.weight(1f)) {
                        Text("لعبة اللودو الملكية — LUDO", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = RoyalGold)
                        Text("تصميم أصلي حصري لتحدّي العقول • نرد عادل 100% (SecureRandom)", fontSize = 11.sp, color = Color(0xFF94A3B8))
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
                            ludoState = LudoEngine.newGame(selectedPlayerCount)
                            mode = "AI"
                            vm.sounds.playJoin()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        height = 52.dp
                    )
                    Spacer(Modifier.height(10.dp))
                    GameButton3D(
                        text = "إنشاء غرفة أصدقاء خاصة بكود (أونلاين)",
                        icon = Icons.Default.GroupAdd,
                        topColor = Color(0xFF34D399),
                        bottomColor = Color(0xFF059669),
                        lipColor = Color(0xFF065F46),
                        textColor = Color.White,
                        onClick = {
                            recordedMatchEnd = false
                            val init = LudoEngine.newGame(selectedPlayerCount)
                            vm.createOnlineMiniGameRoom("LUDO", "PRIVATE", selectedPlayerCount, LudoEngine.toJson(init))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        height = 50.dp
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showJoinDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("انضمام بكود", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                        OutlinedButton(
                            onClick = {
                                recordedMatchEnd = false
                                val init = LudoEngine.newGame(2)
                                vm.findRandomOnlineMiniGameRoom("LUDO", 2, LudoEngine.toJson(init))
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("منافس عشوائي", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    }
                }
            }
        } else {
            val mySeat = if (mode == "ONLINE") myOnlineSeat else ludoState.activeSeats.first()
            val waitingOnline = mode == "ONLINE" && (onlineRoom?.playerIds?.size ?: 0) < 2
            val isMyTurn = !waitingOnline && ludoState.winnerSeat == null && ludoState.currentSeat == mySeat
            val movableTokens = remember(ludoState, isMyTurn) {
                if (isMyTurn && ludoState.diceValue != null) {
                    LudoEngine.movableTokenIndices(ludoState, mySeat, ludoState.diceValue!!)
                } else emptyList()
            }

            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header + Online Room Code
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        if (mode == "ONLINE") vm.leaveOnlineMiniGameRoom()
                        mode = "MENU"
                    }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            "LUDO • دور ${LudoEngine.seatNameAr(ludoState.currentSeat)}",
                            color = seatColors[ludoState.currentSeat],
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                        Text(ludoState.lastEventAr, color = Color(0xFFCBD5E1), fontSize = 11.sp, maxLines = 1)
                    }
                    if (onlineRoom != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RoyalGold.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, RoyalGold),
                            modifier = Modifier.clickable {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cb.setPrimaryClip(ClipData.newPlainText("Ludo Code", onlineRoom.code))
                            }
                        ) {
                            Text("كود: ${onlineRoom.code}", color = RoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                }

                // Active Players Progress Chips
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ludoState.activeSeats.forEachIndexed { seatPos, seatId ->
                        val finished = ludoState.tokens[seatId].count { it == LudoEngine.FINISH_POS }
                        val active = ludoState.currentSeat == seatId
                        val label = if (mode == "ONLINE" && onlineRoom != null) {
                            val uid = onlineRoom.playerIds.getOrNull(seatPos)
                            onlineRoom.playerNames[uid] ?: LudoEngine.seatNameAr(seatId)
                        } else if (seatId == mySeat) myName else "AI ${LudoEngine.seatNameAr(seatId)}"
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = seatColors[seatId].copy(alpha = if (active) 0.28f else 0.12f),
                            border = BorderStroke(if (active) 2.dp else 1.dp, seatColors[seatId]),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                Text("$finished/4 ♛", color = RoyalGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Original 15x15 Interactive Canvas Ludo Board (tap directly on glowing tokens!)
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
                                var bestDist = cell * 1.35f
                                for (tIdx in movableTokens) {
                                    val (gx, gy) = LudoEngine.tokenBoardCoords(mySeat, tIdx, ludoState.tokens[mySeat][tIdx])
                                    val px = gx * cell
                                    val py = gy * cell
                                    val d = hypot(tapOffset.x - px, tapOffset.y - py)
                                    if (d < bestDist) {
                                        bestDist = d
                                        bestIdx = tIdx
                                    }
                                }
                                if (bestIdx != null) {
                                    LudoEngine.moveToken(ludoState, bestIdx)?.let { next ->
                                        vm.sounds.playCorrect()
                                        pushLudoState(next)
                                    }
                                }
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cell = size.width / 15f
                        val bgGrid = Color(0xFF131D36)
                        drawRect(bgGrid)

                        // Draw 4 corner yards
                        val yardSpecs = listOf(
                            Triple(0, 0, seatColors[0]),
                            Triple(9, 0, seatColors[1]),
                            Triple(9, 9, seatColors[2]),
                            Triple(0, 9, seatColors[3])
                        )
                        yardSpecs.forEach { (cx, cy, col) ->
                            drawRoundRect(
                                color = col.copy(alpha = 0.85f),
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

                        // Draw 52 main path squares + 8 Safe Star highlights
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
                                // Draw geometric star safe marker
                                drawCircle(RoyalGold, radius = cell * 0.22f, center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell), style = Stroke(2f))
                                drawCircle(RoyalGold, radius = cell * 0.09f, center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell))
                            }
                        }

                        // Draw 4 colored 6-step home columns
                        LudoEngine.HOME_COLUMN_COORDS.forEachIndexed { seat, coords ->
                            coords.forEach { (c, r) ->
                                drawRect(seatColors[seat].copy(alpha = 0.65f), Offset(c * cell + 1f, r * cell + 1f), Size(cell - 2f, cell - 2f))
                                drawRect(Color.White.copy(alpha = 0.25f), Offset(c * cell + 1f, r * cell + 1f), Size(cell - 2f, cell - 2f), style = Stroke(1f))
                            }
                        }

                        // Draw original 4-triangle Center Crown Finish Zone (6..9, 6..9)
                        val center = Offset(7.5f * cell, 7.5f * cell)
                        val tl = Offset(6f * cell, 6f * cell)
                        val tr = Offset(9f * cell, 6f * cell)
                        val br = Offset(9f * cell, 9f * cell)
                        val bl = Offset(6f * cell, 9f * cell)
                        val tris = listOf(
                            Triple(tl, bl, seatColors[0]),
                            Triple(tl, tr, seatColors[1]),
                            Triple(tr, br, seatColors[2]),
                            Triple(bl, br, seatColors[3])
                        )
                        tris.forEach { (p1, p2, col) ->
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

                        // Draw Yard token sockets
                        LudoEngine.YARD_TOKEN_COORDS.forEachIndexed { seat, list ->
                            list.forEach { (gx, gy) ->
                                drawCircle(seatColors[seat].copy(alpha = 0.32f), radius = cell * 0.44f, center = Offset(gx * cell, gy * cell))
                            }
                        }

                        // Draw all active tokens with glossy crown ring + glowing halo if movable!
                        ludoState.activeSeats.forEach { seat ->
                            for (tIdx in 0..3) {
                                val pos = ludoState.tokens[seat][tIdx]
                                val (gx, gy) = LudoEngine.tokenBoardCoords(seat, tIdx, pos)
                                // Slight offset if stacked with another token
                                val jitterX = ((tIdx % 2) - 0.5f) * (if (pos == LudoEngine.HOME_YARD) 0f else cell * 0.14f)
                                val jitterY = ((tIdx / 2) - 0.5f) * (if (pos == LudoEngine.HOME_YARD) 0f else cell * 0.14f)
                                val pt = Offset(gx * cell + jitterX, gy * cell + jitterY)
                                val isSelectable = isMyTurn && seat == mySeat && tIdx in movableTokens
                                if (isSelectable) {
                                    drawCircle(RoyalGold.copy(alpha = 0.42f), radius = cell * 0.52f, center = pt)
                                    drawCircle(RoyalGold, radius = cell * 0.46f, center = pt, style = Stroke(3f))
                                }
                                drawCircle(Color.Black.copy(alpha = 0.45f), radius = cell * 0.34f, center = pt + Offset(2f, 3f))
                                drawCircle(seatColors[seat], radius = cell * 0.34f, center = pt)
                                drawCircle(Color.White, radius = cell * 0.34f, center = pt, style = Stroke(2.2f))
                                drawCircle(Color.White.copy(alpha = 0.85f), radius = cell * 0.12f, center = pt)
                            }
                        }
                    }
                }

                // Bottom Dice & Quick Token Controls (Leaves clean space for Floating In-Match Chat)
                if (ludoState.winnerSeat != null) {
                    GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth().padding(bottom = 52.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                if (ludoState.winnerSeat == mySeat) "مبارك! أنت بطل اللودو الملكية!"
                                else "فاز ${LudoEngine.seatNameAr(ludoState.winnerSeat!!)} بالمباراة!",
                                color = RoyalGold,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            GameButton3D(
                                text = "مباراة جديدة",
                                onClick = {
                                    recordedMatchEnd = false
                                    pushLudoState(LudoEngine.newGame(ludoState.activeSeats.size))
                                },
                                modifier = Modifier.fillMaxWidth(),
                                height = 46.dp
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF101B34),
                        border = BorderStroke(1.2.dp, if (isMyTurn) RoyalGold else Color.Gray.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 54.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Animated Fair Dice Visual with 6-Roll Golden Glow Burst!
                            val shownVal = ludoState.diceValue ?: 6
                            val isSixRoll = ludoState.diceValue == 6
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .graphicsLayer { rotationZ = diceRotation }
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(selectedDiceStyle.bgHex))
                                    .clickable(enabled = isMyTurn && ludoState.diceValue == null) {
                                        diceSpinCounter++
                                        vm.sounds.playTick()
                                        val next = LudoEngine.applyDiceRoll(ludoState, LudoEngine.rollFairDice())
                                        // If only 1 legal token exists, still allow immediate tap or auto-show button
                                        pushLudoState(next)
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
                                            diceSpinCounter++
                                            vm.sounds.playTick()
                                            pushLudoState(LudoEngine.applyDiceRoll(ludoState, LudoEngine.rollFairDice()))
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
                                                        vm.sounds.playCorrect()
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

            // Phase 9: Non-Blocking Floating In-Match Live Chat Overlay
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
                bottomPaddingDp = 8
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
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDieFace(value: Int, pipColor: Color) {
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
