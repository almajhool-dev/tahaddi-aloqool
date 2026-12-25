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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.data.local.ChatWallpaperCanvas
import com.tahaddi.aloqool.data.local.ChatWallpaperCatalog
import com.tahaddi.aloqool.data.local.OriginalSticker
import com.tahaddi.aloqool.data.local.StickersCatalog
import com.tahaddi.aloqool.data.model.DirectChatMessage
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import java.io.File
import java.io.FileOutputStream

/**
 * WhatsApp-Grade 1-on-1 Private Friend Chat (Sections 6, 7, 8 & 9):
 * - 150 Visual Chat Wallpapers + Custom Gallery Wallpaper per chat or global!
 * - True 3-State Receipts: `✓` Sent (gray), `✓✓` Delivered (gray), `✓✓` Read (blue #38BDF8 respecting privacy)!
 * - Live `يكتب الآن...` typing indicator + Last Seen header + Verified Blue Badge!
 * - Pin Important Message banner, In-Chat Search, Like/Heart Reactions, Reply, Delete!
 * - Photos, File Attachments, 100+ Original Stickers, Recorded Voice Notes with duration & Play/Pause!
 * - Dedicated End-to-End 1-on-1 Private Voice Call button!
 * - Bulletproof IME Keyboard Lifting (never covers messages or input box!).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateChatScreen(
    state: UiState,
    vm: GameViewModel,
    onBack: () -> Unit,
    onPickChatPhoto: () -> Unit,
    onPickChatFile: () -> Unit,
    onOpenWallpaperGallery: (pairId: String) -> Unit,
    onRequestMicForCall: () -> Unit
) {
    val context = LocalContext.current
    val peer = state.activeDirectPeer ?: return
    val myId = state.user?.id ?: ""
    val pairId = remember(myId, peer.id) { vm.firebase.directChatPairId(myId, peer.id) }
    val activeCall = state.activeDirectCall

    var input by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<DirectChatMessage?>(null) }
    var showStickerSheet by remember { mutableStateOf(false) }
    var stickerCat by remember { mutableStateOf("iraqi") }
    var stickerQuery by remember { mutableStateOf("") }
    var searchMode by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // Real Voice Note Recorder + Playback state
    var isRecording by remember { mutableStateOf(false) }
    var recordStartMs by remember { mutableLongStateOf(0L) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordFile by remember { mutableStateOf<File?>(null) }
    var playingAudioMsgId by remember { mutableStateOf<String?>(null) }
    var audioPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recorder?.stop(); recorder?.release() }
            runCatching { audioPlayer?.stop(); audioPlayer?.release() }
            vm.setDirectChatTyping(false)
        }
    }

    // Live Typing Indicator Signal (debounced)
    LaunchedEffect(input) {
        if (input.isNotBlank()) {
            vm.setDirectChatTyping(true)
            kotlinx.coroutines.delay(3500L)
            vm.setDirectChatTyping(false)
        } else {
            vm.setDirectChatTyping(false)
        }
    }

    // Active Chat Wallpaper (150 built-in vector art OR user gallery image)
    val wpRev = state.directChatWallpaperRevision
    val customWpUri = remember(pairId, wpRev) { vm.chatWallpapers.getChatCustomImage(pairId) }
    val wpSpec = remember(pairId, wpRev) {
        ChatWallpaperCatalog.byId(vm.chatWallpapers.getChatWallpaperId(pairId))
            ?: ChatWallpaperCatalog.all150.first()
    }

    val visibleMessages = remember(state.directMessages, searchQuery) {
        if (searchQuery.isBlank()) state.directMessages
        else state.directMessages.filter {
            it.text.contains(searchQuery.trim(), ignoreCase = true) ||
                it.fileName.orEmpty().contains(searchQuery.trim(), ignoreCase = true)
        }
    }
    val pinnedMessage = remember(state.directMessages, state.pinnedDirectMessageId) {
        val pid = state.pinnedDirectMessageId
        if (!pid.isNullOrBlank()) state.directMessages.firstOrNull { it.id == pid }
        else state.directMessages.lastOrNull { it.isPinned }
    }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    val imeVisible = imeBottom > 0

    LaunchedEffect(visibleMessages.size, imeVisible) {
        if (visibleMessages.isNotEmpty()) {
            listState.animateScrollToItem(visibleMessages.lastIndex)
        }
    }

    // Format Peer Status (Live Typing / Online / Last Seen respecting privacy)
    val peerSubtitle = remember(state.peerIsTyping, peer.lastSeenMs, peer.showLastSeen, peer.level) {
        when {
            state.peerIsTyping -> "يكتب الآن..."
            !peer.showLastSeen -> "المستوى ${peer.level}"
            peer.lastSeenMs <= 0L -> "\u200E@${peer.username ?: "..."} • Lv.${peer.level}"
            System.currentTimeMillis() - peer.lastSeenMs < 90_000L -> "متصل الآن"
            else -> {
                val mins = ((System.currentTimeMillis() - peer.lastSeenMs) / 60_000L).coerceAtLeast(1L)
                when {
                    mins < 60L -> "آخر ظهور منذ $mins دقيقة"
                    mins < 1440L -> "آخر ظهور منذ ${mins / 60L} ساعة"
                    else -> "آخر ظهور منذ ${mins / 1440L} يوم"
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Layer 1: Active Chat Wallpaper (150 Visual Vector Wallpapers OR Custom Phone Photo!)
        if (!customWpUri.isNullOrBlank()) {
            SmartImage(
                source = customWpUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
        } else {
            ChatWallpaperCanvas(spec = wpSpec, modifier = Modifier.fillMaxSize())
        }

        // Layer 2: Foreground Chat Column with Bulletproof IME Lifting
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Top Chat Header
            Surface(
                color = Color(0xEB0D1428),
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = Color.White)
                        }
                        PlayerAvatar(peer.photoUrl, peer.displayName, 38)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(
                                    peer.displayName,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                VerifiedBadgeIcon(isVerified = peer.isVerified, isOwner = peer.isOwner, size = 15.dp)
                            }
                            Text(
                                text = peerSubtitle,
                                fontSize = 11.sp,
                                color = if (state.peerIsTyping || peerSubtitle == "متصل الآن") RoyalEmerald else Color(0xFF94A3B8),
                                fontWeight = if (state.peerIsTyping) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                        IconButton(onClick = { searchMode = !searchMode; if (!searchMode) searchQuery = "" }) {
                            Icon(Icons.Default.Search, contentDescription = "بحث في المحادثة", tint = Color(0xFFCBD5E1))
                        }
                        IconButton(onClick = { onOpenWallpaperGallery(pairId) }) {
                            Icon(Icons.Default.Wallpaper, contentDescription = "خلفية المحادثة", tint = Color(0xFF38BDF8))
                        }
                        IconButton(
                            onClick = {
                                if (activeCall != null) vm.endPrivateVoiceCall()
                                else onRequestMicForCall()
                            }
                        ) {
                            Icon(
                                if (activeCall != null) Icons.Default.CallEnd else Icons.Default.Call,
                                contentDescription = "مكالمة صوتية",
                                tint = if (activeCall != null) RoyalCrimson else RoyalEmerald
                            )
                        }
                        IconButton(onClick = { vm.startChallengeFlow(peer) }) {
                            Icon(Icons.Default.FlashOn, contentDescription = "تحدي", tint = RoyalGold)
                        }
                    }

                    // Optional In-Chat Search Field
                    if (searchMode) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("ابحث داخل هذه المحادثة...", fontSize = 12.sp) },
                            singleLine = true,
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Pinned Message Banner
            pinnedMessage?.let { pin ->
                Surface(
                    color = Color(0xD9101C36),
                    border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.PushPin, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "رسالة مثبّتة: ${pin.text.ifBlank { pin.fileName ?: pin.type }}",
                            color = Color.White,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { vm.togglePinDirectMessage(pin.id, currentlyPinned = true) }, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "إلغاء التثبيت", tint = Color(0xFF94A3B8), modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }

            // Messages Feed (auto-scrolls smoothly above keyboard)
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 10.dp)
            ) {
                items(visibleMessages, key = { it.id }) { msg ->
                    val isMe = msg.senderId == myId
                    val iLiked = myId in msg.likedBy
                    val iHearted = myId in msg.heartedBy
                    val isPinnedMsg = msg.isPinned || state.pinnedDirectMessageId == msg.id

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (isMe) 18.dp else 4.dp,
                                bottomEnd = if (isMe) 4.dp else 18.dp
                            ),
                            color = if (isMe) Color(0xE80A4D3C) else Color(0xE6162038),
                            border = BorderStroke(
                                1.dp,
                                if (isPinnedMsg) RoyalGold else if (isMe) RoyalEmerald.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f)
                            ),
                            modifier = Modifier
                                .widthIn(max = 295.dp)
                                .clickable { replyTarget = msg }
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                if (!msg.replyToPreview.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.Black.copy(alpha = 0.28f)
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
                                        if (st != null) OriginalStickerBubble(st) else Text(msg.text, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                    "IMAGE" -> {
                                        if (!msg.mediaData.isNullOrBlank()) {
                                            SmartImage(
                                                source = msg.mediaData,
                                                contentDescription = "صورة",
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(175.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                            )
                                        }
                                        if (msg.text.isNotBlank()) Text(msg.text, fontSize = 13.sp, color = Color.White)
                                    }
                                    "FILE" -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color.Black.copy(alpha = 0.24f))
                                                .padding(8.dp)
                                        ) {
                                            Icon(Icons.Default.InsertDriveFile, contentDescription = null, tint = RoyalGold)
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    msg.fileName?.ifBlank { "ملف مرفق" } ?: "ملف مرفق",
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text("ملف مرسل عبر المحادثة", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                            }
                                        }
                                    }
                                    "AUDIO" -> {
                                        val isPlayingThis = playingAudioMsgId == msg.id
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            IconButton(
                                                onClick = {
                                                    if (isPlayingThis) {
                                                        runCatching { audioPlayer?.stop(); audioPlayer?.release() }
                                                        audioPlayer = null
                                                        playingAudioMsgId = null
                                                    } else {
                                                        runCatching {
                                                            audioPlayer?.stop()
                                                            audioPlayer?.release()
                                                            val bytes = Base64.decode(msg.mediaData.orEmpty(), Base64.DEFAULT)
                                                            val tmp = File(context.cacheDir, "vn_${msg.id}.m4a")
                                                            FileOutputStream(tmp).use { it.write(bytes) }
                                                            val mp = MediaPlayer().apply {
                                                                setDataSource(tmp.absolutePath)
                                                                setOnCompletionListener {
                                                                    it.release()
                                                                    if (playingAudioMsgId == msg.id) playingAudioMsgId = null
                                                                }
                                                                prepare()
                                                                start()
                                                            }
                                                            audioPlayer = mp
                                                            playingAudioMsgId = msg.id
                                                        }
                                                    }
                                                },
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .background(RoyalEmerald)
                                            ) {
                                                Icon(
                                                    if (isPlayingThis) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                    contentDescription = "تشغيل",
                                                    tint = Color.White
                                                )
                                            }
                                            Column {
                                                Text(
                                                    if (isPlayingThis) "جاري تشغيل البصمة..." else "بصمة صوتية",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = Color.White
                                                )
                                                val durText = if (msg.audioDurationSec > 0) "%02d:%02d".format(msg.audioDurationSec / 60, msg.audioDurationSec % 60) else "M4A"
                                                Text(durText, fontSize = 10.sp, color = Color(0xFFCBD5E1))
                                            }
                                        }
                                    }
                                    else -> Text(msg.text, fontSize = 14.sp, color = Color.White)
                                }

                                // Reactions + Pin + True 3-State WhatsApp Receipts Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = if (msg.likedBy.isNotEmpty()) "👍 ${msg.likedBy.size}" else "إعجاب",
                                            fontSize = 10.sp,
                                            color = if (iLiked) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                                            modifier = Modifier.clickable { vm.toggleDirectMessageReaction(msg.id, "likedBy", iLiked) }
                                        )
                                        Text(
                                            text = if (msg.heartedBy.isNotEmpty()) "♥ ${msg.heartedBy.size}" else "قلب",
                                            fontSize = 10.sp,
                                            color = if (iHearted) RoyalCrimson else Color(0xFF94A3B8),
                                            modifier = Modifier.clickable { vm.toggleDirectMessageReaction(msg.id, "heartedBy", iHearted) }
                                        )
                                        Text(
                                            text = if (isPinnedMsg) "مثبّتة" else "تثبيت",
                                            fontSize = 10.sp,
                                            color = if (isPinnedMsg) RoyalGold else Color(0xFF94A3B8),
                                            modifier = Modifier.clickable { vm.togglePinDirectMessage(msg.id, isPinnedMsg) }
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

                                    if (isMe) {
                                        // True 3-State WhatsApp Receipts: SENT (✓ gray), DELIVERED (✓✓ gray), READ (✓✓ blue #38BDF8)
                                        val receiptStatus = when {
                                            msg.isRead || msg.deliveryStatus == "READ" -> "READ"
                                            msg.deliveryStatus == "DELIVERED" -> "DELIVERED"
                                            else -> "SENT"
                                        }
                                        val (tickSymbol, tickColor) = when (receiptStatus) {
                                            "READ" -> "✓✓" to Color(0xFF38BDF8)
                                            "DELIVERED" -> "✓✓" to Color(0xFFCBD5E1)
                                            else -> "✓" to Color(0xFF94A3B8)
                                        }
                                        Text(
                                            text = tickSymbol,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Black,
                                            color = tickColor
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
                Surface(color = Color(0xEB15203A), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "الرد على: ${rep.text.ifBlank { rep.fileName ?: rep.type }}",
                            fontSize = 12.sp,
                            color = RoyalGold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(onClick = { replyTarget = null }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Composer Bar (always sits cleanly directly above the keyboard!)
            Surface(color = Color(0xF00D1428), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showStickerSheet = true }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.EmojiEmotions, contentDescription = "ملصقات", tint = RoyalGold, modifier = Modifier.size(21.dp))
                    }
                    IconButton(onClick = onPickChatPhoto, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Image, contentDescription = "صورة", tint = Color(0xFF38BDF8), modifier = Modifier.size(21.dp))
                    }
                    IconButton(onClick = onPickChatFile, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.AttachFile, contentDescription = "ملف", tint = Color(0xFFCBD5E1), modifier = Modifier.size(20.dp))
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
                                    recordStartMs = System.currentTimeMillis()
                                    isRecording = true
                                }
                            } else {
                                runCatching {
                                    recorder?.stop()
                                    recorder?.release()
                                    recorder = null
                                    isRecording = false
                                    val durSec = ((System.currentTimeMillis() - recordStartMs) / 1000L).toInt().coerceAtLeast(1)
                                    recordFile?.let { f ->
                                        if (f.exists() && f.length() in 100..260_000) {
                                            val b64 = Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
                                            vm.sendDirectVoiceNote(b64, replyTarget?.text, durationSec = durSec)
                                            replyTarget = null
                                        }
                                        f.delete()
                                    }
                                }
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            if (isRecording) Icons.Default.StopCircle else Icons.Default.Mic,
                            contentDescription = "رسالة صوتية",
                            tint = if (isRecording) RoyalCrimson else RoyalEmerald,
                            modifier = Modifier.size(22.dp)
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
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال", tint = RoyalGold)
                    }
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
