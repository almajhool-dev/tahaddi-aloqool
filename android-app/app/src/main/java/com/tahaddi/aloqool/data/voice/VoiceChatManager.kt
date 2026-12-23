package com.tahaddi.aloqool.data.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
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
 * Ultra-Clear HD Peer-to-Peer WebRTC Voice Chat Engine for Players Only (2-6 players).
 * Features:
 * - Hardware Acoustic Echo Cancellation (AEC), Noise Suppression (NS), Automatic Gain Control (AGC)
 * - Active Speaker Detection via WebRTC `getStats` `audioLevel` (live speaking glow per player)
 * - Adjustable Remote Output Volume Gain (`0.2x..3.0x`) + Android 12+ Speakerphone routing
 * - Automatic ICE-Restart Recovery on transient disconnects (no silent dead calls!)
 * - 10 redundant STUN servers + Opus 48kHz FEC voice tuning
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
    private var audioFocusRequest: AudioFocusRequest? = null
    private var statsExecutor: ScheduledExecutorService? = null

    private val iceServers: List<PeerConnection.IceServer> = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun4.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
        PeerConnection.IceServer.builder("stun:global.stun.twilio.com:3478").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun.nextcloud.com:443").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun.sipnet.net:3478").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun.ekiga.net:3478").createIceServer()
    )

    private val peers = ConcurrentHashMap<String, PeerConnection>()
    private val remoteTracks = ConcurrentHashMap<String, AudioTrack>()
    private val remoteDescReady = ConcurrentHashMap<String, Boolean>()
    private val pendingIce = ConcurrentHashMap<String, MutableList<IceCandidate>>()
    private val lastIceRestartAt = ConcurrentHashMap<String, Long>()
    private val activeSpeakersMap = ConcurrentHashMap<String, Long>()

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

    private val _voiceStatus = MutableStateFlow("IDLE")
    val voiceStatus = _voiceStatus.asStateFlow()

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

    private fun configureCommunicationAudio(speaker: Boolean) {
        runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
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
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = audioManager.availableCommunicationDevices
                val wiredOrBt = devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                }
                val targetDevice = when {
                    wiredOrBt != null -> wiredOrBt
                    speaker -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    else -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                }
                if (targetDevice != null) {
                    audioManager.setCommunicationDevice(targetDevice)
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = speaker
            }
            audioManager.isMicrophoneMute = false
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

    fun joinVoiceChannel(roomId: String) {
        if (_inVoice.value && currentRoomId == roomId) return
        leaveVoiceChannel()
        ensureFactory()

        currentRoomId = roomId
        _speakerOn.value = true
        configureCommunicationAudio(speaker = true)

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
        _micMuted.value = false
        _voiceStatus.value = "CONNECTING"
        startActiveSpeakerMonitor()

        transport.onJoinVoice(roomId) { existingPeerIds ->
            if (existingPeerIds.isEmpty()) {
                _voiceStatus.value = "CONNECTED"
            }
            for (peerId in existingPeerIds) {
                createOfferForPeer(roomId, peerId, iceRestart = false)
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
        if (!_inVoice.value || currentRoomId != roomId) return
        val pc = getOrCreatePeerConnection(roomId, fromUserId) ?: return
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
        }, remoteSdp)
    }

    fun handleIncomingAnswer(roomId: String, fromUserId: String, sdpJson: JSONObject) {
        if (!_inVoice.value || currentRoomId != roomId) return
        val pc = peers[fromUserId] ?: return
        val remoteSdp = SessionDescription(SessionDescription.Type.ANSWER, sdpJson.optString("sdp"))
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                remoteDescReady[fromUserId] = true
                flushPendingIce(fromUserId, pc)
            }
        }, remoteSdp)
    }

    fun handleIncomingIce(roomId: String, fromUserId: String, candidateJson: JSONObject) {
        if (!_inVoice.value || currentRoomId != roomId) return
        val candidate = IceCandidate(
            candidateJson.optString("sdpMid"),
            candidateJson.optInt("sdpMLineIndex"),
            candidateJson.optString("candidate")
        )
        val pc = peers[fromUserId]
        if (pc != null && remoteDescReady[fromUserId] == true) {
            pc.addIceCandidate(candidate)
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

    fun handlePeerLeft(peerUserId: String) {
        peers.remove(peerUserId)?.close()
        remoteTracks.remove(peerUserId)
        remoteDescReady.remove(peerUserId)
        pendingIce.remove(peerUserId)
        lastIceRestartAt.remove(peerUserId)
        activeSpeakersMap.remove(peerUserId)
    }

    fun leaveVoiceChannel() {
        stopActiveSpeakerMonitor()
        val roomId = currentRoomId
        if (roomId != null) {
            transport.onLeaveVoice(roomId)
        }
        peers.values.forEach { runCatching { it.close() } }
        peers.clear()
        remoteTracks.clear()
        remoteDescReady.clear()
        pendingIce.clear()
        lastIceRestartAt.clear()
        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        currentRoomId = null
        _inVoice.value = false
        _micMuted.value = false
        _locallyMutedPeers.value = emptySet()
        _voiceStatus.value = "IDLE"

        runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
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
        if (now - last < 4500L) return
        lastIceRestartAt[peerUserId] = now
        val pc = peers[peerUserId] ?: return
        runCatching {
            pc.restartIce()
            createOfferForPeer(roomId, peerUserId, iceRestart = true)
        }
    }

    private fun boostOpusVoiceSdp(sdp: String): String {
        return sdp.replace("useinbandfec=1", "useinbandfec=1;maxaveragebitrate=48000;usedtx=0")
    }

    private fun getOrCreatePeerConnection(roomId: String, peerUserId: String): PeerConnection? {
        peers[peerUserId]?.let { return it }
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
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
                    _voiceStatus.value = "CONNECTED"
                }
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> _voiceStatus.value = "CONNECTED"
                    PeerConnection.IceConnectionState.CHECKING -> _voiceStatus.value = "CONNECTING"
                    PeerConnection.IceConnectionState.DISCONNECTED,
                    PeerConnection.IceConnectionState.FAILED -> {
                        _voiceStatus.value = "RECONNECTING"
                        attemptIceRestart(roomId, peerUserId)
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
