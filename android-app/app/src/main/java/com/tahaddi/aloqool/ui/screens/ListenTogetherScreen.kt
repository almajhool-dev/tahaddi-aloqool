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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * «MUSIC & AUDIO CENTER — استمع مع صديق»
 * - Multi-provider LEGAL global audio search (Apple iTunes Search API + Deezer Public API + HTTP-verified Internet Archive CC/PD + Owner Firestore tracks).
 * - Resolves 302 redirects & verifies HTTP 200/206 audio streams BEFORE Android MediaPlayer loads them, with automatic failover to secondary legal provider!
 * - Strictly Audio-Only UI (ZERO video, ZERO YouTube/Spotify scraping).
 * - Consent-Gated Synchronized Listening («صديقك يريد الاستماع معك» موافقة / رفض) with cover art, picker name, and automatic re-sync on reconnect!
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

    var selectedCategory by remember { mutableStateOf("all") }
    var searchQuery by remember { mutableStateOf("") }
    var remoteResults by remember { mutableStateOf<List<LicensedAudioTrack>>(emptyList()) }
    var searchingRemote by remember { mutableStateOf(false) }
    var searchStatusNote by remember { mutableStateOf<String?>(null) }

    var favoriteIds by remember { mutableStateOf(vm.session.getFavoriteAudioIds()) }
    var recentIds by remember { mutableStateOf(vm.session.getRecentAudioHistory()) }

    var currentTrack by remember { mutableStateOf<LicensedAudioTrack?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(false) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var volumeLevel by remember { mutableFloatStateOf(0.88f) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var showInviteFriendDialog by remember { mutableStateOf(false) }

    val mediaPlayerHolder = remember { mutableStateOf<MediaPlayer?>(null) }
    var playLaunchJob by remember { mutableStateOf<Job?>(null) }

    fun releasePlayer() {
        runCatching {
            mediaPlayerHolder.value?.stop()
            mediaPlayerHolder.value?.release()
        }
        mediaPlayerHolder.value = null
        isPlaying = false
        isBuffering = false
    }

    fun startMediaPlayerWithDirectUrl(
        track: LicensedAudioTrack,
        resolvedUrl: String,
        fallbackCandidate: String?,
        startAtMs: Long,
        autoStart: Boolean
    ) {
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(resolvedUrl)
                setVolume(volumeLevel, volumeLevel)
                setOnPreparedListener { ready ->
                    isBuffering = false
                    playerError = null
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
                    if (!fallbackCandidate.isNullOrBlank() && fallbackCandidate != resolvedUrl) {
                        // Automatic failover to secondary verified legal audio stream!
                        isBuffering = true
                        scope.launch {
                            val fbResolved = LicensedAudioCatalog.resolvePlayableDirectUrl(fallbackCandidate)
                            if (fbResolved != null) {
                                releasePlayer()
                                isBuffering = true
                                startMediaPlayerWithDirectUrl(track, fbResolved, null, startAtMs, autoStart)
                            } else {
                                isBuffering = false
                                playerError = "تعذّر الوصول لخادم الصوت حالياً — جرّب مقطعاً آخر أو تحقّق من الاتصال."
                            }
                        }
                    } else {
                        playerError = "تعذّر تشغيل هذا المقطع الصوتي حالياً — جرّب مقطعاً آخر."
                    }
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

    fun playTrack(track: LicensedAudioTrack, startAtMs: Long = 0L, autoStart: Boolean = true) {
        if (!LicensedAudioPolicy.isAllowedLicense(track.licenseUrl, track.streamUrl)) {
            playerError = "تم رفض الرابط — نسمح فقط بالصوتيات المرخّصة قانونياً."
            return
        }
        playLaunchJob?.cancel()
        releasePlayer()
        currentTrack = track
        playerError = null
        isBuffering = true
        positionMs = startAtMs
        durationMs = track.durationMs
        vm.session.recordAudioPlayed(track.id)
        recentIds = vm.session.getRecentAudioHistory()

        // Resolve 302 redirects & verify HTTP 200/206 BEFORE calling MediaPlayer.setDataSource!
        playLaunchJob = scope.launch {
            val primaryResolved = LicensedAudioCatalog.resolvePlayableDirectUrl(track.streamUrl)
            if (primaryResolved != null) {
                startMediaPlayerWithDirectUrl(
                    track = track,
                    resolvedUrl = primaryResolved,
                    fallbackCandidate = track.fallbackStreamUrl.takeIf { it.isNotBlank() },
                    startAtMs = startAtMs,
                    autoStart = autoStart
                )
            } else if (track.fallbackStreamUrl.isNotBlank()) {
                val fbResolved = LicensedAudioCatalog.resolvePlayableDirectUrl(track.fallbackStreamUrl)
                if (fbResolved != null) {
                    startMediaPlayerWithDirectUrl(track, fbResolved, null, startAtMs, autoStart)
                } else {
                    isBuffering = false
                    playerError = "انتهت صلاحية رابط المصدر أو تعذّر الوصول إليه — اختر نتيجة أخرى."
                }
            } else {
                isBuffering = false
                playerError = "تعذّر تشغيل هذا المقطع من المصدر — اختر مقطعاً آخر من النتائج."
            }
        }
    }

    fun runGlobalAudioSearch(qText: String = searchQuery) {
        val clean = qText.trim()
        if (clean.length < 2) return
        searchQuery = clean
        searchingRemote = true
        searchStatusNote = null
        scope.launch {
            val res = LicensedAudioCatalog.searchGlobalLicensedAudio(clean, selectedCategory)
            remoteResults = res
            searchingRemote = false
            searchStatusNote = if (res.isEmpty()) {
                "لم نعثر على مقاطع قابلة للتشغيل لـ «$clean» — جرّب كتابة اسم الفنان أو الرادود أو عنوان آخر."
            } else {
                "تم العثور على ${res.size} نتيجة صوتية قابلة للتشغيل الفوري لـ «$clean»"
            }
        }
    }

    DisposableEffect(Unit) {
        vm.refreshCloudAudioTracks()
        onDispose {
            playLaunchJob?.cancel()
            releasePlayer()
        }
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
            delay(450)
        }
    }

    val activeSession = state.activeListenSession

    // Auto-resync playback on accepted session change OR network reconnect!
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
            playTrack(
                LicensedAudioTrack(
                    id = sess.trackId.ifBlank { "sync_${sess.id}" },
                    title = sess.trackTitle.ifBlank { "مقطع صوتي مشترك" },
                    artist = sess.trackArtist,
                    streamUrl = sess.trackUrl,
                    artworkUrl = sess.artworkUrl,
                    licenseName = sess.licenseName.ifBlank { "Licensed Audio" },
                    licenseUrl = when {
                        sess.licenseName.contains("iTunes", ignoreCase = true) -> "itunes_official_preview"
                        sess.licenseName.contains("Deezer", ignoreCase = true) -> "deezer_official_preview"
                        else -> "https://creativecommons.org/licenses/"
                    }
                ),
                startAtMs = targetPos,
                autoStart = sess.isPlaying
            )
        } else {
            val mp = mediaPlayerHolder.value
            if (mp != null && !isBuffering) {
                runCatching {
                    val cur = mp.currentPosition.toLong()
                    if (abs(cur - targetPos) > 1800L) {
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
        (remoteResults + state.cloudAudioTracks + LicensedAudioCatalog.curatedTracks).distinctBy { it.streamUrl }
    }

    val visibleTracks = remember(allLocalAndCloud, selectedCategory, searchQuery, favoriteIds, recentIds, remoteResults) {
        val q = searchQuery.trim().lowercase()
        allLocalAndCloud.filter { t ->
            val fromRemoteSearch = remoteResults.any { it.id == t.id }
            val catOk = when (selectedCategory) {
                "all" -> true
                "favorites" -> t.id in favoriteIds
                "recent" -> t.id in recentIds
                else -> fromRemoteSearch || t.category == selectedCategory
            }
            val qOk = q.isBlank() || fromRemoteSearch || t.title.lowercase().contains(q) || t.artist.lowercase().contains(q)
            catOk && qOk
        }
    }

    fun formatTime(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val m = totalSec / 60
        val s = totalSec % 60
        return "%02d:%02d".format(m, s)
    }

    fun seekByDelta(deltaMs: Long) {
        val active = currentTrack ?: return
        val mp = mediaPlayerHolder.value ?: return
        val maxD = durationMs.coerceAtLeast(1000L)
        val target = (positionMs + deltaMs).coerceIn(0L, maxD)
        positionMs = target
        runCatching { mp.seekTo(target.toInt()) }
        if (activeSession != null && LicensedAudioPolicy.canSyncPlayback(activeSession.status)) {
            vm.syncListenPlaybackState(activeSession.id, active, isPlaying, target)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 36.dp)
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
                    Text("بحث صوتي عالمي مباشر (لطميات، أغاني، أناشيد، موسيقى هادئة) + استمع مع صديقك", fontSize = 10.sp, color = RoyalEmerald)
                }
            }
        }

        // Incoming Consent-Gated Listen Invite Banner («صديقك يريد الاستماع معك»)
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
                            Text(
                                "اختار «${pendingInvite.pickerName.ifBlank { pendingInvite.hostName }}» المقطع: «${pendingInvite.trackTitle}»",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Text("لن يبدأ الصوت إلا بعد ضغط «موافقة».", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

        // Active Synchronized Session Status Bar (shows Picker Name + Sync Now + Leave)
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
                            Text(
                                "اختار المقطع: ${activeSession.pickerName.ifBlank { activeSession.hostName }} • التشغيل والتقديم متزامن تلقائياً",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (activeSession.status == "ACCEPTED" && currentTrack != null) {
                            IconButton(onClick = {
                                val target = LicensedAudioPolicy.computeSyncedPositionMs(
                                    activeSession.positionMs,
                                    activeSession.isPlaying,
                                    activeSession.updatedAtMs
                                )
                                runCatching { mediaPlayerHolder.value?.seekTo(target.toInt()) }
                                positionMs = target
                            }) {
                                Icon(Icons.Default.Refresh, contentDescription = "إعادة مزامنة", tint = RoyalGold)
                            }
                        }
                        TextButton(onClick = {
                            vm.endListenSession(activeSession.id)
                            releasePlayer()
                        }) { Text("مغادرة", color = RoyalCrimson, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }

        // Active Audio-Only Music Player Card (with Cover Art, ±10s Seek, Volume, Favorites)
        item {
            val active = currentTrack
            GameCard3D(accent = RoyalPurple, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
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
                            Icon(
                                if (isPlaying) Icons.Default.GraphicEq else Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = RoyalGold,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            active?.title ?: "ابحث عن أي فنان أو رادود أو اختر مقطعاً أدناه",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (active != null) {
                            Text("${active.artist} • ${active.sourceName}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${active.durationLabel.ifBlank { active.licenseName }}",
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
                    Text(playerError!!, color = RoyalCrimson, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(onClick = { seekByDelta(-10_000L) }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Default.Replay10, contentDescription = "-10s", tint = RoyalGold)
                            }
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
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(if (isPlaying) "إيقاف" else "تشغيل", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            }
                            IconButton(onClick = { seekByDelta(10_000L) }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Default.Forward10, contentDescription = "+10s", tint = RoyalGold)
                            }
                        }

                        OutlinedButton(
                            onClick = { showInviteFriendDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("استمع مع صديق", fontWeight = FontWeight.Bold, fontSize = 11.sp)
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

        // Global Live Audio Search Bar (Apple iTunes + Deezer + Verified Internet Archive CC/PD)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("ابحث: باسم الكربلائي، كاظم، موسيقى هادئة، أناشيد...", fontSize = 12.sp) },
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

                // Quick 1-Tap Global Audio Discovery Chips (Latmiyat, Arabic, Iraqi, Calm, Sad, Nature, Nasheed)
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

        // Tracks List (with Cover Art, Artist/Radood, Duration, Legal Source Badge, Favorite)
        if (visibleTracks.isEmpty()) {
            item {
                Text(
                    "لا توجد مقاطع مطابقة محلياً — اضغط زر «بحث» أعلاه للبحث المباشر عالمياً في اللطميات والأغاني والأناشيد والموسيقى.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(visibleTracks, key = { "${it.id}_${it.streamUrl.hashCode()}" }) { track ->
                val isCurrent = currentTrack?.streamUrl == track.streamUrl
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
                                Icon(
                                    if (isCurrent && isPlaying) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                                    contentDescription = null,
                                    tint = if (isCurrent) RoyalGold else RoyalEmerald,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(track.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${track.artist} • ${track.durationLabel.ifBlank { track.licenseName }}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            if (isCurrent && isPlaying) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                            contentDescription = null,
                            tint = if (isCurrent) RoyalGold else RoyalEmerald,
                            modifier = Modifier.size(28.dp)
                        )
                        IconButton(onClick = { favoriteIds = vm.session.toggleFavoriteAudio(track.id) }, modifier = Modifier.size(34.dp)) {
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
