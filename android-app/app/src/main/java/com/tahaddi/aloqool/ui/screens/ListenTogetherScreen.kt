package com.tahaddi.aloqool.ui.screens

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.data.local.LicensedAudioCatalog
import com.tahaddi.aloqool.data.local.LicensedAudioPolicy
import com.tahaddi.aloqool.data.local.LicensedAudioTrack
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * «استمع مع صديقك» — Audio-Only Licensed Streaming & Consent-Gated Synchronized Listening.
 * - Strictly Audio-Only UI (ZERO video, ZERO YouTube/Spotify scraping!)
 * - Plays verified Creative Commons / Public Domain tracks from Internet Archive & Owner-curated licensed Firestore tracks.
 * - Enforces explicit Friend Consent («هل تريد الاستماع مع صديقك؟» موافقة / رفض) before synchronizing Play/Pause/Seek!
 */
@Composable
fun ListenTogetherScreen(
    state: UiState,
    vm: GameViewModel,
    onBack: () -> Unit
) {
    val lang = state.language
    val scope = rememberCoroutineScope()
    val myUid = state.user?.id.orEmpty()

    var selectedCategory by remember { mutableStateOf("all") }
    var searchQuery by remember { mutableStateOf("") }
    var remoteResults by remember { mutableStateOf<List<LicensedAudioTrack>>(emptyList()) }
    var searchingRemote by remember { mutableStateOf(false) }

    var favoriteIds by remember { mutableStateOf(vm.session.getFavoriteAudioIds()) }
    var recentIds by remember { mutableStateOf(vm.session.getRecentAudioHistory()) }

    var currentTrack by remember { mutableStateOf<LicensedAudioTrack?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(false) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var volumeLevel by remember { mutableFloatStateOf(0.85f) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var showInviteFriendDialog by remember { mutableStateOf(false) }

    val mediaPlayerHolder = remember { mutableStateOf<MediaPlayer?>(null) }

    fun releasePlayer() {
        runCatching {
            mediaPlayerHolder.value?.stop()
            mediaPlayerHolder.value?.release()
        }
        mediaPlayerHolder.value = null
        isPlaying = false
        isBuffering = false
    }

    fun playTrack(track: LicensedAudioTrack, startAtMs: Long = 0L, autoStart: Boolean = true) {
        if (!LicensedAudioPolicy.isAllowedLicense(track.licenseUrl, track.streamUrl)) {
            playerError = "تم رفض الرابط — نسمح فقط بالصوتيات المرخّصة قانونياً (CC / Public Domain)."
            return
        }
        releasePlayer()
        currentTrack = track
        playerError = null
        isBuffering = true
        vm.session.recordAudioPlayed(track.id)
        recentIds = vm.session.getRecentAudioHistory()

        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(track.streamUrl)
                setVolume(volumeLevel, volumeLevel)
                setOnPreparedListener { ready ->
                    isBuffering = false
                    durationMs = ready.duration.toLong().coerceAtLeast(1000L)
                    if (startAtMs > 0L && startAtMs < durationMs) {
                        runCatching { ready.seekTo(startAtMs.toInt()) }
                    }
                    if (autoStart) {
                        ready.start()
                        isPlaying = true
                    } else {
                        isPlaying = false
                    }
                }
                setOnCompletionListener {
                    isPlaying = false
                    positionMs = 0L
                }
                setOnErrorListener { _, _, _ ->
                    isBuffering = false
                    isPlaying = false
                    playerError = "تعذّر تشغيل هذا المقطع الصوتي حالياً — جرّب مقطعاً آخر."
                    true
                }
                prepareAsync()
            }
            mediaPlayerHolder.value = mp
        }.onFailure { err ->
            isBuffering = false
            playerError = "خطأ في تشغيل الصوت: ${err.message}"
        }
    }

    DisposableEffect(Unit) {
        vm.refreshCloudAudioTracks()
        onDispose { releasePlayer() }
    }

    // Track live playback progress
    LaunchedEffect(isPlaying, mediaPlayerHolder.value) {
        while (isPlaying) {
            val mp = mediaPlayerHolder.value
            if (mp != null) {
                runCatching {
                    if (mp.isPlaying) {
                        positionMs = mp.currentPosition.toLong()
                        durationMs = mp.duration.toLong().coerceAtLeast(1000L)
                    }
                }
            }
            delay(500)
        }
    }

    // Synchronize playback ONLY when the active Listen Together session is explicitly ACCEPTED!
    val activeSession = state.activeListenSession
    LaunchedEffect(
        activeSession?.id,
        activeSession?.status,
        activeSession?.trackUrl,
        activeSession?.isPlaying,
        activeSession?.positionMs,
        activeSession?.updatedAtMs
    ) {
        val sess = activeSession ?: return@LaunchedEffect
        if (!LicensedAudioPolicy.canSyncPlayback(sess.status)) return@LaunchedEffect
        if (sess.trackUrl.isBlank()) return@LaunchedEffect

        val targetPos = LicensedAudioPolicy.computeSyncedPositionMs(
            basePositionMs = sess.positionMs,
            isPlaying = sess.isPlaying,
            updatedAtMs = sess.updatedAtMs
        )

        if (currentTrack?.streamUrl != sess.trackUrl) {
            playTrack(
                LicensedAudioTrack(
                    id = sess.trackId.ifBlank { "sync_${sess.id}" },
                    title = sess.trackTitle.ifBlank { "مقطع صوتي مشترك" },
                    artist = sess.trackArtist,
                    streamUrl = sess.trackUrl,
                    licenseName = sess.licenseName.ifBlank { "Creative Commons" },
                    licenseUrl = "https://creativecommons.org/licenses/"
                ),
                startAtMs = targetPos,
                autoStart = sess.isPlaying
            )
        } else {
            val mp = mediaPlayerHolder.value
            if (mp != null && !isBuffering) {
                runCatching {
                    val cur = mp.currentPosition.toLong()
                    if (abs(cur - targetPos) > 2200L) {
                        mp.seekTo(targetPos.toInt())
                        positionMs = targetPos
                    }
                    if (sess.isPlaying && !mp.isPlaying) {
                        mp.start()
                        isPlaying = true
                    } else if (!sess.isPlaying && mp.isPlaying) {
                        mp.pause()
                        isPlaying = false
                    }
                }
            }
        }
    }

    val allLocalAndCloud = remember(state.cloudAudioTracks, remoteResults) {
        (state.cloudAudioTracks + LicensedAudioCatalog.curatedTracks + remoteResults).distinctBy { it.streamUrl }
    }

    val visibleTracks = remember(allLocalAndCloud, selectedCategory, searchQuery, favoriteIds, recentIds) {
        val q = searchQuery.trim().lowercase()
        allLocalAndCloud.filter { t ->
            val catOk = when (selectedCategory) {
                "all" -> true
                "favorites" -> t.id in favoriteIds
                "recent" -> t.id in recentIds
                else -> t.category == selectedCategory
            }
            val qOk = q.isBlank() || t.title.lowercase().contains(q) || t.artist.lowercase().contains(q)
            catOk && qOk
        }
    }

    fun formatTime(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val m = totalSec / 60
        val s = totalSec % 60
        return "%02d:%02d".format(m, s)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(RoyalPurple, RoyalBlue))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Headphones, contentDescription = null, tint = Color.White)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr(lang, "استمع مع صديقك (صوت مرخّص)", "Listen Together (Licensed Audio)"), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Text("صوت فقط • مكتبة Creative Commons وPublic Domain قانونية 100% ومزامنة بموافقة الصديق", fontSize = 10.sp, color = RoyalEmerald)
                }
            }
        }

        // Incoming Consent-Gated Listen Invite Banner («هل تريد الاستماع مع صديقك؟»)
        val pendingInvite = state.incomingListenInvite
        if (pendingInvite != null && pendingInvite.status == "INVITED") {
            item {
                GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                    Text("دعوة استماع متزامن مع صديق!", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 14.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "هل تريد الاستماع مع صديقك «${pendingInvite.hostName}» إلى «${pendingInvite.trackTitle}»؟",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text("لن يبدأ الصوت إلا بعد ضغط «موافقة».", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { vm.respondListenInvite(pendingInvite.id, accept = true) },
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald),
                            modifier = Modifier.weight(1f)
                        ) { Text("موافقة والاستماع معاً", fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = { vm.respondListenInvite(pendingInvite.id, accept = false) },
                            modifier = Modifier.weight(1f)
                        ) { Text("رفض", color = RoyalCrimson, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }

        // Active Synchronized Session Status Bar
        if (activeSession != null && activeSession.status in setOf("INVITED", "ACCEPTED")) {
            val partnerName = if (activeSession.hostId == myUid) activeSession.guestName else activeSession.hostName
            item {
                GameCard3D(accent = if (activeSession.status == "ACCEPTED") RoyalEmerald else RoyalGold, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (activeSession.status == "ACCEPTED") Icons.Default.Sync else Icons.Default.HourglassTop,
                            contentDescription = null,
                            tint = if (activeSession.status == "ACCEPTED") RoyalEmerald else RoyalGold
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (activeSession.status == "ACCEPTED") "متزامن صوتياً مع $partnerName"
                                else "بانتظار موافقة $partnerName على الاستماع معاً...",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                color = if (activeSession.status == "ACCEPTED") RoyalEmerald else RoyalGold
                            )
                            Text("التشغيل والإيقاف والتقديم يتزامن تلقائياً بينكما", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = {
                            vm.endListenSession(activeSession.id)
                            releasePlayer()
                        }) { Text("إنهاء", color = RoyalCrimson, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }

        // Active Audio-Only Music Player Card
        item {
            val active = currentTrack
            GameCard3D(accent = RoyalPurple, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brush.linearGradient(listOf(RoyalPurple, RoyalBlue))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isPlaying) Icons.Default.GraphicEq else Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = RoyalGold,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            active?.title ?: "اختر مقطعاً صوتياً من المكتبة المرخّصة أدناه",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (active != null) {
                            Text("${active.artist} • ${active.sourceName}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            Text("الترخيص القانوني: ${active.licenseName}", fontSize = 10.sp, color = RoyalEmerald, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (active != null) {
                        IconButton(onClick = { favoriteIds = vm.session.toggleFavoriteAudio(active.id) }) {
                            Icon(
                                if (active.id in favoriteIds) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "مفضلة",
                                tint = if (active.id in favoriteIds) RoyalCrimson else Color.Gray
                            )
                        }
                    }
                }

                if (playerError != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(playerError!!, color = RoyalCrimson, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                if (active != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatTime(positionMs), fontSize = 10.sp, color = RoyalGold)
                        Text(if (isBuffering) "جاري التحميل الصوتي..." else formatTime(durationMs), fontSize = 10.sp, color = RoyalGold)
                    }
                    Slider(
                        value = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                        onValueChange = { frac ->
                            val target = (frac * durationMs).toLong()
                            positionMs = target
                            runCatching { mediaPlayerHolder.value?.seekTo(target.toInt()) }
                            if (activeSession != null && LicensedAudioPolicy.canSyncPlayback(activeSession.status)) {
                                vm.syncListenPlaybackState(activeSession.id, active, isPlaying, target)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(28.dp)
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Button(
                            onClick = {
                                val mp = mediaPlayerHolder.value
                                if (mp == null) {
                                    playTrack(active)
                                } else {
                                    val nextPlaying = !isPlaying
                                    runCatching {
                                        if (nextPlaying) mp.start() else mp.pause()
                                        isPlaying = nextPlaying
                                    }
                                    if (activeSession != null && LicensedAudioPolicy.canSyncPlayback(activeSession.status)) {
                                        vm.syncListenPlaybackState(activeSession.id, active, nextPlaying, positionMs)
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color(0xFF111827)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(if (isPlaying) "إيقاف مؤقت" else "تشغيل", fontWeight = FontWeight.ExtraBold)
                        }

                        OutlinedButton(
                            onClick = { showInviteFriendDialog = true },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("استمع مع صديقك", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Icon(Icons.Default.VolumeDown, contentDescription = null, modifier = Modifier.size(18.dp), tint = RoyalGold)
                        Slider(
                            value = volumeLevel,
                            onValueChange = { v ->
                                volumeLevel = v
                                runCatching { mediaPlayerHolder.value?.setVolume(v, v) }
                            },
                            valueRange = 0f..1f,
                            modifier = Modifier.weight(1f).height(26.dp)
                        )
                        Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp), tint = RoyalGold)
                    }
                }
            }
        }

        // Search Bar (Curated + Live Legal Internet Archive CC/PD Search)
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث في الأناشيد أو الموسيقى المرخّصة...", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (searchQuery.trim().length >= 2) {
                            searchingRemote = true
                            scope.launch {
                                val res = LicensedAudioCatalog.searchInternetArchiveLicensed(searchQuery, selectedCategory)
                                remoteResults = res
                                searchingRemote = false
                            }
                        }
                    },
                    enabled = !searchingRemote && searchQuery.trim().length >= 2,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (searchingRemote) "..." else "بحث CC", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Category Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(LicensedAudioCatalog.categories) { (key, label) ->
                    FilterChip(
                        selected = selectedCategory == key,
                        onClick = { selectedCategory = key },
                        label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                }
            }
        }

        // Tracks List
        if (visibleTracks.isEmpty()) {
            item {
                Text(
                    "لا توجد مقاطع مطابقة في هذا التصنيف حالياً — جرّب «الكل» أو ابحث بالزر أعلاه في مكتبة Creative Commons.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(visibleTracks, key = { it.id }) { track ->
                val isCurrent = currentTrack?.id == track.id
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isCurrent) RoyalPurple.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (isCurrent) RoyalGold else Color.Transparent),
                    modifier = Modifier.fillMaxWidth().clickable {
                        playTrack(track)
                        if (activeSession != null && LicensedAudioPolicy.canSyncPlayback(activeSession.status)) {
                            vm.syncListenPlaybackState(activeSession.id, track, true, 0L)
                        }
                    }
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (isCurrent && isPlaying) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                            contentDescription = null,
                            tint = if (isCurrent) RoyalGold else RoyalEmerald,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(track.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${track.artist} • ${track.licenseName}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        IconButton(onClick = { favoriteIds = vm.session.toggleFavoriteAudio(track.id) }) {
                            Icon(
                                if (track.id in favoriteIds) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = null,
                                tint = if (track.id in favoriteIds) RoyalCrimson else Color.Gray,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showInviteFriendDialog && currentTrack != null) {
        AlertDialog(
            onDismissRequest = { showInviteFriendDialog = false },
            title = { Text("اختر صديقاً للاستماع معاً", fontWeight = FontWeight.ExtraBold) },
            text = {
                if (state.friendsPayload.friends.isEmpty()) {
                    Text("أضف أصدقاءك أولاً من قسم الأصدقاء لتتمكن من دعوتهم للاستماع معك.")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.friendsPayload.friends, key = { it.id }) { f ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                PlayerAvatar(f.photoUrl, f.displayName, 36)
                                Spacer(Modifier.width(8.dp))
                                Text(f.displayName, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                                Button(onClick = {
                                    vm.inviteFriendToListenTogether(f, currentTrack!!)
                                    showInviteFriendDialog = false
                                }) { Text("دعوة") }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showInviteFriendDialog = false }) { Text("إغلاق") } }
        )
    }
}
