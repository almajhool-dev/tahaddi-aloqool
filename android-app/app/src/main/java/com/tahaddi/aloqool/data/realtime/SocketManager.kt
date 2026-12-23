package com.tahaddi.aloqool.data.realtime

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.tahaddi.aloqool.data.local.SessionStore
import com.tahaddi.aloqool.data.model.*
import io.socket.client.Ack
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

sealed interface RealtimeEvent {
    data class RoomUpdated(val room: RoomDto) : RealtimeEvent
    data class RoomClosed(val roomId: String) : RealtimeEvent
    data class ChatMessage(val message: RoomChatMessage) : RealtimeEvent
    data class ChallengeReceived(val challengeId: String, val senderName: String, val categoryId: String) : RealtimeEvent
    data class ChallengeAccepted(val challengeId: String, val room: RoomDto) : RealtimeEvent
    data class ChallengeRejected(val challengeId: String) : RealtimeEvent
    data class MatchStarted(val snapshot: MatchSnapshotDto) : RealtimeEvent
    data class TurnStarted(
        val matchId: String,
        val turnNumber: Int,
        val roundNumber: Int,
        val isTieBreaker: Boolean,
        val tieBreakerRound: Int,
        val playerId: String,
        val timeLimitSeconds: Int,
        val question: QuestionDto
    ) : RealtimeEvent
    data class OpenAnswerSubmitted(
        val matchId: String,
        val turnNumber: Int,
        val playerId: String,
        val openAnswerText: String,
        val criteria: List<EvaluationCriterion>
    ) : RealtimeEvent
    data class TurnResult(val result: TurnResultDto) : RealtimeEvent
    data class TieBreakerStarted(val matchId: String, val round: Int, val tiedScore: Int) : RealtimeEvent
    data class MatchEnded(val ended: MatchEndedDto) : RealtimeEvent
    data class MatchStateSync(val matches: List<MatchSnapshotDto>) : RealtimeEvent
    data class PlayerConnection(val userId: String, val connected: Boolean) : RealtimeEvent
    data class NotificationArrived(val notification: NotificationDto) : RealtimeEvent
    data class AppConfigUpdated(val settings: Map<String, String>) : RealtimeEvent
    data class VoicePeerJoined(val roomId: String, val userId: String, val displayName: String) : RealtimeEvent
    data class VoicePeerLeft(val roomId: String, val userId: String) : RealtimeEvent
    data class WebRtcOffer(val roomId: String, val fromUserId: String, val sdp: JSONObject) : RealtimeEvent
    data class WebRtcAnswer(val roomId: String, val fromUserId: String, val sdp: JSONObject) : RealtimeEvent
    data class WebRtcIceCandidate(val roomId: String, val fromUserId: String, val candidate: JSONObject) : RealtimeEvent
}

class SocketManager(private val session: SessionStore) {
    private val gson = Gson()
    private var socket: Socket? = null

    private val _connected = MutableStateFlow(false)
    val connected = _connected.asStateFlow()

