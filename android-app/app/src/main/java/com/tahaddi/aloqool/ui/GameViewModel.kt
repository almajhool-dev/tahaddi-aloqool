package com.tahaddi.aloqool.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tahaddi.aloqool.data.local.SessionStore
import com.tahaddi.aloqool.data.model.*
import com.tahaddi.aloqool.data.network.ApiClient
import com.tahaddi.aloqool.data.realtime.RealtimeEvent
import com.tahaddi.aloqool.data.realtime.SocketManager
import com.tahaddi.aloqool.data.voice.VoiceChatManager
import com.tahaddi.aloqool.service.GoogleAuthHelper
import com.tahaddi.aloqool.service.NotificationHelper
import com.tahaddi.aloqool.service.SoundEffectsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class SetupDraft(
    val mode: String = "CREATE_PRIVATE", // CREATE_PRIVATE | CREATE_PUBLIC | CHALLENGE | EDIT_ROOM
    val targetFriendId: String? = null,
    val targetFriendName: String? = null,
    val editingRoomId: String? = null,
    val roomName: String = "",
    val categoryId: String = "general_culture",
    val difficulty: String = "medium",
    val roundsPerPlayer: Int = 5,
    val timeLimitSeconds: Int = 25,
    val maxPlayers: Int = 2,
    val allowEmbarrassing: Boolean = false,
    val voiceEnabled: Boolean = true
)

data class UiState(
    val initialized: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val info: String? = null,
    val user: UserProfile? = null,
    val language: String = "ar",
    val isDarkTheme: Boolean = true,
    val soundEnabled: Boolean = true,
    val serverUrl: String = "",
    val socketConnected: Boolean = false,

    val friendsPayload: FriendsPayload = FriendsPayload(),
    val searchResults: List<PlayerSummary> = emptyList(),
    val challenges: List<ChallengeItem> = emptyList(),
    val pendingChallenge: ChallengeItem? = null,
    val categories: List<CategoryItem> = emptyList(),
    val publicRooms: List<RoomDto> = emptyList(),
    val leaderboard: List<LeaderboardEntry> = emptyList(),
    val leaderboardScope: String = "global",
    val allBadges: List<BadgeDto> = emptyList(),
    val matchHistory: List<MatchHistoryEntry> = emptyList(),
    val notifications: List<NotificationDto> = emptyList(),

    val setupDraft: SetupDraft = SetupDraft(),
    val activeRoom: RoomDto? = null,
    val roomMessages: List<RoomChatMessage> = emptyList(),

    val activeMatch: MatchSnapshotDto? = null,
    val lastTurnResult: TurnResultDto? = null,
    val pendingOpenVote: RealtimeEvent.OpenAnswerSubmitted? = null,
    val tieBreakerBannerRound: Int = 0,
    val turnRemainingSeconds: Int = 0,
    val matchEnded: MatchEndedDto? = null,
    val navigationTrigger: String? = null,
    val remoteConfig: Map<String, String> = emptyMap()
) {
    val forceUpdateRequired: Boolean
        get() {
            val minVer = remoteConfig["appMinVersionCode"]?.toIntOrNull() ?: 0
            val forced = remoteConfig["forceUpdate"] == "true"
            return (minVer > com.tahaddi.aloqool.BuildConfig.VERSION_CODE) ||
                (forced && (remoteConfig["appLatestVersionName"]?.isNotBlank() == true) &&
                    remoteConfig["appLatestVersionName"] != com.tahaddi.aloqool.BuildConfig.VERSION_NAME)
        }
    val maintenanceMode: Boolean
        get() = remoteConfig["maintenanceMode"] == "true"
}

class GameViewModel(application: Application) : AndroidViewModel(application) {
    val session = SessionStore(application)
    val api = ApiClient(session)
    val socket = SocketManager(session)
    val voice = VoiceChatManager(application, socket)
    val sounds = SoundEffectsManager(application, session)

