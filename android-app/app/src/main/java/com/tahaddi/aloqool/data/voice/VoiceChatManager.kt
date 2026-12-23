package com.tahaddi.aloqool.data.voice

import android.content.Context
import android.media.AudioManager
import com.tahaddi.aloqool.data.model.IceServerConfig
import com.tahaddi.aloqool.data.realtime.SocketManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import org.webrtc.*
import java.util.concurrent.ConcurrentHashMap

/**
 * Genuine Peer-to-Peer Mesh WebRTC Voice Engine for room voice chat (2-6 players).
 * Uses Socket.IO signaling + free Google STUN (and optional TURN if configured on server).
 */
class VoiceChatManager(
    private val context: Context,
    private val socketManager: SocketManager
) {
    private var factory: PeerConnectionFactory? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var currentRoomId: String? = null
    private var iceServers: List<PeerConnection.IceServer> = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
    )

    private val peers = ConcurrentHashMap<String, PeerConnection>()
    private val remoteTracks = ConcurrentHashMap<String, AudioTrack>()

    private val _inVoice = MutableStateFlow(false)
    val inVoice = _inVoice.asStateFlow()

    private val _micMuted = MutableStateFlow(false)
    val micMuted = _micMuted.asStateFlow()

    private val _locallyMutedPeers = MutableStateFlow<Set<String>>(emptySet())
    val locallyMutedPeers = _locallyMutedPeers.asStateFlow()

    private fun ensureFactory() {
        if (factory != null) return
        val initOptions = PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
            .setEnableInternalTracer(false)
            .createInitializationOptions()
        PeerConnectionFactory.initialize(initOptions)
        factory = PeerConnectionFactory.builder().createPeerConnectionFactory()
    }

    fun joinVoiceChannel(roomId: String) {
        if (_inVoice.value && currentRoomId == roomId) return
        leaveVoiceChannel()
        ensureFactory()

        currentRoomId = roomId
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        audioManager.isSpeakerphoneOn = true

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
        }
        audioSource = factory?.createAudioSource(constraints)
        localAudioTrack = factory?.createAudioTrack("TAHADDI_AUDIO_${System.currentTimeMillis()}", audioSource)?.apply {
            setEnabled(true)
        }

        _inVoice.value = true
        _micMuted.value = false

        socketManager.joinVoice(roomId) { existingPeerIds, serverIce ->
            iceServers = parseIceServers(serverIce)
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
        socketManager.setVoiceMuted(roomId, nextMuted)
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
        pc.setRemoteDescription(SimpleSdpObserver(), remoteSdp)
        pc.createAnswer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription) {
                pc.setLocalDescription(SimpleSdpObserver(), desc)
                val out = JSONObject().put("type", "answer").put("sdp", desc.description)
                socketManager.sendWebRtcAnswer(roomId, fromUserId, out)
            }
        }, MediaConstraints())
    }

    fun handleIncomingAnswer(roomId: String, fromUserId: String, sdpJson: JSONObject) {
        if (!_inVoice.value || currentRoomId != roomId) return
        val pc = peers[fromUserId] ?: return
        val remoteSdp = SessionDescription(SessionDescription.Type.ANSWER, sdpJson.optString("sdp"))
        pc.setRemoteDescription(SimpleSdpObserver(), remoteSdp)
    }

    fun handleIncomingIce(roomId: String, fromUserId: String, candidateJson: JSONObject) {
        if (!_inVoice.value || currentRoomId != roomId) return
        val pc = peers[fromUserId] ?: return
        val candidate = IceCandidate(
            candidateJson.optString("sdpMid"),
            candidateJson.optInt("sdpMLineIndex"),
            candidateJson.optString("candidate")
        )
        pc.addIceCandidate(candidate)
    }

    fun handlePeerLeft(peerUserId: String) {
        peers.remove(peerUserId)?.close()
        remoteTracks.remove(peerUserId)
    }

    fun leaveVoiceChannel() {
        val roomId = currentRoomId
        if (roomId != null) {
            socketManager.leaveVoice(roomId)
        }
        peers.values.forEach { runCatching { it.close() } }
        peers.clear()
        remoteTracks.clear()
        localAudioTrack?.dispose()
        localAudioTrack = null
        audioSource?.dispose()
        audioSource = null
        currentRoomId = null
        _inVoice.value = false
        _micMuted.value = false
        _locallyMutedPeers.value = emptySet()

        runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager.mode = AudioManager.MODE_NORMAL
        }
    }

    private fun createOfferForPeer(roomId: String, peerUserId: String) {
        val pc = getOrCreatePeerConnection(roomId, peerUserId) ?: return
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription) {
                pc.setLocalDescription(SimpleSdpObserver(), desc)
                val out = JSONObject().put("type", "offer").put("sdp", desc.description)
                socketManager.sendWebRtcOffer(roomId, peerUserId, out)
            }
        }, MediaConstraints())
    }

    private fun getOrCreatePeerConnection(roomId: String, peerUserId: String): PeerConnection? {
        peers[peerUserId]?.let { return it }
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }

        val pc = factory?.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                val obj = JSONObject()
                    .put("sdpMid", candidate.sdpMid)
                    .put("sdpMLineIndex", candidate.sdpMLineIndex)
                    .put("candidate", candidate.sdp)
                socketManager.sendWebRtcIce(roomId, peerUserId, obj)
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is AudioTrack) {
                    remoteTracks[peerUserId] = track
                    val muted = _locallyMutedPeers.value.contains(peerUserId)
                    track.setEnabled(!muted)
                }
            }

            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
        }) ?: return null

        localAudioTrack?.let { track ->
            pc.addTrack(track, listOf("tahaddi_voice_stream"))
        }

        peers[peerUserId] = pc
        return pc
    }

    private fun parseIceServers(configs: List<IceServerConfig>): List<PeerConnection.IceServer> {
        val result = mutableListOf<PeerConnection.IceServer>()
        for (cfg in configs) {
            val urls = when (val u = cfg.urls) {
                is String -> listOf(u)
                is List<*> -> u.filterIsInstance<String>()
                else -> emptyList()
            }
            for (url in urls) {
                val builder = PeerConnection.IceServer.builder(url)
                if (!cfg.username.isNullOrBlank()) builder.setUsername(cfg.username)
                if (!cfg.credential.isNullOrBlank()) builder.setPassword(cfg.credential)
                result.add(builder.createIceServer())
            }
        }
        return if (result.isNotEmpty()) result else listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
        )
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }
}