    private val _events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 64)
    val events = _events.asSharedFlow()

    fun connect() {
        val token = session.accessToken
        if (token.isBlank()) return
        disconnect()

        val opts = IO.Options.builder()
            .setAuth(mapOf("token" to token))
            .setReconnection(true)
            .setReconnectionDelay(1500)
            .setReconnectionAttempts(Int.MAX_VALUE)
            .setTransports(arrayOf("websocket", "polling"))
            .build()

        val s = IO.socket(session.serverUrl, opts)
        socket = s

        s.on(Socket.EVENT_CONNECT) { _connected.value = true }
        s.on(Socket.EVENT_DISCONNECT) { _connected.value = false }
        s.on(Socket.EVENT_CONNECT_ERROR) { _connected.value = false }

        s.on("room:updated") { args ->
            val obj = args.firstOrNull()?.toString() ?: return@on
            runCatching { gson.fromJson(obj, RoomDto::class.java) }
                .onSuccess { _events.tryEmit(RealtimeEvent.RoomUpdated(it)) }
        }

        s.on("room:closed") { args ->
            val json = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(RealtimeEvent.RoomClosed(json.optString("roomId")))
        }

        s.on("room:chat_message") { args ->
            val obj = args.firstOrNull()?.toString() ?: return@on
            runCatching { gson.fromJson(obj, RoomChatMessage::class.java) }
                .onSuccess { _events.tryEmit(RealtimeEvent.ChatMessage(it)) }
        }

        s.on("challenge:received") { args ->
            val json = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(
                RealtimeEvent.ChallengeReceived(
                    json.optString("id"),
                    json.optString("senderName"),
                    json.optString("categoryId")
                )
            )
        }

        s.on("challenge:accepted") { args ->
            val json = args.firstOrNull() as? JSONObject ?: return@on
            val room = gson.fromJson(json.optJSONObject("room")?.toString() ?: return@on, RoomDto::class.java)
            _events.tryEmit(RealtimeEvent.ChallengeAccepted(json.optString("challengeId"), room))
        }

        s.on("challenge:rejected") { args ->
            val json = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(RealtimeEvent.ChallengeRejected(json.optString("challengeId")))
        }

        s.on("match:started") { args ->
            val obj = args.firstOrNull()?.toString() ?: return@on
            runCatching { gson.fromJson(obj, MatchSnapshotDto::class.java) }
                .onSuccess { _events.tryEmit(RealtimeEvent.MatchStarted(it)) }
        }

        s.on("match:turn_started") { args ->
            val json = args.firstOrNull() as? JSONObject ?: return@on
            val q = gson.fromJson(json.optJSONObject("question")?.toString() ?: return@on, QuestionDto::class.java)
            _events.tryEmit(
                RealtimeEvent.TurnStarted(
                    matchId = json.optString("matchId"),
                    turnNumber = json.optInt("turnNumber"),
                    roundNumber = json.optInt("roundNumber"),
                    isTieBreaker = json.optBoolean("isTieBreaker"),
                    tieBreakerRound = json.optInt("tieBreakerRound"),
                    playerId = json.optString("playerId"),
                    timeLimitSeconds = json.optInt("timeLimitSeconds", 25),
                    question = q
                )
            )
        }

        s.on("match:open_answer_submitted") { args ->
            val json = args.firstOrNull() as? JSONObject ?: return@on
            val criteria: List<EvaluationCriterion> = gson.fromJson(
                json.optJSONArray("criteria")?.toString() ?: "[]",
                object : TypeToken<List<EvaluationCriterion>>() {}.type
            )
            _events.tryEmit(
                RealtimeEvent.OpenAnswerSubmitted(
                    matchId = json.optString("matchId"),
                    turnNumber = json.optInt("turnNumber"),
                    playerId = json.optString("playerId"),
                    openAnswerText = json.optString("openAnswerText"),
                    criteria = criteria
                )
            )
        }

        s.on("match:turn_result") { args ->
            val obj = args.firstOrNull()?.toString() ?: return@on
            runCatching { gson.fromJson(obj, TurnResultDto::class.java) }
                .onSuccess { _events.tryEmit(RealtimeEvent.TurnResult(it)) }
        }

        s.on("match:tie_breaker_started") { args ->
            val json = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(
                RealtimeEvent.TieBreakerStarted(
                    json.optString("matchId"),
                    json.optInt("tieBreakerRound", 1),
                    json.optInt("tiedScore", 0)
                )
            )
        }

        s.on("match:ended") { args ->
            val obj = args.firstOrNull()?.toString() ?: return@on
            runCatching { gson.fromJson(obj, MatchEndedDto::class.java) }
                .onSuccess { _events.tryEmit(RealtimeEvent.MatchEnded(it)) }
        }

        s.on("match:state_sync") { args ->
            val json = args.firstOrNull() as? JSONObject ?: return@on
            val matches: List<MatchSnapshotDto> = gson.fromJson(
                json.optJSONArray("matches")?.toString() ?: "[]",
                object : TypeToken<List<MatchSnapshotDto>>() {}.type
            )
            _events.tryEmit(RealtimeEvent.MatchStateSync(matches))
        }

        s.on("match:player_connection") { args ->
            val json = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(RealtimeEvent.PlayerConnection(json.optString("userId"), json.optBoolean("connected")))
        }

        s.on("notification:new") { args ->
            val obj = args.firstOrNull()?.toString() ?: return@on
            runCatching { gson.fromJson(obj, NotificationDto::class.java) }
                .onSuccess { _events.tryEmit(RealtimeEvent.NotificationArrived(it)) }
        }

        s.on("app:config_updated") { args ->
            val json = args.firstOrNull() as? JSONObject ?: return@on
            val settingsObj = json.optJSONObject("settings") ?: return@on
            val map = mutableMapOf<String, String>()
            val keys = settingsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = settingsObj.optString(k)
            }
            _events.tryEmit(RealtimeEvent.AppConfigUpdated(map))
        }

        // WebRTC Voice Signaling
        s.on("voice:peer_joined") { args ->
            val json = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(
                RealtimeEvent.VoicePeerJoined(
                    json.optString("roomId"),
                    json.optString("userId"),
                    json.optString("displayName")
                )
            )
        }

        s.on("voice:peer_left") { args ->
            val json = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(RealtimeEvent.VoicePeerLeft(json.optString("roomId"), json.optString("userId")))
        }

        s.on("webrtc:offer") { args ->
            val json = args.firstOrNull() as? JSONObject ?: return@on
            val sdp = json.optJSONObject("sdp") ?: return@on
            _events.tryEmit(RealtimeEvent.WebRtcOffer(json.optString("roomId"), json.optString("fromUserId"), sdp))
        }

        s.on("webrtc:answer") { args ->
            val json = args.firstOrNull() as? JSONObject ?: return@on
            val sdp = json.optJSONObject("sdp") ?: return@on
            _events.tryEmit(RealtimeEvent.WebRtcAnswer(json.optString("roomId"), json.optString("fromUserId"), sdp))
        }

        s.on("webrtc:ice_candidate") { args ->
            val json = args.firstOrNull() as? JSONObject ?: return@on
            val cand = json.optJSONObject("candidate") ?: return@on
            _events.tryEmit(RealtimeEvent.WebRtcIceCandidate(json.optString("roomId"), json.optString("fromUserId"), cand))
        }

        s.connect()
    }

    fun subscribeRoom(
        roomId: String,
        onResult: (RoomDto?, List<RoomChatMessage>, MatchSnapshotDto?) -> Unit
    ) {
        socket?.emit("room:subscribe", JSONObject().put("roomId", roomId), Ack { args ->
            val res = args.firstOrNull() as? JSONObject ?: return@Ack
            if (!res.optBoolean("ok")) {
                onResult(null, emptyList(), null)
                return@Ack
            }
            val room = res.optJSONObject("room")?.let { gson.fromJson(it.toString(), RoomDto::class.java) }
            val messages: List<RoomChatMessage> = res.optJSONArray("messages")?.let {
                gson.fromJson(it.toString(), object : TypeToken<List<RoomChatMessage>>() {}.type)
            } ?: emptyList()
            val match = res.optJSONObject("activeMatch")?.let { gson.fromJson(it.toString(), MatchSnapshotDto::class.java) }
            onResult(room, messages, match)
        })
    }

    fun setReady(roomId: String, isReady: Boolean) {
        socket?.emit("room:set_ready", JSONObject().put("roomId", roomId).put("isReady", isReady))
    }

    fun sendChat(roomId: String, message: String) {
        socket?.emit("room:chat", JSONObject().put("roomId", roomId).put("message", message))
    }

    fun submitObjectiveAnswer(matchId: String, turnNumber: Int, selectedIndex: Int, onAck: (Boolean, String?) -> Unit) {
        val payload = JSONObject()
            .put("matchId", matchId)
            .put("turnNumber", turnNumber)
            .put("selectedIndex", selectedIndex)
        socket?.emit("match:submit_answer", payload, Ack { args ->
            val res = args.firstOrNull() as? JSONObject
            onAck(res?.optBoolean("accepted") == true, res?.optString("error"))
        })
    }

    fun submitOpenAnswer(matchId: String, turnNumber: Int, openAnswer: String, onAck: (Boolean, String?) -> Unit) {
        val payload = JSONObject()
            .put("matchId", matchId)
            .put("turnNumber", turnNumber)
            .put("openAnswer", openAnswer)
        socket?.emit("match:submit_answer", payload, Ack { args ->
            val res = args.firstOrNull() as? JSONObject
            onAck(res?.optBoolean("accepted") == true, res?.optString("error"))
        })
    }

    fun submitOpenVote(matchId: String, turnNumber: Int, scores: Map<String, Int>, onAck: (Boolean, String?) -> Unit) {
        val scoresObj = JSONObject()
        scores.forEach { (k, v) -> scoresObj.put(k, v) }
        val payload = JSONObject()
            .put("matchId", matchId)
            .put("turnNumber", turnNumber)
            .put("scores", scoresObj)
        socket?.emit("match:submit_open_vote", payload, Ack { args ->
            val res = args.firstOrNull() as? JSONObject
            onAck(res?.optBoolean("accepted") == true, res?.optString("error"))
        })
    }

    fun joinVoice(roomId: String, onJoined: (List<String>, List<IceServerConfig>) -> Unit) {
        socket?.emit("voice:join", JSONObject().put("roomId", roomId), Ack { args ->
            val res = args.firstOrNull() as? JSONObject ?: return@Ack
            if (!res.optBoolean("ok")) return@Ack
            val peerIds = mutableListOf<String>()
            val peersArr = res.optJSONArray("peers")
            if (peersArr != null) {
                for (i in 0 until peersArr.length()) {
                    peerIds.add(peersArr.getJSONObject(i).optString("userId"))
                }
            }
            val iceList: List<IceServerConfig> = res.optJSONArray("iceServers")?.let {
                gson.fromJson(it.toString(), object : TypeToken<List<IceServerConfig>>() {}.type)
            } ?: emptyList()
            onJoined(peerIds, iceList)
        })
    }

    fun leaveVoice(roomId: String) {
        socket?.emit("voice:leave", JSONObject().put("roomId", roomId))
    }

    fun setVoiceMuted(roomId: String, isMuted: Boolean) {
        socket?.emit("voice:mute", JSONObject().put("roomId", roomId).put("isMuted", isMuted))
    }

    fun sendWebRtcOffer(roomId: String, targetUserId: String, sdp: JSONObject) {
        socket?.emit(
            "webrtc:offer",
            JSONObject().put("roomId", roomId).put("targetUserId", targetUserId).put("sdp", sdp)
        )
    }

    fun sendWebRtcAnswer(roomId: String, targetUserId: String, sdp: JSONObject) {
        socket?.emit(
            "webrtc:answer",
            JSONObject().put("roomId", roomId).put("targetUserId", targetUserId).put("sdp", sdp)
        )
    }

    fun sendWebRtcIce(roomId: String, targetUserId: String, candidate: JSONObject) {
        socket?.emit(
            "webrtc:ice_candidate",
            JSONObject().put("roomId", roomId).put("targetUserId", targetUserId).put("candidate", candidate)
        )
    }

    fun disconnect() {
        socket?.disconnect()
        socket?.off()
        socket = null
        _connected.value = false
    }
}
