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

interface VoiceSignalTransport {
    fun onJoinVoice(roomId: String, onPeersReady: (List<String>) -> Unit)
    fun onLeaveVoice(roomId: String)
    fun onMuteChanged(roomId: String, isMuted: Boolean)
    fun sendOffer(roomId: String, targetUserId: String, sdp: JSONObject)
    fun sendAnswer(roomId: String, targetUserId: String, sdp: JSONObject)
    fun sendIce(roomId: String, targetUserId: String, candidate: JSONObject)
}

/**
 * Ultra-Clear HD Peer-to-Peer WebRTC Voice Chat Engine for Players Only (2-6 players).
 * Features:
 * - Hardware Acoustic Echo Cancellation (AEC), Noise Suppression (NS), Automatic Gain Control (AGC)
 * - Proper Android 12+ (API 31+) Speakerphone routing + AudioFocus for crystal-clear loud audio
 * - Queued ICE candidates + strict SDP state sequencing (eliminates silent failed connections)
 * - 5 redundant STUN servers + continuous ICE gathering + boosted remote volume (2.5x)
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

    private val _inVoice = MutableStateFlow(false)
    val inVoice = _inVoice.asStateFlow()

    private val _micMuted = MutableStateFlow(false)
    val micMuted = _micMuted.asStateFlow()

    private val _speakerOn = MutableStateFlow(true)
    val speakerOn = _speakerOn.asStateFlow()

    private val _locallyMutedPeers = MutableStateFlow<Set<String>>(emptySet())
    val locallyMutedPeers = _locallyMutedPeers.asStateFlow()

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

        transport.onJoinVoice(roomId) { existingPeerIds ->
            if (existingPeerIds.isEmpty()) {
                _voiceStatus.value = "CONNECTED"
            }
            for (peerId in existingPeerIds) {
                createOfferForPeer(roomId, peerId)
            }
        }
    }

    fun toggleMicMute() {
        val roomId = currentRoomId ?: return
        val nextMuted = !_micMuted.value
        _micMuted.value = nextMuted
        localAudioTrack?.setEnabled(!nextMuted)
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
    }

    fun leaveVoiceChannel() {
        val roomId = currentRoomId
        if (roomId != null) {
            transport.onLeaveVoice(roomId)
        }
        peers.values.forEach { runCatching { it.close() } }
        peers.clear()
        remoteTracks.clear()
        remoteDescReady.clear()
        pendingIce.clear()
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

    private fun createOfferForPeer(roomId: String, peerUserId: String) {
        val pc = getOrCreatePeerConnection(roomId, peerUserId) ?: return
        remoteDescReady[peerUserId] = false
        val offerConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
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

    private fun boostOpusVoiceSdp(sdp: String): String {
        // Tune Opus codec for high-clarity voice (48kHz, FEC enabled, 48kbps voice bitrate)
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
                    track.setVolume(2.5) // Boosted crystal-clear loud audio
                    _voiceStatus.value = "CONNECTED"
                }
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> _voiceStatus.value = "CONNECTED"
                    PeerConnection.IceConnectionState.CHECKING -> _voiceStatus.value = "CONNECTING"
                    PeerConnection.IceConnectionState.DISCONNECTED,
                    PeerConnection.IceConnectionState.FAILED -> _voiceStatus.value = "RECONNECTING"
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
}
