package com.tahaddi.aloqool.service

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.tahaddi.aloqool.data.local.LicensedAudioCatalog
import com.tahaddi.aloqool.data.local.LicensedAudioPolicy
import com.tahaddi.aloqool.data.local.LicensedAudioTrack
import com.tahaddi.aloqool.data.local.SessionStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class UserAudioPlaylist(
    val id: String = "",
    val name: String = "",
    val tracks: List<LicensedAudioTrack> = emptyList()
)

data class GlobalAudioUiState(
    val currentTrack: LicensedAudioTrack? = null,
    val queue: List<LicensedAudioTrack> = emptyList(),
    val queueIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 0.88f,
    val error: String? = null,
    val playlists: List<UserAudioPlaylist> = emptyList()
)

/**
 * Persistent App-Wide Full-Length Audio Controller (Section 2):
 * - Keeps full-length audio playing continuously while navigating across ANY screen in the app!
 * - Powers the Persistent Mini-Player bar AND Android Lock-Screen / Notification Media Controls (`MediaSession`)!
 * - Supports Seek, Skip -10s / +10s, Next / Previous Queue Navigation, Custom User Playlists, Favorites & History!
 */
class GlobalAudioPlayerController(
    private val context: Context,
    private val session: SessionStore
) {
    private val gson = Gson()
    private val prefs = context.applicationContext.getSharedPreferences("tahaddi_music_playlists_v11", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(GlobalAudioUiState(playlists = loadPlaylists()))
    val state: StateFlow<GlobalAudioUiState> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var launchJob: Job? = null
    private var tickerJob: Job? = null
    private var mediaSession: MediaSession? = null
    private var receiverRegistered = false

    private val actionPrefix = "${context.packageName}.MEDIA_CTRL_"

    private val mediaReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                "${actionPrefix}TOGGLE" -> togglePlayPause()
                "${actionPrefix}NEXT" -> playNext()
                "${actionPrefix}PREV" -> playPrevious()
                "${actionPrefix}STOP" -> stopAndClear()
            }
        }
    }

    init {
        initMediaSession()
        registerMediaReceiver()
    }

    private fun initMediaSession() {
        runCatching {
            val ms = MediaSession(context.applicationContext, "TahaddiGlobalAudio")
            ms.setCallback(object : MediaSession.Callback() {
                override fun onPlay() = resume()
                override fun onPause() = pause()
                override fun onSkipToNext() = playNext()
                override fun onSkipToPrevious() = playPrevious()
                override fun onSeekTo(pos: Long) = seekTo(pos)
                override fun onStop() = stopAndClear()
            })
            ms.isActive = true
            mediaSession = ms
        }
    }

    private fun registerMediaReceiver() {
        if (receiverRegistered) return
        receiverRegistered = true
        val filter = IntentFilter().apply {
            addAction("${actionPrefix}TOGGLE")
            addAction("${actionPrefix}NEXT")
            addAction("${actionPrefix}PREV")
            addAction("${actionPrefix}STOP")
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.applicationContext.registerReceiver(mediaReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.applicationContext.registerReceiver(mediaReceiver, filter)
            }
        }
    }

    private fun actionPendingIntent(cmd: String): PendingIntent {
        val intent = Intent("$actionPrefix$cmd").setPackage(context.packageName)
        return PendingIntent.getBroadcast(
            context.applicationContext,
            cmd.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun playTrack(
        track: LicensedAudioTrack,
        queueList: List<LicensedAudioTrack> = _state.value.queue.ifEmpty { listOf(track) },
        startAtMs: Long = 0L,
        autoStart: Boolean = true
    ) {
        if (!LicensedAudioPolicy.isAllowedLicense(track.licenseUrl, track.streamUrl)) {
            _state.update { it.copy(error = "تم رفض الرابط — نسمح فقط بالصوتيات المرخّصة قانونياً.") }
            return
        }
        launchJob?.cancel()
        releaseMediaPlayerOnly()

        val effectiveQueue = if (queueList.any { it.id == track.id }) queueList else listOf(track) + queueList
        val idx = effectiveQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        session.recordAudioPlayed(track.id)

        _state.update {
            it.copy(
                currentTrack = track,
                queue = effectiveQueue,
                queueIndex = idx,
                isBuffering = true,
                isPlaying = false,
                positionMs = startAtMs,
                durationMs = track.durationMs,
                error = null
            )
        }
        updateMediaSessionAndNotification()

        launchJob = scope.launch {
            val primary = LicensedAudioCatalog.resolvePlayableDirectUrl(track.streamUrl)
            val chosen = primary ?: track.fallbackStreamUrl.takeIf { it.isNotBlank() }?.let {
                LicensedAudioCatalog.resolvePlayableDirectUrl(it)
            }
            if (chosen == null) {
                _state.update {
                    it.copy(
                        isBuffering = false,
                        isPlaying = false,
                        error = "تعذّر الوصول لمصدر الصوت حالياً — جرّب مقطعاً آخر."
                    )
                }
                return@launch
            }
            startMediaPlayerDirect(track, chosen, track.fallbackStreamUrl.takeIf { it.isNotBlank() && it != chosen }, startAtMs, autoStart)
        }
    }

    private fun startMediaPlayerDirect(
        track: LicensedAudioTrack,
        url: String,
        fallbackUrl: String?,
        startAtMs: Long,
        autoStart: Boolean
    ) {
        runCatching {
            val vol = _state.value.volume
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(url)
                setVolume(vol, vol)
                setOnPreparedListener { ready ->
                    val realDur = ready.duration.toLong().coerceAtLeast(track.durationMs).coerceAtLeast(1000L)
                    if (startAtMs in 1L until realDur) {
                        runCatching { ready.seekTo(startAtMs.toInt()) }
                    }
                    if (autoStart) ready.start()
                    _state.update {
                        it.copy(
                            isBuffering = false,
                            isPlaying = autoStart,
                            durationMs = realDur,
                            error = null
                        )
                    }
                    startTicker()
                    updateMediaSessionAndNotification()
                }
                setOnCompletionListener {
                    _state.update { it.copy(isPlaying = false, positionMs = it.durationMs) }
                    val st = _state.value
                    if (st.queue.size > 1 && st.queueIndex in 0 until st.queue.lastIndex) {
                        playNext()
                    } else {
                        updateMediaSessionAndNotification()
                    }
                }
                setOnErrorListener { _, _, _ ->
                    if (!fallbackUrl.isNullOrBlank()) {
                        launchJob = scope.launch {
                            val fb = LicensedAudioCatalog.resolvePlayableDirectUrl(fallbackUrl)
                            if (fb != null) {
                                releaseMediaPlayerOnly()
                                startMediaPlayerDirect(track, fb, null, startAtMs, autoStart)
                            } else {
                                _state.update { it.copy(isBuffering = false, isPlaying = false, error = "تعذّر تشغيل هذا المقطع حالياً.") }
                            }
                        }
                    } else {
                        _state.update { it.copy(isBuffering = false, isPlaying = false, error = "تعذّر تشغيل هذا المقطع حالياً.") }
                    }
                    true
                }
                prepareAsync()
            }
            player = mp
        }.onFailure { err ->
            _state.update { it.copy(isBuffering = false, isPlaying = false, error = err.message) }
        }
    }

    fun togglePlayPause() {
        val mp = player ?: return
        if (_state.value.isPlaying) pause() else resume()
    }

    fun pause() {
        runCatching { if (player?.isPlaying == true) player?.pause() }
        _state.update { it.copy(isPlaying = false) }
        updateMediaSessionAndNotification()
    }

    fun resume() {
        runCatching { player?.start() }
        _state.update { it.copy(isPlaying = true) }
        startTicker()
        updateMediaSessionAndNotification()
    }

    fun seekTo(targetMs: Long) {
        val dur = _state.value.durationMs.coerceAtLeast(1000L)
        val clamped = targetMs.coerceIn(0L, dur)
        runCatching { player?.seekTo(clamped.toInt()) }
        _state.update { it.copy(positionMs = clamped) }
        updateMediaSessionAndNotification()
    }

    fun skipBy(deltaMs: Long) {
        seekTo(_state.value.positionMs + deltaMs)
    }

    fun setVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        runCatching { player?.setVolume(clamped, clamped) }
        _state.update { it.copy(volume = clamped) }
    }

    fun playNext() {
        val st = _state.value
        if (st.queue.isEmpty()) return
        val nextIdx = (st.queueIndex + 1) % st.queue.size
        playTrack(st.queue[nextIdx], st.queue)
    }

    fun playPrevious() {
        val st = _state.value
        if (st.queue.isEmpty()) return
        if (st.positionMs > 4000L) {
            seekTo(0L)
            return
        }
        val prevIdx = if (st.queueIndex <= 0) st.queue.lastIndex else st.queueIndex - 1
        playTrack(st.queue[prevIdx], st.queue)
    }

    fun stopAndClear() {
        launchJob?.cancel()
        tickerJob?.cancel()
        releaseMediaPlayerOnly()
        _state.update {
            it.copy(
                currentTrack = null,
                isPlaying = false,
                isBuffering = false,
                positionMs = 0L,
                durationMs = 0L,
                error = null
            )
        }
        NotificationHelper.cancelMediaNotification(context)
    }

    // --- User Custom Playlists Persistence ---
    fun createPlaylist(name: String): UserAudioPlaylist {
        val clean = name.trim().ifBlank { "قائمة تشغيل" }
        val pl = UserAudioPlaylist(id = "pl_${System.currentTimeMillis()}", name = clean, tracks = emptyList())
        val updated = _state.value.playlists + pl
        savePlaylists(updated)
        _state.update { it.copy(playlists = updated) }
        return pl
    }

    fun addTrackToPlaylist(playlistId: String, track: LicensedAudioTrack) {
        val updated = _state.value.playlists.map { pl ->
            if (pl.id == playlistId && pl.tracks.none { it.id == track.id }) {
                pl.copy(tracks = pl.tracks + track)
            } else pl
        }
        savePlaylists(updated)
        _state.update { it.copy(playlists = updated) }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        val updated = _state.value.playlists.map { pl ->
            if (pl.id == playlistId) pl.copy(tracks = pl.tracks.filterNot { it.id == trackId }) else pl
        }
        savePlaylists(updated)
        _state.update { it.copy(playlists = updated) }
    }

    fun deletePlaylist(playlistId: String) {
        val updated = _state.value.playlists.filterNot { it.id == playlistId }
        savePlaylists(updated)
        _state.update { it.copy(playlists = updated) }
    }

    private fun loadPlaylists(): List<UserAudioPlaylist> = runCatching {
        val raw = prefs.getString("user_playlists_json", null) ?: return emptyList()
        gson.fromJson<List<UserAudioPlaylist>>(raw, object : TypeToken<List<UserAudioPlaylist>>() {}.type) ?: emptyList()
    }.getOrDefault(emptyList())

    private fun savePlaylists(list: List<UserAudioPlaylist>) {
        runCatching { prefs.edit().putString("user_playlists_json", gson.toJson(list)).apply() }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (_state.value.isPlaying) {
                val mp = player
                if (mp != null) {
                    runCatching {
                        if (mp.isPlaying) {
                            val pos = mp.currentPosition.toLong()
                            val dur = mp.duration.toLong().coerceAtLeast(_state.value.durationMs).coerceAtLeast(1000L)
                            _state.update { it.copy(positionMs = pos, durationMs = dur) }
                        }
                    }
                }
                delay(450L)
            }
        }
    }

    private fun updateMediaSessionAndNotification() {
        val st = _state.value
        val track = st.currentTrack ?: return
        runCatching {
            val meta = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, st.durationMs)
                .build()
            mediaSession?.setMetadata(meta)
            val pb = PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_STOP
                )
                .setState(
                    if (st.isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    st.positionMs,
                    1.0f
                )
                .build()
            mediaSession?.setPlaybackState(pb)
        }
        NotificationHelper.showMediaPlaybackNotification(
            context = context,
            title = track.title,
            artist = track.artist,
            isPlaying = st.isPlaying,
            mediaActionIntent = ::actionPendingIntent
        )
    }

    private fun releaseMediaPlayerOnly() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
    }

    fun release() {
        stopAndClear()
        runCatching {
            if (receiverRegistered) {
                context.applicationContext.unregisterReceiver(mediaReceiver)
                receiverRegistered = false
            }
        }
        runCatching { mediaSession?.release() }
        mediaSession = null
        scope.cancel()
    }
}
