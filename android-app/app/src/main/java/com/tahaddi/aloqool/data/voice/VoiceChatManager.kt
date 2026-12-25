package com.tahaddi.aloqool.data.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import org.webrtc.*
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

interface VoiceSignalTransport {
    fun onJoinVoice(roomId: String, onPeersReady: (List<String>) -> Unit)
    fun onLeaveVoice(roomId: String)
    fun onMuteChanged(roomId: String, isMuted: Boolean)
    fun sendOffer(roomId: String, targetUserId: String, sdp: JSONObject)
    fun sendAnswer(roomId: String, targetUserId: String, sdp: JSONObject)
    fun sendIce(roomId: String, targetUserId: String, candidate: JSONObject)
}

/**
 * Pure Kotlin helper for voice gain normalization & speaker threshold (JVM unit-testable).
 */
object VoiceAudioMath {
    const val MIN_GAIN = 0.2f
    const val MAX_GAIN = 3.0f
    const val DEFAULT_GAIN = 2.0f
    const val ACTIVE_SPEAKER_AUDIO_LEVEL_THRESHOLD = 0.025

    fun clampGain(gain: Float): Float = gain.coerceIn(MIN_GAIN, MAX_GAIN)
    fun isSpeaking(audioLevel: Double, isMuted: Boolean): Boolean =
        !isMuted && audioLevel >= ACTIVE_SPEAKER_AUDIO_LEVEL_THRESHOLD
}

/**
 * Pure Kotlin WebRTC Perfect Negotiation & Lifecycle Policy (JVM unit-testable).
 * Eliminates simultaneous-offer glare (the #1 cause of silent one-way/dead audio when 2 players join voice!)
 * and ensures stale/failed PeerConnections are always torn down and cleanly recreated.
 */
object VoiceNegotiationPolicy {
    const val STATE_IDLE = "IDLE"
    const val STATE_CONNECTING = "CONNECTING"
    const val STATE_CONNECTED = "CONNECTED"
    const val STATE_RECONNECTING = "RECONNECTING"
    const val STATE_DISCONNECTED = "DISCONNECTED"

    /**
     * Deterministic Polite/Impolite tie-breaker using UIDs:
     * - Smaller UID is the POLITE peer (yields on offer glare and recreates cleanly to accept).
     * - Larger UID is the IMPOLITE initiator (creates the offer when both peers appear in voice).
     */
    fun isPolitePeer(localUid: String, remoteUid: String): Boolean {
        if (localUid.isBlank() || remoteUid.isBlank()) return false
        return localUid < remoteUid
    }

    fun shouldInitiateOffer(localUid: String, remoteUid: String): Boolean {
        if (localUid.isBlank() || remoteUid.isBlank() || localUid == remoteUid) return false
        return localUid > remoteUid
    }

    /**
     * Detects broken/stale PeerConnection states that MUST be destroyed and recreated
     * instead of reused when returning to a room or recovering from a drop.
     */
    fun isConnectionBroken(iceState: String?, signalingState: String?): Boolean {
        val ice = iceState?.uppercase().orEmpty()
        val sig = signalingState?.uppercase().orEmpty()
        return ice == "CLOSED" || ice == "FAILED" || sig == "CLOSED"
    }

    /**
     * Glare resolution when an incoming OFFER arrives while our local PeerConnection is not STABLE.
     * - Polite peer accepts (after recreating/rolling back local offer).
     * - Impolite peer ignores the colliding offer so its own offer wins cleanly.
     */
    fun shouldAcceptGlareOffer(localUid: String, remoteUid: String, signalingState: String): Boolean {
        if (signalingState.equals("STABLE", ignoreCase = true)) return true
        return isPolitePeer(localUid, remoteUid)
    }

    fun arabicPeerVoiceLabel(connectionState: String, isMicMuted: Boolean): String = when (connectionState.uppercase()) {
        STATE_CONNECTING -> "جاري الاتصال"
        STATE_RECONNECTING -> "جاري إعادة الاتصال"
        STATE_DISCONNECTED -> "انقطع الاتصال"
        STATE_CONNECTED -> if (isMicMuted) "متصل • المايك مكتوم" else "متصل • المايك يعمل"
        else -> if (isMicMuted) "المايك مكتوم" else "المايك جاهز"
    }
}

