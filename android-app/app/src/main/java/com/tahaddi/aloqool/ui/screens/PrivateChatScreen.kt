package com.tahaddi.aloqool.ui.screens

import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.data.local.OriginalSticker
import com.tahaddi.aloqool.data.local.StickersCatalog
import com.tahaddi.aloqool.data.model.DirectChatMessage
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import java.io.File
import java.io.FileOutputStream

/**
 * 1-on-1 Private Friend Chat with:
 * - Text, Reply-to-Message, Delete own message, Sent/Read receipts
 * - Compressed Gallery Photos
 * - Original Stickers Picker (Search + Categories)
 * - Real Recorded Voice Notes (AAC/M4A via Android MediaRecorder + MediaPlayer)
 * - Dedicated 1-on-1 Private Voice Call button (separate from Group Room Voice!)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateChatScreen(
    state: UiState,
    vm: GameViewModel,
    onBack: () -> Unit,
    onPickChatPhoto: () -> Unit,
    onRequestMicForCall: () -> Unit
) {
    val context = LocalContext.current
    val peer = state.activeDirectPeer ?: return
    val myId = state.user?.id ?: ""
    val inVoice by vm.inVoice.collectAsState()
    val micMuted by vm.micMuted.collectAsState()
    val speakerOn by vm.speakerOn.collectAsState()

    var input by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<DirectChatMessage?>(null) }
    var showStickerSheet by remember { mutableStateOf(false) }
    var stickerCat by remember { mutableStateOf("iraqi") }
    var stickerQuery by remember { mutableStateOf("") }

    // Real Voice Note Recorder state
    var isRecording by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordFile by remember { mutableStateOf<File?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recorder?.stop(); recorder?.release() }
        }
    }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    val imeVisible = imeBottom > 0

    LaunchedEffect(state.directMessages.size, imeVisible) {
        if (state.directMessages.isNotEmpty()) {
            listState.animateScrollToItem(state.directMessages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                }
                PlayerAvatar(peer.photoUrl, peer.displayName, 38)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(peer.displayName, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1)
                    Text("\u200E@${peer.username ?: "..."} • Lv.${peer.level}", fontSize = 11.sp, color = RoyalGold)
                }
                IconButton(
                    onClick = {
                        if (inVoice) vm.endPrivateVoiceCall()
                        else onRequestMicForCall()
                    }
                ) {
                    Icon(
                        if (inVoice) Icons.Default.CallEnd else Icons.Default.Call,
                        contentDescription = "مكالمة صوتية",
                        tint = if (inVoice) RoyalCrimson else RoyalEmerald
                    )
                }
                IconButton(onClick = { vm.startChallengeFlow(peer) }) {
                    Icon(Icons.Default.FlashOn, contentDescription = "تحدي", tint = RoyalGold)
                }
            }
        }

        // Active 1-on-1 Private Voice Call Banner
        if (inVoice) {
            Surface(
                color = RoyalEmerald.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, RoyalEmerald),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = RoyalEmerald)
                    Spacer(Modifier.width(8.dp))
                    Text("مكالمة صوتية خاصة نشطة مع ${peer.displayName}", fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.toggleSpeakerphone() }, modifier = Modifier.size(34.dp)) {
                        Icon(if (speakerOn) Icons.Default.VolumeUp else Icons.Default.Hearing, contentDescription = null, tint = RoyalGold)
                    }
                    IconButton(onClick = { vm.toggleMicMute() }, modifier = Modifier.size(34.dp)) {
                        Icon(if (micMuted) Icons.Default.MicOff else Icons.Default.Mic, contentDescription = null, tint = if (micMuted) RoyalCrimson else RoyalEmerald)
                    }
                    IconButton(onClick = { vm.endPrivateVoiceCall() }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.CallEnd, contentDescription = null, tint = RoyalCrimson)
                    }
                }
            }
        }

        // Messages Feed (auto-scrolls above keyboard)
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 10.dp)
        ) {
                items(state.directMessages, key = { it.id }) { msg ->
                    val isMe = msg.senderId == myId
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isMe) RoyalBlue.copy(alpha = 0.28f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (isMe) RoyalBlue.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.1f)),
                            modifier = Modifier
                                .widthIn(max = 285.dp)
                                .clickable { replyTarget = msg }
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (!msg.replyToPreview.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.Black.copy(alpha = 0.25f)
                                    ) {
                                        Text(
                                            "↩ ${msg.replyToPreview}",
                                            fontSize = 11.sp,
                                            color = RoyalGoldLight,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                when (msg.type) {
                                    "STICKER" -> {
                                        val st = StickersCatalog.byId(msg.mediaData.orEmpty())
                                        if (st != null) {
                                            OriginalStickerBubble(st)
                                        } else {
                                            Text(msg.text, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    "IMAGE" -> {
                                        if (!msg.mediaData.isNullOrBlank()) {
                                            SmartImage(
                                                source = msg.mediaData,
                                                contentDescription = "صورة",
                                                modifier = Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(12.dp))
                                            )
                                        }
                                        if (msg.text.isNotBlank()) Text(msg.text, fontSize = 13.sp)
                                    }
                                    "AUDIO" -> {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            IconButton(
                                                onClick = {
                                                    runCatching {
                                                        val bytes = Base64.decode(msg.mediaData.orEmpty(), Base64.DEFAULT)
                                                        val tmp = File(context.cacheDir, "vn_${msg.id}.m4a")
                                                        FileOutputStream(tmp).use { it.write(bytes) }
                                                        MediaPlayer().apply {
                                                            setDataSource(tmp.absolutePath)
                                                            setOnCompletionListener { it.release() }
                                                            prepare()
                                                            start()
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.size(36.dp).clip(CircleShape).background(RoyalEmerald)
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = "تشغيل", tint = Color.White)
                                            }
                                            Text("رسالة صوتية", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }
                                    }
                                    else -> Text(msg.text, fontSize = 14.sp)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        if (isMe) (if (msg.isRead) "✓✓ مقروءة" else "✓ أُرسلت") else "",
                                        fontSize = 10.sp,
                                        color = if (msg.isRead) RoyalEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (isMe) {
                                        Text(
                                            "حذف",
                                            fontSize = 10.sp,
                                            color = RoyalCrimson,
                                            modifier = Modifier.clickable { vm.deleteDirectMessage(msg.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Reply preview bar
            replyTarget?.let { rep ->
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("الرد على: ${rep.text.ifBlank { rep.type }}", fontSize = 12.sp, color = RoyalGold, modifier = Modifier.weight(1f), maxLines = 1)
                        IconButton(onClick = { replyTarget = null }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Composer Bar
            Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showStickerSheet = true }) {
                        Icon(Icons.Default.EmojiEmotions, contentDescription = "ملصقات", tint = RoyalGold)
                    }
                    IconButton(onClick = onPickChatPhoto) {
                        Icon(Icons.Default.Image, contentDescription = "صورة", tint = RoyalBlue)
                    }
                    IconButton(
                        onClick = {
                            if (!isRecording) {
                                runCatching {
                                    val outFile = File(context.cacheDir, "rec_${System.currentTimeMillis()}.m4a")
                                    val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
                                    mr.setAudioSource(MediaRecorder.AudioSource.MIC)
                                    mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                                    mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                                    mr.setAudioEncodingBitRate(32000)
                                    mr.setAudioSamplingRate(16000)
                                    mr.setOutputFile(outFile.absolutePath)
                                    mr.prepare()
                                    mr.start()
                                    recorder = mr
                                    recordFile = outFile
                                    isRecording = true
                                }
                            } else {
                                runCatching {
                                    recorder?.stop()
                                    recorder?.release()
                                    recorder = null
                                    isRecording = false
                                    recordFile?.let { f ->
                                        if (f.exists() && f.length() in 100..260_000) {
                                            val b64 = Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
                                            vm.sendDirectVoiceNote(b64, replyTarget?.text)
                                            replyTarget = null
                                        }
                                        f.delete()
                                    }
                                }
                            }
                        }
                    ) {
                        Icon(
                            if (isRecording) Icons.Default.StopCircle else Icons.Default.Mic,
                            contentDescription = "رسالة صوتية",
                            tint = if (isRecording) RoyalCrimson else RoyalEmerald
                        )
                    }
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text(if (isRecording) "جاري التسجيل... اضغط إيقاف" else "اكتب رسالة...", fontSize = 13.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (input.isNotBlank()) {
                                vm.sendDirectTextMessage(input.trim(), replyTarget?.text)
                                input = ""
                                replyTarget = null
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال", tint = RoyalGold)
                    }
                }
            }
        }

    // Original Stickers Picker Sheet
    if (showStickerSheet) {
        ModalBottomSheet(onDismissRequest = { showStickerSheet = false }) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("مكتبة الملصقات الأصلية (${StickersCatalog.allStickers.size} ملصق جاهز)", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = RoyalGold)
                OutlinedTextField(
                    value = stickerQuery,
                    onValueChange = { stickerQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("ابحث عن ملصق...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(StickersCatalog.categories) { cat ->
                        FilterChip(
                            selected = stickerCat == cat.id,
                            onClick = { stickerCat = cat.id },
                            label = { Text(cat.nameAr, fontSize = 11.sp) }
                        )
                    }
                }
                val filtered = StickersCatalog.filter(if (stickerQuery.isBlank()) stickerCat else "ALL", stickerQuery)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(290.dp)
                ) {
                    items(filtered, key = { it.id }) { st ->
                        Box(
                            modifier = Modifier.clickable {
                                vm.sendDirectSticker(st.id, st.caption)
                                showStickerSheet = false
                            }
                        ) {
                            OriginalStickerBubble(st)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
fun OriginalStickerBubble(sticker: OriginalSticker) {
    val c1 = StickersCatalog.colorOf(sticker.accentHex)
    val c2 = StickersCatalog.colorOf(sticker.secondaryHex)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(c1, c2)))
            .border(1.5.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(sticker.titleAr, color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(3.dp))
            Text(sticker.caption, color = Color.White.copy(alpha = 0.92f), fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}
