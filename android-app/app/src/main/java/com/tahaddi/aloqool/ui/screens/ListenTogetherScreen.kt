package com.tahaddi.aloqool.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tahaddi.aloqool.data.local.AudioDiscoveryResult
import com.tahaddi.aloqool.data.local.LicensedAudioCatalog
import com.tahaddi.aloqool.data.local.LicensedAudioPolicy
import com.tahaddi.aloqool.data.local.LicensedAudioTrack
import com.tahaddi.aloqool.data.local.SmartAudioDiscoveryEngine
import com.tahaddi.aloqool.service.AudioRepeatMode
import com.tahaddi.aloqool.service.PerformanceMonitor
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * «SMART MUSIC & HUSSAINI AUDIO CENTER» (v13.0.0):
 * - Powered by `SmartAudioDiscoveryEngine` + `AudioValidationSystem` (zero raw/noise/random audio!).
 * - Strict 15 separate non-mixed audio categories (`AUDIO_CATEGORIES_15`) + Favorites / History / Playlists.
 * - Single stable `GlobalAudioPlayerController` with Audio Focus, single-player generation lock,
 *   background playback, Lock-Screen MediaSession controls, Repeat Mode, and Listen Together sync.
 * - Rich Track Cards: real verified cover artwork, title, artist/radood, album, real duration,
 *   audio quality/bitrate, verified source, Play, Favorite, Add-to-Playlist, and Share!
 */
