package com.tahaddi.aloqool.data.realtime

import com.tahaddi.aloqool.data.model.*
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
    data class VoicePeerLeft(val roomId: String, val userId: String, val displayName: String) : RealtimeEvent
    data class WebRtcOffer(val roomId: String, val fromUserId: String, val sdp: JSONObject) : RealtimeEvent
    data class WebRtcAnswer(val roomId: String, val fromUserId: String, val sdp: JSONObject) : RealtimeEvent
    data class WebRtcIceCandidate(val roomId: String, val fromUserId: String, val candidate: JSONObject) : RealtimeEvent
}
