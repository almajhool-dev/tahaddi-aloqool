package com.tahaddi.aloqool.service

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.tahaddi.aloqool.data.local.AudioSearchTelemetry
import com.tahaddi.aloqool.data.local.AudioValidationSystem
import com.tahaddi.aloqool.data.local.LicensedAudioPolicy
import com.tahaddi.aloqool.data.local.LicensedAudioTrack
import com.tahaddi.aloqool.data.local.SessionStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

enum class AudioRepeatMode(val labelAr: String) {
    OFF("تكرار متوقف"),
    ALL("تكرار القائمة"),
    ONE("تكرار المقطع")
}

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
    val repeatMode: AudioRepeatMode = AudioRepeatMode.OFF,
    val error: String? = null,
    val playlists: List<UserAudioPlaylist> = emptyList()
)

/**
 * Pure Kotlin queue navigation & reflection-free playlist codec (100% R8-safe & JVM unit-testable).
 */
object AudioPlayerLogic {
    fun nextQueueIndex(currentIndex: Int, queueSize: Int, repeatMode: AudioRepeatMode, fromAutoComplete: Boolean): Int {
        if (queueSize <= 0) return -1
        if (repeatMode == AudioRepeatMode.ONE && fromAutoComplete) {
            return currentIndex.coerceIn(0, queueSize - 1)
        }
        val next = currentIndex + 1
        return when {
            next < queueSize -> next
            repeatMode == AudioRepeatMode.ALL -> 0
            !fromAutoComplete && queueSize > 1 -> 0
            else -> -1
        }
    }

    fun previousQueueIndex(currentIndex: Int, queueSize: Int): Int {
        if (queueSize <= 0) return -1
        return if (currentIndex <= 0) queueSize - 1 else currentIndex - 1
    }

    fun playlistsToJson(list: List<UserAudioPlaylist>): String {
        val arr = JsonArray()
        for (pl in list) {
            val obj = JsonObject()
            obj.addProperty("id", pl.id)
            obj.addProperty("name", pl.name)
            val tracksArr = JsonArray()
            for (t in pl.tracks) {
                val tobj = JsonObject()
                tobj.addProperty("id", t.id)
                tobj.addProperty("title", t.title)
                tobj.addProperty("artist", t.artist)
                tobj.addProperty("album", t.album)
                tobj.addProperty("category", t.category)
                tobj.addProperty("streamUrl", t.streamUrl)
                tobj.addProperty("fallbackStreamUrl", t.fallbackStreamUrl)
                tobj.addProperty("artworkUrl", t.artworkUrl)
                tobj.addProperty("durationMs", t.durationMs)
                tobj.addProperty("originalDurationMs", t.originalDurationMs)
                tobj.addProperty("isPreview", t.isPreview)
                tobj.addProperty("streamAvailability", t.streamAvailability.name)
                tobj.addProperty("sourceIdKey", t.sourceIdKey)
                tobj.addProperty("licenseName", t.licenseName)
                tobj.addProperty("licenseUrl", t.licenseUrl)
                tobj.addProperty("sourceName", t.sourceName)
                tobj.addProperty("durationLabel", t.durationLabel)
                tobj.addProperty("qualityLabel", t.qualityLabel)
                tobj.addProperty("bitrateKbps", t.bitrateKbps)
                tracksArr.add(tobj)
            }
            obj.add("tracks", tracksArr)
            arr.add(obj)
        }
        return arr.toString()
    }