    private val _state = MutableStateFlow(
        UiState(
            language = session.language,
            isDarkTheme = session.isDarkTheme,
            soundEnabled = session.soundEnabled,
            serverUrl = session.serverUrl,
            user = session.getCachedUser()
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    val inVoice: StateFlow<Boolean> = voice.inVoice
    val micMuted: StateFlow<Boolean> = voice.micMuted
    val locallyMutedPeers: StateFlow<Set<String>> = voice.locallyMutedPeers

    private var timerJob: Job? = null

    init {
        observeSocket()
        bootstrap()
    }

    private fun bootstrap() {
        viewModelScope.launch {
            // Always check live Remote Config & Force Update status from production server
            runCatching { api.fetchPublicConfig() }
                .onSuccess { cfg -> _state.update { it.copy(remoteConfig = cfg) } }

            if (session.accessToken.isNotBlank()) {
                runCatching { api.fetchMe() }
                    .onSuccess { user ->
                        _state.update {
                            it.copy(
                                initialized = true,
                                user = user,
                                language = user.language,
                                isDarkTheme = user.theme != "light",
                                soundEnabled = user.soundEnabled
                            )
                        }
                        session.language = user.language
                        session.isDarkTheme = user.theme != "light"
                        session.soundEnabled = user.soundEnabled
                        socket.connect()
                        refreshHomeData()
                    }
                    .onFailure {
                        _state.update { it.copy(initialized = true) }
                    }
            } else {
                delay(700)
                _state.update { it.copy(initialized = true) }
            }
        }
    }

    private fun observeSocket() {
        viewModelScope.launch {
            socket.connected.collect { ok ->
                _state.update { it.copy(socketConnected = ok) }
            }
        }

        viewModelScope.launch {
            socket.events.collect { event ->
                when (event) {
                    is RealtimeEvent.RoomUpdated -> {
                        _state.update { it.copy(activeRoom = event.room) }
                    }
                    is RealtimeEvent.RoomClosed -> {
                        if (_state.value.activeRoom?.id == event.roomId) {
                            voice.leaveVoiceChannel()
                            _state.update {
                                it.copy(activeRoom = null, activeMatch = null, navigationTrigger = "home")
                            }
                        }
                    }
                    is RealtimeEvent.ChatMessage -> {
                        _state.update { it.copy(roomMessages = (it.roomMessages + event.message).takeLast(80)) }
                    }
                    is RealtimeEvent.ChallengeReceived -> {
                        sounds.playJoin()
                        refreshChallenges()
                        NotificationHelper.showNotification(
                            getApplication(),
                            if (_state.value.language == "en") "New Challenge!" else "تحدّي جديد!",
                            if (_state.value.language == "en") "${event.senderName} challenged you!"
                            else "يتحداك ${event.senderName} في مباراة مباشرة!"
                        )
                    }
                    is RealtimeEvent.ChallengeAccepted -> {
                        sounds.playJoin()
                        enterRoom(event.room)
                        _state.update { it.copy(pendingChallenge = null, navigationTrigger = "room_lobby") }
                    }
                    is RealtimeEvent.ChallengeRejected -> {
                        _state.update {
                            it.copy(
                                pendingChallenge = null,
                                info = if (it.language == "en") "Challenge declined" else "تم رفض التحدي",
                                navigationTrigger = "challenges"
                            )
                        }
                    }
                    is RealtimeEvent.MatchStarted -> {
                        sounds.playJoin()
                        _state.update {
                            it.copy(
                                activeMatch = event.snapshot,
                                lastTurnResult = null,
                                pendingOpenVote = null,
                                tieBreakerBannerRound = 0,
                                matchEnded = null,
                                navigationTrigger = "match"
                            )
                        }
                        startCountdown(event.snapshot.timeLimitSeconds)
                    }
                    is RealtimeEvent.TurnStarted -> {
                        _state.update { curr ->
                            val m = curr.activeMatch ?: return@update curr
                            val nextTurn = MatchTurnDto(
                                turnNumber = event.turnNumber,
                                roundNumber = event.roundNumber,
                                isTieBreaker = event.isTieBreaker,
                                playerId = event.playerId,
                                phase = "ANSWERING",
                                remainingMs = event.timeLimitSeconds * 1000L,
                                question = event.question
                            )
                            curr.copy(
                                activeMatch = m.copy(
                                    status = if (event.isTieBreaker) "TIE_BREAKER" else "ACTIVE",
                                    roundNumber = event.roundNumber,
                                    tieBreakerRounds = event.tieBreakerRound,
                                    currentTurn = nextTurn
                                ),
                                pendingOpenVote = null
                            )
                        }
                        startCountdown(event.timeLimitSeconds)
                    }
                    is RealtimeEvent.OpenAnswerSubmitted -> {
                        _state.update { it.copy(pendingOpenVote = event) }
                    }
                    is RealtimeEvent.TurnResult -> {
                        timerJob?.cancel()
                        if (event.result.isCorrect) sounds.playCorrect() else sounds.playWrong()
                        _state.update { curr ->
                            val m = curr.activeMatch
                            val updatedPlayers = m?.players?.map { p ->
                                val scoreMatch = event.result.scores.find { it.userId == p.userId }
                                if (scoreMatch != null) p.copy(score = scoreMatch.score, correctAnswers = scoreMatch.correctAnswers)
                                else p
                            } ?: emptyList()
                            curr.copy(
                                activeMatch = m?.copy(players = updatedPlayers),
                                lastTurnResult = event.result,
                                pendingOpenVote = null
                            )
                        }
                    }
                    is RealtimeEvent.TieBreakerStarted -> {
                        sounds.playJoin()
                        _state.update { it.copy(tieBreakerBannerRound = event.round) }
                    }
                    is RealtimeEvent.MatchEnded -> {
                        timerJob?.cancel()
                        val myId = _state.value.user?.id
                        if (event.ended.winnerId == myId) sounds.playWin() else sounds.playLose()
                        _state.update {
                            it.copy(
                                activeMatch = null,
                                matchEnded = event.ended,
                                pendingOpenVote = null,
                                navigationTrigger = "match_result"
                            )
                        }
                        refreshProfile()
                    }
                    is RealtimeEvent.MatchStateSync -> {
                        val first = event.matches.firstOrNull()
                        if (first != null) {
                            _state.update {
                                it.copy(activeMatch = first, navigationTrigger = "match")
                            }
                            startCountdown((first.currentTurn?.remainingMs ?: 20000L).toInt() / 1000)
                        }
                    }
                    is RealtimeEvent.PlayerConnection -> {
                        _state.update { curr ->
                            val m = curr.activeMatch ?: return@update curr
                            curr.copy(
                                activeMatch = m.copy(
                                    players = m.players.map { p ->
                                        if (p.userId == event.userId) p.copy(connected = event.connected) else p
                                    }
                                )
                            )
                        }
                    }
                    is RealtimeEvent.NotificationArrived -> {
                        val n = event.notification
                        _state.update { it.copy(notifications = listOf(n) + it.notifications) }
                        val isEn = _state.value.language == "en"
                        NotificationHelper.showNotification(
                            getApplication(),
                            if (isEn) n.titleEn else n.titleAr,
                            if (isEn) n.bodyEn else n.bodyAr
                        )
                    }
                    is RealtimeEvent.AppConfigUpdated -> {
                        _state.update { it.copy(remoteConfig = event.settings) }
                    }
                    is RealtimeEvent.VoicePeerJoined -> Unit
                    is RealtimeEvent.VoicePeerLeft -> voice.handlePeerLeft(event.userId)
                    is RealtimeEvent.WebRtcOffer -> voice.handleIncomingOffer(event.roomId, event.fromUserId, event.sdp)
                    is RealtimeEvent.WebRtcAnswer -> voice.handleIncomingAnswer(event.roomId, event.fromUserId, event.sdp)
                    is RealtimeEvent.WebRtcIceCandidate -> voice.handleIncomingIce(event.roomId, event.fromUserId, event.candidate)
                }
            }
        }
    }

    private fun startCountdown(seconds: Int) {
        timerJob?.cancel()
        _state.update { it.copy(turnRemainingSeconds = seconds.coerceAtLeast(1)) }
        timerJob = viewModelScope.launch {
            var remaining = seconds.coerceAtLeast(1)
            while (remaining > 0) {
                delay(1000)
                remaining -= 1
                _state.update { it.copy(turnRemainingSeconds = remaining) }
                if (remaining in 1..5) sounds.playTick()
            }
        }
    }

    fun consumeNavigationTrigger() {
        _state.update { it.copy(navigationTrigger = null) }
    }

    fun clearBanner() {
        _state.update { it.copy(error = null, info = null) }
    }

    fun signInWithGoogle(activityContext: Context) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val tokenResult = GoogleAuthHelper(activityContext).signInAndGetIdToken(null)
            tokenResult.fold(
                onSuccess = { idToken ->
                    runCatching { api.signInWithGoogle(idToken) }
                        .onSuccess { authRes ->
                            _state.update {
                                it.copy(
                                    loading = false,
                                    user = authRes.user,
                                    navigationTrigger = if (authRes.user.needsProfileSetup) "profile_setup" else "home"
                                )
                            }
                            socket.connect()
                            refreshHomeData()
                        }
                        .onFailure { err ->
                            val msg = if (_state.value.language == "en") {
                                "Could not reach game server. Try Instant 3D Mode or retry shortly."
                            } else {
                                "تعذّر الاتصال بالسيرفر الآن — يمكنك اللعب فوراً في وضع التحدّي 3D أو المحاولة بعد ثوانٍ."
                            }
                            _state.update { it.copy(loading = false, error = err.message?.takeIf { it.contains("BANNED") } ?: msg) }
                        }
                },
                onFailure = {
                    val friendly = if (_state.value.language == "en") {
                        "Google Sign-In is being activated on this build. Use Play Now 3D right away!"
                    } else {
                        "تسجيل Google بانتظار ربط OAuth Client ID في لوحة Google — يمكنك الضغط على (العب الآن 3D) فوراً!"
                    }
                    _state.update { it.copy(loading = false, error = friendly) }
                }
            )
        }
    }

