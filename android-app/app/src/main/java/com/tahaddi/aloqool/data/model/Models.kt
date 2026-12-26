package com.tahaddi.aloqool.data.model

data class BadgeDto(
    val id: String = "",
    val code: String = "",
    val nameAr: String = "",
    val nameEn: String = "",
    val descriptionAr: String = "",
    val descriptionEn: String = "",
    val icon: String = "",
    val tier: String = "BRONZE",
    val unlocked: Boolean = true,
    val earnedAt: String? = null
)

data class UserProfile(
    val id: String = "",
    val email: String? = null,
    val displayName: String = "",
    val username: String? = null,
    val photoUrl: String? = null,
    val bio: String = "",
    val level: Int = 1,
    val xp: Long = 0L,
    val currentLevelXp: Long = 0L,
    val nextLevelXp: Long = 130L,
    val levelProgressPercent: Int = 0,
    val levelTitleAr: String = "مبتدئ واعد",
    val levelTierColorHex: String = "#94A3B8",
    val wins: Int = 0,
    val losses: Int = 0,
    val totalMatches: Int = 0,
    val winRate: Int = 0,
    val winStreak: Int = 0,
    val bestStreak: Int = 0,
    val rankScore: Int = 1000,
    val globalRank: Int = 1,
    val role: String = "USER",
    val allowEmbarrassing: Boolean = true,
    val language: String = "ar",
    val theme: String = "dark",
    val soundEnabled: Boolean = true,
    val needsProfileSetup: Boolean = false,
    val birthDate: String? = null,
    val countryIso: String = "IQ",
    val dialectCode: String = "iq",
    val warningsCount: Int = 0,
    val lastWarning: String = "",
    val twoFactorEnabled: Boolean = false,
    val isVerified: Boolean = false,
    val isOwner: Boolean = false,
    val preferredServerRegion: String = "AUTO",
    val lastSeenMs: Long = 0L,
    val readReceiptsEnabled: Boolean = true,
    val showLastSeen: Boolean = true,
    val badges: List<BadgeDto> = emptyList()
)

data class DirectChatMessage(
    val id: String = "",
    val pairId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val type: String = "TEXT", // TEXT, STICKER, IMAGE, AUDIO, FILE, INVITE
    val text: String = "",
    val mediaData: String? = null,
    val fileName: String? = null,
    val audioDurationSec: Int = 0,
    val replyToPreview: String? = null,
    val isRead: Boolean = false,
    val deliveryStatus: String = "SENT", // SENT | DELIVERED | READ
    val deliveredAtMs: Long = 0L,
    val readAtMs: Long = 0L,
    val likedBy: List<String> = emptyList(),
    val heartedBy: List<String> = emptyList(),
    val isPinned: Boolean = false,
    val createdAt: String = ""
)

data class AuthResponse(
    val isNewUser: Boolean = false,
    val accessToken: String = "",
    val refreshToken: String = "",
    val user: UserProfile = UserProfile()
)

data class PlayerSummary(
    val id: String = "",
    val displayName: String = "",
    val username: String? = null,
    val photoUrl: String? = null,
    val bio: String = "",
    val level: Int = 1,
    val rankScore: Int = 1000,
    val wins: Int = 0,
    val losses: Int = 0,
    val isVerified: Boolean = false,
    val isOwner: Boolean = false,
    val countryIso: String = "IQ",
    val preferredServerRegion: String = "AUTO",
    val lastSeenMs: Long = 0L,
    val showLastSeen: Boolean = true
)

data class FriendRequestItem(
    val friendshipId: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String? = null,
    val photoUrl: String? = null,
    val level: Int = 1,
    val createdAt: String = ""
)

data class FriendsPayload(
    val friends: List<PlayerSummary> = emptyList(),
    val incomingRequests: List<FriendRequestItem> = emptyList(),
    val outgoingRequests: List<FriendRequestItem> = emptyList()
)

