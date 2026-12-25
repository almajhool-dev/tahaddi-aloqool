package com.tahaddi.aloqool.ui.screens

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tahaddi.aloqool.data.local.LicensedAudioCatalog
import com.tahaddi.aloqool.data.local.LicensedAudioPolicy
import com.tahaddi.aloqool.data.local.LicensedAudioTrack
import com.tahaddi.aloqool.service.PerformanceMonitor
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * «MUSIC & AUDIO CENTER — استمع مع صديق» (v11.0.0 Full-Length Persistent Edition — Section 2):
 * - Powered by `vm.globalAudio` (`GlobalAudioPlayerController`) so full-length audio NEVER stops when leaving the screen!
 * - Synchronized seamlessly with the Persistent Mini-Player bar AND Android Lock-Screen / Notification Media Controls!
 * - Legal Full-Length Search: **Audius Open Full-Length API** + **Internet Archive Open Full Audio** + **Owner Cloud Tracks**.
 * - «المقاطع الكاملة فقط» toggle is ON by default (never mislabels 30s previews as full tracks!).
 * - Supports Next/Previous queue navigation, -10s/+10s, Seek bar, Custom User Playlists, Favorites, Listening History, and Consent-Gated Listen Together!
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
    val perf by PerformanceMonitor.snapshot.collectAsState()
    val audioState by vm.globalAudio.state.collectAsState()

    var selectedCategory by remember { mutableStateOf("all") }
    var searchQuery by remember { mutableStateOf("") }
    var fullTracksOnly by remember { mutableStateOf(true) }
    var remoteResults by remember { mutableStateOf<List<LicensedAudioTrack>>(emptyList()) }
    var searchingRemote by remember { mutableStateOf(false) }
    var searchStatusNote by remember { mutableStateOf<String?>(null) }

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

    val allLocalAndCloud = remember(state.cloudAudioTracks, remoteResults) {
        (remoteResults + state.cloudAudioTracks + LicensedAudioCatalog.curatedTracks).distinctBy { it.streamUrl }
    }

    val visibleTracks = remember(
        allLocalAndCloud, selectedCategory, searchQuery, favoriteIds, recentIds, remoteResults, fullTracksOnly, activePlaylistId, audioState.playlists
    ) {
        if (selectedCategory == "playlists" && !activePlaylistId.isNullOrBlank()) {
            return@remember audioState.playlists.firstOrNull { it.id == activePlaylistId }?.tracks.orEmpty()
        }
        val q = searchQuery.trim().lowercase()
        allLocalAndCloud.filter { t ->
            if (fullTracksOnly && t.isPreview) return@filter false
            val fromRemoteSearch = remoteResults.any { it.id == t.id }
            val catOk = when (selectedCategory) {
                "all" -> true
                "favorites" -> t.id in favoriteIds
                "recent" -> t.id in recentIds
                "playlists" -> false
                else -> fromRemoteSearch || t.category == selectedCategory
            }
            val qOk = q.isBlank() || fromRemoteSearch || t.title.lowercase().contains(q) || t.artist.lowercase().contains(q)
            catOk && qOk
        }
    }

    fun playFromHere(track: LicensedAudioTrack, startAtMs: Long = 0L, autoStart: Boolean = true) {
        val queue = visibleTracks.ifEmpty { listOf(track) }
        vm.globalAudio.playTrack(track, queueList = queue, startAtMs = startAtMs, autoStart = autoStart)
        recentIds = vm.session.getRecentAudioHistory()
    }

    fun runGlobalAudioSearch(qText: String = searchQuery) {
        val clean = qText.trim()
        if (clean.length < 2) return
        searchQuery = clean
        searchingRemote = true
        searchStatusNote = null
        scope.launch {
            val res = LicensedAudioCatalog.searchGlobalLicensedAudio(clean, selectedCategory, fullTracksOnly = fullTracksOnly)
            remoteResults = res
            searchingRemote = false
            val fullCount = res.count { !it.isPreview }
            searchStatusNote = if (res.isEmpty()) {
                if (fullTracksOnly) "لم نجد مقاطع كاملة مرخّصة لـ «$clean» — جرّب اسماً آخر أو أوقف خيار «الكاملة فقط» لعرض معاينات 30 ثانية."
                else "لم نعثر على مقاطع صوتية لـ «$clean» — جرّب اسم الفنان أو الرادود."
            } else {
                "تم العثور على ${res.size} نتيجة ($fullCount مقطع كامل مرخّص) لـ «$clean»"
            }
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

    fun formatTime(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        return "%02d:%02d".format(totalSec / 60, totalSec % 60)
    }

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
                    Text(tr(lang, "MUSIC & AUDIO CENTER", "MUSIC & AUDIO CENTER"), fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = RoyalGold)
                    Text("صوتيات كاملة مرخّصة (Audius + Internet Archive) • تشغيل مستمر بالخلفية", fontSize = 10.sp, color = RoyalEmerald)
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

        // Full-Featured Persistent Audio Player Card
        item {
            val active = currentTrack
            GameCard3D(accent = RoyalPurple, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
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
                            active?.title ?: "اختر مقطعاً كاملاً أو ابحث عن فنان / رادود أدناه",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (active != null) {
                            Text("${active.artist} • ${active.sourceName}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = if (active.isPreview) "معاينة رسمية 0:30 فقط (${active.licenseName})"
                                else "مقطع كامل • ${formatTime(durationMs.coerceAtLeast(active.durationMs))}",
                                fontSize = 10.sp,
                                color = if (active.isPreview) RoyalGold else RoyalEmerald,
                                fontWeight = FontWeight.Bold
                            )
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
                    Text(playerError, color = RoyalCrimson, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                if (active != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatTime(positionMs), fontSize = 10.sp, color = RoyalGold)
                        Text(if (isBuffering) "جاري التحقق والتشغيل..." else formatTime(durationMs), fontSize = 10.sp, color = RoyalGold)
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

        // Global Full-Length Audio Search + Full-Only Toggle
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("ابحث: باسم الكربلائي، لطميات، أغاني، موسيقى...", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runGlobalAudioSearch() }),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { runGlobalAudioSearch() },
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
                        if (fullTracksOnly) "عرض المقاطع الكاملة فقط (Audius + Archive)" else "شامل المقاطع الكاملة + معاينات 30 ثانية (بشارة واضحة)",
                        fontSize = 11.sp,
                        color = if (fullTracksOnly) RoyalEmerald else RoyalGold,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = fullTracksOnly,
                        onCheckedChange = {
                            fullTracksOnly = it
                            if (searchQuery.trim().length >= 2) runGlobalAudioSearch()
                        }
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(LicensedAudioCatalog.quickSearchSuggestions) { (queryStr, chipLabel) ->
                        AssistChip(
                            onClick = { runGlobalAudioSearch(queryStr) },
                            label = { Text(chipLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                searchStatusNote?.let { note ->
                    Text(note, fontSize = 11.sp, color = RoyalEmerald, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Category + Playlists Chips
        item {
            val allCats = LicensedAudioCatalog.categories + ("playlists" to "قوائم التشغيل (${audioState.playlists.size})")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(allCats) { (key, label) ->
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

        // Tracks List
        if (visibleTracks.isEmpty() && selectedCategory != "playlists") {
            item {
                Text(
                    "لا توجد مقاطع مطابقة محلياً — اضغط زر «بحث» أعلاه للبحث المباشر عن مقاطع كاملة مرخّصة.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else if (visibleTracks.isNotEmpty()) {
            items(visibleTracks, key = { "${it.id}_${it.streamUrl.hashCode()}" }) { track ->
                val isCurrent = currentTrack?.streamUrl == track.streamUrl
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
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(RoyalPurple.copy(alpha = 0.25f)),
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
                                Icon(if (isCurrent && isPlaying) Icons.Default.PauseCircle else Icons.Default.PlayCircle, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(30.dp))
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(track.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${track.artist} • ${track.durationLabel.ifBlank { if (track.isPreview) "معاينة 0:30" else formatTime(track.durationMs) }}",
                                fontSize = 11.sp,
                                color = if (track.isPreview) RoyalGold else RoyalEmerald,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { trackForPlaylist = track }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.PlaylistAdd, contentDescription = "إضافة لقائمة", tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { favoriteIds = vm.session.toggleFavoriteAudio(track.id) }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                if (track.id in favoriteIds) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = null,
                                tint = if (track.id in favoriteIds) RoyalCrimson else Color.Gray,
                                modifier = Modifier.size(19.dp)
                            )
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
