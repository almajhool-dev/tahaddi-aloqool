package com.tahaddi.aloqool.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.ListenerRegistration
import com.tahaddi.aloqool.BuildConfig
import com.tahaddi.aloqool.data.firebase.FirebaseGameService
import com.tahaddi.aloqool.data.local.SessionStore
import com.tahaddi.aloqool.data.model.*
import com.tahaddi.aloqool.data.realtime.RealtimeEvent
import com.tahaddi.aloqool.data.voice.VoiceChatManager
import com.tahaddi.aloqool.data.voice.VoiceSignalTransport
import com.tahaddi.aloqool.service.GoogleAuthHelper
import com.tahaddi.aloqool.service.NotificationHelper
import com.tahaddi.aloqool.service.SoundEffectsManager
import com.tahaddi.aloqool.service.findActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream

data class SetupDraft(
    val mode: String = "CREATE_PRIVATE",
    val targetFriendId: String? = null,
    val targetFriendName: String? = null,
    val editingRoomId: String? = null,
    val roomName: String = "",
    val categoryId: String = "religious_islamic",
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
    val socketConnected: Boolean = true,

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
            return (minVer > BuildConfig.VERSION_CODE) ||
                (forced && !remoteConfig["appLatestVersionName"].isNullOrBlank() &&
                    remoteConfig["appLatestVersionName"] != BuildConfig.VERSION_NAME)
        }
    val maintenanceMode: Boolean
        get() = remoteConfig["maintenanceMode"] == "true"
}

class GameViewModel(application: Application) : AndroidViewModel(application) {
    val session = SessionStore(application)
    val firebase = FirebaseGameService(application, session)
    val sounds = SoundEffectsManager(application, session)

    private val voiceTransport = object : VoiceSignalTransport {
        override fun onJoinVoice(roomId: String, onPeersReady: (List<String>) -> Unit) {
            val myUid = firebase.currentUid() ?: return
            viewModelScope.launch {
                runCatching {
                    firebase.updateRoomMemberFlag(roomId, myUid) { it.copy(inVoice = true, isMicMuted = false) }
                }
                val peers = _state.value.activeRoom?.members
                    ?.filter { it.inVoice && it.userId != myUid }
                    ?.map { it.userId }
                    ?: emptyList()
                onPeersReady(peers)
            }
        }

        override fun onLeaveVoice(roomId: String) {
            val myUid = firebase.currentUid() ?: return
            viewModelScope.launch {
                runCatching {
                    firebase.updateRoomMemberFlag(roomId, myUid) { it.copy(inVoice = false, isMicMuted = false) }
                }
            }
        }

        override fun onMuteChanged(roomId: String, isMuted: Boolean) {
            val myUid = firebase.currentUid() ?: return
            viewModelScope.launch {
                runCatching {
                    firebase.updateRoomMemberFlag(roomId, myUid) { it.copy(isMicMuted = isMuted) }
                }
            }
        }

        override fun sendOffer(roomId: String, targetUserId: String, sdp: JSONObject) {
            firebase.sendVoiceSignal(roomId, targetUserId, "offer", sdp)
        }

        override fun sendAnswer(roomId: String, targetUserId: String, sdp: JSONObject) {
            firebase.sendVoiceSignal(roomId, targetUserId, "answer", sdp)
        }

        override fun sendIce(roomId: String, targetUserId: String, candidate: JSONObject) {
            firebase.sendVoiceSignal(roomId, targetUserId, "ice", candidate)
        }
    }

    val voice = VoiceChatManager(application, voiceTransport)