data class ChallengeItem(
    val id: String = "",
    val senderId: String = "",
    val receiverId: String = "",
    val direction: String = "INCOMING",
    val status: String = "PENDING",
    val categoryId: String = "general_culture",
    val difficulty: String = "medium",
    val roundsPerPlayer: Int = 5,
    val timeLimitSeconds: Int = 25,
    val roomId: String? = null,
    val sender: PlayerSummary? = null,
    val receiver: PlayerSummary? = null,
    val createdAt: String = ""
)

data class CategoryCounts(
    val total: Int = 0,
    val easy: Int = 0,
    val medium: Int = 0,
    val veryHard: Int = 0
)

data class CategoryItem(
    val id: String = "",
    val nameAr: String = "",
    val nameEn: String = "",
    val descriptionAr: String = "",
    val descriptionEn: String = "",
    val icon: String = "",
    val colorHex: String = "#2563EB",
    val isSensitive: Boolean = false,
    val counts: CategoryCounts = CategoryCounts()
)

data class RoomMember(
    val userId: String = "",
    val displayName: String = "",
    val username: String? = null,
    val photoUrl: String? = null,
    val level: Int = 1,
    val role: String = "PLAYER",
    val isReady: Boolean = false,
    val isConnected: Boolean = true,
    val inVoice: Boolean = false,
    val isMicMuted: Boolean = false,
    val isVerified: Boolean = false,
    val isOwner: Boolean = false
)

data class RoomDto(
    val id: String = "",
    val code: String = "",
    val name: String = "",
    val hostId: String = "",
    val visibility: String = "PRIVATE",
    val maxPlayers: Int = 2,
    val status: String = "WAITING",
    val categoryId: String? = "general_culture",
    val difficulty: String = "medium",
    val roundsPerPlayer: Int = 5,
    val timeLimitSeconds: Int = 25,
    val allowEmbarrassing: Boolean = false,
    val voiceEnabled: Boolean = true,
    val allowSpectators: Boolean = false,
    val playerIds: List<String> = emptyList(),
    val spectatorIds: List<String> = emptyList(),
    val activeMatchId: String? = null,
    val members: List<RoomMember> = emptyList()
)

data class AdminUserItem(
    val uid: String = "",
    val email: String = "",
    val lastIp: String = "",
    val birthDate: String = "",
    val displayName: String = "",
    val username: String? = null,
    val level: Int = 1,
    val wins: Int = 0,
    val losses: Int = 0,
    val warningsCount: Int = 0,
    val isBanned: Boolean = false,
    val banReason: String = "",
    val appVersionCode: Int = 0,
    val appVersionName: String = "",
    val deviceModel: String = "",
    val isVerified: Boolean = false,
    val isOwner: Boolean = false
)

enum class OtaDecision { NONE, OPTIONAL, MANDATORY }