/**
 * Bulletproof HD Peer-to-Peer WebRTC Voice Chat Engine for Players Only (2-6 players).
 * Fixes all room audio lifecycle failures:
 * - WebRTC Perfect Negotiation (deterministic initiator + polite/impolite glare resolution -> zero silent calls!)
 * - Never reuses CLOSED/FAILED/stale PeerConnections when returning from a match to the room
 * - Live `syncRoomPeers` automatically connects newcomers and disposes departing peers with zero duplicate PCs
 * - Hardware AEC + Noise Suppression + AGC + Opus 48kHz In-Band FEC
 * - Dynamic Bluetooth SCO / BLE Headset / Wired / Speakerphone routing via `AudioDeviceCallback`
 * - Automatic ICE-restart & full rebuild on internet drop/recovery
 * - Per-peer live voice state (`CONNECTING`, `CONNECTED`, `RECONNECTING`, `DISCONNECTED`)
 * - Strict full mic/audio teardown on room exit so microphone NEVER stays active!
 */
class VoiceChatManager(
    private val context: Context,
    private val transport: VoiceSignalTransport
) {
    private var factory: PeerConnectionFactory? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var currentRoomId: String? = null
    @Volatile
    private var localUserId: String = ""
    private var audioFocusRequest: AudioFocusRequest? = null
    private var audioDeviceCallback: AudioDeviceCallback? = null
    private var statsExecutor: ScheduledExecutorService? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val defaultStunServers: List<PeerConnection.IceServer> = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun4.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
        PeerConnection.IceServer.builder("stun:global.stun.twilio.com:3478").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun.nextcloud.com:443").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun.relay.metered.ca:80").createIceServer()
    )

    @Volatile
    private var dynamicTurnServers: List<PeerConnection.IceServer> = emptyList()

    private fun currentIceServers(): List<PeerConnection.IceServer> =
        defaultStunServers + dynamicTurnServers

    /**
     * Configures TURN relay servers dynamically from Firestore `config/public`
     * (`turnUrls` comma-separated, `turnUsername`, `turnCredential`) for symmetric mobile 4G/5G NAT traversal!
     */
    fun configureTurnServers(urlsCsv: String?, username: String?, credential: String?) {
        val urls = urlsCsv.orEmpty().split(',').map { it.trim() }.filter { it.startsWith("turn:") || it.startsWith("turns:") }
        if (urls.isEmpty()) {
            dynamicTurnServers = emptyList()
            return
        }
        val built = mutableListOf<PeerConnection.IceServer>()
        for (u in urls) {
            runCatching {
                val b = PeerConnection.IceServer.builder(u)
                if (!username.isNullOrBlank()) b.setUsername(username.trim())
                if (!credential.isNullOrBlank()) b.setPassword(credential.trim())
                built.add(b.createIceServer())
            }
        }
        dynamicTurnServers = built
    }

    private val peers = ConcurrentHashMap<String, PeerConnection>()
    private val remoteTracks = ConcurrentHashMap<String, AudioTrack>()
    private val remoteDescReady = ConcurrentHashMap<String, Boolean>()
    private val pendingIce = ConcurrentHashMap<String, MutableList<IceCandidate>>()
    private val lastIceRestartAt = ConcurrentHashMap<String, Long>()
    private val activeSpeakersMap = ConcurrentHashMap<String, Long>()
    private val peerStateMap = ConcurrentHashMap<String, String>()
    private val peerOfferWatchdogAt = ConcurrentHashMap<String, Long>()

    private val _inVoice = MutableStateFlow(false)
    val inVoice = _inVoice.asStateFlow()

    private val _micMuted = MutableStateFlow(false)
    val micMuted = _micMuted.asStateFlow()

    private val _speakerOn = MutableStateFlow(true)
    val speakerOn = _speakerOn.asStateFlow()

    private val _locallyMutedPeers = MutableStateFlow<Set<String>>(emptySet())
    val locallyMutedPeers = _locallyMutedPeers.asStateFlow()

    private val _activeSpeakerIds = MutableStateFlow<Set<String>>(emptySet())
    val activeSpeakerIds = _activeSpeakerIds.asStateFlow()

    private val _remoteVolumeGain = MutableStateFlow(VoiceAudioMath.DEFAULT_GAIN)
    val remoteVolumeGain = _remoteVolumeGain.asStateFlow()

    private val _voiceStatus = MutableStateFlow(VoiceNegotiationPolicy.STATE_IDLE)
    val voiceStatus = _voiceStatus.asStateFlow()

    private val _peerVoiceStates = MutableStateFlow<Map<String, String>>(emptyMap())
    val peerVoiceStates = _peerVoiceStates.asStateFlow()

    fun setLocalUserId(uid: String) {
        if (uid.isNotBlank()) {
            localUserId = uid
        }
    }

    private fun updatePeerState(peerId: String, state: String) {
        peerStateMap[peerId] = state
        _peerVoiceStates.value = peerStateMap.toMap()
        recomputeAggregateVoiceStatus()
    }

    private fun removePeerState(peerId: String) {
        peerStateMap.remove(peerId)
        _peerVoiceStates.value = peerStateMap.toMap()
        recomputeAggregateVoiceStatus()
    }

    private fun recomputeAggregateVoiceStatus() {
        if (!_inVoice.value) {
            _voiceStatus.value = VoiceNegotiationPolicy.STATE_IDLE
            return
        }
        val states = peerStateMap.values
        _voiceStatus.value = when {
            states.isEmpty() -> VoiceNegotiationPolicy.STATE_CONNECTED
            states.any { it == VoiceNegotiationPolicy.STATE_CONNECTED } -> VoiceNegotiationPolicy.STATE_CONNECTED
            states.any { it == VoiceNegotiationPolicy.STATE_RECONNECTING } -> VoiceNegotiationPolicy.STATE_RECONNECTING
            states.any { it == VoiceNegotiationPolicy.STATE_CONNECTING } -> VoiceNegotiationPolicy.STATE_CONNECTING
            else -> VoiceNegotiationPolicy.STATE_DISCONNECTED
        }
    }

    private fun ensureFactory() {
        if (factory != null) return
        val appCtx = context.applicationContext
        val initOptions = PeerConnectionFactory.InitializationOptions.builder(appCtx)
            .setEnableInternalTracer(false)
            .createInitializationOptions()
        PeerConnectionFactory.initialize(initOptions)

        val adm = JavaAudioDeviceModule.builder(appCtx)
            .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
            .setUseHardwareAcousticEchoCanceler(JavaAudioDeviceModule.isBuiltInAcousticEchoCancelerSupported())
            .setUseHardwareNoiseSuppressor(JavaAudioDeviceModule.isBuiltInNoiseSuppressorSupported())
            .createAudioDeviceModule()
        audioDeviceModule = adm

        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .createPeerConnectionFactory()
    }

    private fun registerAudioDeviceWatcher() {
        unregisterAudioDeviceWatcher()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val cb = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    if (_inVoice.value) configureCommunicationAudio(_speakerOn.value)
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    if (_inVoice.value) configureCommunicationAudio(_speakerOn.value)
                }
            }
            audioDeviceCallback = cb
            audioManager.registerAudioDeviceCallback(cb, mainHandler)
        }
    }

    private fun unregisterAudioDeviceWatcher() {
        val cb = audioDeviceCallback ?: return
        audioDeviceCallback = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.unregisterAudioDeviceCallback(cb)
            }
        }
    }

    fun configureCommunicationAudio(speaker: Boolean) {
        runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (audioFocusRequest == null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                        .setAudioAttributes(attrs)
                        .setAcceptsDelayedFocusGain(false)
                        .build()
                    audioFocusRequest = req
                    audioManager.requestAudioFocus(req)
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.requestAudioFocus(
                        null,
                        AudioManager.STREAM_VOICE_CALL,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                    )
                }
            }
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = audioManager.availableCommunicationDevices
                val btOrHeadset = devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                }
                val targetDevice = when {
                    btOrHeadset != null -> btOrHeadset
                    speaker -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    else -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                }
                if (targetDevice != null) {
                    audioManager.setCommunicationDevice(targetDevice)
                }
            } else {
                @Suppress("DEPRECATION")
                val hasBtSco = audioManager.isBluetoothScoAvailableOffCall &&
                    (audioManager.isBluetoothScoOn || audioManager.isBluetoothA2dpOn)
                @Suppress("DEPRECATION")
                if (hasBtSco) {
                    audioManager.startBluetoothSco()
                    audioManager.isBluetoothScoOn = true
                    audioManager.isSpeakerphoneOn = false
                } else {
                    audioManager.isBluetoothScoOn = false
                    audioManager.isSpeakerphoneOn = speaker
                }
            }
            audioManager.isMicrophoneMute = _micMuted.value
        }
    }

    fun toggleSpeakerphone() {
        val next = !_speakerOn.value
        _speakerOn.value = next
        if (_inVoice.value) {
            configureCommunicationAudio(next)
        }
    }

    fun setRemoteVolumeGain(gain: Float) {
        val clamped = VoiceAudioMath.clampGain(gain)
        _remoteVolumeGain.value = clamped
        remoteTracks.values.forEach { track ->
            runCatching { track.setVolume(clamped.toDouble()) }
        }
    }

    fun joinVoiceChannel(roomId: String, myUid: String = localUserId) {
        if (myUid.isNotBlank()) localUserId = myUid
        if (_inVoice.value && currentRoomId == roomId && localAudioTrack != null) {
            // Re-apply audio routing AND ask transport for fresh peer list so returning from a match ALWAYS heals dead tracks!
            configureCommunicationAudio(_speakerOn.value)
            localAudioTrack?.setEnabled(!_micMuted.value)
            transport.onJoinVoice(roomId) { existingPeerIds ->
                ensureHealthyAfterRoomReturn(roomId, existingPeerIds)
            }
            return
        }
        // CRITICAL FIX: pass notifyTransport = false when transitioning cleanly into a new/same channel
        // so an async onLeaveVoice(inVoice=false) can NEVER race and overwrite our new onJoinVoice(inVoice=true)!
        val previousRoom = currentRoomId
        leaveVoiceChannel(notifyTransport = previousRoom != null && previousRoom != roomId)
        ensureFactory()

        currentRoomId = roomId
        _speakerOn.value = true
        _micMuted.value = false
        configureCommunicationAudio(speaker = true)
        registerAudioDeviceWatcher()

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googTypingNoiseDetection", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAudioMirroring", "false"))
        }
        audioSource = factory?.createAudioSource(constraints)
        localAudioTrack = factory?.createAudioTrack("TAHADDI_HD_AUDIO_${System.currentTimeMillis()}", audioSource)?.apply {
            setEnabled(true)
            setVolume(1.5)
        }

        _inVoice.value = true
        _voiceStatus.value = VoiceNegotiationPolicy.STATE_CONNECTING
        startActiveSpeakerMonitor()

        transport.onJoinVoice(roomId) { existingPeerIds ->
            syncRoomPeers(roomId, existingPeerIds)
        }
    }

    /**
     * Continuously synchronizes the live WebRTC mesh with the room's active voice members:
     * - Disposes peers that left voice (no leaked/orphan PeerConnections).
     * - Never duplicates an already healthy connection.
     * - Destroys & rebuilds any broken/stale connection cleanly.
     * - Applies deterministic Perfect Negotiation so only ONE peer sends the initial offer (zero glare!).
     */
    fun syncRoomPeers(roomId: String, activeVoicePeerIds: List<String>) {
        if (!_inVoice.value || currentRoomId != roomId) return
        val targetSet = activeVoicePeerIds.filter { it.isNotBlank() && it != localUserId }.toSet()

        // 1. Clean up peers who left voice
        val stalePeers = peers.keys.filter { it !in targetSet }
        for (gone in stalePeers) {
            handlePeerLeft(gone)
        }
        val staleStates = peerStateMap.keys.filter { it !in targetSet }
        for (gone in staleStates) {
            removePeerState(gone)
        }

        if (targetSet.isEmpty()) {
            _voiceStatus.value = VoiceNegotiationPolicy.STATE_CONNECTED
            return
        }

        // 2. Connect missing or broken peers
        val now = System.currentTimeMillis()
        for (peerId in targetSet) {
            val existing = peers[peerId]
            val broken = existing != null && VoiceNegotiationPolicy.isConnectionBroken(
                existing.iceConnectionState()?.name,
                existing.signalingState()?.name
            )
            if (broken) {
                destroyPeerConnectionOnly(peerId)
            }
            val currentPc = peers[peerId]
            if (currentPc == null) {
                updatePeerState(peerId, VoiceNegotiationPolicy.STATE_CONNECTING)
                if (localUserId.isBlank() || VoiceNegotiationPolicy.shouldInitiateOffer(localUserId, peerId)) {
                    peerOfferWatchdogAt[peerId] = now
                    createOfferForPeer(roomId, peerId, iceRestart = false)
                } else {
                    // Polite peer waits briefly for impolite peer's offer; watchdog in stats loop recovers if missed!
                    peerOfferWatchdogAt.putIfAbsent(peerId, now)
                }
            }
        }
    }

    /**
     * Called when a player returns from a finished/exited match back into the Room Lobby:
     * Re-applies audio routing (speaker/BT) and rebuilds any PeerConnection that degraded during navigation.
     */
    fun ensureHealthyAfterRoomReturn(roomId: String, activeVoicePeerIds: List<String>) {
        if (!_inVoice.value || currentRoomId != roomId) return
        configureCommunicationAudio(_speakerOn.value)
        // Re-enable local audio track respecting current mute setting
        localAudioTrack?.setEnabled(!_micMuted.value)
        remoteTracks.forEach { (peerId, track) ->
            val muted = _locallyMutedPeers.value.contains(peerId)
            runCatching {
                track.setEnabled(!muted)
                track.setVolume(_remoteVolumeGain.value.toDouble())
            }
        }
        val targetSet = activeVoicePeerIds.filter { it.isNotBlank() && it != localUserId }
        for (peerId in targetSet) {
            val pc = peers[peerId]
            val ice = pc?.iceConnectionState()
            val healthy = ice == PeerConnection.IceConnectionState.CONNECTED ||
                ice == PeerConnection.IceConnectionState.COMPLETED
            if (!healthy) {
                destroyPeerConnectionOnly(peerId)
                updatePeerState(peerId, VoiceNegotiationPolicy.STATE_RECONNECTING)
                if (localUserId.isBlank() || VoiceNegotiationPolicy.shouldInitiateOffer(localUserId, peerId)) {
                    createOfferForPeer(roomId, peerId, iceRestart = false)
                } else {
                    peerOfferWatchdogAt[peerId] = System.currentTimeMillis()
                }
            }
        }
    }

    /**
     * Called automatically when device connectivity drops and comes back online while in voice.
     */
    fun reconnectAfterNetworkRestore(activeVoicePeerIds: List<String>) {
        val roomId = currentRoomId ?: return
        if (!_inVoice.value) return
        configureCommunicationAudio(_speakerOn.value)
        val targets = activeVoicePeerIds.filter { it.isNotBlank() && it != localUserId }
        if (targets.isEmpty()) {
            _voiceStatus.value = VoiceNegotiationPolicy.STATE_CONNECTED
            return
        }
        for (peerId in targets) {
            updatePeerState(peerId, VoiceNegotiationPolicy.STATE_RECONNECTING)
            val pc = peers[peerId]
            if (pc == null || VoiceNegotiationPolicy.isConnectionBroken(pc.iceConnectionState()?.name, pc.signalingState()?.name)) {
                destroyPeerConnectionOnly(peerId)
                if (localUserId.isBlank() || VoiceNegotiationPolicy.shouldInitiateOffer(localUserId, peerId)) {
                    createOfferForPeer(roomId, peerId, iceRestart = false)
                } else {
                    peerOfferWatchdogAt[peerId] = System.currentTimeMillis()
                }
            } else {
                attemptIceRestart(roomId, peerId)
            }
        }
    }

    private fun startActiveSpeakerMonitor() {
        stopActiveSpeakerMonitor()
        val exec = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "tahaddi-voice-speaker-stats").apply { isDaemon = true }
        }
        statsExecutor = exec
        exec.scheduleAtFixedRate({
            if (!_inVoice.value) return@scheduleAtFixedRate
            val now = System.currentTimeMillis()
            val roomId = currentRoomId

            // Watchdog: if a polite peer waited > 4s for an offer and still has no PeerConnection, initiate cleanly!
            if (roomId != null) {
                peerOfferWatchdogAt.forEach { (peerId, startedAt) ->
                    val state = peerStateMap[peerId]
                    if ((state == VoiceNegotiationPolicy.STATE_CONNECTING || state == VoiceNegotiationPolicy.STATE_RECONNECTING) &&
                        peers[peerId] == null && now - startedAt > 4000L
                    ) {
                        peerOfferWatchdogAt[peerId] = now
                        createOfferForPeer(roomId, peerId, iceRestart = false)
                    }
                }
            }

            peers.forEach { (peerId, pc) ->
                runCatching {
                    pc.getStats { report ->
                        for (stat in report.statsMap.values) {
                            val level = (stat.members["audioLevel"] as? Number)?.toDouble() ?: continue
                            when (stat.type) {
                                "inbound-rtp" -> {
                                    val muted = _locallyMutedPeers.value.contains(peerId)
                                    if (VoiceAudioMath.isSpeaking(level, muted)) {
                                        activeSpeakersMap[peerId] = System.currentTimeMillis()
                                    }
                                }
                                "media-source" -> {
                                    if (VoiceAudioMath.isSpeaking(level, _micMuted.value)) {
                                        activeSpeakersMap[LOCAL_SPEAKER_KEY] = System.currentTimeMillis()
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // Expire inactive speakers after 900ms
            activeSpeakersMap.entries.removeIf { now - it.value > 900L }
            val nextSet = activeSpeakersMap.keys.toSet()
            if (_activeSpeakerIds.value != nextSet) {
                _activeSpeakerIds.value = nextSet
            }
        }, 500L, 450L, TimeUnit.MILLISECONDS)
    }

    private fun stopActiveSpeakerMonitor() {
        runCatching { statsExecutor?.shutdownNow() }
        statsExecutor = null
        activeSpeakersMap.clear()
        _activeSpeakerIds.value = emptySet()
    }

    fun toggleMicMute() {
        val roomId = currentRoomId ?: return
        val nextMuted = !_micMuted.value
        _micMuted.value = nextMuted
        localAudioTrack?.setEnabled(!nextMuted)
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.isMicrophoneMute = nextMuted
        }
        if (nextMuted) activeSpeakersMap.remove(LOCAL_SPEAKER_KEY)
        transport.onMuteChanged(roomId, nextMuted)
    }

    fun toggleMuteRemotePeer(peerUserId: String) {
        val current = _locallyMutedPeers.value.toMutableSet()
        val nowMuted = if (current.contains(peerUserId)) {
            current.remove(peerUserId)
            false
        } else {
            current.add(peerUserId)
            true
        }
        _locallyMutedPeers.value = current
        remoteTracks[peerUserId]?.setEnabled(!nowMuted)
        if (nowMuted) activeSpeakersMap.remove(peerUserId)
    }

    fun handleIncomingOffer(roomId: String, fromUserId: String, sdpJson: JSONObject) {
        if (!_inVoice.value || currentRoomId != roomId || fromUserId == localUserId) return
        val existing = peers[fromUserId]
        if (existing != null) {
            val sigName = existing.signalingState()?.name ?: "STABLE"
            if (!VoiceNegotiationPolicy.shouldAcceptGlareOffer(localUserId, fromUserId, sigName)) {
                // Impolite peer ignores colliding offer; our local offer will win cleanly!
                return
            }
            if (sigName != "STABLE" || VoiceNegotiationPolicy.isConnectionBroken(existing.iceConnectionState()?.name, sigName)) {
                // Polite peer cleanly resets colliding/broken PC before applying remote offer!
                destroyPeerConnectionOnly(fromUserId)
            }
        }
        val pc = getOrCreatePeerConnection(roomId, fromUserId) ?: return
        updatePeerState(fromUserId, VoiceNegotiationPolicy.STATE_CONNECTING)
        val remoteSdp = SessionDescription(SessionDescription.Type.OFFER, sdpJson.optString("sdp"))
        remoteDescReady[fromUserId] = false
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                remoteDescReady[fromUserId] = true
                flushPendingIce(fromUserId, pc)
                val answerConstraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
                }
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(desc: SessionDescription) {
                        val tunedSdp = SessionDescription(desc.type, boostOpusVoiceSdp(desc.description))
                        pc.setLocalDescription(SimpleSdpObserver(), tunedSdp)
                        val out = JSONObject().put("type", "answer").put("sdp", tunedSdp.description)
                        transport.sendAnswer(roomId, fromUserId, out)
                    }
                }, answerConstraints)
            }

            override fun onSetFailure(error: String?) {
                // On unexpected SDP mismatch, cleanly tear down so watchdog/sync recreates
                destroyPeerConnectionOnly(fromUserId)
                updatePeerState(fromUserId, VoiceNegotiationPolicy.STATE_RECONNECTING)
            }
        }, remoteSdp)
    }

    fun handleIncomingAnswer(roomId: String, fromUserId: String, sdpJson: JSONObject) {
        if (!_inVoice.value || currentRoomId != roomId || fromUserId == localUserId) return
        val pc = peers[fromUserId] ?: return
        if (pc.signalingState() != PeerConnection.SignalingState.HAVE_LOCAL_OFFER) return
        val remoteSdp = SessionDescription(SessionDescription.Type.ANSWER, sdpJson.optString("sdp"))
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                remoteDescReady[fromUserId] = true
                flushPendingIce(fromUserId, pc)
            }
        }, remoteSdp)
    }

    fun handleIncomingIce(roomId: String, fromUserId: String, candidateJson: JSONObject) {
        if (!_inVoice.value || currentRoomId != roomId || fromUserId == localUserId) return
        val sdp = candidateJson.optString("candidate")
        if (sdp.isBlank()) return
        val candidate = IceCandidate(
            candidateJson.optString("sdpMid"),
            candidateJson.optInt("sdpMLineIndex"),
            sdp
        )
        val pc = peers[fromUserId]
        if (pc != null && remoteDescReady[fromUserId] == true) {
            runCatching { pc.addIceCandidate(candidate) }
        } else {
            val queue = pendingIce.getOrPut(fromUserId) { Collections.synchronizedList(mutableListOf()) }
            queue.add(candidate)
        }
    }

    private fun flushPendingIce(peerUserId: String, pc: PeerConnection) {
        val queued = pendingIce.remove(peerUserId) ?: return
        synchronized(queued) {
            for (c in queued) {
                runCatching { pc.addIceCandidate(c) }
            }
        }
    }

    private fun destroyPeerConnectionOnly(peerUserId: String) {
        peers.remove(peerUserId)?.let { pc ->
            runCatching { pc.close() }
            runCatching { pc.dispose() }
        }
        remoteTracks.remove(peerUserId)?.let { trk ->
            runCatching { trk.setEnabled(false) }
        }
        remoteDescReady.remove(peerUserId)
        pendingIce.remove(peerUserId)
        activeSpeakersMap.remove(peerUserId)
    }

    fun handlePeerLeft(peerUserId: String) {
        destroyPeerConnectionOnly(peerUserId)
        lastIceRestartAt.remove(peerUserId)
        peerOfferWatchdogAt.remove(peerUserId)
        removePeerState(peerUserId)
    }

    fun leaveVoiceChannel(notifyTransport: Boolean = true) {
        stopActiveSpeakerMonitor()
        unregisterAudioDeviceWatcher()
        val roomId = currentRoomId
        currentRoomId = null
        _inVoice.value = false
        _micMuted.value = false
        if (notifyTransport && roomId != null) {
            transport.onLeaveVoice(roomId)
        }
        peers.values.forEach { pc ->
            runCatching { pc.close() }
            runCatching { pc.dispose() }
        }
        peers.clear()
        remoteTracks.values.forEach { runCatching { it.setEnabled(false) } }
        remoteTracks.clear()
        remoteDescReady.clear()
        pendingIce.clear()
        lastIceRestartAt.clear()
        peerOfferWatchdogAt.clear()
        peerStateMap.clear()
        _peerVoiceStates.value = emptyMap()
        runCatching { localAudioTrack?.setEnabled(false) }
        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        _locallyMutedPeers.value = emptySet()
        _voiceStatus.value = VoiceNegotiationPolicy.STATE_IDLE

        runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager.isMicrophoneMute = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                if (audioManager.isBluetoothScoOn) {
                    audioManager.stopBluetoothSco()
                    audioManager.isBluetoothScoOn = false
                }
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            }
            audioManager.mode = AudioManager.MODE_NORMAL
        }
    }

    private fun createOfferForPeer(roomId: String, peerUserId: String, iceRestart: Boolean) {
        val pc = getOrCreatePeerConnection(roomId, peerUserId) ?: return
        remoteDescReady[peerUserId] = false
        val offerConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
            if (iceRestart) {
                mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
            }
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription) {
                val tunedSdp = SessionDescription(desc.type, boostOpusVoiceSdp(desc.description))
                pc.setLocalDescription(SimpleSdpObserver(), tunedSdp)
                val out = JSONObject().put("type", "offer").put("sdp", tunedSdp.description)
                transport.sendOffer(roomId, peerUserId, out)
            }
        }, offerConstraints)
    }

    private fun attemptIceRestart(roomId: String, peerUserId: String) {
        val now = System.currentTimeMillis()
        val last = lastIceRestartAt[peerUserId] ?: 0L
        if (now - last < 4000L) return
        lastIceRestartAt[peerUserId] = now
        val pc = peers[peerUserId] ?: return
        if (VoiceNegotiationPolicy.isConnectionBroken(pc.iceConnectionState()?.name, pc.signalingState()?.name)) {
            destroyPeerConnectionOnly(peerUserId)
            createOfferForPeer(roomId, peerUserId, iceRestart = false)
            return
        }
        runCatching {
            pc.restartIce()
            createOfferForPeer(roomId, peerUserId, iceRestart = true)
        }
    }

    private fun boostOpusVoiceSdp(sdp: String): String {
        return sdp.replace("useinbandfec=1", "useinbandfec=1;maxaveragebitrate=48000;usedtx=0")
    }

    private fun getOrCreatePeerConnection(roomId: String, peerUserId: String): PeerConnection? {
        peers[peerUserId]?.let { existing ->
            if (!VoiceNegotiationPolicy.isConnectionBroken(existing.iceConnectionState()?.name, existing.signalingState()?.name)) {
                return existing
            }
            destroyPeerConnectionOnly(peerUserId)
        }
        val rtcConfig = PeerConnection.RTCConfiguration(currentIceServers()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            iceCandidatePoolSize = 4
            enableDscp = true
        }

        val pc = factory?.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                val obj = JSONObject()
                    .put("sdpMid", candidate.sdpMid)
                    .put("sdpMLineIndex", candidate.sdpMLineIndex)
                    .put("candidate", candidate.sdp)
                transport.sendIce(roomId, peerUserId, obj)
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is AudioTrack) {
                    remoteTracks[peerUserId] = track
                    val muted = _locallyMutedPeers.value.contains(peerUserId)
                    track.setEnabled(!muted)
                    track.setVolume(_remoteVolumeGain.value.toDouble())
                    peerOfferWatchdogAt.remove(peerUserId)
                    updatePeerState(peerUserId, VoiceNegotiationPolicy.STATE_CONNECTED)
                }
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        peerOfferWatchdogAt.remove(peerUserId)
                        updatePeerState(peerUserId, VoiceNegotiationPolicy.STATE_CONNECTED)
                    }
                    PeerConnection.IceConnectionState.CHECKING,
                    PeerConnection.IceConnectionState.NEW -> {
                        updatePeerState(peerUserId, VoiceNegotiationPolicy.STATE_CONNECTING)
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        updatePeerState(peerUserId, VoiceNegotiationPolicy.STATE_RECONNECTING)
                        attemptIceRestart(roomId, peerUserId)
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        updatePeerState(peerUserId, VoiceNegotiationPolicy.STATE_RECONNECTING)
                        destroyPeerConnectionOnly(peerUserId)
                        if (_inVoice.value && currentRoomId == roomId) {
                            createOfferForPeer(roomId, peerUserId, iceRestart = false)
                        }
                    }
                    PeerConnection.IceConnectionState.CLOSED -> {
                        updatePeerState(peerUserId, VoiceNegotiationPolicy.STATE_DISCONNECTED)
                    }
                    else -> {}
                }
            }

            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
        }) ?: return null

        localAudioTrack?.let { track ->
            pc.addTrack(track, listOf("tahaddi_hd_voice_stream"))
        }

        peers[peerUserId] = pc
        return pc
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }

    companion object {
        const val LOCAL_SPEAKER_KEY = "__LOCAL_SELF__"
    }
}