    private val _state = MutableStateFlow(
        UiState(
            language = session.language,
            isDarkTheme = session.isDarkTheme,
            soundEnabled = session.soundEnabled,
            categories = firebase.questionEngine.categories,
            user = session.getCachedUser()
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    val inVoice: StateFlow<Boolean> = voice.inVoice
    val micMuted: StateFlow<Boolean> = voice.micMuted
    val locallyMutedPeers: StateFlow<Set<String>> = voice.locallyMutedPeers

    private var configListener: ListenerRegistration? = null
    private var notifListener: ListenerRegistration? = null
    private var challengeListener: ListenerRegistration? = null
    private var pendingChallengeListener: ListenerRegistration? = null
    private var roomListener: ListenerRegistration? = null
    private var roomMsgListener: ListenerRegistration? = null
    private var voiceSignalListener: ListenerRegistration? = null
    private var matchListener: ListenerRegistration? = null
    private var timerJob: Job? = null
    private var lastObservedTurnKey: String = ""

    init {
        configListener = firebase.observeRemoteConfig { cfg ->
            _state.update { it.copy(remoteConfig = cfg) }
        }
        bootstrap()
    }

    private fun bootstrap() {
        viewModelScope.launch {
            if (firebase.currentUid() != null) {
                runCatching { firebase.fetchMe() }
                    .onSuccess { user ->
                        _state.update {
                            it.copy(
                                initialized = true,
                                user = user,
                                language = user.language,
                                isDarkTheme = user.theme != "light",
                                soundEnabled = user.soundEnabled,
                                socketConnected = true
                            )
                        }
                        attachUserListeners()
                        refreshHomeData()
                    }
                    .onFailure {
                        _state.update { it.copy(initialized = true, user = null) }
                    }
            } else {
                delay(650)
                _state.update { it.copy(initialized = true, user = null) }
            }
        }
    }

    private fun attachUserListeners() {
        notifListener?.remove()
        notifListener = firebase.observeNotifications { list ->
            val prevIds = _state.value.notifications.map { it.id }.toSet()
            val newest = list.firstOrNull { !it.isRead && !prevIds.contains(it.id) }
            if (newest != null && prevIds.isNotEmpty()) {
                val isEn = _state.value.language == "en"
                NotificationHelper.showNotification(
                    getApplication(),
                    if (isEn) newest.titleEn else newest.titleAr,
                    if (isEn) newest.bodyEn else newest.bodyAr
                )
            }
            _state.update { it.copy(notifications = list) }
        }

        challengeListener?.remove()
        challengeListener = firebase.observeChallenges { _ ->
            refreshChallenges()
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
            val signInResult = tokenResult.fold(
                onSuccess = { idToken ->
                    runCatching { firebase.signInWithGoogleIdToken(idToken) }
                },
                onFailure = { credErr ->
                    if (credErr is androidx.credentials.exceptions.GetCredentialCancellationException) {
                        Result.failure(Exception("تم إلغاء تسجيل الدخول"))
                    } else {
                        val activity = activityContext.findActivity()
                        if (activity != null) {
                            runCatching { firebase.signInWithGoogleWebOAuth(activity) }
                        } else {
                            Result.failure(credErr)
                        }
                    }
                }
            )
            signInResult.onSuccess { user ->
                _state.update {
                    it.copy(
                        loading = false,
                        user = user,
                        socketConnected = true,
                        navigationTrigger = if (user.needsProfileSetup) "profile_setup" else "home"
                    )
                }
                attachUserListeners()
                refreshHomeData()
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        loading = false,
                        error = err.localizedMessage ?: "تعذّر تسجيل الدخول بواسطة Google، حاول مجدداً"
                    )
                }
            }
        }
    }

    fun refreshHomeData() {
        refreshProfile()
        refreshCategories()
        refreshFriends()
        refreshChallenges()
        refreshPublicRooms()
        refreshLeaderboard(_state.value.leaderboardScope)
    }

    fun refreshProfile() = launchSafe {
        val user = firebase.fetchMe()
        val badges = firebase.getBadges(user)
        val history = runCatching { firebase.getMatchHistory() }.getOrDefault(emptyList())
        _state.update { it.copy(user = user, allBadges = badges, matchHistory = history) }
    }