data class OtaUpdateConfig(
    val enabled: Boolean = true,
    val latestVersionCode: Int = 0,
    val latestVersionName: String = "",
    val minVersionCode: Int = 0,
    val mode: String = "MANDATORY",
    val apkUrl: String = "",
    val sha256: String = "",
    val releaseDate: String = "",
    val changelogAr: String = "",
    val changelogEn: String = ""
) {
    companion object {
        fun fromRemoteConfig(cfg: Map<String, String>): OtaUpdateConfig {
            val enabledRaw = cfg["appUpdateEnabled"]
            val enabled = if (enabledRaw.isNullOrBlank()) {
                cfg["forceUpdate"] == "true" || (cfg["appMinVersionCode"]?.toIntOrNull() ?: 0) > 0
            } else {
                enabledRaw.equals("true", ignoreCase = true)
            }
            val minCode = cfg["appMinVersionCode"]?.toIntOrNull() ?: 0
            val latestCode = cfg["appLatestVersionCode"]?.toIntOrNull() ?: minCode
            val modeRaw = cfg["appUpdateMode"]?.uppercase()?.takeIf { it == "MANDATORY" || it == "OPTIONAL" }
                ?: if (cfg["forceUpdate"] == "true") "MANDATORY" else "OPTIONAL"
            return OtaUpdateConfig(
                enabled = enabled,
                latestVersionCode = latestCode,
                latestVersionName = cfg["appLatestVersionName"].orEmpty().trim(),
                minVersionCode = minCode,
                mode = modeRaw,
                apkUrl = cfg["appUpdateUrl"].orEmpty().trim(),
                sha256 = cfg["appUpdateSha256"].orEmpty().trim().lowercase(),
                releaseDate = cfg["appUpdateReleaseDate"].orEmpty().trim(),
                changelogAr = cfg["appUpdateMessageAr"].orEmpty().trim(),
                changelogEn = cfg["appUpdateMessageEn"].orEmpty().trim()
            )
        }
    }

    fun evaluate(currentVersionCode: Int, currentVersionName: String): OtaDecision {
        if (!enabled) return OtaDecision.NONE
        if (currentVersionCode < minVersionCode) return OtaDecision.MANDATORY
        val hasNewerCode = latestVersionCode > currentVersionCode
        val hasNewerName = latestVersionName.isNotBlank() &&
            latestVersionName != currentVersionName &&
            latestVersionCode >= currentVersionCode
        if (!hasNewerCode && !hasNewerName) return OtaDecision.NONE
        return if (mode == "MANDATORY") OtaDecision.MANDATORY else OtaDecision.OPTIONAL
    }
}

data class AdminReportItem(
    val id: String = "",
    val reporterId: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val reason: String = "",
    val details: String = "",
    val status: String = "OPEN",
    val createdAt: String = ""
)

data class AdminQuestionItem(
    val id: String = "",
    val categoryId: String = "",
    val difficulty: String = "medium",
    val textAr: String = "",
    val optionsAr: List<String> = emptyList(),
    val correctIndex: Int = 0
)

data class CustomTemplateItem(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val category: String = "BG", // BG, LOGO, BUTTON, PROFILE, LOGIN, HOME, QUESTION, RESULT, ROOM, TRANSITION
    val imageDataUri: String = "",
    val thumbDataUri: String = "",
    val isPublished: Boolean = true,
    val sortOrder: Int = 0,
    val usageCount: Int = 0,
    val createdAt: String = ""
)

data class RoomChatMessage(
    val id: String = "",
    val roomId: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String? = null,
    val photoUrl: String? = null,
    val level: Int = 1,
    val message: String = "",
    val replyToId: String? = null,
    val replyToName: String? = null,
    val replyToText: String? = null,
    val stickerId: String? = null,
    val likedBy: List<String> = emptyList(),
    val heartedBy: List<String> = emptyList(),
    val isVerified: Boolean = false,
    val isOwner: Boolean = false,
    val createdAt: String = ""
)

data class EvaluationCriterion(
    val key: String = "",
    val labelAr: String = "",
    val labelEn: String = "",
    val maxScore: Int = 5
)

data class QuestionDto(
    val id: String = "",
    val categoryId: String = "",
    val difficulty: String = "medium",
    val questionType: String = "objective",
    val textAr: String = "",
    val textEn: String = "",
    val optionsAr: List<String>? = null,
    val optionsEn: List<String>? = null,
    val evaluationCriteria: List<EvaluationCriterion>? = null
)

data class MatchPlayerDto(
    val userId: String = "",
    val displayName: String = "",
    val username: String? = null,
    val photoUrl: String? = null,
    val level: Int = 1,
    val turnOrder: Int = 0,
    val score: Int = 0,
    val correctAnswers: Int = 0,
    val totalAnswers: Int = 0,
    val connected: Boolean = true
)

