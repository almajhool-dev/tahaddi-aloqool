package com.tahaddi.aloqool.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.data.local.*
import com.tahaddi.aloqool.data.model.RoomChatMessage
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import kotlinx.coroutines.delay

/**
 * Real Playable «DOMINO» (Double-Six 28 Tiles) — Phase 6.
 * Supports:
 * - Solo vs Strategic AI Opponent (immediate 1-tap play)
 * - Online Private Room with Friend by Room Code (`game_rooms`)
 * - Online Random Matchmaking (`game_rooms`)
 * - Full Double-Six rules (7-tile deal, highest double opener, strict left/right end matching,
 *   boneyard draw, blocked pip-sum scoring, multi-round match to 100 pts, Domino leaderboard XP)
 * - Non-blocking Floating In-Match Live Chat Overlay (separate from Voice).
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

    var mode by remember { mutableStateOf("MENU") } // MENU | AI | ONLINE
    var dominoState by remember { mutableStateOf(DominoEngine.newMatch(targetScore = 100)) }
    var selectedTileIdx by remember { mutableStateOf<Int?>(null) }
    var joinCodeInput by remember { mutableStateOf("") }
    var showJoinDialog by remember { mutableStateOf(false) }
    var recordedMatchEnd by remember { mutableStateOf(false) }
    val localChatMessages = remember { mutableStateListOf<RoomChatMessage>() }

    // Sync online Firestore room state into local DominoState
    val myOnlineSeat = remember(onlineRoom, myUid) {
        if (onlineRoom == null) 0 else onlineRoom.playerIds.indexOf(myUid).coerceAtLeast(0)
    }
    LaunchedEffect(onlineRoom?.id, onlineRoom?.stateJson, onlineRoom?.status) {
        if (onlineRoom != null) {
            mode = "ONLINE"
            val parsed = DominoEngine.fromJson(onlineRoom.stateJson)
            if (parsed != null) dominoState = parsed
        }
    }

    // Record XP & Domino Leaderboard once per finished match
    LaunchedEffect(dominoState.matchWinner) {
        val mw = dominoState.matchWinner
        if (mw != null && !recordedMatchEnd) {
            recordedMatchEnd = true
            val mySeat = if (mode == "ONLINE") myOnlineSeat else 0
            vm.recordMiniGameResult("DOMINO", won = mw == mySeat)
        }
    }

    // Strategic AI Turn loop in AI mode
    LaunchedEffect(mode, dominoState.currentPlayer, dominoState.board.size, dominoState.boneyard.size, dominoState.roundWinner) {
        if (mode == "AI" && dominoState.roundWinner == null && dominoState.matchWinner == null && dominoState.currentPlayer == 1) {
            delay(650)
            val next = DominoEngine.takeAiStep(dominoState, 1)
            if (next != dominoState) {
                vm.sounds.playTick()
                dominoState = next
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (state.activeGameRoom?.gameType == "DOMINO") {
                vm.leaveOnlineMiniGameRoom()
            }
        }
    }

    fun applyMyMove(next: DominoState) {
        vm.sounds.playTick()
        selectedTileIdx = null
        dominoState = next
        if (mode == "ONLINE" && onlineRoom != null) {
            val winnerUid = next.matchWinner?.let { idx -> onlineRoom.playerIds.getOrNull(idx) }
            vm.pushOnlineMiniGameState(
                roomId = onlineRoom.id,
                stateJson = DominoEngine.toJson(next),
                status = if (next.matchWinner != null) "FINISHED" else "PLAYING",
                winnerId = winnerUid
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0A1424), Color(0xFF0B271D), Color(0xFF08141C))))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (mode == "MENU") {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White) }
                    Column(Modifier.weight(1f)) {
                        Text("لعبة الدومنة الملكية — DOMINO", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = RoyalGold)
                        Text("قواعد Double-Six الكاملة (28 قطعة • السوق • القفل وحساب النقاط)", fontSize = 11.sp, color = Color(0xFF94A3B8))
                    }
                }

                GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                    Text("اختر نمط اللعب", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = RoyalGold)
                    Spacer(Modifier.height(10.dp))
                    GameButton3D(
                        text = "لعب فوري ضد الذكاء الاصطناعي (AI)",
                        icon = Icons.Default.SmartToy,
                        onClick = {
                            recordedMatchEnd = false
                            dominoState = DominoEngine.newMatch(targetScore = 100)
                            selectedTileIdx = null
                            mode = "AI"
                            vm.sounds.playJoin()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        height = 52.dp
                    )
                    Spacer(Modifier.height(10.dp))
                    GameButton3D(
                        text = "إنشاء غرفة خاصة بكود مع صديق (أونلاين)",
                        icon = Icons.Default.GroupAdd,
                        topColor = Color(0xFF34D399),
                        bottomColor = Color(0xFF059669),
                        lipColor = Color(0xFF065F46),
                        textColor = Color.White,
                        onClick = {
                            recordedMatchEnd = false
                            val init = DominoEngine.newMatch(targetScore = 100)
                            vm.createOnlineMiniGameRoom("DOMINO", "PRIVATE", 2, DominoEngine.toJson(init))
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
                        ) {
                            Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("انضمام بكود", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                recordedMatchEnd = false
                                val init = DominoEngine.newMatch(targetScore = 100)
                                vm.findRandomOnlineMiniGameRoom("DOMINO", 2, DominoEngine.toJson(init))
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

                GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                    Text("القواعد الاحترافية المعتمدة", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "• 28 قطعة Double-Six (من [0|0] إلى [6|6])، 7 قطع لكل لاعب و14 في السوق.\n" +
                            "• يبدأ صاحب أعلى دبل، وتُطبَّق مطابقة الطرفين وتوجيه القطع تلقائياً.\n" +
                            "• السحب من السوق متاح فقط عند عدم وجود قطعة مطابقة، والتمرير بعد نفاد السوق.\n" +
                            "• عند القفل يفوز الأقل مجموع نقاط ويحصد الفرق، والفائز بالمباراة يحصل على XP وتصنيف الدومنة!",
                        fontSize = 12.sp,
                        lineHeight = 19.sp
                    )
                }
            }
        } else {
            val mySeat = if (mode == "ONLINE") myOnlineSeat else 0
            val oppSeat = 1 - mySeat
            val myHand = dominoState.hands.getOrElse(mySeat) { emptyList() }
            val oppCount = dominoState.hands.getOrElse(oppSeat) { emptyList() }.size
            val oppName = if (mode == "ONLINE" && onlineRoom != null) {
                val oppUid = onlineRoom.playerIds.getOrNull(oppSeat)
                if (oppUid != null) onlineRoom.playerNames[oppUid] ?: "منافس" else "بانتظار منافس..."
            } else "الذكاء الاصطناعي"
            val waitingOnlineGuest = mode == "ONLINE" && (onlineRoom?.playerIds?.size ?: 0) < 2
            val isMyTurn = !waitingOnlineGuest && dominoState.roundWinner == null && dominoState.matchWinner == null && dominoState.currentPlayer == mySeat
            val myLegalMoves = remember(dominoState, mySeat) { DominoEngine.legalMoves(dominoState, mySeat) }
            val playableIndices = remember(myLegalMoves) { myLegalMoves.map { it.tileIndex }.toSet() }

            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Top Bar + Scoreboard + Online Room Code
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        if (mode == "ONLINE") vm.leaveOnlineMiniGameRoom()
                        mode = "MENU"
                    }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("DOMINO • جولة ${dominoState.roundNumber}", color = RoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        Text(dominoState.lastActionAr, color = Color(0xFFCBD5E1), fontSize = 11.sp, maxLines = 1)
                    }
                    if (onlineRoom != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RoyalGold.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, RoyalGold),
                            modifier = Modifier.clickable {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cb.setPrimaryClip(ClipData.newPlainText("Domino Code", onlineRoom.code))
                            }
                        ) {
                            Text("كود: ${onlineRoom.code}", color = RoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                }

                // Opponent & My Scores Bar
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF102032),
                    border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(myName, color = if (isMyTurn) RoyalGold else Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            Text("نقاطك: ${dominoState.scores[mySeat]} / ${dominoState.targetScore}", color = RoyalEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Surface(shape = RoundedCornerShape(10.dp), color = RoyalGold.copy(alpha = 0.16f)) {
                            Text(
                                "السوق: ${dominoState.boneyard.size}",
                                color = RoyalGold,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(oppName, color = if (!isMyTurn && dominoState.roundWinner == null) RoyalGold else Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            Text("نقاطه: ${dominoState.scores[oppSeat]} • قطع: $oppCount", color = Color(0xFF94A3B8), fontSize = 11.sp)
                        }
                    }
                }

                if (waitingOnlineGuest && onlineRoom != null) {
                    GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                        Text("شارك الكود (${onlineRoom.code}) مع صديقك ليبدأ اللعب فوراً!", color = RoyalGold, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                }

                // Felt Domino Table Area (Scrollable horizontal chain + glowing Left/Right drop controls)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.radialGradient(listOf(Color(0xFF0E5A3E), Color(0xFF083B28), Color(0xFF052418))))
                        .border(4.dp, Color(0xFF6B3E26), RoundedCornerShape(22.dp))
                        .padding(12.dp)
                ) {
                    if (dominoState.board.isEmpty()) {
                        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("الطاولة جاهزة", color = RoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                            Text("اختر أي قطعة من يدك لافتتاح الجولة", color = Color(0xFFD1FAE5), fontSize = 12.sp)
                        }
                    } else {
                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Surface(shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = 0.45f)) {
                                    Text("الطرف الأيسر: ${dominoState.leftEnd}", color = RoyalGold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                }
                                Surface(shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = 0.45f)) {
                                    Text("الطرف الأيمن: ${dominoState.rightEnd}", color = RoyalGold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                dominoState.board.forEach { tile ->
                                    DominoTileGraphic(
                                        tile = tile,
                                        horizontal = !tile.isDouble,
                                        highlight = false,
                                        modifier = if (tile.isDouble) Modifier.size(34.dp, 64.dp) else Modifier.size(64.dp, 34.dp)
                                    )
                                }
                            }
                            // Explicit Left/Right end placement bar when selected tile can go on both ends
                            val selIdx = selectedTileIdx
                            if (isMyTurn && selIdx != null && selIdx in myHand.indices) {
                                val selTile = myHand[selIdx]
                                val canL = DominoEngine.canPlaceOnEnd(dominoState, selTile, DominoEnd.LEFT)
                                val canR = DominoEngine.canPlaceOnEnd(dominoState, selTile, DominoEnd.RIGHT)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (canL) {
                                        Button(
                                            onClick = { DominoEngine.playTile(dominoState, mySeat, selIdx, DominoEnd.LEFT)?.let(::applyMyMove) },
                                            colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color.Black),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("ضع على اليسار (${dominoState.leftEnd})", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp) }
                                    }
                                    if (canR) {
                                        Button(
                                            onClick = { DominoEngine.playTile(dominoState, mySeat, selIdx, DominoEnd.RIGHT)?.let(::applyMyMove) },
                                            colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald, contentColor = Color.White),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("ضع على اليمين (${dominoState.rightEnd})", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp) }
                                    }
                                }
                            } else {
                                Spacer(Modifier.height(4.dp))
                            }
                        }
                    }
                }

                // Round / Match Finished Banner
                if (dominoState.roundWinner != null) {
                    GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                when {
                                    dominoState.matchWinner == mySeat -> "ألف مبروك! فزت بمباراة الدومنة!"
                                    dominoState.matchWinner != null -> "انتهت المباراة لصالح $oppName"
                                    dominoState.roundWinner == mySeat -> "فزت بهذه الجولة!"
                                    dominoState.roundWinner == -1 -> "تعادل في قفل الطاولة — أعد الجولة"
                                    else -> "فاز $oppName بهذه الجولة"
                                },
                                color = RoyalGold,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            GameButton3D(
                                text = if (dominoState.matchWinner != null) "مباراة جديدة" else "الجولة التالية",
                                onClick = {
                                    if (dominoState.matchWinner != null) {
                                        recordedMatchEnd = false
                                        applyMyMove(DominoEngine.newMatch(targetScore = 100))
                                    } else {
                                        applyMyMove(
                                            DominoEngine.dealRound(
                                                scores = dominoState.scores,
                                                roundNumber = dominoState.roundNumber + 1,
                                                targetScore = dominoState.targetScore
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                height = 46.dp
                            )
                        }
                    }
                }

                // Draw / Pass Action Bar when player has no legal move
                if (isMyTurn && myLegalMoves.isEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (dominoState.boneyard.isNotEmpty()) {
                            GameButton3D(
                                text = "سحب قطعة من السوق (${dominoState.boneyard.size})",
                                icon = Icons.Default.AddBox,
                                onClick = { DominoEngine.drawFromBoneyard(dominoState, mySeat)?.let(::applyMyMove) },
                                modifier = Modifier.fillMaxWidth(),
                                height = 46.dp
                            )
                        } else {
                            GameButton3D(
                                text = "تمرير الدور (لا توجد قطعة مطابقة)",
                                icon = Icons.Default.SkipNext,
                                topColor = Color(0xFFF87171),
                                bottomColor = Color(0xFFDC2626),
                                lipColor = Color(0xFF7F1D1D),
                                textColor = Color.White,
                                onClick = { DominoEngine.passTurn(dominoState, mySeat)?.let(::applyMyMove) },
                                modifier = Modifier.fillMaxWidth(),
                                height = 46.dp
                            )
                        }
                    }
                }

                // Player Hand Tiles Tray (Horizontal scroll, glowing playable borders, 1-tap play if single legal end!)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF0E172A),
                    border = BorderStroke(1.2.dp, if (isMyTurn) RoyalGold else Color.Gray.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 54.dp)
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text(
                            if (isMyTurn) "قطعك (${myHand.size}) — اضغط على قطعة مضيئة للعبها" else "قطعك (${myHand.size}) — بانتظار دورك...",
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
                                        .clickable(enabled = playable) {
                                            val canL = DominoEngine.canPlaceOnEnd(dominoState, tile, DominoEnd.LEFT)
                                            val canR = DominoEngine.canPlaceOnEnd(dominoState, tile, DominoEnd.RIGHT)
                                            if (dominoState.board.isEmpty() || (canL && !canR)) {
                                                DominoEngine.playTile(dominoState, mySeat, idx, if (canL) DominoEnd.LEFT else DominoEnd.RIGHT)?.let(::applyMyMove)
                                            } else if (canR && !canL) {
                                                DominoEngine.playTile(dominoState, mySeat, idx, DominoEnd.RIGHT)?.let(::applyMyMove)
                                            } else {
                                                selectedTileIdx = if (isSelected) null else idx
                                            }
                                        }
                                ) {
                                    DominoTileGraphic(
                                        tile = tile,
                                        horizontal = false,
                                        highlight = playable || isSelected,
                                        selected = isSelected,
                                        modifier = Modifier.size(44.dp, 82.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Phase 9: Non-Blocking Floating In-Match Live Chat Overlay (works in BOTH Online & Solo without pausing!)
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
                bottomPaddingDp = 8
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
}

@Composable
private fun DominoTileGraphic(
    tile: DominoTile,
    horizontal: Boolean,
    highlight: Boolean,
    selected: Boolean = false,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        selected -> RoyalEmerald
        highlight -> RoyalGold
        else -> Color(0xFFCBD5E1)
    }
    Canvas(modifier = modifier) {
        val r = CornerRadius(12f, 12f)
        // Shadow
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.35f),
            topLeft = Offset(3f, 4f),
            size = size,
            cornerRadius = r
        )
        // Ivory body
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFFFFDF7), Color(0xFFF1EBDC))),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = r
        )
        drawRoundRect(
            color = borderColor,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = r,
            style = Stroke(width = if (highlight || selected) 4.5f else 2f)
        )
        if (horizontal) {
            val midX = size.width / 2f
            drawLine(Color(0xFF94A3B8), Offset(midX, 6f), Offset(midX, size.height - 6f), strokeWidth = 2.5f)
            drawPips(tile.left, Offset(0f, 0f), Size(midX, size.height))
            drawPips(tile.right, Offset(midX, 0f), Size(midX, size.height))
        } else {
            val midY = size.height / 2f
            drawLine(Color(0xFF94A3B8), Offset(6f, midY), Offset(size.width - 6f, midY), strokeWidth = 2.5f)
            drawPips(tile.left, Offset(0f, 0f), Size(size.width, midY))
            drawPips(tile.right, Offset(0f, midY), Size(size.width, midY))
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPips(value: Int, origin: Offset, box: Size) {
    val cx = origin.x + box.width * 0.5f
    val cy = origin.y + box.height * 0.5f
    val dx = box.width * 0.26f
    val dy = box.height * 0.26f
    val rad = (minOf(box.width, box.height) * 0.105f).coerceAtLeast(2.4f)
    val pipColor = when (value) {
        1 -> Color(0xFFDC2626)
        6 -> Color(0xFF0F172A)
        5 -> Color(0xFF1D4ED8)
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