    fun saveProfile(displayName: String, username: String, bio: String, navigateHomeAfter: Boolean = false) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching {
                firebase.updateProfile(displayName = displayName, username = username, bio = bio)
            }.onSuccess { user ->
                _state.update {
                    it.copy(
                        loading = false,
                        user = user,
                        info = if (it.language == "en") "Profile saved" else "تم حفظ الملف الشخصي بنجاح",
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
                val dataUri = withContext(Dispatchers.IO) {
                    val stream = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("تعذّر قراءة الصورة")
                    val bmp = BitmapFactory.decodeStream(stream)
                    stream.close()
                    val scaled = Bitmap.createScaledBitmap(bmp, 180, 180, true)
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
                    "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                }
                firebase.updateProfile(photoDataUri = dataUri)
            }.onSuccess { user ->
                _state.update {
                    it.copy(loading = false, user = user, info = if (it.language == "en") "Avatar updated" else "تم تحديث صورتك الشخصية")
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
        if (firebase.currentUid() != null) {
            launchSafe {
                val updated = firebase.updateProfile(
                    language = language,
                    theme = isDarkTheme?.let { if (it) "dark" else "light" },
                    soundEnabled = soundEnabled,
                    allowEmbarrassing = allowEmbarrassing
                )
                _state.update { it.copy(user = updated) }
                if (allowEmbarrassing != null) refreshCategories()
            }
        }
    }

    fun searchUsers(query: String) = launchSafe {
        val list = firebase.searchUsers(query)
        _state.update { it.copy(searchResults = list) }
    }

    fun refreshFriends() = launchSafe {
        val payload = firebase.getFriends()
        _state.update { it.copy(friendsPayload = payload) }
    }

    fun sendFriendRequest(targetUserId: String) = launchSafe {
        firebase.sendFriendRequest(targetUserId, _state.value.user?.displayName ?: "لاعب")
        _state.update { it.copy(info = if (it.language == "en") "Friend request sent" else "تم إرسال طلب الصداقة") }
        refreshFriends()
    }

    fun acceptFriend(friendshipId: String) = launchSafe {
        firebase.respondFriendRequest(friendshipId, true, _state.value.user?.displayName ?: "لاعب")
        refreshFriends()
    }

    fun rejectFriend(friendshipId: String) = launchSafe {
        firebase.respondFriendRequest(friendshipId, false, _state.value.user?.displayName ?: "لاعب")
        refreshFriends()
    }

    fun refreshChallenges() = launchSafe {
        val list = firebase.getAllMyChallenges()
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
        val me = _state.value.user ?: return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching {
                when (draft.mode) {
                    "CHALLENGE" -> {
                        val ch = firebase.sendChallenge(
                            me = me,
                            receiverId = draft.targetFriendId!!,
                            receiverName = draft.targetFriendName ?: "صديق",
                            categoryId = draft.categoryId,
                            difficulty = draft.difficulty,
                            roundsPerPlayer = draft.roundsPerPlayer,
                            timeLimitSeconds = draft.timeLimitSeconds
                        )
                        _state.update {
                            it.copy(loading = false, pendingChallenge = ch, navigationTrigger = "challenge_waiting")
                        }
                        pendingChallengeListener?.remove()
                        pendingChallengeListener = firebase.observeChallengeById(ch.id) { updated ->
                            if (updated.status == "ACCEPTED" && !updated.roomId.isNullOrBlank()) {
                                pendingChallengeListener?.remove()
                                enterRoomById(updated.roomId)
                                _state.update { it.copy(pendingChallenge = null, navigationTrigger = "room_lobby") }
                            } else if (updated.status == "REJECTED") {
                                pendingChallengeListener?.remove()
                                _state.update {
                                    it.copy(
                                        pendingChallenge = null,
                                        info = if (it.language == "en") "Challenge declined" else "تم رفض التحدي",
                                        navigationTrigger = "challenges"
                                    )
                                }
                            }
                        }
                        refreshChallenges()
                    }
                    "EDIT_ROOM" -> {
                        val updated = firebase.updateRoomSettings(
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
                        val room = firebase.createRoom(
                            host = me,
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
        val me = _state.value.user ?: return@launchSafe
        val room = firebase.acceptChallenge(challengeId, me)
        enterRoom(room)
        _state.update { it.copy(navigationTrigger = "room_lobby") }
        refreshChallenges()
    }

    fun rejectChallenge(challengeId: String) = launchSafe {
        firebase.rejectChallenge(challengeId)
        refreshChallenges()
    }

    fun joinRoomByCode(code: String) {
        val me = _state.value.user ?: return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching { firebase.joinRoomByCode(code, me) }
                .onSuccess { room ->
                    enterRoom(room)
                    _state.update { it.copy(loading = false, navigationTrigger = "room_lobby") }
                }
                .onFailure { err -> _state.update { it.copy(loading = false, error = err.message) } }
        }
    }

    fun joinPublicRoom(roomId: String) {
        val me = _state.value.user ?: return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching { firebase.joinRoom(roomId, me) }
                .onSuccess { room ->
                    enterRoom(room)
                    _state.update { it.copy(loading = false, navigationTrigger = "room_lobby") }
                }
                .onFailure { err -> _state.update { it.copy(loading = false, error = err.message) } }
        }
    }

    private fun enterRoomById(roomId: String) {
        enterRoom(RoomDto(id = roomId))
    }

    private fun enterRoom(room: RoomDto) {
        sounds.playJoin()
        _state.update { it.copy(activeRoom = room, roomMessages = emptyList()) }

        roomListener?.remove()
        roomListener = firebase.observeRoom(room.id) { fresh ->
            if (fresh == null) {
                voice.leaveVoiceChannel()
                _state.update { it.copy(activeRoom = null, activeMatch = null, navigationTrigger = "home") }
                return@observeRoom
            }
            val prevMatchId = _state.value.activeRoom?.activeMatchId
            _state.update { it.copy(activeRoom = fresh) }
            if (!fresh.activeMatchId.isNullOrBlank() && fresh.activeMatchId != prevMatchId) {
                attachMatchListener(fresh.activeMatchId)
            }
        }

        roomMsgListener?.remove()
        roomMsgListener = firebase.observeRoomMessages(room.id) { msgs ->
            _state.update { it.copy(roomMessages = msgs) }
        }

        voiceSignalListener?.remove()
        voiceSignalListener = firebase.observeVoiceSignals(room.id) { fromUid, type, payload ->
            when (type) {
                "offer" -> voice.handleIncomingOffer(room.id, fromUid, payload)
                "answer" -> voice.handleIncomingAnswer(room.id, fromUid, payload)
                "ice" -> voice.handleIncomingIce(room.id, fromUid, payload)
            }
        }
    }

    private fun attachMatchListener(matchId: String) {
        matchListener?.remove()
        lastObservedTurnKey = ""
        _state.update { it.copy(matchEnded = null, lastTurnResult = null, navigationTrigger = "match") }

        matchListener = firebase.observeMatch(matchId) { snapshot, lastRes, ended ->
            if (ended != null) {
                timerJob?.cancel()
                matchListener?.remove()
                val myId = firebase.currentUid()
                if (ended.winnerId == myId) sounds.playWin() else sounds.playLose()
                _state.update {
                    it.copy(
                        activeMatch = null,
                        lastTurnResult = lastRes,
                        matchEnded = ended,
                        pendingOpenVote = null,
                        navigationTrigger = "match_result"
                    )
                }
                refreshProfile()
                return@observeMatch
            }
            if (snapshot != null) {
                val turn = snapshot.currentTurn
                val turnKey = "${snapshot.matchId}_${turn?.turnNumber}_${turn?.phase}"
                val openVote = if (turn?.phase == "VOTING" && !turn.openAnswerText.isNullOrBlank()) {
                    RealtimeEvent.OpenAnswerSubmitted(
                        matchId = snapshot.matchId,
                        turnNumber = turn.turnNumber,
                        playerId = turn.playerId,
                        openAnswerText = turn.openAnswerText,
                        criteria = turn.question.evaluationCriteria ?: emptyList()
                    )
                } else null

                _state.update {
                    it.copy(
                        activeMatch = snapshot,
                        lastTurnResult = lastRes,
                        pendingOpenVote = openVote,
                        tieBreakerBannerRound = snapshot.tieBreakerRounds
                    )
                }
                if (turnKey != lastObservedTurnKey && turn?.phase == "ANSWERING") {
                    lastObservedTurnKey = turnKey
                    if (lastRes != null) {
                        if (lastRes.isCorrect) sounds.playCorrect() else sounds.playWrong()
                    }
                    startCountdown(snapshot.matchId, snapshot.timeLimitSeconds, turn.playerId == firebase.currentUid())
                }
            }
        }
    }

    private fun startCountdown(matchId: String, seconds: Int, isMyTurn: Boolean) {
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
            if (isMyTurn) {
                runCatching { firebase.submitLiveObjectiveAnswer(matchId, -1, 0) }
            }
        }
    }

    fun leaveActiveRoom() {
        val roomId = _state.value.activeRoom?.id ?: return
        val uid = firebase.currentUid() ?: return
        voice.leaveVoiceChannel()
        roomListener?.remove()
        roomMsgListener?.remove()
        voiceSignalListener?.remove()
        matchListener?.remove()
        launchSafe { firebase.leaveRoom(roomId, uid) }
        _state.update { it.copy(activeRoom = null, activeMatch = null, roomMessages = emptyList(), navigationTrigger = "home") }
    }

    fun toggleReady() {
        val room = _state.value.activeRoom ?: return
        val uid = firebase.currentUid() ?: return
        launchSafe {
            firebase.updateRoomMemberFlag(room.id, uid) { it.copy(isReady = !it.isReady) }
        }
    }

    fun inviteFriendToActiveRoom(friendUserId: String) = launchSafe {
        val room = _state.value.activeRoom ?: return@launchSafe
        firebase.inviteFriendToRoom(room, friendUserId, _state.value.user?.displayName ?: "لاعب")
        _state.update { it.copy(info = if (it.language == "en") "Invite sent!" else "تم إرسال الدعوة بنجاح!") }
    }

    fun sendRoomChat(text: String) {
        val roomId = _state.value.activeRoom?.id ?: return
        val me = _state.value.user ?: return
        launchSafe { firebase.sendRoomMessage(roomId, me, text) }
    }

    fun startActiveRoomMatch() {
        val room = _state.value.activeRoom ?: return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching { firebase.startLiveMatch(room) }
                .onSuccess { matchId ->
                    _state.update { it.copy(loading = false) }
                    attachMatchListener(matchId)
                }
                .onFailure { err -> _state.update { it.copy(loading = false, error = err.message) } }
        }
    }

    fun submitObjectiveAnswer(optionIndex: Int) {
        val match = _state.value.activeMatch ?: return
        timerJob?.cancel()
        launchSafe {
            firebase.submitLiveObjectiveAnswer(match.matchId, optionIndex, _state.value.turnRemainingSeconds)
        }
    }

    fun submitOpenAnswer(text: String) {
        val match = _state.value.activeMatch ?: return
        timerJob?.cancel()
        launchSafe { firebase.submitLiveOpenAnswer(match.matchId, text) }
    }

    fun submitOpenVote(scores: Map<String, Int>) {
        val vote = _state.value.pendingOpenVote ?: return
        launchSafe {
            firebase.submitLiveOpenVote(vote.matchId, scores)
            _state.update { it.copy(pendingOpenVote = null) }
        }
    }

    fun joinRoomVoice() {
        val roomId = _state.value.activeRoom?.id ?: return
        voice.joinVoiceChannel(roomId)
    }

    fun leaveRoomVoice() = voice.leaveVoiceChannel()
    fun toggleMicMute() = voice.toggleMicMute()
    fun toggleMutePeer(peerUserId: String) = voice.toggleMuteRemotePeer(peerUserId)

    fun refreshCategories(includeSensitive: Boolean? = null) {
        val allow = includeSensitive ?: (_state.value.user?.allowEmbarrassing == true)
        val filtered = firebase.questionEngine.categories.filter { allow || !it.isSensitive }
        _state.update { it.copy(categories = filtered) }
    }

    fun refreshPublicRooms() = launchSafe {
        val list = firebase.getPublicRooms()
        _state.update { it.copy(publicRooms = list) }
    }

    fun refreshLeaderboard(scope: String) = launchSafe {
        val list = firebase.getLeaderboard(scope)
        _state.update { it.copy(leaderboardScope = scope, leaderboard = list) }
    }

    fun refreshNotifications() {}

    fun markAllNotificationsRead() = launchSafe {
        firebase.markAllNotificationsRead()
    }

    fun submitReport(targetType: String, targetId: String, reason: String, details: String) = launchSafe {
        firebase.submitReport(targetType, targetId, reason, details)
        _state.update { it.copy(info = if (it.language == "en") "Report sent" else "تم إرسال البلاغ للإدارة") }
    }

    fun logout() {
        voice.leaveVoiceChannel()
        roomListener?.remove()
        roomMsgListener?.remove()
        voiceSignalListener?.remove()
        matchListener?.remove()
        notifListener?.remove()
        challengeListener?.remove()
        firebase.auth.signOut()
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
        configListener?.remove()
        notifListener?.remove()
        challengeListener?.remove()
        pendingChallengeListener?.remove()
        roomListener?.remove()
        roomMsgListener?.remove()
        voiceSignalListener?.remove()
        matchListener?.remove()
        voice.leaveVoiceChannel()
        sounds.release()
    }
}