@Composable
fun ListenTogetherScreen(
    state: UiState,
    vm: GameViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lang = state.language
    val scope = rememberCoroutineScope()
    val myUid = state.user?.id.orEmpty()
    val perf by PerformanceMonitor.snapshot.collectAsState()
    val audioState by vm.globalAudio.state.collectAsState()

    var selectedCategory by remember { mutableStateOf("all") }
    var searchQuery by remember { mutableStateOf("") }
    var fullTracksOnly by remember { mutableStateOf(true) }
    var lastDiscovery by remember { mutableStateOf<AudioDiscoveryResult?>(null) }
    var searchingRemote by remember { mutableStateOf(false) }
    var activeSearchJob by remember { mutableStateOf<Job?>(null) }

    var favoriteIds by remember { mutableStateOf(vm.session.getFavoriteAudioIds()) }
    var recentIds by remember { mutableStateOf(vm.session.getRecentAudioHistory()) }
    var showInviteFriendDialog by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var trackForPlaylist by remember { mutableStateOf<LicensedAudioTrack?>(null) }
    var activePlaylistId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        vm.refreshCloudAudioTracks()
    }

    val currentTrack = audioState.currentTrack
    val isPlaying = audioState.isPlaying
    val isBuffering = audioState.isBuffering
    val durationMs = audioState.durationMs
    val positionMs = audioState.positionMs
    val volumeLevel = audioState.volume
    val playerError = audioState.error

    val isSearchMode = lastDiscovery != null && searchQuery.trim().length >= 2

    val baseCatalog = remember(state.cloudAudioTracks) {
        (state.cloudAudioTracks + LicensedAudioCatalog.curatedTracks).distinctBy { it.streamUrl }
    }

    // Strict non-mixed category filtering:
    // - In Search Mode: show ONLY verified search results matching `lastDiscovery` (further strictly filtered if user picks a specific category!)
    // - In Browse Mode: show ONLY tracks genuinely classified under `selectedCategory` (ZERO category mixing!)
    val visibleTracks = remember(
        baseCatalog, lastDiscovery, isSearchMode, selectedCategory, favoriteIds, recentIds, fullTracksOnly, activePlaylistId, audioState.playlists
    ) {
        if (selectedCategory == "playlists") {
            if (!activePlaylistId.isNullOrBlank()) {
                return@remember audioState.playlists.firstOrNull { it.id == activePlaylistId }?.tracks.orEmpty()
            }
            return@remember emptyList()
        }

        val sourcePool = if (isSearchMode) {
            lastDiscovery?.tracks.orEmpty()
        } else {
            val discoveredPool = lastDiscovery?.tracks.orEmpty()
            (discoveredPool + baseCatalog).distinctBy { it.streamUrl }
        }

        sourcePool.filter { t ->
            if (fullTracksOnly && t.isPreview) return@filter false
            when (selectedCategory) {
                "all" -> true
                "favorites" -> t.id in favoriteIds
                "recent" -> t.id in recentIds
                else -> t.category == selectedCategory
            }
        }
    }

    fun playFromHere(track: LicensedAudioTrack, startAtMs: Long = 0L, autoStart: Boolean = true) {
        val queue = visibleTracks.ifEmpty { listOf(track) }
        vm.globalAudio.playTrack(track, queueList = queue, startAtMs = startAtMs, autoStart = autoStart)
        recentIds = vm.session.getRecentAudioHistory()
    }

    fun runSmartAudioSearch(qText: String = searchQuery, catOverride: String = selectedCategory) {
        val clean = qText.trim()
        if (clean.length < 2) {
            lastDiscovery = null
            return
        }
        searchQuery = clean
        activeSearchJob?.cancel()
        searchingRemote = true
        val effectiveCat = if (catOverride in SmartAudioDiscoveryEngine.CATEGORY_LABEL_MAP) catOverride else "all"
        activeSearchJob = scope.launch {
            val discovery = SmartAudioDiscoveryEngine.search(
                query = clean,
                selectedCategory = effectiveCat,
                fullTracksOnly = fullTracksOnly,
                cloudTracks = state.cloudAudioTracks,
                localTracks = LicensedAudioCatalog.curatedTracks,
                validateLiveStreams = true
            )
            lastDiscovery = discovery
            searchingRemote = false
        }
    }

    fun shareTrack(ctx: Context, track: LicensedAudioTrack) {
        val albumPart = if (track.album.isNotBlank()) "\nالألبوم: ${track.album}" else ""
        val catLabel = SmartAudioDiscoveryEngine.CATEGORY_LABEL_MAP[track.category] ?: "صوتيات"
        val durPart = track.durationLabel.ifBlank { SmartAudioDiscoveryEngine.formatDuration(track.durationMs) }
        val shareText = buildString {
            append("🎧 أستمع الآن في تطبيق «تحدّي العقول»:\n")
            append("المقطع: ${track.title}\n")
            append("الفنان / الرادود: ${track.artist}")
            append(albumPart)
            append("\nالتصنيف: $catLabel • المدة: $durPart")
            append("\nالمصدر: ${track.sourceName}")
        }
        runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, track.title)
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            ctx.startActivity(Intent.createChooser(sendIntent, "مشاركة المقطع الصوتي"))
        }
    }

    val activeSession = state.activeListenSession

    // Auto-resync playback on accepted Listen Together session change OR reconnect
    LaunchedEffect(
        activeSession?.id,
        activeSession?.status,
        activeSession?.trackUrl,
        activeSession?.isPlaying,
        activeSession?.positionMs,
        activeSession?.updatedAtMs,
        perf.isNetworkOnline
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
            vm.globalAudio.playTrack(
                LicensedAudioTrack(
                    id = sess.trackId.ifBlank { "sync_${sess.id}" },
                    title = sess.trackTitle.ifBlank { "مقطع صوتي مشترك" },
                    artist = sess.trackArtist,
                    streamUrl = sess.trackUrl,
                    artworkUrl = sess.artworkUrl,
                    licenseName = sess.licenseName.ifBlank { "Licensed Audio" },
                    licenseUrl = when {
                        sess.licenseName.contains("Audius", ignoreCase = true) -> "audius_open_stream"
                        sess.licenseName.contains("Archive", ignoreCase = true) -> "archive_public_audio"
                        sess.licenseName.contains("iTunes", ignoreCase = true) -> "itunes_official_preview"
                        sess.licenseName.contains("Deezer", ignoreCase = true) -> "deezer_official_preview"
                        else -> "https://creativecommons.org/licenses/"
                    }
                ),
                startAtMs = targetPos,
                autoStart = sess.isPlaying
            )
        } else if (!isBuffering) {
            if (abs(positionMs - targetPos) > 1800L) vm.globalAudio.seekTo(targetPos)
            if (sess.isPlaying && !isPlaying) vm.globalAudio.resume()
            else if (!sess.isPlaying && isPlaying) vm.globalAudio.pause()
        }
    }

    fun formatTime(ms: Long): String = SmartAudioDiscoveryEngine.formatDuration(ms)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 128.dp)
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
                    Text(
                        tr(lang, "محرك الصوتيات الذكي", "SMART AUDIO DISCOVERY"),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = RoyalGold
                    )
                    Text(
                        "بحث ذكي بدون أصوات عشوائية • 15 تصنيفاً منفصلاً • تشغيل كامل ومستمر",
                        fontSize = 10.sp,
                        color = RoyalEmerald
                    )
                }
            }
        }

        // Incoming Listen Together Invite Banner
        val pendingInvite = state.incomingListenInvite
        if (pendingInvite != null && pendingInvite.status == "INVITED") {
            item {
                GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (pendingInvite.artworkUrl.isNotBlank()) {
                            AsyncImage(
                                model = pendingInvite.artworkUrl,
                                contentDescription = pendingInvite.trackTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(54.dp).clip(RoundedCornerShape(12.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)).background(RoyalGold.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Default.MusicNote, contentDescription = null, tint = RoyalGold) }
                        }
                        Column(Modifier.weight(1f)) {
                            Text("صديقك يريد الاستماع معك!", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 14.sp)
                            Text("اختار «${pendingInvite.pickerName.ifBlank { pendingInvite.hostName }}»: ${pendingInvite.trackTitle}", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { vm.respondListenInvite(pendingInvite.id, accept = true) },
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald),
                            modifier = Modifier.weight(1f)
                        ) { Text("موافقة", fontWeight = FontWeight.ExtraBold) }
                        OutlinedButton(
                            onClick = { vm.respondListenInvite(pendingInvite.id, accept = false) },
                            modifier = Modifier.weight(1f)
                        ) { Text("رفض", color = RoyalCrimson, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }

        // Active Synced Session Bar
        if (activeSession != null && activeSession.status in setOf("INVITED", "ACCEPTED")) {
            val partnerName = if (activeSession.hostId == myUid) activeSession.guestName else activeSession.hostName
            item {
                GameCard3D(accent = if (activeSession.status == "ACCEPTED") RoyalEmerald else RoyalGold, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (activeSession.status == "ACCEPTED") Icons.Default.Sync else Icons.Default.HourglassTop, contentDescription = null, tint = RoyalEmerald)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (activeSession.status == "ACCEPTED") "متزامن صوتياً مع $partnerName" else "بانتظار موافقة $partnerName...",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                color = RoyalEmerald
                            )
                        }
                        TextButton(onClick = { vm.endListenSession(activeSession.id) }) {
                            Text("مغادرة", color = RoyalCrimson, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Full-Featured Single Stable Audio Player Card
        item {
            val active = currentTrack
            GameCard3D(accent = RoyalPurple, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(66.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brush.linearGradient(listOf(RoyalPurple, RoyalBlue))),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!active?.artworkUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = active?.artworkUrl,
                                contentDescription = active?.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(if (isPlaying) Icons.Default.GraphicEq else Icons.Default.MusicNote, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(30.dp))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            active?.title ?: "ابحث عن رادود أو لطمية أو أغنية أو موسيقى أدناه",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (active != null) {
                            val albumTxt = if (active.album.isNotBlank()) " • ${active.album}" else ""
                            Text(
                                "${active.artist}$albumTxt",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val qualPart = if (active.qualityLabel.isNotBlank()) " • ${active.qualityLabel}" else ""
                            Text(
                                text = if (active.isPreview) {
                                    "معاينة رسمية 0:30 فقط • ${active.sourceName}"
                                } else {
                                    "مقطع كامل • ${formatTime(durationMs.coerceAtLeast(active.durationMs))}$qualPart"
                                },
                                fontSize = 10.sp,
                                color = if (active.isPreview) RoyalGold else RoyalEmerald,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (active != null) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(onClick = { favoriteIds = vm.session.toggleFavoriteAudio(active.id) }, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    if (active.id in favoriteIds) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "مفضلة",
                                    tint = if (active.id in favoriteIds) RoyalCrimson else Color.Gray,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(onClick = { shareTrack(context, active) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Share, contentDescription = "مشاركة", tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                if (playerError != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(playerError, color = RoyalCrimson, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.globalAudio.retryCurrentTrack() }) {
                            Text("إعادة المحاولة", color = RoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                        }
                    }
                }

                if (active != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatTime(positionMs), fontSize = 10.sp, color = RoyalGold)
                        Text(if (isBuffering) "جاري التحقق من سلامة الصوت..." else formatTime(durationMs), fontSize = 10.sp, color = RoyalGold)
                    }
                    Slider(
                        value = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                        onValueChange = { frac ->
                            val target = (frac * durationMs).toLong()
                            vm.globalAudio.seekTo(target)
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            IconButton(onClick = { vm.globalAudio.playPrevious() }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.SkipPrevious, contentDescription = "السابق", tint = Color.White)
                            }
                            IconButton(onClick = { vm.globalAudio.skipBy(-10_000L) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Replay10, contentDescription = "-10s", tint = RoyalGold)
                            }
                            Button(
                                onClick = {
                                    vm.globalAudio.togglePlayPause()
                                    if (activeSession != null && LicensedAudioPolicy.canSyncPlayback(activeSession.status)) {
                                        vm.syncListenPlaybackState(activeSession.id, active, !isPlaying, positionMs)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color(0xFF111827)),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
                            }
                            IconButton(onClick = { vm.globalAudio.skipBy(10_000L) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Forward10, contentDescription = "+10s", tint = RoyalGold)
                            }
                            IconButton(onClick = { vm.globalAudio.playNext() }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.SkipNext, contentDescription = "التالي", tint = Color.White)
                            }
                            IconButton(onClick = { vm.globalAudio.toggleRepeatMode() }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = if (audioState.repeatMode == AudioRepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                    contentDescription = audioState.repeatMode.labelAr,
                                    tint = if (audioState.repeatMode == AudioRepeatMode.OFF) Color.Gray else RoyalEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { showInviteFriendDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("مع صديق", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Icon(Icons.Default.VolumeDown, contentDescription = null, modifier = Modifier.size(18.dp), tint = RoyalGold)
                        Slider(
                            value = volumeLevel,
                            onValueChange = { vm.globalAudio.setVolume(it) },
                            valueRange = 0f..1f,
                            modifier = Modifier.weight(1f).height(26.dp)
                        )
                        Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp), tint = RoyalGold)
                    }
                }
            }
        }

        // SMART AUDIO DISCOVERY Search Box + Full-Only Toggle
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            if (it.trim().isEmpty()) {
                                activeSearchJob?.cancel()
                                searchingRemote = false
                                lastDiscovery = null
                            }
                        },
                        placeholder = { Text("ابحث: باسم الكربلائي، مرتضى حرب، لطميات محرم، كاظم الساهر...", fontSize = 12.sp) },
                        singleLine = true,
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = {
                                    activeSearchJob?.cancel()
                                    searchingRemote = false
                                    searchQuery = ""
                                    lastDiscovery = null
                                }) {
                                    Icon(Icons.Default.Close, contentDescription = "مسح")
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runSmartAudioSearch() }),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { runSmartAudioSearch() },
                        enabled = !searchingRemote && searchQuery.trim().length >= 2,
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color(0xFF111827)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(54.dp)
                    ) {
                        if (searchingRemote) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF111827))
                        } else {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("بحث", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                // Transparent Full-Length Only Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (fullTracksOnly) "المقاطع الكاملة فقط (Archive + Audius + Wikimedia + السحابة)"
                        else "الكاملة + معاينات رسمية 30ث (iTunes/Deezer بشارة واضحة)",
                        fontSize = 11.sp,
                        color = if (fullTracksOnly) RoyalEmerald else RoyalGold,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = fullTracksOnly,
                        onCheckedChange = {
                            fullTracksOnly = it
                            if (searchQuery.trim().length >= 2) runSmartAudioSearch()
                        }
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(LicensedAudioCatalog.quickSearchSuggestions) { (queryStr, chipLabel) ->
                        AssistChip(
                            onClick = {
                                selectedCategory = "all"
                                runSmartAudioSearch(queryStr, "all")
                            },
                            label = { Text(chipLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                // Smart Discovery Status Summary Banner
                lastDiscovery?.let { disc ->
                    if (!searchingRemote && disc.tracks.isNotEmpty()) {
                        val fullCount = disc.tracks.count { !it.isPreview }
                        val cacheTag = if (disc.fromCache) " • ذاكرة سريعة" else ""
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RoyalEmerald.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "✔ ${disc.tracks.size} نتيجة مطابقة ($fullCount كامل) • ${disc.detectedIntentLabel}$cacheTag",
                                    fontSize = 11.sp,
                                    color = RoyalEmerald,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                if (disc.totalRejected > 0) {
                                    Text(
                                        "استُبعد ${disc.totalRejected}",
                                        fontSize = 10.sp,
                                        color = RoyalGold,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ALL 15 Distinct Non-Mixed Categories + Favorites / Recent / Playlists
        item {
            val allCats = LicensedAudioCatalog.categories + ("playlists" to "قوائم التشغيل (${audioState.playlists.size})")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(allCats, key = { it.first }) { (key, label) ->
                    FilterChip(
                        selected = selectedCategory == key,
                        onClick = {
                            selectedCategory = key
                            if (key != "playlists") activePlaylistId = null
                        },
                        label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                }
            }
        }

        // User Custom Playlists Management Section
        if (selectedCategory == "playlists") {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("قوائم التشغيل الخاصة بك", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RoyalGold)
                    Button(onClick = { showCreatePlaylistDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إنشاء قائمة", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (audioState.playlists.isEmpty()) {
                item {
                    Text("لم تنشئ قائمة تشغيل بعد — اضغط «إنشاء قائمة» أو اضغط أيقونة (+) بجانب أي مقطع.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                items(audioState.playlists, key = { it.id }) { pl ->
                    val isOpen = activePlaylistId == pl.id
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isOpen) RoyalPurple.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth().clickable {
                            activePlaylistId = if (isOpen) null else pl.id
                        }
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.QueueMusic, contentDescription = null, tint = RoyalGold)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(pl.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("${pl.tracks.size} مقطع", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (pl.tracks.isNotEmpty()) {
                                IconButton(onClick = { vm.globalAudio.playTrack(pl.tracks.first(), queueList = pl.tracks) }) {
                                    Icon(Icons.Default.PlayCircle, contentDescription = "تشغيل القائمة", tint = RoyalEmerald)
                                }
                            }
                            IconButton(onClick = {
                                if (activePlaylistId == pl.id) activePlaylistId = null
                                vm.globalAudio.deletePlaylist(pl.id)
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف", tint = RoyalCrimson)
                            }
                        }
                    }
                }
            }
        }

        // Loading Skeleton / Progress while Smart Search Runs
        if (searchingRemote) {
            item {
                GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp, color = RoyalGold)
                        Column {
                            Text("جاري البحث الذكي والتحقق من سلامة الصوت...", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = RoyalGold)
                            Text("يتم فحص المطابقة والترويسات الصوتية واستبعاد الأصوات العشوائية تلقائياً", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Tracks List OR Exact Strict Empty State Message
        if (!searchingRemote && visibleTracks.isEmpty() && selectedCategory != "playlists") {
            item {
                GameCard3D(accent = RoyalBlue, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.SearchOff, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(34.dp))
                        Text(
                            text = if (isSearchMode) {
                                SmartAudioDiscoveryEngine.EMPTY_SEARCH_MESSAGE_AR
                            } else {
                                "لا توجد مقاطع محلية في تصنيف «${SmartAudioDiscoveryEngine.CATEGORY_LABEL_MAP[selectedCategory] ?: "هذا القسم"}» — استخدم البحث الذكي أعلاه لجلب مقاطع موثّقة في هذا التصنيف."
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        if (isSearchMode && fullTracksOnly) {
                            OutlinedButton(
                                onClick = {
                                    fullTracksOnly = false
                                    runSmartAudioSearch()
                                }
                            ) {
                                Text("البحث أيضاً في المعاينات الرسمية (30ث)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = RoyalGold)
                            }
                        } else if (!isSearchMode && selectedCategory in SmartAudioDiscoveryEngine.CATEGORY_LABEL_MAP) {
                            val catLabel = SmartAudioDiscoveryEngine.CATEGORY_LABEL_MAP[selectedCategory].orEmpty()
                            Button(
                                onClick = { runSmartAudioSearch(catLabel, selectedCategory) },
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color(0xFF111827))
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("بحث مباشر في «$catLabel»", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        } else if (visibleTracks.isNotEmpty()) {
            items(visibleTracks, key = { "${it.id}_${it.streamUrl.hashCode()}" }) { track ->
                val isCurrent = currentTrack?.streamUrl == track.streamUrl
                val catArabic = SmartAudioDiscoveryEngine.CATEGORY_LABEL_MAP[track.category] ?: "صوتيات"
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isCurrent) RoyalPurple.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (isCurrent) RoyalGold else Color.Transparent),
                    modifier = Modifier.fillMaxWidth().clickable {
                        playFromHere(track)
                        if (activeSession != null && LicensedAudioPolicy.canSyncPlayback(activeSession.status)) {
                            vm.syncListenPlaybackState(activeSession.id, track, true, 0L)
                        }
                    }
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Brush.linearGradient(listOf(RoyalPurple.copy(alpha = 0.35f), RoyalBlue.copy(alpha = 0.35f)))),
                                contentAlignment = Alignment.Center
                            ) {
                                if (track.artworkUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = track.artworkUrl,
                                        contentDescription = track.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        if (isCurrent && isPlaying) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                                        contentDescription = null,
                                        tint = RoyalGold,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    track.title,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    buildString {
                                        append(track.artist)
                                        if (track.album.isNotBlank()) append(" • ${track.album}")
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    buildString {
                                        append(track.durationLabel.ifBlank { if (track.isPreview) "معاينة رسمية 0:30 فقط" else "${formatTime(track.durationMs)} • كامل" })
                                        if (track.qualityLabel.isNotBlank()) append(" • ${track.qualityLabel}")
                                    },
                                    fontSize = 10.sp,
                                    color = if (track.isPreview) RoyalGold else RoyalEmerald,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            // Play/Pause, Share, Playlist, Favorite buttons
                            IconButton(
                                onClick = {
                                    if (isCurrent) vm.globalAudio.togglePlayPause() else playFromHere(track)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    if (isCurrent && isPlaying) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                                    contentDescription = "تشغيل",
                                    tint = RoyalGold,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        // Metadata Pills + Action Row (Category, Verified Source, Accuracy, Favorite, Playlist, Share)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(shape = RoundedCornerShape(6.dp), color = RoyalBlue.copy(alpha = 0.22f)) {
                                    Text(
                                        catArabic,
                                        fontSize = 9.sp,
                                        color = Color(0xFF93C5FD),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        maxLines = 1
                                    )
                                }
                                Surface(shape = RoundedCornerShape(6.dp), color = RoyalEmerald.copy(alpha = 0.16f)) {
                                    Text(
                                        (if (track.contentValidated) "✔ " else "") + track.sourceName,
                                        fontSize = 9.sp,
                                        color = RoyalEmerald,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isSearchMode && track.relevanceScore > 0) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = RoyalGold.copy(alpha = 0.18f)) {
                                        Text(
                                            "مطابقة ${track.relevanceScore}%",
                                            fontSize = 9.sp,
                                            color = RoyalGold,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { trackForPlaylist = track }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.PlaylistAdd, contentDescription = "إضافة لقائمة", tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { shareTrack(context, track) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.Share, contentDescription = "مشاركة", tint = Color(0xFFA78BFA), modifier = Modifier.size(17.dp))
                                }
                                IconButton(onClick = { favoriteIds = vm.session.toggleFavoriteAudio(track.id) }, modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        if (track.id in favoriteIds) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = "مفضلة",
                                        tint = if (track.id in favoriteIds) RoyalCrimson else Color.Gray,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("إنشاء قائمة تشغيل جديدة", fontWeight = FontWeight.ExtraBold) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    placeholder = { Text("مثلاً: لطميات مختارة / موسيقى تركيز") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val created = vm.globalAudio.createPlaylist(newPlaylistName)
                    activePlaylistId = created.id
                    newPlaylistName = ""
                    showCreatePlaylistDialog = false
                }) { Text("إنشاء") }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) { Text("إلغاء") }
            }
        )
    }

    trackForPlaylist?.let { targetTrack ->
        AlertDialog(
            onDismissRequest = { trackForPlaylist = null },
            title = { Text("إضافة «${targetTrack.title}» إلى قائمة", fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (audioState.playlists.isEmpty()) {
                        Text("لا توجد قوائم بعد — اضغط بالأسفل لإنشاء قائمة وإضافة المقطع إليها.")
                    } else {
                        audioState.playlists.forEach { pl ->
                            OutlinedButton(
                                onClick = {
                                    vm.globalAudio.addTrackToPlaylist(pl.id, targetTrack)
                                    trackForPlaylist = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(pl.name) }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val created = vm.globalAudio.createPlaylist("مفضلتي ${audioState.playlists.size + 1}")
                    vm.globalAudio.addTrackToPlaylist(created.id, targetTrack)
                    trackForPlaylist = null
                }) { Text("قائمة جديدة + إضافة") }
            },
            dismissButton = { TextButton(onClick = { trackForPlaylist = null }) { Text("إغلاق") } }
        )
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
                                    vm.inviteFriendToListenTogether(f, currentTrack)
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