    fun refreshHomeData() {
        refreshProfile()
        refreshCategories()
        refreshFriends()
        refreshChallenges()
        refreshPublicRooms()
        refreshLeaderboard(_state.value.leaderboardScope)
        refreshNotifications()
    }

    fun refreshProfile() = launchSafe {
        val user = api.fetchMe()
        val badges = runCatching { api.getBadges() }.getOrDefault(emptyList())
        val history = runCatching { api.getMatchHistory() }.getOrDefault(emptyList())
        _state.update { it.copy(user = user, allBadges = badges, matchHistory = history) }
    }

    fun saveProfile(displayName: String, username: String, bio: String, navigateHomeAfter: Boolean = false) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching {
                api.updateProfile(displayName = displayName, username = username, bio = bio)
            }.onSuccess { user ->
                _state.update {
                    it.copy(
                        loading = false,
                        user = user,
                        info = if (it.language == "en") "Profile saved" else "تم حفظ الملف الشخصي",
                        navigationTrigger = if (navigateHomeAfter) "home" else null
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(loading = false, error = err.message) }
            }
        }
    }

    fun uploadAvatarFromUri(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    val stream = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Cannot read image")
                    val bmp = BitmapFactory.decodeStream(stream)
                    stream.close()
                    val scaled = Bitmap.createScaledBitmap(bmp, 512, 512, true)
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
                    out.toByteArray()
                }
                api.uploadAvatar(bytes, "image/jpeg")
            }.onSuccess { user ->
                _state.update {
                    it.copy(
                        loading = false,
                        user = user,
                        info = if (it.language == "en") "Avatar updated" else "تم تحديث الصورة الشخصية"
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(loading = false, error = err.message) }
            }
        }
    }

    fun updatePreferences(
        language: String? = null,
        isDarkTheme: Boolean? = null,
        soundEnabled: Boolean? = null,
        allowEmbarrassing: Boolean? = null
    ) {
        language?.let { session.language = it }
        isDarkTheme?.let { session.isDarkTheme = it }
        soundEnabled?.let { session.soundEnabled = it }
        _state.update {
            it.copy(
                language = language ?: it.language,
                isDarkTheme = isDarkTheme ?: it.isDarkTheme,
                soundEnabled = soundEnabled ?: it.soundEnabled
            )
        }
        launchSafe {
            val updated = api.updateProfile(
                language = language,
                theme = isDarkTheme?.let { if (it) "dark" else "light" },
                soundEnabled = soundEnabled,
                allowEmbarrassing = allowEmbarrassing
            )
            _state.update { it.copy(user = updated) }
            if (allowEmbarrassing != null) refreshCategories()
        }
    }

    fun searchUsers(query: String) = launchSafe {
        val list = if (query.trim().length >= 2) api.searchUsers(query.trim()) else emptyList()
        _state.update { it.copy(searchResults = list) }
    }

    fun refreshFriends() = launchSafe {
        val payload = api.getFriends()
        _state.update { it.copy(friendsPayload = payload) }
    }

    fun sendFriendRequest(targetUserId: String) = launchSafe {
        api.sendFriendRequest(targetUserId)
        _state.update { it.copy(info = if (it.language == "en") "Friend request sent" else "تم إرسال طلب الصداقة") }
        refreshFriends()
    }

    fun acceptFriend(friendshipId: String) = launchSafe {
        api.acceptFriendRequest(friendshipId)
        refreshFriends()
    }

    fun rejectFriend(friendshipId: String) = launchSafe {
        api.rejectFriendRequest(friendshipId)
        refreshFriends()
    }

    fun refreshChallenges() = launchSafe {
        val list = api.getChallenges()
        _state.update { it.copy(challenges = list) }
    }

    fun startChallengeFlow(friend: PlayerSummary) {
        _state.update {
            it.copy(
                setupDraft = SetupDraft(
                    mode = "CHALLENGE",
                    targetFriendId = friend.id,
                    targetFriendName = friend.displayName,
                    allowEmbarrassing = it.user?.allowEmbarrassing == true
                ),
                navigationTrigger = "category_select"
            )
        }
        refreshCategories()
    }

    fun startCreateRoomFlow(visibility: String) {
        _state.update {
            it.copy(
                setupDraft = SetupDraft(
                    mode = if (visibility == "PUBLIC") "CREATE_PUBLIC" else "CREATE_PRIVATE",
                    maxPlayers = if (visibility == "PUBLIC") 4 else 2,
                    allowEmbarrassing = it.user?.allowEmbarrassing == true
                ),
                navigationTrigger = "category_select"
            )
        }
        refreshCategories()
    }

    fun updateSetupDraft(transform: (SetupDraft) -> SetupDraft) {
        _state.update { it.copy(setupDraft = transform(it.setupDraft)) }
    }

    fun confirmSetupAndProceed() {
        val draft = _state.value.setupDraft
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching {
                when (draft.mode) {
                    "CHALLENGE" -> {
                        val ch = api.sendChallenge(
                            receiverId = draft.targetFriendId!!,
                            categoryId = draft.categoryId,
                            difficulty = draft.difficulty,
                            roundsPerPlayer = draft.roundsPerPlayer,
                            timeLimitSeconds = draft.timeLimitSeconds
                        )
                        _state.update {
                            it.copy(loading = false, pendingChallenge = ch, navigationTrigger = "challenge_waiting")
                        }
                        refreshChallenges()
                    }
                    "EDIT_ROOM" -> {
                        val updated = api.updateRoomSettings(
                            roomId = draft.editingRoomId!!,
                            categoryId = draft.categoryId,
                            difficulty = draft.difficulty,
                            roundsPerPlayer = draft.roundsPerPlayer,
                            timeLimitSeconds = draft.timeLimitSeconds,
                            allowEmbarrassing = draft.allowEmbarrassing
                        )
                        _state.update { it.copy(loading = false, activeRoom = updated, navigationTrigger = "room_lobby") }
                    }
                    else -> {
                        val room = api.createRoom(
                            name = draft.roomName,
                            visibility = if (draft.mode == "CREATE_PUBLIC") "PUBLIC" else "PRIVATE",
                            maxPlayers = draft.maxPlayers,
                            categoryId = draft.categoryId,
                            difficulty = draft.difficulty,
                            roundsPerPlayer = draft.roundsPerPlayer,
                            timeLimitSeconds = draft.timeLimitSeconds,
                            allowEmbarrassing = draft.allowEmbarrassing,
                            voiceEnabled = draft.voiceEnabled
                        )
                        enterRoom(room)
                        _state.update { it.copy(loading = false, navigationTrigger = "room_lobby") }
                    }
                }
            }.onFailure { err ->
                _state.update { it.copy(loading = false, error = err.message) }
            }
        }
    }

    fun acceptChallenge(challengeId: String) = launchSafe {
        val room = api.acceptChallenge(challengeId)
        enterRoom(room)
        _state.update { it.copy(navigationTrigger = "room_lobby") }
        refreshChallenges()
    }

    fun rejectChallenge(challengeId: String) = launchSafe {
        api.rejectChallenge(challengeId)
        refreshChallenges()
    }

    fun joinRoomByCode(code: String) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching { api.joinRoomByCode(code) }
                .onSuccess { (room, activeMatch) ->
                    enterRoom(room)
                    _state.update {
                        it.copy(
                            loading = false,
                            activeMatch = activeMatch,
                            navigationTrigger = if (activeMatch != null) "match" else "room_lobby"
                        )
                    }
                }
                .onFailure { err -> _state.update { it.copy(loading = false, error = err.message) } }
        }
    }

    fun joinPublicRoom(roomId: String) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching { api.joinRoom(roomId) }
                .onSuccess { (room, activeMatch) ->
                    enterRoom(room)
                    _state.update {
                        it.copy(
                            loading = false,
                            activeMatch = activeMatch,
                            navigationTrigger = if (activeMatch != null) "match" else "room_lobby"
                        )
                    }
                }
                .onFailure { err -> _state.update { it.copy(loading = false, error = err.message) } }
        }
    }

    private fun enterRoom(room: RoomDto) {
        sounds.playJoin()
        _state.update { it.copy(activeRoom = room, roomMessages = emptyList()) }
        socket.subscribeRoom(room.id) { freshRoom, msgs, liveMatch ->
            _state.update {
                it.copy(
                    activeRoom = freshRoom ?: room,
                    roomMessages = msgs,
                    activeMatch = liveMatch ?: it.activeMatch
                )
            }
        }
    }

    fun leaveActiveRoom() {
        val roomId = _state.value.activeRoom?.id ?: return
        voice.leaveVoiceChannel()
        launchSafe { api.leaveRoom(roomId) }
        _state.update { it.copy(activeRoom = null, activeMatch = null, roomMessages = emptyList(), navigationTrigger = "home") }
    }

    fun toggleReady() {
        val room = _state.value.activeRoom ?: return
        val me = room.members.find { it.userId == _state.value.user?.id } ?: return
        socket.setReady(room.id, !me.isReady)
    }

    fun inviteFriendToActiveRoom(friendUserId: String) = launchSafe {
        val roomId = _state.value.activeRoom?.id ?: return@launchSafe
        api.inviteToRoom(roomId, friendUserId)
        _state.update { it.copy(info = if (it.language == "en") "Invite sent!" else "تم إرسال الدعوة بنجاح!") }
    }

    fun sendRoomChat(text: String) {
        val roomId = _state.value.activeRoom?.id ?: return
        if (text.isBlank()) return
        socket.sendChat(roomId, text.trim())
    }

    fun startActiveRoomMatch() {
        val roomId = _state.value.activeRoom?.id ?: return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching { api.startMatch(roomId) }
                .onSuccess { _state.update { it.copy(loading = false) } }
                .onFailure { err -> _state.update { it.copy(loading = false, error = err.message) } }
        }
    }

    fun submitObjectiveAnswer(optionIndex: Int) {
        val match = _state.value.activeMatch ?: return
        val turn = match.currentTurn ?: return
        socket.submitObjectiveAnswer(match.matchId, turn.turnNumber, optionIndex) { ok, err ->
            if (!ok && !err.isNullOrBlank()) {
                _state.update { it.copy(error = err) }
            }
        }
    }

    fun submitOpenAnswer(text: String) {
        val match = _state.value.activeMatch ?: return
        val turn = match.currentTurn ?: return
        socket.submitOpenAnswer(match.matchId, turn.turnNumber, text) { ok, err ->
            if (!ok && !err.isNullOrBlank()) {
                _state.update { it.copy(error = err) }
            }
        }
    }

    fun submitOpenVote(scores: Map<String, Int>) {
        val voteEvent = _state.value.pendingOpenVote ?: return
        socket.submitOpenVote(voteEvent.matchId, voteEvent.turnNumber, scores) { ok, err ->
            if (ok) {
                _state.update { it.copy(pendingOpenVote = null) }
            } else if (!err.isNullOrBlank()) {
                _state.update { it.copy(error = err) }
            }
        }
    }

    fun joinRoomVoice() {
        val roomId = _state.value.activeRoom?.id ?: return
        voice.joinVoiceChannel(roomId)
    }

    fun leaveRoomVoice() = voice.leaveVoiceChannel()
    fun toggleMicMute() = voice.toggleMicMute()
    fun toggleMutePeer(peerUserId: String) = voice.toggleMuteRemotePeer(peerUserId)

    fun refreshCategories(includeSensitive: Boolean? = null) = launchSafe {
        val list = api.getCategories(includeSensitive)
        _state.update { it.copy(categories = list) }
    }

    fun refreshPublicRooms() = launchSafe {
        val list = api.getPublicRooms()
        _state.update { it.copy(publicRooms = list) }
    }

    fun refreshLeaderboard(scope: String) = launchSafe {
        val list = api.getLeaderboard(scope)
        _state.update { it.copy(leaderboardScope = scope, leaderboard = list) }
    }

    fun refreshNotifications() = launchSafe {
        val list = api.getNotifications()
        _state.update { it.copy(notifications = list) }
    }

    fun markAllNotificationsRead() = launchSafe {
        api.markNotificationsRead()
        refreshNotifications()
    }

    fun submitReport(targetType: String, targetId: String, reason: String, details: String) = launchSafe {
        api.submitReport(targetType, targetId, reason, details)
        _state.update { it.copy(info = if (it.language == "en") "Report submitted" else "تم إرسال البلاغ للمراجعة") }
    }

    fun logout() {
        voice.leaveVoiceChannel()
        socket.disconnect()
        session.clearSession()
        _state.update {
            it.copy(
                user = null,
                activeRoom = null,
                activeMatch = null,
                matchEnded = null,
                navigationTrigger = "login"
            )
        }
    }

    private fun launchSafe(block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }.onFailure { err ->
                _state.update { it.copy(error = err.message) }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        voice.leaveVoiceChannel()
        socket.disconnect()
        sounds.release()
    }
}
