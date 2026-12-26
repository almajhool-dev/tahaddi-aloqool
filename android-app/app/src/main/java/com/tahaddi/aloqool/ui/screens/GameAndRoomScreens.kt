package com.tahaddi.aloqool.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun CategorySelectionScreen(
    state: UiState,
    vm: GameViewModel,
    onBack: () -> Unit,
    onNext: () -> Unit
) {
    val lang = state.language
    val draft = state.setupDraft

    LaunchedEffect(draft.allowEmbarrassing) {
        vm.refreshCategories(includeSensitive = draft.allowEmbarrassing)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = null) }
            Text(tr(lang, "اختر تصنيف الأسئلة", "Choose Question Category"), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(tr(lang, "تضمين الأسئلة المحرجة والنقاشية", "Include Embarrassing & Debate"), fontSize = 13.sp)
            Switch(
                checked = draft.allowEmbarrassing,
                onCheckedChange = { enabled ->
                    vm.updateSetupDraft { it.copy(allowEmbarrassing = enabled) }
                }
            )
        }

        var favCategories by remember { mutableStateOf(vm.session.getFavoriteCategoryIds()) }
        val sortedCategories = remember(state.categories, favCategories) {
            state.categories.sortedByDescending { it.id in favCategories }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(sortedCategories, key = { it.id }) { cat ->
                val selected = draft.categoryId == cat.id
                val isFav = cat.id in favCategories
                val accent = runCatching { Color(android.graphics.Color.parseColor(cat.colorHex)) }.getOrDefault(RoyalBlue)
                Card(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(if (selected) 2.5.dp else 1.dp, if (selected) RoyalGold else accent.copy(alpha = 0.4f)),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) RoyalGold.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier
                        .height(126.dp)
                        .clickable { vm.updateSetupDraft { it.copy(categoryId = cat.id) } }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Text(
                                    tr(lang, "${cat.counts.total} سؤال", "${cat.counts.total} Qs"),
                                    fontSize = 10.sp,
                                    color = RoyalGold,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(
                                onClick = {
                                    favCategories = vm.session.toggleFavoriteCategory(cat.id)
                                },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = tr(lang, "مفضل", "Favorite"),
                                    tint = if (isFav) RoyalGold else Color.Gray,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            if (lang == "en") cat.nameEn else cat.nameAr,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            maxLines = 2
                        )
                        Text(
                            if (lang == "en") cat.descriptionEn else cat.descriptionAr,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onNext,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text(tr(lang, "التالي: اختيار مستوى الصعوبة والإعدادات", "Next: Difficulty & Room Settings"), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun DifficultySetupScreen(
    state: UiState,
    vm: GameViewModel,
    onBack: () -> Unit
) {
    val lang = state.language
    val draft = state.setupDraft

    val difficulties = listOf(
        Triple("easy", tr(lang, "سهل — معلومات واضحة", "Easy — Clear Fundamentals"), tr(lang, "معرفة عامة أساسية وممتعة بدون تعقيد (+12 / خطأ −3)", "Accessible fundamentals & warm-up (+12 / wrong -3)")),
        Triple("medium", tr(lang, "متوسط — معرفة وتحليل", "Medium — Knowledge & Reasoning"), tr(lang, "يحتاج تركيزاً وفهماً دقيقاً بلا أسئلة سطحية (+20 / خطأ −4)", "Solid knowledge & precision, zero trivial fillers (+20 / wrong -4)")),
        Triple("hard", tr(lang, "صعب — النخبة والعباقرة", "Hard — Specialist & Genius"), tr(lang, "أسئلة متخصصة عميقة واستنتاج نادر فقط — لا ينزل للسهل أبداً (+35 / خطأ −6)", "Deep specialist, analytical & genius questions only (+35 / wrong -6)"))
    )
    val normalizedCurrent = com.tahaddi.aloqool.data.local.QuestionEngineLogic.normalizeThreeTier(draft.difficulty)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = null) }
                Text(tr(lang, "مستوى الصعوبة وإعدادات المباراة", "Difficulty & Match Setup"), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        items(difficulties) { (key, title, desc) ->
            val selected = normalizedCurrent == key
            Card(
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(if (selected) 2.5.dp else 1.dp, if (selected) RoyalGold else Color.Gray.copy(alpha = 0.3f)),
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) RoyalGold.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.updateSetupDraft { it.copy(difficulty = key) } }
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selected, onClick = { vm.updateSetupDraft { it.copy(difficulty = key) } })
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        Text(desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${tr(lang, "عدد الجولات لكل لاعب", "Rounds per player")}: ${draft.roundsPerPlayer}", fontWeight = FontWeight.Bold)
                    Slider(
                        value = draft.roundsPerPlayer.toFloat(),
                        onValueChange = { v -> vm.updateSetupDraft { it.copy(roundsPerPlayer = v.roundToInt()) } },
                        valueRange = 2f..10f,
                        steps = 7
                    )

                    Text("${tr(lang, "وقت الإجابة", "Answer time limit")}: ${draft.timeLimitSeconds}s", fontWeight = FontWeight.Bold)
                    Slider(
                        value = draft.timeLimitSeconds.toFloat(),
                        onValueChange = { v -> vm.updateSetupDraft { it.copy(timeLimitSeconds = v.roundToInt()) } },
                        valueRange = 15f..60f,
                        steps = 8
                    )

                    if (draft.mode != "CHALLENGE") {
                        Text("${tr(lang, "أقصى عدد للاعبين بالغرفة", "Max Room Players")}: ${draft.maxPlayers}", fontWeight = FontWeight.Bold)
                        Slider(
                            value = draft.maxPlayers.toFloat(),
                            onValueChange = { v -> vm.updateSetupDraft { it.copy(maxPlayers = v.roundToInt()) } },
                            valueRange = 2f..6f,
                            steps = 3
                        )

                        OutlinedTextField(
                            value = draft.roomName,
                            onValueChange = { v -> vm.updateSetupDraft { it.copy(roomName = v) } },
                            label = { Text(tr(lang, "اسم الغرفة (اختياري)", "Room Name (optional)")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(tr(lang, "تفعيل الدردشة الصوتية المباشرة", "Enable Live Voice Chat"), fontWeight = FontWeight.Bold)
                            Switch(
                                checked = draft.voiceEnabled,
                                onCheckedChange = { v -> vm.updateSetupDraft { it.copy(voiceEnabled = v) } }
                            )
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(tr(lang, "السماح للآخرين بالمشاهدة فقط", "Allow Spectators (View-Only)"), fontWeight = FontWeight.Bold)
                                Text(
                                    tr(lang, "المشاهد يرى المباراة فقط ولا يسمع صوتكم ولا يقرأ رسائلكم", "Spectators can ONLY watch — zero voice or chat access"),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = draft.allowSpectators,
                                onCheckedChange = { v -> vm.updateSetupDraft { it.copy(allowSpectators = v) } }
                            )
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = { vm.confirmSetupAndProceed() },
                enabled = !state.loading,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color(0xFF111827)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Text(
                    when (draft.mode) {
                        "CHALLENGE" -> tr(lang, "إرسال طلب التحدي الآن", "Send Challenge Now")
                        "EDIT_ROOM" -> tr(lang, "تحديث إعدادات الغرفة", "Save Room Settings")
                        else -> tr(lang, "إنشاء الغرفة والبدء", "Create Room")
                    },
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp
                )
            }
        }
    }
}

@Composable
fun RoomsBrowserScreen(state: UiState, vm: GameViewModel, onBack: () -> Unit) {
    val lang = state.language
    LaunchedEffect(Unit) { vm.refreshPublicRooms() }

    val allRooms = remember(state.publicRooms, state.spectatableRooms) {
        (state.publicRooms + state.spectatableRooms).distinctBy { it.id }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = null) }
                Text(tr(lang, "غرف اللعب والمشاهدة الحية", "Live Rooms & Spectate"), fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
            }
            IconButton(onClick = { vm.refreshPublicRooms() }) { Icon(Icons.Default.Refresh, contentDescription = null) }
        }

        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { vm.startCreateRoomFlow("PUBLIC") },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(tr(lang, "إنشاء غرفة عامة مع دردشة صوتية", "Create Public Voice Room"), fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))

        if (allRooms.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(tr(lang, "لا توجد غرف متاحة حالياً — أنشئ أول غرفة!", "No live rooms yet — create the first one!"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(allRooms, key = { it.id }) { r ->
                    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(r.name, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                                    Text(
                                        "${tr(lang, "الكود", "Code")}: ${r.code} • ${r.members.size}/${r.maxPlayers} • ${DesignStudioCatalog.arabicDifficultyName(r.difficulty)}" +
                                            if (r.allowSpectators) " • 👁 ${r.spectatorIds.size}" else "",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (r.visibility == "PUBLIC" && r.status == "WAITING" && r.members.size < r.maxPlayers) {
                                    Button(onClick = { vm.joinPublicRoom(r.id) }) {
                                        Text(tr(lang, "انضمام", "Join"))
                                    }
                                }
                            }
                            if (r.allowSpectators) {
                                OutlinedButton(
                                    onClick = { vm.watchRoomAsSpectator(r.id) },
                                    modifier = Modifier.fillMaxWidth(),
                                    border = BorderStroke(1.dp, RoyalGold)
                                ) {
                                    Icon(Icons.Default.Visibility, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(tr(lang, "مشاهدة المباراة فقط (بدون صوت أو دردشة)", "Watch Only (No Voice/Chat)"), color = RoyalGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RoomLobbyScreen(
    state: UiState,
    vm: GameViewModel,
    onRequestMicPermission: () -> Unit,
    onEditSettings: () -> Unit
) {
    val lang = state.language
    val room = state.activeRoom
    if (room == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.MeetingRoom, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(36.dp))
                    Text(tr(lang, "انتهت جلسة الغرفة أو تم إغلاقها", "Room session ended or closed"), fontWeight = FontWeight.ExtraBold, color = RoyalGold)
                    GameButton3D(
                        text = tr(lang, "العودة للرئيسية", "Back to Home"),
                        onClick = { vm.leaveActiveRoom() },
                        modifier = Modifier.fillMaxWidth(),
                        height = 44.dp
                    )
                }
            }
        }
        return
    }
    val myId = state.user?.id ?: ""
    val isSpectating = state.isSpectating
    val isHost = !isSpectating && room.hostId == myId
    val inVoice by vm.inVoice.collectAsState()
    val micMuted by vm.micMuted.collectAsState()
    val speakerOn by vm.speakerOn.collectAsState()
    val voiceStatus by vm.voiceStatus.collectAsState()
    val locallyMutedPeers by vm.locallyMutedPeers.collectAsState()
    val activeSpeakerIds by vm.activeSpeakerIds.collectAsState()
    val remoteVolumeGain by vm.remoteVolumeGain.collectAsState()
    val context = LocalContext.current

    var chatInput by remember { mutableStateOf("") }
    var replyToMsg by remember { mutableStateOf<com.tahaddi.aloqool.data.model.RoomChatMessage?>(null) }
    var showRoomStickers by remember { mutableStateOf(false) }
    val peerVoiceStates by vm.peerVoiceStates.collectAsState()
    var showInviteDialog by remember { mutableStateOf(false) }
    var chatFieldFocused by remember { mutableStateOf(false) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    val compactForKeyboard = !isSpectating && (imeBottom > 0 || chatFieldFocused)
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val roomChatListState = androidx.compose.foundation.lazy.rememberLazyListState()

    LaunchedEffect(room.id) {
        vm.onReturnedToRoomFromMatch()
    }

    LaunchedEffect(state.roomMessages.size, compactForKeyboard) {
        if (state.roomMessages.isNotEmpty()) {
            roomChatListState.animateScrollToItem(state.roomMessages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(14.dp)
    ) {
        if (compactForKeyboard) {
            // Compact top bar while typing so Room Chat & Input rise clearly above the keyboard
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().height(44.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(if (inVoice) RoyalEmerald else RoyalGold))
                        Text("${room.name} (${room.code})", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, maxLines = 1)
                    }
                    TextButton(
                        onClick = {
                            chatFieldFocused = false
                            focusManager.clearFocus()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text(tr(lang, "إخفاء الكيبورد ✓", "Done ✓"), color = RoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        } else {
        // Room Header + Copy Code + Leave
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(room.name, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        Text(
                            "${DesignStudioCatalog.arabicCategoryName(room.categoryId)} • ${DesignStudioCatalog.arabicDifficultyName(room.difficulty)} • ${room.roundsPerPlayer} ${tr(lang, "جولات", "rds")} • ${room.timeLimitSeconds}s",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RoyalGold.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, RoyalGold),
                        modifier = Modifier.clickable {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("Room Code", room.code))
                        }
                    ) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(room.code, fontWeight = FontWeight.ExtraBold, color = RoyalGold)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Default.ContentCopy, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(14.dp))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isSpectating) {
                        OutlinedButton(onClick = { showInviteDialog = true }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr(lang, "دعوة صديق", "Invite"), fontSize = 12.sp)
                        }
                    }
                    if (isHost) {
                        OutlinedButton(onClick = onEditSettings, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr(lang, "الإعدادات", "Setup"), fontSize = 12.sp)
                        }
                    }
                    OutlinedButton(
                        onClick = { vm.leaveActiveRoom() },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalCrimson),
                        modifier = if (isSpectating) Modifier.fillMaxWidth() else Modifier
                    ) {
                        Icon(Icons.Default.ExitToApp, contentDescription = null, modifier = Modifier.size(16.dp))
                        if (isSpectating) {
                            Spacer(Modifier.width(6.dp))
                            Text(tr(lang, "مغادرة المشاهدة", "Leave Spectating"))
                        }
                    }
                }

                // Live Host Toggle: Allow Spectators (View-Only, NO voice/chat)
                if (isHost) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Visibility, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${tr(lang, "السماح بالمشاهدة للآخرين", "Allow Spectators")} (${room.spectatorIds.size})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Switch(
                            checked = room.allowSpectators,
                            onCheckedChange = { vm.toggleAllowSpectators(it) }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // SPECTATOR VIEW-ONLY PRIVACY BANNER (Voice & Chat COMPLETELY HIDDEN & BLOCKED!)
        if (isSpectating) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = RoyalGold.copy(alpha = 0.16f)),
                border = BorderStroke(1.dp, RoyalGold),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Visibility, contentDescription = null, tint = RoyalGold)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        tr(
                            lang,
                            "وضع المشاهدة فقط — بانتظار بدء المباراة. الصوت والدردشة مغلقان تماماً لحماية خصوصية اللاعبين.",
                            "Spectator View-Only Mode — Voice & Chat are strictly locked for player privacy."
                        ),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        // HD Real-Time WebRTC Voice Bar (PLAYERS ONLY — NEVER SHOWN TO SPECTATORS!)
        if (!isSpectating && room.voiceEnabled) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = if (inVoice) RoyalEmerald.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, if (inVoice) RoyalEmerald else Color.Gray.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (inVoice) Icons.Default.GraphicEq else Icons.Default.HeadsetMic,
                            contentDescription = null,
                            tint = if (inVoice) RoyalEmerald else RoyalGold
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (inVoice) tr(lang, "صوت HD مباشر", "HD Live Voice")
                                else tr(lang, "الدردشة الصوتية المباشرة HD", "HD Room Voice Chat"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            if (inVoice) {
                                Text(
                                    when (voiceStatus) {
                                        "CONNECTED" -> tr(lang, "متصل • ${if (micMuted) "المايك مكتوم" else "المايك يعمل"}", "Connected • ${if (micMuted) "Mic Muted" else "Mic Live"}")
                                        "RECONNECTING" -> tr(lang, "جاري إعادة الاتصال بالصوت...", "Reconnecting audio...")
                                        "DISCONNECTED" -> tr(lang, "انقطع الاتصال الصوتي", "Audio disconnected")
                                        else -> tr(lang, "جاري الاتصال بالصوت...", "Connecting audio...")
                                    },
                                    fontSize = 11.sp,
                                    color = when (voiceStatus) {
                                        "CONNECTED" -> if (micMuted) RoyalGold else RoyalEmerald
                                        "DISCONNECTED" -> RoyalCrimson
                                        else -> RoyalGold
                                    }
                                )
                            }
                        }
                        if (inVoice) {
                            IconButton(onClick = { vm.reconnectVoiceManually() }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Default.Refresh, contentDescription = "إعادة ربط الصوت", tint = RoyalGold, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { vm.toggleSpeakerphone() }, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    if (speakerOn) Icons.Default.VolumeUp else Icons.Default.Hearing,
                                    contentDescription = null,
                                    tint = if (speakerOn) RoyalGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(onClick = { vm.toggleMicMute() }, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    if (micMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                    contentDescription = null,
                                    tint = if (micMuted) RoyalCrimson else RoyalEmerald,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(onClick = { vm.leaveRoomVoice() }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Default.CallEnd, contentDescription = null, tint = RoyalCrimson, modifier = Modifier.size(20.dp))
                            }
                        } else {
                            Button(
                                onClick = onRequestMicPermission,
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(tr(lang, "فتح المايك HD", "Join HD Voice"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (inVoice) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        ) {
                            Text(
                                tr(lang, "الصوت ${(remoteVolumeGain * 100).roundToInt()}%", "Vol ${(remoteVolumeGain * 100).roundToInt()}%"),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = RoyalGold,
                                modifier = Modifier.width(66.dp)
                            )
                            Slider(
                                value = remoteVolumeGain,
                                onValueChange = { vm.setRemoteVoiceVolume(it) },
                                valueRange = 0.2f..3.0f,
                                modifier = Modifier.weight(1f).height(26.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        // Ludo King-Style Player Seats List (with Active Speaker Glow + Per-Peer Live Connection State)
        Text("${tr(lang, "اللاعبون في الغرفة", "Players")} (${room.members.size}/${room.maxPlayers})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            room.members.forEach { member ->
                val isLocallyMuted = locallyMutedPeers.contains(member.userId)
                val isSpeakingNow = !isSpectating && member.inVoice && !member.isMicMuted && (
                    activeSpeakerIds.contains(member.userId) ||
                        (member.userId == myId && activeSpeakerIds.contains(com.tahaddi.aloqool.data.voice.VoiceChatManager.LOCAL_SPEAKER_KEY))
                )
                val peerStateRaw = if (member.userId == myId) voiceStatus else (peerVoiceStates[member.userId] ?: if (member.inVoice) "CONNECTING" else "IDLE")
                val peerVoiceLabel = if (!isSpectating && member.inVoice) {
                    com.tahaddi.aloqool.data.voice.VoiceNegotiationPolicy.arabicPeerVoiceLabel(peerStateRaw, member.isMicMuted)
                } else null
                Card(
                    shape = RoundedCornerShape(14.dp),
                    border = if (isSpeakingNow) BorderStroke(2.dp, RoyalEmerald) else null,
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSpeakingNow) RoyalEmerald.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        PlayerAvatar(member.photoUrl, member.displayName, 38, borderColor = if (isSpeakingNow) RoyalEmerald else RoyalGold)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(member.displayName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                if (member.isVerified || member.isOwner) {
                                    Spacer(Modifier.width(4.dp))
                                    VerifiedBadgeIcon(isVerified = member.isVerified, isOwner = member.isOwner, size = 14.dp)
                                }
                                if (member.role == "HOST") {
                                    Spacer(Modifier.width(6.dp))
                                    Text(tr(lang, "المضيف", "Host"), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = RoyalGold)
                                }
                                if (isSpeakingNow) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(tr(lang, "يتحدث الآن", "Speaking"), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = RoyalEmerald)
                                }
                            }
                            Text(
                                buildString {
                                    append("Lv.${member.level} • ${if (member.isReady) tr(lang, "جاهز", "Ready") else tr(lang, "ينتظر", "Waiting")}")
                                    if (!peerVoiceLabel.isNullOrBlank()) append(" • $peerVoiceLabel")
                                },
                                fontSize = 11.sp,
                                color = when {
                                    peerStateRaw == "DISCONNECTED" -> RoyalCrimson
                                    peerStateRaw == "RECONNECTING" || peerStateRaw == "CONNECTING" -> RoyalGold
                                    peerVoiceLabel != null && !member.isMicMuted -> RoyalEmerald
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        if (!isSpectating && member.inVoice) {
                            Icon(
                                if (member.isMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                contentDescription = null,
                                tint = if (member.isMicMuted) RoyalCrimson else RoyalEmerald,
                                modifier = Modifier.size(18.dp)
                            )
                            if (member.userId != myId) {
                                IconButton(onClick = { vm.toggleMutePeer(member.userId) }) {
                                    Icon(
                                        if (isLocallyMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                        contentDescription = null,
                                        tint = if (isLocallyMuted) RoyalCrimson else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        } // end !compactForKeyboard

        // Live Threaded Room Comments, Replies, Likes/Hearts, Stickers & Moderation (PLAYERS ONLY!)
        if (!isSpectating) {
            Card(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Column(Modifier.fillMaxSize().padding(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr(lang, "تعليقات ودردشة الغرفة (تفاعلات وردود)", "Room Comments & Replies"), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = RoyalGold)
                        Text("${state.roomMessages.size}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LazyColumn(
                        state = roomChatListState,
                        modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(state.roomMessages, key = { it.id }) { msg ->
                            val iLiked = msg.likedBy.contains(myId)
                            val iHearted = msg.heartedBy.contains(myId)
                            val stickerObj = msg.stickerId?.let { sid ->
                                com.tahaddi.aloqool.data.local.StickersCatalog.allStickers.find { it.id == sid }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.18f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    if (!msg.replyToName.isNullOrBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = RoyalBlue.copy(alpha = 0.14f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                "↩ رد على ${msg.replyToName}: ${msg.replyToText.orEmpty()}",
                                                fontSize = 10.sp,
                                                color = RoyalGold,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(msg.displayName, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = RoyalGold)
                                        VerifiedBadgeIcon(isVerified = msg.isVerified, isOwner = msg.isOwner, size = 13.dp)
                                        Text("Lv.${msg.level}", fontSize = 10.sp, color = RoyalEmerald)
                                    }
                                    if (stickerObj != null) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    androidx.compose.ui.graphics.Brush.linearGradient(
                                                        listOf(Color(stickerObj.accentHex), Color(stickerObj.secondaryHex))
                                                    )
                                                )
                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text(stickerObj.caption, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                                        }
                                    } else {
                                        Text(msg.message, fontSize = 13.sp)
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(top = 2.dp)
                                    ) {
                                        Text(
                                            text = if (msg.likedBy.isNotEmpty()) "إعجاب (${msg.likedBy.size})" else "إعجاب",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (iLiked) RoyalGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.clickable { vm.toggleRoomCommentReaction(msg.id, "likedBy", iLiked) }
                                        )
                                        Text(
                                            text = if (msg.heartedBy.isNotEmpty()) "قلب (${msg.heartedBy.size})" else "قلب",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (iHearted) RoyalCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.clickable { vm.toggleRoomCommentReaction(msg.id, "heartedBy", iHearted) }
                                        )
                                        Text(
                                            text = "رد",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = RoyalBlue,
                                            modifier = Modifier.clickable { replyToMsg = msg }
                                        )
                                        if (msg.userId == myId || state.isAdmin) {
                                            Text(
                                                text = "حذف",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = RoyalCrimson,
                                                modifier = Modifier.clickable { vm.deleteRoomComment(msg.id) }
                                            )
                                        } else {
                                            Text(
                                                text = "إبلاغ",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.clickable { vm.reportRoomComment(msg) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val activeReply = replyToMsg
                    if (activeReply != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = RoyalBlue.copy(alpha = 0.16f),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                        ) {
                            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("الرد على ${activeReply.displayName}: ${activeReply.message.take(40)}", fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1)
                                Text("إلغاء", fontSize = 11.sp, color = RoyalCrimson, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { replyToMsg = null })
                            }
                        }
                    }

                    if (showRoomStickers) {
                        androidx.compose.foundation.lazy.LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                        ) {
                            items(com.tahaddi.aloqool.data.local.StickersCatalog.allStickers.take(24), key = { it.id }) { st ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(st.accentHex).copy(alpha = 0.22f),
                                    border = BorderStroke(1.dp, Color(st.accentHex)),
                                    modifier = Modifier.clickable {
                                        vm.sendRoomChat("", replyTo = replyToMsg, stickerId = st.id)
                                        replyToMsg = null
                                        showRoomStickers = false
                                    }
                                ) {
                                    Text(st.titleAr, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = { showRoomStickers = !showRoomStickers }) {
                            Icon(Icons.Default.EmojiEmotions, contentDescription = "ملصقات", tint = if (showRoomStickers) RoyalGold else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedTextField(
                            value = chatInput,
                            onValueChange = { chatInput = it },
                            placeholder = { Text(tr(lang, "اكتب تعليقاً أو رداً...", "Write comment or reply..."), fontSize = 13.sp) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { chatFieldFocused = it.isFocused }
                        )
                        IconButton(onClick = {
                            if (chatInput.isNotBlank()) {
                                vm.sendRoomChat(chatInput, replyTo = replyToMsg)
                                chatInput = ""
                                replyToMsg = null
                            }
                        }) {
                            Icon(Icons.Default.Send, contentDescription = null, tint = RoyalGold)
                        }
                    }
                }
            }

            if (!compactForKeyboard) {
                Spacer(Modifier.height(10.dp))

                // Start Match / Ready CTA
                if (isHost) {
                    Button(
                        onClick = { vm.startActiveRoomMatch() },
                        enabled = room.members.size >= 2 && !state.loading,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color(0xFF111827)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (room.members.size < 2) tr(lang, "بانتظار انضمام لاعب ثانٍ...", "Waiting for at least 2 players...")
                            else tr(lang, "ابدأ المباراة المباشرة الآن!", "Start Live Match!"),
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                } else {
                    Button(
                        onClick = { vm.toggleReady() },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text(tr(lang, "تبديل حالة الاستعداد (جاهز)", "Toggle Ready"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showInviteDialog) {
        AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            title = { Text(tr(lang, "دعوة صديق إلى الغرفة", "Invite Friend to Room")) },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.friendsPayload.friends, key = { it.id }) { f ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(f.displayName, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            Button(onClick = {
                                vm.inviteFriendToActiveRoom(f.id)
                                showInviteDialog = false
                            }) { Text(tr(lang, "دعوة", "Invite")) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showInviteDialog = false }) { Text(tr(lang, "إغلاق", "Close")) } }
        )
    }
}

@Composable
fun MatchScreen(state: UiState, vm: GameViewModel, onRequestMicPermission: () -> Unit = {}) {
    val lang = state.language
    val perf by com.tahaddi.aloqool.service.PerformanceMonitor.snapshot.collectAsState()
    val match = state.activeMatch
    if (match == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = RoyalGold, modifier = Modifier.size(32.dp))
                    Text(tr(lang, "جاري استعادة بيانات المباراة...", "Restoring live match..."), fontWeight = FontWeight.ExtraBold, color = RoyalGold)
                    GameButton3D(
                        text = tr(lang, "العودة للرئيسية", "Back to Home"),
                        onClick = { vm.leaveActiveRoom() },
                        modifier = Modifier.fillMaxWidth(),
                        height = 44.dp
                    )
                }
            }
        }
        return
    }
    val turn = match.currentTurn
    val myId = state.user?.id ?: ""
    val isSpectating = state.isSpectating
    val isMyTurn = !isSpectating && turn?.playerId == myId
    val inVoice by vm.inVoice.collectAsState()
    val micMuted by vm.micMuted.collectAsState()
    val speakerOn by vm.speakerOn.collectAsState()
    val voiceStatus by vm.voiceStatus.collectAsState()
    var openAnswerInput by remember(turn?.turnNumber) { mutableStateOf("") }
    var submittedTurn by remember(turn?.turnNumber) { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    LaunchedEffect(match.matchId) {
        com.tahaddi.aloqool.service.GlobalGameHealthEngine.updateScreenContext("match", "QUIZ", match.matchId)
    }

    LaunchedEffect(turn?.turnNumber) {
        // Ensure new question starts smoothly scrolled to top so question + all 4 options are immediately visible
        scrollState.scrollTo(0)
    }

    // Open-ended rubric vote state
    val voteEvent = state.pendingOpenVote
    val voteScores = remember(voteEvent?.turnNumber) {
        mutableStateMapOf<String, Int>().apply {
            voteEvent?.criteria?.forEach { put(it.key, 4) }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MiniGameConnectionBanner(isOnline = perf.isNetworkOnline, networkType = perf.networkType)
            // Top Spectator Privacy Bar OR Compact In-Match HD Voice Controls for Players
            if (isSpectating) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = RoyalGold.copy(alpha = 0.2f)),
                    border = BorderStroke(1.dp, RoyalGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Visibility, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            tr(lang, "مشاهدة مباشرة فقط (الصوت والدردشة مخفيان)", "Spectating Live (No Voice/Chat)"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { vm.leaveActiveRoom() }) {
                            Text(tr(lang, "خروج", "Exit"), color = RoyalCrimson, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else if (state.activeRoom?.voiceEnabled == true) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = if (inVoice) RoyalEmerald.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (inVoice) Icons.Default.GraphicEq else Icons.Default.Mic,
                            contentDescription = null,
                            tint = if (inVoice) RoyalEmerald else RoyalGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (inVoice) com.tahaddi.aloqool.data.voice.VoiceNegotiationPolicy.arabicPeerVoiceLabel(voiceStatus, micMuted)
                            else tr(lang, "صوت المباراة المباشر", "Match Voice"),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (inVoice) {
                            IconButton(onClick = { vm.reconnectVoiceManually() }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Refresh, contentDescription = "إعادة ربط", tint = RoyalGold, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { vm.toggleSpeakerphone() }, modifier = Modifier.size(34.dp)) {
                                Icon(if (speakerOn) Icons.Default.VolumeUp else Icons.Default.Hearing, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { vm.toggleMicMute() }, modifier = Modifier.size(34.dp)) {
                                Icon(if (micMuted) Icons.Default.MicOff else Icons.Default.Mic, contentDescription = null, tint = if (micMuted) RoyalCrimson else RoyalEmerald, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { vm.leaveRoomVoice() }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.CallEnd, contentDescription = null, tint = RoyalCrimson, modifier = Modifier.size(18.dp))
                            }
                        } else {
                            TextButton(onClick = onRequestMicPermission, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                                Text(tr(lang, "فتح المايك", "Join Mic"), color = RoyalEmerald, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Sudden-Death Tie-Breaker Banner
            if (match.status == "TIE_BREAKER" || state.tieBreakerBannerRound > 0) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = RoyalCrimson),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = tr(
                            lang,
                            "جولة كسر التعادل الحاسمة #${match.tieBreakerRounds.coerceAtLeast(1)} — أسئلة أصعب، لا تعادل!",
                            "SUDDEN-DEATH TIE-BREAKER #${match.tieBreakerRounds.coerceAtLeast(1)} — Harder Questions, No Ties!"
                        ),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(8.dp)
                    )
                }
            }

            // Compact Balanced Scoreboard Arena Header (frees vertical space so all 4 options stay in view!)
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
                border = BorderStroke(1.2.dp, RoyalGold.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    match.players.forEach { p ->
                        val active = turn?.playerId == p.userId
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Box(contentAlignment = Alignment.BottomCenter) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (active) RoyalGold.copy(alpha = 0.28f) else Color.Transparent)
                                        .border(if (active) 2.2.dp else 1.dp, if (active) RoyalGold else Color.Gray.copy(alpha = 0.4f), CircleShape)
                                        .padding(2.dp)
                                ) {
                                    PlayerAvatar(p.photoUrl, p.displayName, if (active) 42 else 36)
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) RoyalGold else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        "Lv.${p.level}",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (active) Color.Black else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(p.displayName, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                            Text("${p.score} ${tr(lang, "نقطة", "pts")}", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = if (active) RoyalGold else RoyalEmerald)
                            if (active) {
                                Text(
                                    tr(lang, "الدور الحالي", "ACTIVE TURN"),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RoyalGold
                                )
                            } else if (!p.connected) {
                                Text(tr(lang, "منقطع...", "Offline..."), fontSize = 9.sp, color = RoyalCrimson)
                            }
                        }
                    }
                }
            }

            // Countdown Timer Bar + Round & Category Lock Badge (Granular Flow -> Zero Full-Screen Recompositions!)
            val turnRemainingSeconds by vm.turnTimerFlow.collectAsState()
            val progress = (turnRemainingSeconds.toFloat() / match.timeLimitSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)
            val timerColor = when {
                turnRemainingSeconds <= 5 -> RoyalCrimson
                turnRemainingSeconds <= 10 -> RoyalGold
                else -> RoyalEmerald
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(
                            "${tr(lang, "الجولة", "Round")} ${turn?.roundNumber ?: match.roundNumber}/${match.roundsPerPlayer}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(shape = RoundedCornerShape(10.dp), color = RoyalBlue.copy(alpha = 0.18f)) {
                        Text(
                            DesignStudioCatalog.arabicCategoryName(match.categoryId),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = RoyalBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = timerColor.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, timerColor)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Timer, contentDescription = null, tint = timerColor, modifier = Modifier.size(14.dp))
                        Text("${turnRemainingSeconds}s", fontWeight = FontWeight.ExtraBold, color = timerColor, fontSize = 13.sp)
                    }
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                color = timerColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp))
            )

            // Active Question Card (Readable & Proportionally Sized for All Screen Sizes)
            if (turn != null) {
                val activePlayerName = match.players.find { it.userId == turn.playerId }?.displayName ?: ""
                val qAccent = when (state.designConfig.questionStyle) {
                    "MILLIONAIRE_STAGE" -> Color(0xFF38BDF8)
                    "NEON_BORDER" -> Color(0xFF22D3EE)
                    "ESPORTS_HUD" -> Color(0xFFF43F5E)
                    else -> if (isMyTurn) RoyalGold else RoyalBlue
                }
                GameCard3D(accent = qAccent, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isMyTurn) tr(lang, "دورك الآن للإجابة!", "YOUR TURN TO ANSWER!")
                            else tr(lang, "دور اللاعب: $activePlayerName", "Waiting for $activePlayerName..."),
                            color = if (isMyTurn) RoyalGold else RoyalBlue,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                        Surface(shape = RoundedCornerShape(8.dp), color = qAccent.copy(alpha = 0.18f)) {
                            Text(
                                DesignStudioCatalog.arabicDifficultyName(turn.question.difficulty),
                                color = qAccent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (lang == "en") turn.question.textEn else turn.question.textAr,
                        fontSize = 17.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                // Objective 4-option buttons OR Open-ended input/voting — ALL 4 ALWAYS VISIBLE & TAPPABLE!
                if (voteEvent != null) {
                    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(tr(lang, "إجابة اللاعب:", "Player's Answer:"), fontWeight = FontWeight.Bold, color = RoyalGold)
                            Text(voteEvent.openAnswerText, fontSize = 15.sp)
                            if (!isSpectating && voteEvent.playerId != myId) {
                                Text(tr(lang, "قيّم الإجابة حسب المعايير (1 إلى 5):", "Rate answer by rubric (1 to 5):"), fontWeight = FontWeight.Bold)
                                voteEvent.criteria.forEach { c ->
                                    val score = voteScores[c.key] ?: 3
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(if (lang == "en") c.labelEn else c.labelAr, fontSize = 13.sp)
                                        Row {
                                            (1..c.maxScore).forEach { star ->
                                                IconButton(onClick = { voteScores[c.key] = star }, modifier = Modifier.size(32.dp)) {
                                                    Icon(
                                                        Icons.Default.Star,
                                                        contentDescription = null,
                                                        tint = if (star <= score) RoyalGold else Color.Gray
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                GameButton3D(
                                    text = tr(lang, "تأكيد التقييم", "Submit Rating"),
                                    onClick = { vm.submitOpenVote(voteScores.toMap()) },
                                    modifier = Modifier.fillMaxWidth(),
                                    height = 48.dp
                                )
                            } else {
                                Text(tr(lang, "بانتظار تقييم الخصم لإجابتك...", "Waiting for opponent rating..."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                } else if (turn.question.questionType == "objective") {
                    val options = (if (lang == "en") turn.question.optionsEn else turn.question.optionsAr) ?: emptyList()
                    val letters = listOf("أ", "ب", "ج", "د")
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        options.forEachIndexed { idx, optText ->
                            val enabledOpt = isMyTurn && !submittedTurn
                            Surface(
                                shape = RoundedCornerShape(15.dp),
                                color = if (enabledOpt) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                border = BorderStroke(1.3.dp, if (enabledOpt) qAccent.copy(alpha = 0.65f) else Color.Gray.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clickable(enabled = enabledOpt) {
                                        submittedTurn = true
                                        vm.submitObjectiveAnswer(idx)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(qAccent.copy(alpha = 0.22f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(letters.getOrElse(idx) { "${idx + 1}" }, color = qAccent, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = optText,
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Open-Ended Answer Input
                    if (isMyTurn && !submittedTurn) {
                        OutlinedTextField(
                            value = openAnswerInput,
                            onValueChange = { openAnswerInput = it },
                            label = { Text(tr(lang, "اكتب إجابتك بوضوح وعمق...", "Write a clear, thoughtful answer...")) },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        GameButton3D(
                            text = tr(lang, "إرسال الإجابة للتقييم", "Submit Answer for Rating"),
                            onClick = {
                                if (openAnswerInput.trim().length >= 3) {
                                    submittedTurn = true
                                    vm.submitOpenAnswer(openAnswerInput.trim())
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            height = 48.dp
                        )
                    } else {
                        Text(
                            tr(lang, "بانتظار إجابة اللاعب...", "Waiting for player's answer..."),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Latest Turn Result Feedback Banner (Correct / Wrong + Points Delta)
            state.lastTurnResult?.let { res ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (res.isCorrect) RoyalEmerald.copy(alpha = 0.22f) else RoyalCrimson.copy(alpha = 0.22f)
                    ),
                    border = BorderStroke(1.2.dp, if (res.isCorrect) RoyalEmerald else RoyalCrimson),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (res.isCorrect) Icons.Default.CheckCircle else Icons.Default.Cancel,
                            contentDescription = null,
                            tint = if (res.isCorrect) RoyalEmerald else RoyalCrimson,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (res.isCorrect) tr(lang, "إجابة صحيحة! (+${res.pointsAwarded} نقطة)", "Correct! (+${res.pointsAwarded} pts)")
                                else tr(lang, "إجابة غير صحيحة أو انتهى الوقت", "Incorrect or Time Expired"),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (res.isCorrect) RoyalEmerald else RoyalCrimson
                            )
                            val exp = if (lang == "en") res.explanationEn else res.explanationAr
                            if (exp.isNotBlank()) Text(exp, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Safe bottom breathing room so option #4 & feedback are NEVER covered by Android nav bar or floating chat button
            Spacer(Modifier.height(64.dp))
        }

        // Phase 9: Non-Blocking Live In-Match Text Chat Overlay (Players ONLY — completely separate from Voice Mic!)
        if (!isSpectating) {
            InMatchChatOverlay(
                messages = state.roomMessages,
                myUserId = myId,
                language = lang,
                onSendMessage = { txt, rep, stId -> vm.sendRoomChat(txt, rep, stId) },
                onToggleReaction = { msgId, field, active -> vm.toggleRoomCommentReaction(msgId, field, active) },
                bottomPaddingDp = 12
            )
        }
    }
}

@Composable
fun MatchResultScreen(state: UiState, onBackToRoom: () -> Unit, onBackHome: () -> Unit) {
    val lang = state.language
    val ended = state.matchEnded ?: return
    val myId = state.user?.id ?: ""
    val iWon = ended.winnerId == myId

    Box(modifier = Modifier.fillMaxSize()) {
        // Animated Victory Sparkles Celebration Canvas when player wins!
        if (iWon) {
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val colors = listOf(RoyalGold, RoyalEmerald, RoyalBlue, RoyalPurple, RoyalGoldLight)
                for (i in 0 until 28) {
                    val x = ((i * 67 + 23) % 100) / 100f * w
                    val y = ((i * 39 + 15) % 60) / 100f * h
                    drawCircle(
                        color = colors[i % colors.size].copy(alpha = 0.45f),
                        radius = (3 + (i % 5)).toFloat(),
                        center = androidx.compose.ui.geometry.Offset(x, y)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .clip(CircleShape)
                        .background(if (iWon) RoyalGold.copy(alpha = 0.2f) else RoyalCrimson.copy(alpha = 0.16f))
                        .border(2.5.dp, if (iWon) RoyalGold else RoyalCrimson, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (iWon) Icons.Default.EmojiEvents else Icons.Default.SentimentDissatisfied,
                        contentDescription = null,
                        tint = if (iWon) RoyalGold else RoyalCrimson,
                        modifier = Modifier.size(62.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (iWon) tr(lang, "انتصار مستحق! أنت الفائز!", "VICTORY! YOU WON!") else tr(lang, "حظاً أوفر في الجولة القادمة", "DEFEAT — TRY AGAIN!"),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (iWon) RoyalGold else RoyalCrimson,
                    textAlign = TextAlign.Center
                )
                if (ended.tieBreakerRounds > 0) {
                    Text(
                        tr(lang, "حُسمت المباراة بعد ${ended.tieBreakerRounds} جولة كسر تعادل!", "Decided after ${ended.tieBreakerRounds} tie-breaker round(s)!"),
                        color = RoyalGoldLight,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (iWon && ended.winnerAward != null) {
                item {
                    GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("+${ended.winnerAward.xpEarned} XP", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = RoyalGold)
                            if (ended.winnerAward.leveledUp) {
                                Text(
                                    tr(lang, "ترقيت إلى المستوى ${ended.winnerAward.newLevel}!", "Leveled up to Lv.${ended.winnerAward.newLevel}!"),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RoyalEmerald,
                                    fontSize = 15.sp
                                )
                            }
                            ended.winnerAward.newBadges.forEach { b ->
                                Text(if (lang == "en") b.nameEn else b.nameAr, fontWeight = FontWeight.Bold, color = RoyalGoldLight)
                            }
                        }
                    }
                }
            }

            items(ended.standings) { st ->
                GameCard3D(accent = if (st.isWinner) RoyalGold else RoyalBlue, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (st.isWinner) Icons.Default.EmojiEvents else Icons.Default.SportsEsports,
                            contentDescription = null,
                            tint = if (st.isWinner) RoyalGold else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(st.displayName, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Text("${st.correctAnswers}/${st.totalAnswers} ${tr(lang, "إجابات صحيحة", "correct")}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${st.score} ${tr(lang, "نقطة", "pts")}", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = RoyalGold)
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (state.activeRoom != null) {
                        GameButton3D(
                            text = tr(lang, "العودة للغرفة", "Back to Room"),
                            onClick = onBackToRoom,
                            modifier = Modifier.weight(1f),
                            height = 50.dp
                        )
                    }
                    OutlinedButton(onClick = onBackHome, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f).height(52.dp)) {
                        Text(tr(lang, "الصفحة الرئيسية", "Home"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