data class MatchTurnDto(
    val turnNumber: Int = 1,
    val roundNumber: Int = 1,
    val isTieBreaker: Boolean = false,
    val playerId: String = "",
    val phase: String = "ANSWERING",
    val remainingMs: Long = 25000,
    val question: QuestionDto = QuestionDto(),
    val openAnswerText: String? = null,
    val votesSubmittedCount: Int = 0,
    val votesRequiredCount: Int = 1
)

data class MatchSnapshotDto(
    val matchId: String = "",
    val roomId: String = "",
    val categoryId: String = "",
    val difficulty: String = "medium",
    val roundsPerPlayer: Int = 5,
    val timeLimitSeconds: Int = 25,
    val status: String = "ACTIVE",
    val roundNumber: Int = 1,
    val tieBreakerRounds: Int = 0,
    val players: List<MatchPlayerDto> = emptyList(),
    val currentTurn: MatchTurnDto? = null
)

data class TurnScoreSummary(
    val userId: String = "",
    val displayName: String = "",
    val score: Int = 0,
    val correctAnswers: Int = 0
)

data class TurnResultDto(
    val matchId: String = "",
    val turnNumber: Int = 0,
    val roundNumber: Int = 0,
    val isTieBreaker: Boolean = false,
    val playerId: String = "",
    val questionType: String = "objective",
    val selectedIndex: Int? = null,
    val correctIndex: Int? = null,
    val openAnswer: String? = null,
    val isCorrect: Boolean = false,
    val timedOut: Boolean = false,
    val pointsAwarded: Int = 0,
    val explanationAr: String = "",
    val explanationEn: String = "",
    val scores: List<TurnScoreSummary> = emptyList()
)

data class MatchStandingDto(
    val userId: String = "",
    val displayName: String = "",
    val username: String? = null,
    val photoUrl: String? = null,
    val score: Int = 0,
    val correctAnswers: Int = 0,
    val totalAnswers: Int = 0,
    val isWinner: Boolean = false,
    val xpEarned: Int = 0
)

data class AwardSummaryDto(
    val userId: String = "",
    val xpEarned: Int = 0,
    val oldLevel: Int = 1,
    val newLevel: Int = 1,
    val leveledUp: Boolean = false,
    val newBadges: List<BadgeDto> = emptyList()
)

data class MatchEndedDto(
    val matchId: String = "",
    val roomId: String = "",
    val endReason: String = "COMPLETED",
    val winnerId: String = "",
    val loserId: String? = null,
    val tieBreakerRounds: Int = 0,
    val standings: List<MatchStandingDto> = emptyList(),
    val winnerAward: AwardSummaryDto? = null
)

data class LeaderboardEntry(
    val rank: Int = 1,
    val userId: String = "",
    val displayName: String = "",
    val username: String? = null,
    val photoUrl: String? = null,
    val countryIso: String = "IQ",
    val level: Int = 1,
    val xp: Long = 0L,
    val wins: Int = 0,
    val losses: Int = 0,
    val winRate: Int = 0,
    val rankScore: Int = 1000,
    val weeklyScore: Int = 0,
    val monthlyScore: Int = 0,
    val categoryScore: Int = 0,
    val isVerified: Boolean = false,
    val isOwner: Boolean = false,
    val isCurrentUser: Boolean = false
)

data class TournamentDto(
    val id: String = "",
    val titleAr: String = "",
    val titleEn: String = "",
    val type: String = "DAILY", // DAILY, WEEKLY, GLOBAL, CATEGORY, DIFFICULTY
    val categoryId: String = "general_culture",
    val difficulty: String = "hard",
    val scheduleLabelAr: String = "",
    val maxParticipants: Int = 64,
    val participantIds: List<String> = emptyList(),
    val rulesAr: String = "",
    val prizeAr: String = "",
    val status: String = "OPEN" // OPEN, ACTIVE, COMPLETED
)

object LeaderboardLogic {
    val TOP_TIERS = listOf(1, 3, 4, 10, 100)