    fun playlistsFromJson(raw: String): List<UserAudioPlaylist> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val parsed = JsonParser.parseString(raw)
            if (!parsed.isJsonArray) return emptyList()
            val arr = parsed.asJsonArray
            buildList {
                for (el in arr) {
                    if (!el.isJsonObject) continue
                    val obj = el.asJsonObject
                    val tracksEl = obj.get("tracks")
                    val tracks = buildList {
                        if (tracksEl != null && tracksEl.isJsonArray) {
                            for (te in tracksEl.asJsonArray) {
                                if (!te.isJsonObject) continue
                                val t = te.asJsonObject
                                val streamUrl = t.str("streamUrl").trim()
                                if (streamUrl.isBlank()) continue
                                val isPrev = t.bool("isPreview", false)
                                val avail = runCatching {
                                    com.tahaddi.aloqool.data.local.StreamAvailability.valueOf(t.str("streamAvailability"))
                                }.getOrNull() ?: if (isPrev) {
                                    com.tahaddi.aloqool.data.local.StreamAvailability.PREVIEW_ONLY
                                } else {
                                    com.tahaddi.aloqool.data.local.StreamAvailability.FULL_STREAM
                                }
                                add(
                                    LicensedAudioTrack(
                                        id = t.str("id"),
                                        title = t.str("title"),
                                        artist = t.str("artist"),
                                        album = t.str("album"),
                                        category = t.str("category", "other"),
                                        streamUrl = streamUrl,
                                        fallbackStreamUrl = t.str("fallbackStreamUrl"),
                                        artworkUrl = t.str("artworkUrl"),
                                        durationMs = t.lng("durationMs", 0L),
                                        originalDurationMs = t.lng("originalDurationMs", 0L),
                                        isPreview = isPrev,
                                        streamAvailability = avail,
                                        sourceIdKey = t.str("sourceIdKey", "internet_archive"),
                                        licenseName = t.str("licenseName", "Creative Commons"),
                                        licenseUrl = t.str("licenseUrl"),
                                        sourceName = t.str("sourceName", "Internet Archive"),
                                        durationLabel = t.str("durationLabel"),
                                        qualityLabel = t.str("qualityLabel"),
                                        bitrateKbps = t.intVal("bitrateKbps", 0)
                                    )
                                )
                            }
                        }
                    }
                    add(
                        UserAudioPlaylist(
                            id = obj.str("id"),
                            name = obj.str("name", "قائمة تشغيل"),
                            tracks = tracks
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Enforces physical duration honesty: NEVER displays a 3-minute seekbar on an actual 30-second audio file!
     * Always trusts the real MediaPlayer decoded duration when > 0, and detects unexpected preview-length streams.
     */
    fun resolveHonestPlaybackTrackAndDuration(
        track: LicensedAudioTrack,
        mediaPlayerDurationMs: Long
    ): Pair<LicensedAudioTrack, Long> {
        val realDur = if (mediaPlayerDurationMs > 0L) {
            mediaPlayerDurationMs
        } else {
            track.durationMs.coerceAtLeast(1000L)
        }
        val isActuallyShortPreview = mediaPlayerDurationMs in 1L..35_000L
        val honestTrack = if (isActuallyShortPreview && (!track.isPreview || track.streamAvailability != com.tahaddi.aloqool.data.local.StreamAvailability.PREVIEW_ONLY)) {
            track.copy(
                durationMs = realDur,
                isPreview = true,
                streamAvailability = com.tahaddi.aloqool.data.local.StreamAvailability.PREVIEW_ONLY,
                durationLabel = "معاينة ${com.tahaddi.aloqool.data.local.SmartAudioDiscoveryEngine.formatDuration(realDur)} فقط"
            )
        } else {
            track.copy(durationMs = realDur)
        }
        return honestTrack to realDur
    }

    private fun JsonObject.str(key: String, def: String = ""): String =
        get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString ?: def

    private fun JsonObject.lng(key: String, def: Long = 0L): Long =
        runCatching { get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asLong }.getOrNull() ?: def

    private fun JsonObject.intVal(key: String, def: Int = 0): Int =
        runCatching { get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asInt }.getOrNull() ?: def

    private fun JsonObject.bool(key: String, def: Boolean = false): Boolean =
        runCatching { get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asBoolean }.getOrNull() ?: def
}

/**
 * Single Stable Persistent App-Wide Audio Controller (v13.0.0):
 * - Single-player concurrency lock (`playGeneration: AtomicLong`) -> ZERO overlapping streams even on rapid taps!
 * - Native Android `AudioManager` Audio Focus -> automatically pauses/ducks on phone calls, WebRTC voice chat, or other media apps!
 * - Live Binary Audio Validation before loading `MediaPlayer` + automatic fallback URL recovery + telemetry to `AudioSearchTelemetry` & `GlobalGameHealthEngine`!
 * - Keeps full-length audio playing seamlessly across screens + Lock-Screen / Notification `MediaSession` controls!
 * - 100% reflection-free JSON playlist storage (R8 Full-Mode safe!).
 */
class GlobalAudioPlayerController(
    private val context: Context,
    private val session: SessionStore
) {
    private val prefs = context.applicationContext.getSharedPreferences("tahaddi_music_playlists_v11", Context.MODE_PRIVATE)
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(GlobalAudioUiState(playlists = loadPlaylists()))
    val state: StateFlow<GlobalAudioUiState> = _state.asStateFlow()

    private val playerLock = Any()
    private val playGeneration = AtomicLong(0L)
    private var player: MediaPlayer? = null
    private var launchJob: Job? = null
    private var tickerJob: Job? = null
    private var mediaSession: MediaSession? = null
    private var receiverRegistered = false
    private var focusRequest: AudioFocusRequest? = null
    private var pausedByTransientFocusLoss = false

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

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                pausedByTransientFocusLoss = false
                if (_state.value.isPlaying) pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (_state.value.isPlaying) {
                    pausedByTransientFocusLoss = true
                    pauseInternal(abandonFocus = false)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                val duckVol = (_state.value.volume * 0.25f).coerceIn(0.05f, 0.35f)
                synchronized(playerLock) { runCatching { player?.setVolume(duckVol, duckVol) } }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                val vol = _state.value.volume
                synchronized(playerLock) { runCatching { player?.setVolume(vol, vol) } }
                if (pausedByTransientFocusLoss) {
                    pausedByTransientFocusLoss = false
                    resume()
                }
            }
        }
    }

    init {
        initMediaSession()
        registerMediaReceiver()
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(true)
                    .setOnAudioFocusChangeListener(audioFocusListener)
                    .build()
                focusRequest = req
                am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    audioFocusListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        }.getOrDefault(true)
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(audioFocusListener)
            }
        }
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
            AudioSearchTelemetry.recordPlaybackError(track.title, track.streamUrl, "رابط غير مرخّص قانونياً", isExpired = false)
            _state.update { it.copy(error = "تم رفض الرابط — نسمح فقط بالصوتيات المرخّصة قانونياً.") }
            return
        }

        // Atomically invalidate any previous in-flight prepare/network probe -> ZERO overlapping audio!
        val gen = playGeneration.incrementAndGet()
        pausedByTransientFocusLoss = false
        launchJob?.cancel()
        tickerJob?.cancel()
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
            val primaryValidation = AudioValidationSystem.validateStreamLive(
                rawUrl = track.streamUrl,
                isPreview = track.isPreview,
                declaredDurationMs = track.durationMs,
                declaredBitrateKbps = track.bitrateKbps
            )
            if (gen != playGeneration.get()) return@launch

            val chosenUrl: String?
            val updatedQuality: String
            val updatedBitrate: Int

            if (primaryValidation.valid) {
                chosenUrl = primaryValidation.resolvedUrl.ifBlank { track.streamUrl }
                updatedQuality = primaryValidation.qualityLabel.ifBlank { track.qualityLabel }
                updatedBitrate = primaryValidation.estimatedBitrateKbps.coerceAtLeast(track.bitrateKbps)
            } else {
                val fbRaw = track.fallbackStreamUrl.takeIf { it.isNotBlank() && it != track.streamUrl }
                val fbValidation = fbRaw?.let {
                    AudioValidationSystem.validateStreamLive(
                        rawUrl = it,
                        isPreview = track.isPreview,
                        declaredDurationMs = track.durationMs,
                        declaredBitrateKbps = track.bitrateKbps
                    )
                }
                if (gen != playGeneration.get()) return@launch

                if (fbValidation?.valid == true) {
                    chosenUrl = fbValidation.resolvedUrl.ifBlank { fbRaw }
                    updatedQuality = fbValidation.qualityLabel.ifBlank { track.qualityLabel }
                    updatedBitrate = fbValidation.estimatedBitrateKbps.coerceAtLeast(track.bitrateKbps)
                } else {
                    val reasonText = primaryValidation.detail.ifBlank { primaryValidation.rejectionReason?.labelAr ?: "رابط صوتي غير متاح" }
                    AudioSearchTelemetry.recordPlaybackError(track.title, track.streamUrl, reasonText, isExpired = true)
                    GlobalGameHealthEngine.recordEvent(
                        severity = "WARNING",
                        category = "NETWORK_DISCONNECT",
                        screen = "listen_together",
                        reason = "فشل التحقق من الرابط الصوتي: ${track.title}",
                        technicalDetails = reasonText,
                        recoveryAction = "تم منع التعليق وعرض زر إعادة المحاولة"
                    )
                    _state.update {
                        it.copy(
                            isBuffering = false,
                            isPlaying = false,
                            error = "الرابط الصوتي تالف أو منتهي الصلاحية حالياً — اضغط إعادة المحاولة أو اختر مقطعاً آخر."
                        )
                    }
                    return@launch
                }
            }

            val enrichedTrack = track.copy(
                qualityLabel = updatedQuality,
                bitrateKbps = updatedBitrate,
                contentValidated = true
            )
            _state.update { it.copy(currentTrack = enrichedTrack) }

            startMediaPlayerDirect(
                gen = gen,
                track = enrichedTrack,
                url = chosenUrl,
                fallbackUrl = track.fallbackStreamUrl.takeIf { it.isNotBlank() && it != chosenUrl },
                startAtMs = startAtMs,
                autoStart = autoStart
            )
        }
    }

    fun retryCurrentTrack() {
        val current = _state.value.currentTrack ?: return
        playTrack(current, queueList = _state.value.queue.ifEmpty { listOf(current) }, startAtMs = _state.value.positionMs, autoStart = true)
    }

    private fun startMediaPlayerDirect(
        gen: Long,
        track: LicensedAudioTrack,
        url: String,
        fallbackUrl: String?,
        startAtMs: Long,
        autoStart: Boolean
    ) {
        if (gen != playGeneration.get()) return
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
                    if (gen != playGeneration.get()) {
                        runCatching { ready.release() }
                        return@setOnPreparedListener
                    }
                    val (honestTrack, realDur) = AudioPlayerLogic.resolveHonestPlaybackTrackAndDuration(
                        track = track,
                        mediaPlayerDurationMs = ready.duration.toLong()
                    )
                    if (startAtMs in 1L until realDur) {
                        runCatching { ready.seekTo(startAtMs.toInt()) }
                    }
                    val shouldStart = autoStart && requestAudioFocus()
                    if (shouldStart) {
                        runCatching { ready.start() }
                    }
                    _state.update {
                        it.copy(
                            currentTrack = honestTrack,
                            isBuffering = false,
                            isPlaying = shouldStart,
                            durationMs = realDur,
                            error = null
                        )
                    }
                    if (shouldStart) startTicker()
                    updateMediaSessionAndNotification()
                }
                setOnCompletionListener {
                    if (gen != playGeneration.get()) return@setOnCompletionListener
                    tickerJob?.cancel()
                    val st = _state.value
                    val nextIdx = AudioPlayerLogic.nextQueueIndex(
                        currentIndex = st.queueIndex,
                        queueSize = st.queue.size,
                        repeatMode = st.repeatMode,
                        fromAutoComplete = true
                    )
                    if (nextIdx in st.queue.indices) {
                        playTrack(st.queue[nextIdx], st.queue, startAtMs = 0L, autoStart = true)
                    } else {
                        _state.update { it.copy(isPlaying = false, positionMs = it.durationMs) }
                        abandonAudioFocus()
                        updateMediaSessionAndNotification()
                    }
                }
                setOnErrorListener { failedMp, what, extra ->
                    if (gen != playGeneration.get()) {
                        runCatching { failedMp.release() }
                        return@setOnErrorListener true
                    }
                    val errDetail = "MediaPlayer error (what=$what, extra=$extra)"
                    if (!fallbackUrl.isNullOrBlank()) {
                        launchJob = scope.launch {
                            val fb = AudioValidationSystem.validateStreamLive(fallbackUrl, track.isPreview, track.durationMs)
                            if (gen != playGeneration.get()) return@launch
                            if (fb.valid) {
                                releaseMediaPlayerOnly()
                                startMediaPlayerDirect(gen, track, fb.resolvedUrl.ifBlank { fallbackUrl }, null, startAtMs, autoStart)
                            } else {
                                AudioSearchTelemetry.recordPlaybackError(track.title, url, errDetail, isExpired = true)
                                _state.update { it.copy(isBuffering = false, isPlaying = false, error = "تعذّر تشغيل هذا المقطع — تحقق من الاتصال أو جرّب مقطعاً آخر.") }
                            }
                        }
                    } else {
                        AudioSearchTelemetry.recordPlaybackError(track.title, url, errDetail, isExpired = false)
                        _state.update { it.copy(isBuffering = false, isPlaying = false, error = "تعذّر تشغيل هذا المقطع — اضغط إعادة المحاولة.") }
                    }
                    true
                }
                prepareAsync()
            }
            synchronized(playerLock) {
                if (gen != playGeneration.get()) {
                    runCatching { mp.release() }
                } else {
                    player = mp
                }
            }
        }.onFailure { err ->
            AudioSearchTelemetry.recordPlaybackError(track.title, url, err.message ?: "init failure", isExpired = false)
            _state.update { it.copy(isBuffering = false, isPlaying = false, error = "تعذّر تهيئة المشغّل: ${err.message ?: "خطأ غير متوقع"}") }
        }
    }

    fun togglePlayPause() {
        val st = _state.value
        if (player == null && st.currentTrack != null) {
            retryCurrentTrack()
            return
        }
        if (st.isPlaying) pause() else resume()
    }

    fun pause() {
        pausedByTransientFocusLoss = false
        pauseInternal(abandonFocus = true)
    }

    private fun pauseInternal(abandonFocus: Boolean) {
        tickerJob?.cancel()
        synchronized(playerLock) {
            runCatching { if (player?.isPlaying == true) player?.pause() }
        }
        if (abandonFocus) abandonAudioFocus()
        _state.update { it.copy(isPlaying = false) }
        updateMediaSessionAndNotification()
    }

    fun resume() {
        val st = _state.value
        if (player == null && st.currentTrack != null) {
            retryCurrentTrack()
            return
        }
        if (!requestAudioFocus()) return
        val started = synchronized(playerLock) {
            runCatching {
                player?.let { mp ->
                    if (st.durationMs > 0L && st.positionMs >= st.durationMs - 500L) {
                        mp.seekTo(0)
                    }
                    mp.start()
                    true
                } ?: false
            }.getOrDefault(false)
        }
        if (started) {
            _state.update { it.copy(isPlaying = true, error = null) }
            startTicker()
            updateMediaSessionAndNotification()
        }
    }

    fun seekTo(targetMs: Long) {
        val dur = _state.value.durationMs.coerceAtLeast(1000L)
        val clamped = targetMs.coerceIn(0L, dur)
        synchronized(playerLock) { runCatching { player?.seekTo(clamped.toInt()) } }
        _state.update { it.copy(positionMs = clamped) }
        updateMediaSessionAndNotification()
    }

    fun skipBy(deltaMs: Long) {
        seekTo(_state.value.positionMs + deltaMs)
    }

    fun setVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        synchronized(playerLock) { runCatching { player?.setVolume(clamped, clamped) } }
        _state.update { it.copy(volume = clamped) }
    }

    fun toggleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            AudioRepeatMode.OFF -> AudioRepeatMode.ALL
            AudioRepeatMode.ALL -> AudioRepeatMode.ONE
            AudioRepeatMode.ONE -> AudioRepeatMode.OFF
        }
        _state.update { it.copy(repeatMode = next) }
    }

    fun playNext() {
        val st = _state.value
        val nextIdx = AudioPlayerLogic.nextQueueIndex(
            currentIndex = st.queueIndex,
            queueSize = st.queue.size,
            repeatMode = st.repeatMode,
            fromAutoComplete = false
        )
        if (nextIdx in st.queue.indices) {
            playTrack(st.queue[nextIdx], st.queue)
        }
    }

    fun playPrevious() {
        val st = _state.value
        if (st.queue.isEmpty()) return
        if (st.positionMs > 4000L) {
            seekTo(0L)
            return
        }
        val prevIdx = AudioPlayerLogic.previousQueueIndex(st.queueIndex, st.queue.size)
        if (prevIdx in st.queue.indices) {
            playTrack(st.queue[prevIdx], st.queue)
        }
    }

    fun stopAndClear() {
        playGeneration.incrementAndGet()
        pausedByTransientFocusLoss = false
        launchJob?.cancel()
        tickerJob?.cancel()
        releaseMediaPlayerOnly()
        abandonAudioFocus()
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

    // --- User Custom Playlists Persistence (100% Reflection-Free JSON — R8 Safe!) ---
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

    private fun loadPlaylists(): List<UserAudioPlaylist> {
        val raw = prefs.getString("user_playlists_json", null) ?: return emptyList()
        return AudioPlayerLogic.playlistsFromJson(raw)
    }

    private fun savePlaylists(list: List<UserAudioPlaylist>) {
        runCatching {
            prefs.edit().putString("user_playlists_json", AudioPlayerLogic.playlistsToJson(list)).apply()
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (_state.value.isPlaying) {
                val snap = synchronized(playerLock) {
                    val mp = player
                    if (mp != null) {
                        runCatching {
                            if (mp.isPlaying) mp.currentPosition.toLong() to mp.duration.toLong() else null
                        }.getOrNull()
                    } else null
                }
                if (snap != null) {
                    val (pos, rawDur) = snap
                    val dur = if (rawDur > 0L) rawDur else _state.value.durationMs.coerceAtLeast(1000L)
                    _state.update { it.copy(positionMs = pos.coerceIn(0L, dur), durationMs = dur) }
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
                .putString(MediaMetadata.METADATA_KEY_ALBUM, track.album)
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
        synchronized(playerLock) {
            val old = player
            player = null
            if (old != null) {
                runCatching { if (old.isPlaying) old.stop() }
                runCatching { old.reset() }
                runCatching { old.release() }
            }
        }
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
