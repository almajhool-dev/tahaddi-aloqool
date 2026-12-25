package com.tahaddi.aloqool.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.data.local.*
import com.tahaddi.aloqool.data.model.RoomChatMessage
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Real Playable «BILLIARDS — 8-BALL POOL» with 60FPS 2D Rigid-Body Physics (Phase 8).
 * Features:
 * - Touch/drag 360° aiming directly on the pool table + dotted aiming ray + ghost ball + predicted deflection line
 * - Fine-tune aim buttons (◀ / ▶), pull-back Cue Stick animation, Power Slider & Strike button
 * - Authentic 60Hz sub-stepped collisions, rail bounce, cloth friction, 6 pockets, 8-Ball Solids/Stripes & Scratch rules
 * - 4 selectable Table & Cue themes
 * - Solo vs Smart AI + Online Private Code Room + Online Random Matchmaking + Billiards XP/Leaderboard + In-Match Chat!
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

    var mode by remember { mutableStateOf("MENU") } // MENU | AI | ONLINE
    var selectedTheme by remember { mutableStateOf(BilliardsPhysicsEngine.tableThemes.first()) }
    var poolState by remember { mutableStateOf(BilliardsPhysicsEngine.newRack()) }
    var aimAngle by remember { mutableFloatStateOf((-PI / 2.0).toFloat()) }
    var shotPower by remember { mutableFloatStateOf(0.68f) }
    var joinCodeInput by remember { mutableStateOf("") }
    var showJoinDialog by remember { mutableStateOf(false) }
    var recordedMatchEnd by remember { mutableStateOf(false) }
    val localChatMessages = remember { mutableStateListOf<RoomChatMessage>() }

    val myOnlineSeat = remember(onlineRoom, myUid) {
        if (onlineRoom == null) 0 else onlineRoom.playerIds.indexOf(myUid).coerceAtLeast(0)
    }

    LaunchedEffect(onlineRoom?.id, onlineRoom?.stateJson, onlineRoom?.status) {
        if (onlineRoom != null) {
            mode = "ONLINE"
            val parsed = BilliardsPhysicsEngine.fromJson(onlineRoom.stateJson)
            if (parsed != null && !poolState.isMoving) {
                poolState = parsed
            }
        }
    }

    LaunchedEffect(poolState.winner) {
        val w = poolState.winner
        if (w != null && !recordedMatchEnd) {
            recordedMatchEnd = true
            val mySeat = if (mode == "ONLINE") myOnlineSeat else 0
            vm.recordMiniGameResult("BILLIARDS", won = w == mySeat)
        }
    }

    // Real 60Hz Physics Animation Loop whenever any ball is in motion!
    LaunchedEffect(poolState.isMoving) {
        if (!poolState.isMoving) return@LaunchedEffect
        var lastSfxMs = 0L
        while (poolState.isMoving) {
            val res = BilliardsPhysicsEngine.stepFrame(poolState, 1f / 60f)
            val now = System.currentTimeMillis()
            if (res.newlyPocketedIds.isNotEmpty()) {
                vm.sounds.playCorrect()
                lastSfxMs = now
            } else if (res.ballCollisionCount > 0 && now - lastSfxMs > 90L) {
                vm.sounds.playTick()
                lastSfxMs = now
            }
            poolState = res.state
            if (!res.state.isMoving) {
                // Push settled board state to Firestore for Online opponent!
                if (mode == "ONLINE" && onlineRoom != null) {
                    val winUid = res.state.winner?.let { idx -> onlineRoom.playerIds.getOrNull(idx) }
                    vm.pushOnlineMiniGameState(
                        roomId = onlineRoom.id,
                        stateJson = BilliardsPhysicsEngine.toJson(res.state),
                        status = if (res.state.winner != null) "FINISHED" else "PLAYING",
                        winnerId = winUid
                    )
                }
                break
            }
            delay(16L)
        }
    }

    // Smart AI Shot Execution in AI Mode
    LaunchedEffect(mode, poolState.currentPlayer, poolState.isMoving, poolState.winner) {
        if (mode == "AI" && !poolState.isMoving && poolState.winner == null && poolState.currentPlayer == 1) {
            delay(800)
            val (aiAngle, aiPower) = BilliardsPhysicsEngine.computeAiShot(poolState, aiPlayer = 1)
            aimAngle = aiAngle
            shotPower = aiPower
            vm.sounds.playTick()
            poolState = BilliardsPhysicsEngine.shootCueBall(poolState, aiAngle, aiPower)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (state.activeGameRoom?.gameType == "BILLIARDS") {
                vm.leaveOnlineMiniGameRoom()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0A1020), Color(0xFF0A1D29), Color(0xFF070D1A))))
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
                        Text("البليارد الملكي — 8-BALL BILLIARDS", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = RoyalGold)
                        Text("محرك فيزياء 2D حقيقي 60FPS • تصادم مرن • 6 جيوب • قواعد 8-Ball الكاملة", fontSize = 11.sp, color = Color(0xFF94A3B8))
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
                        text = "لعب فوري ضد الذكاء الاصطناعي (8-Ball AI)",
                        icon = Icons.Default.SmartToy,
                        onClick = {
                            recordedMatchEnd = false
                            poolState = BilliardsPhysicsEngine.newRack()
                            aimAngle = (-PI / 2.0).toFloat()
                            mode = "AI"
                            vm.sounds.playJoin()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        height = 52.dp
                    )
                    Spacer(Modifier.height(10.dp))
                    GameButton3D(
                        text = "إنشاء غرفة بليارد خاصة بكود مع صديق",
                        icon = Icons.Default.GroupAdd,
                        topColor = Color(0xFF34D399),
                        bottomColor = Color(0xFF059669),
                        lipColor = Color(0xFF065F46),
                        textColor = Color.White,
                        onClick = {
                            recordedMatchEnd = false
                            val init = BilliardsPhysicsEngine.newRack()
                            vm.createOnlineMiniGameRoom("BILLIARDS", "PRIVATE", 2, BilliardsPhysicsEngine.toJson(init))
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
                                val init = BilliardsPhysicsEngine.newRack()
                                vm.findRandomOnlineMiniGameRoom("BILLIARDS", 2, BilliardsPhysicsEngine.toJson(init))
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("منافس عشوائي", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    }
                }
            }
        } else {
            val mySeat = if (mode == "ONLINE") myOnlineSeat else 0
            val oppSeat = 1 - mySeat
            val waitingOnline = mode == "ONLINE" && (onlineRoom?.playerIds?.size ?: 0) < 2
            val isMyTurn = !waitingOnline && !poolState.isMoving && poolState.winner == null && poolState.currentPlayer == mySeat
            val myGroupAr = when (poolState.playerGroups[mySeat]) {
                "SOLIDS" -> "كراتك: كاملة (1–7)"
                "STRIPES" -> "كراتك: مخططة (9–15)"
                else -> "الطاولة مفتوحة"
            }
            val oppName = if (mode == "ONLINE" && onlineRoom != null) {
                onlineRoom.playerNames[onlineRoom.playerIds.getOrNull(oppSeat)] ?: "منافس"
            } else "الذكاء الاصطناعي"
            val aimGuide = remember(poolState, aimAngle, isMyTurn) {
                if (isMyTurn) BilliardsPhysicsEngine.computeAimPreview(poolState, aimAngle) else null
            }

            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Top Bar + Player Groups + Online Code
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        if (mode == "ONLINE") vm.leaveOnlineMiniGameRoom()
                        mode = "MENU"
                    }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            "8-BALL • $myGroupAr",
                            color = RoyalGold,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                        Text(poolState.statusAr, color = Color(0xFFCBD5E1), fontSize = 11.sp, maxLines = 1)
                    }
                    if (onlineRoom != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RoyalGold.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, RoyalGold),
                            modifier = Modifier.clickable {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cb.setPrimaryClip(ClipData.newPlainText("Billiards Code", onlineRoom.code))
                            }
                        ) {
                            Text("كود: ${onlineRoom.code}", color = RoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                }

                // Interactive 2D Physics Billiards Canvas Table (Touch/Drag to aim 360°!)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(BilliardsPhysicsEngine.TABLE_W / BilliardsPhysicsEngine.TABLE_H)
                            .clip(RoundedCornerShape(18.dp))
                            .pointerInput(isMyTurn, poolState.balls) {
                                detectTapGestures { tap ->
                                    if (!isMyTurn) return@detectTapGestures
                                    val cue = poolState.balls.firstOrNull { it.isCue && !it.pocketed } ?: return@detectTapGestures
                                    val scale = size.width / BilliardsPhysicsEngine.TABLE_W
                                    val tx = tap.x / scale
                                    val ty = tap.y / scale
                                    aimAngle = atan2(ty - cue.y, tx - cue.x)
                                }
                            }
                            .pointerInput(isMyTurn, poolState.balls) {
                                detectDragGestures { change, _ ->
                                    if (!isMyTurn) return@detectDragGestures
                                    change.consume()
                                    val cue = poolState.balls.firstOrNull { it.isCue && !it.pocketed } ?: return@detectDragGestures
                                    val scale = size.width / BilliardsPhysicsEngine.TABLE_W
                                    val tx = change.position.x / scale
                                    val ty = change.position.y / scale
                                    aimAngle = atan2(ty - cue.y, tx - cue.x)
                                }
                            }
                    ) {
                        val railPx = size.width * 0.055f
                        val playW = size.width - railPx * 2f
                        val playH = size.height - railPx * 2f
                        val sx = playW / BilliardsPhysicsEngine.TABLE_W
                        val sy = playH / BilliardsPhysicsEngine.TABLE_H
                        fun toScreen(x: Float, y: Float) = Offset(railPx + x * sx, railPx + y * sy)

                        // Outer Mahogany/Obsidian Rail Frame
                        drawRoundRect(
                            color = Color(selectedTheme.railHex),
                            topLeft = Offset.Zero,
                            size = size,
                            cornerRadius = CornerRadius(24f, 24f)
                        )
                        // Inner Felt Cloth with spotlight radial gradient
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
                        drawCircle(
                            color = Color.White.copy(alpha = 0.22f),
                            radius = 4f,
                            center = toScreen(0.5f, BilliardsPhysicsEngine.TABLE_H * 0.28f)
                        )

                        // 6 Pockets
                        val pktPx = BilliardsPhysicsEngine.POCKET_RADIUS * sx
                        BilliardsPhysicsEngine.POCKETS.forEach { (px, py) ->
                            val c = toScreen(px, py)
                            drawCircle(Color(0xFF020617), radius = pktPx, center = c)
                            drawCircle(RoyalGold.copy(alpha = 0.55f), radius = pktPx, center = c, style = Stroke(2.2f))
                        }

                        // Aiming Line + Ghost Ball + Deflection Guide + Pull-back Cue Stick
                        val cue = poolState.balls.firstOrNull { it.isCue && !it.pocketed }
                        if (isMyTurn && cue != null && aimGuide != null) {
                            val cuePt = toScreen(cue.x, cue.y)
                            val hitPt = toScreen(aimGuide.hitX, aimGuide.hitY)
                            drawLine(
                                color = Color.White.copy(alpha = 0.75f),
                                start = cuePt,
                                end = hitPt,
                                strokeWidth = 2.4f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                            )
                            val rPx = BilliardsPhysicsEngine.BALL_RADIUS * sx
                            drawCircle(Color.White.copy(alpha = 0.45f), radius = rPx, center = hitPt, style = Stroke(2f))
                            if (aimGuide.targetBallId != null) {
                                val tgtBall = poolState.balls.firstOrNull { it.id == aimGuide.targetBallId }
                                if (tgtBall != null) {
                                    drawLine(
                                        color = RoyalGold.copy(alpha = 0.85f),
                                        start = toScreen(tgtBall.x, tgtBall.y),
                                        end = toScreen(aimGuide.deflectX, aimGuide.deflectY),
                                        strokeWidth = 3f
                                    )
                                }
                            }
                            // Cue Stick drawn behind cue ball scaled by shotPower pullback!
                            val pullback = (0.06f + shotPower * 0.14f) * sx
                            val stickLen = 0.42f * sx
                            val dirX = cos(aimAngle)
                            val dirY = sin(aimAngle)
                            val tip = Offset(cuePt.x - dirX * pullback, cuePt.y - dirY * pullback)
                            val butt = Offset(cuePt.x - dirX * (pullback + stickLen), cuePt.y - dirY * (pullback + stickLen))
                            drawLine(
                                color = Color(selectedTheme.cueHex),
                                start = tip,
                                end = butt,
                                strokeWidth = 7f,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = Color(0xFF38BDF8),
                                start = tip,
                                end = Offset(tip.x - dirX * 8f, tip.y - dirY * 8f),
                                strokeWidth = 7.5f,
                                cap = StrokeCap.Round
                            )
                        }

                        // Draw all active numbered balls with 3D specular highlight & stripe band!
                        val ballRadPx = BilliardsPhysicsEngine.BALL_RADIUS * sx
                        poolState.balls.forEach { b ->
                            if (b.pocketed) return@forEach
                            val pt = toScreen(b.x, b.y)
                            val col = Color(BilliardsPhysicsEngine.ballColorHex(b.id))
                            // Shadow
                            drawCircle(Color.Black.copy(alpha = 0.4f), radius = ballRadPx, center = pt + Offset(2.5f, 3f))
                            if (b.isStripe) {
                                // White base + colored middle band
                                drawCircle(Color(0xFFFFFDF7), radius = ballRadPx, center = pt)
                                drawCircle(col, radius = ballRadPx * 0.72f, center = pt)
                            } else {
                                drawCircle(col, radius = ballRadPx, center = pt)
                            }
                            if (!b.isCue) {
                                // Center number badge circle
                                drawCircle(Color.White.copy(alpha = 0.9f), radius = ballRadPx * 0.38f, center = pt)
                                if (b.isEight) {
                                    drawCircle(Color.Black, radius = ballRadPx * 0.18f, center = pt)
                                }
                            }
                            // Glossy 3D highlight
                            drawCircle(
                                Color.White.copy(alpha = 0.45f),
                                radius = ballRadPx * 0.26f,
                                center = pt + Offset(-ballRadPx * 0.28f, -ballRadPx * 0.28f)
                            )
                        }
                    }
                }

                // Bottom Shot Power + Fine-Tune Aim + Strike Control (or Winner Banner)
                if (poolState.winner != null) {
                    GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth().padding(bottom = 52.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                if (poolState.winner == mySeat) "مبارك! فزت بمباراة البليارد 8-Ball!" else "فاز $oppName بمباراة البليارد",
                                color = RoyalGold,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            GameButton3D(
                                text = "مباراة جديدة (رصّ الكرات)",
                                onClick = {
                                    recordedMatchEnd = false
                                    val fresh = BilliardsPhysicsEngine.newRack()
                                    poolState = fresh
                                    if (mode == "ONLINE" && onlineRoom != null) {
                                        vm.pushOnlineMiniGameState(onlineRoom.id, BilliardsPhysicsEngine.toJson(fresh), "PLAYING", null)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                height = 44.dp
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF0E172A),
                        border = BorderStroke(1.2.dp, if (isMyTurn) RoyalGold else Color.Gray.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 54.dp)
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IconButton(
                                    onClick = { aimAngle -= 0.045f },
                                    enabled = isMyTurn,
                                    modifier = Modifier.size(34.dp)
                                ) { Icon(Icons.Default.RotateLeft, contentDescription = "يسار", tint = RoyalGold) }
                                Text("القوة ${(shotPower * 100).toInt()}%", fontSize = 11.sp, color = RoyalGold, fontWeight = FontWeight.Bold)
                                Slider(
                                    value = shotPower,
                                    onValueChange = { shotPower = it },
                                    valueRange = 0.15f..1.0f,
                                    enabled = isMyTurn,
                                    modifier = Modifier.weight(1f).height(26.dp)
                                )
                                IconButton(
                                    onClick = { aimAngle += 0.045f },
                                    enabled = isMyTurn,
                                    modifier = Modifier.size(34.dp)
                                ) { Icon(Icons.Default.RotateRight, contentDescription = "يمين", tint = RoyalGold) }
                            }
                            GameButton3D(
                                text = when {
                                    waitingOnline -> "بانتظار صديقك بكود الغرفة..."
                                    poolState.isMoving -> "الكرات تتحرك..."
                                    isMyTurn -> "اضرب الكرة الآن! (${(shotPower * 100).toInt()}%)"
                                    else -> "دور $oppName..."
                                },
                                icon = Icons.Default.Sports,
                                enabled = isMyTurn,
                                onClick = {
                                    vm.sounds.playTick()
                                    poolState = BilliardsPhysicsEngine.shootCueBall(poolState, aimAngle, shotPower)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                height = 44.dp
                            )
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
                bottomPaddingDp = 8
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
}