    fun sliceTop(entries: List<LeaderboardEntry>, topLimit: Int): List<LeaderboardEntry> {
        val safeLimit = topLimit.coerceIn(1, 100)
        return entries.take(safeLimit).mapIndexed { idx, e -> e.copy(rank = idx + 1) }
    }

    fun rankAndSort(entries: List<LeaderboardEntry>, scope: String): List<LeaderboardEntry> {
        val sorted = when (scope) {
            "weekly" -> entries.sortedWith(compareByDescending<LeaderboardEntry> { it.weeklyScore }.thenByDescending { it.rankScore })
            "monthly" -> entries.sortedWith(compareByDescending<LeaderboardEntry> { it.monthlyScore }.thenByDescending { it.rankScore })
            "category" -> entries.sortedWith(compareByDescending<LeaderboardEntry> { it.categoryScore }.thenByDescending { it.rankScore })
            else -> entries.sortedWith(compareByDescending<LeaderboardEntry> { it.rankScore }.thenByDescending { it.wins })
        }
        return sorted.mapIndexed { idx, e -> e.copy(rank = idx + 1) }
    }
}

data class MatchHistoryEntry(
    val matchId: String = "",
    val categoryId: String = "",
    val categoryNameAr: String = "",
    val categoryNameEn: String = "",
    val difficulty: String = "medium",
    val status: String = "COMPLETED",
    val isWinner: Boolean = false,
    val score: Int = 0,
    val correctAnswers: Int = 0,
    val totalAnswers: Int = 0,
    val xpEarned: Int = 0,
    val tieBreakerRounds: Int = 0,
    val startedAt: String = ""
)

data class NotificationDto(
    val id: String = "",
    val type: String = "",
    val titleAr: String = "",
    val titleEn: String = "",
    val bodyAr: String = "",
    val bodyEn: String = "",
    val isRead: Boolean = false,
    val createdAt: String = ""
)

data class IceServerConfig(
    val urls: Any? = null,
    val username: String? = null,
    val credential: String? = null
)

data class GameRoomDto(
    val id: String = "",
    val code: String = "",
    val gameType: String = "DOMINO", // DOMINO | LUDO | BILLIARDS
    val visibility: String = "PRIVATE", // PRIVATE | PUBLIC
    val status: String = "WAITING", // WAITING | PLAYING | FINISHED
    val hostId: String = "",
    val hostName: String = "",
    val maxPlayers: Int = 2,
    val playerIds: List<String> = emptyList(),
    val playerNames: Map<String, String> = emptyMap(),
    val lastHeartbeats: Map<String, Long> = emptyMap(),
    val stateJson: String = "",
    val stateVersion: Long = 0L,
    val winnerId: String? = null,
    val updatedAtMs: Long = 0L
)

data class MiniGameStateWriteResult(
    val accepted: Boolean,
    val authoritativeRoom: GameRoomDto? = null,
    val conflictReason: String? = null
)

data class GameInviteDto(
    val id: String = "",
    val gameType: String = "DOMINO", // DOMINO | LUDO | BILLIARDS
    val roomId: String = "",
    val roomCode: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val receiverId: String = "",
    val status: String = "PENDING", // PENDING | ACCEPTED | REJECTED
    val createdAtMs: Long = 0L
)

/**
 * Dedicated 1-on-1 Private Voice Call session stored in Firestore `direct_calls/{callId}`
 * with isolated WebRTC signaling subcollection `direct_calls/{callId}/signals`!
 */
data class DirectCallDto(
    val id: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val callerPhotoUrl: String? = null,
    val calleeId: String = "",
    val calleeName: String = "",
    val calleePhotoUrl: String? = null,
    val status: String = "RINGING", // RINGING | ACCEPTED | REJECTED | ENDED | MISSED
    val createdAtMs: Long = 0L,
    val acceptedAtMs: Long = 0L,
    val endedAtMs: Long = 0L
)
