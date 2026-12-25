package com.tahaddi.aloqool.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.asImageBitmap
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
import kotlinx.coroutines.async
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
    val voiceEnabled: Boolean = true,
    val allowSpectators: Boolean = false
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
    val spectatableRooms: List<RoomDto> = emptyList(),
    val leaderboard: List<LeaderboardEntry> = emptyList(),
    val leaderboardScope: String = "global",
    val allBadges: List<BadgeDto> = emptyList(),
    val matchHistory: List<MatchHistoryEntry> = emptyList(),
    val notifications: List<NotificationDto> = emptyList(),

    val setupDraft: SetupDraft = SetupDraft(),
    val activeRoom: RoomDto? = null,
    val isSpectating: Boolean = false,
    val roomMessages: List<RoomChatMessage> = emptyList(),

    val activeMatch: MatchSnapshotDto? = null,
    val lastTurnResult: TurnResultDto? = null,
    val pendingOpenVote: RealtimeEvent.OpenAnswerSubmitted? = null,
    val tieBreakerBannerRound: Int = 0,
    val turnRemainingSeconds: Int = 0,
    val matchEnded: MatchEndedDto? = null,
    val navigationTrigger: String? = null,
    val remoteConfig: Map<String, String> = emptyMap(),
    val customLogoUri: String? = null,
    val previousLogoUri: String? = null,
    val customBgUri: String? = null,
    val identityVersion: Int = 1,

    // In-App Admin Studio State (loaded strictly for pendragonartoriasama@gmail.com)
    val adminUsers: List<AdminUserItem> = emptyList(),
    val adminRooms: List<RoomDto> = emptyList(),
    val adminQuestions: List<AdminQuestionItem> = emptyList(),
    val adminReports: List<AdminReportItem> = emptyList(),
    val adminTotalMatches: Int = 0,
    val customTemplates: List<CustomTemplateItem> = emptyList(),
    val favoriteTemplateIds: Set<String> = emptySet(),
    val pendingIconCropUri: Uri? = null,
    val pendingTemplatePhotoUri: Uri? = null,
    val pendingAvatarCropUri: Uri? = null,
    val pendingAvatarEditBitmap: android.graphics.Bitmap? = null,
    val inspectedPlayer: PlayerSummary? = null,
    val isServerVerifiedAdmin: Boolean = false,
    val adminBypassedUpdateOnce: Boolean = false,
    val optionalUpdateDismissed: Boolean = false,
    val previousDesignBackup: Map<String, String>? = null,

    // Global Ultimate Edition State (Countries, Dialects, 1-on-1 Direct Chat, Play & Learn OCR)
    val countryIso: String = "IQ",
    val dialectCode: String = "iq",
    val activeDirectPeer: PlayerSummary? = null,
    val directMessages: List<DirectChatMessage> = emptyList(),
    val playLearnExtractedText: String = "",
    val playLearnOcrStatus: String = "",
    val playLearnOcrWarnings: List<String> = emptyList(),
    val playLearnLessonLanguage: String = "ar",
    val savedLessons: List<com.tahaddi.aloqool.data.local.SavedStudentLesson> = emptyList(),

    // Priority 5 & 6: Licensed Listen Together + Global TOP Rankings + Tournaments
    val cloudAudioTracks: List<com.tahaddi.aloqool.data.local.LicensedAudioTrack> = emptyList(),
    val activeListenSession: com.tahaddi.aloqool.data.local.ListenSessionDto? = null,
    val incomingListenInvite: com.tahaddi.aloqool.data.local.ListenSessionDto? = null,
    val leaderboardCategory: String = "football",
    val leaderboardTopLimit: Int = 100,
    val tournaments: List<TournamentDto> = emptyList(),
    val activeGameRoom: GameRoomDto? = null,
    val miniGameMessages: List<RoomChatMessage> = emptyList()
) {
    /**
     * Strictly requires BOTH the authorized owner identity AND server-verified Firestore admin check.
     */
    val isAdmin: Boolean
        get() = isServerVerifiedAdmin &&
            user?.email?.equals(FirebaseGameService.OWNER_ADMIN_EMAIL, ignoreCase = true) == true

    val designConfig: com.tahaddi.aloqool.ui.theme.DesignThemeConfig
        get() = com.tahaddi.aloqool.ui.theme.DesignStudioCatalog.resolveFromConfig(remoteConfig)

    val activeTemplate: String
        get() = designConfig.paletteKey

    val animatedBgStyle: String
        get() = designConfig.animatedBg

    val customAppTitle: String?
        get() = remoteConfig["appTitleAr"]?.takeIf { it.isNotBlank() }

    val homeSectionOrder: List<String>
        get() {
            val raw = remoteConfig["homeLayoutOrder"].orEmpty()
            val parsed = raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
            return if (parsed.isNotEmpty()) parsed
            else listOf("ANNOUNCEMENT", "PROFILE", "ARENA", "SPECTATE", "CHALLENGES")
        }

    val rawMaintenanceEnabled: Boolean
        get() = remoteConfig["maintenanceMode"] == "true"

    val otaConfig: OtaUpdateConfig
        get() = OtaUpdateConfig.fromRemoteConfig(remoteConfig)

    val otaDecision: OtaDecision
        get() = otaConfig.evaluate(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)

    val updateAvailableNow: Boolean
        get() = otaDecision != OtaDecision.NONE

    val forceUpdateRequired: Boolean
        get() = otaDecision == OtaDecision.MANDATORY && !(isAdmin && adminBypassedUpdateOnce)

    val showOptionalUpdateDialog: Boolean
        get() = otaDecision == OtaDecision.OPTIONAL && !optionalUpdateDismissed

    val maintenanceMode: Boolean
        get() = !isAdmin && rawMaintenanceEnabled
}

class GameViewModel(application: Application) : AndroidViewModel(application) {
    val session = SessionStore(application)
    val gameSessions = com.tahaddi.aloqool.data.local.ActiveGameSessionStore(application)
    val firebase = FirebaseGameService(application, session)
    val sounds = SoundEffectsManager(application, session)
    val gameAudio = com.tahaddi.aloqool.service.ProceduralGameAudio(session)
    val dialectVoice = com.tahaddi.aloqool.service.DialectVoiceManager(application).apply {
        activeDialectCode = session.dialectCode
        enabled = session.soundEnabled
    }
    private val _incomingGameInvite = MutableStateFlow<GameInviteDto?>(null)
    val incomingGameInvite: StateFlow<GameInviteDto?> = _incomingGameInvite.asStateFlow()
    private val _turnTimerFlow = MutableStateFlow(0)
    val turnTimerFlow: StateFlow<Int> = _turnTimerFlow.asStateFlow()
    private var incomingGameInviteListener: ListenerRegistration? = null
    private var directMsgListener: ListenerRegistration? = null

    private val voiceTransport = object : VoiceSignalTransport {
        override fun onJoinVoice(roomId: String, onPeersReady: (List<String>) -> Unit) {
            if (_state.value.isSpectating) return
            val myUid = firebase.currentUid() ?: return
            voice.setLocalUserId(myUid)
            viewModelScope.launch {
                runCatching { firebase.clearMyStaleVoiceSignals(roomId) }
                runCatching {
                    firebase.updateRoomMemberFlag(roomId, myUid) { it.copy(inVoice = true, isMicMuted = false) }
                }
                val freshRoom = runCatching { firebase.getRoomById(roomId) }.getOrNull() ?: _state.value.activeRoom
                val peers = freshRoom?.members
                    ?.filter { it.inVoice && it.userId != myUid }
                    ?.map { it.userId }
                    ?: emptyList()
                onPeersReady(peers)
            }
        }

        override fun onLeaveVoice(roomId: String) {
            if (_state.value.isSpectating) return
            val myUid = firebase.currentUid() ?: return
            viewModelScope.launch {
                runCatching {
                    firebase.updateRoomMemberFlag(roomId, myUid) { it.copy(inVoice = false, isMicMuted = false) }
                }
            }
        }

        override fun onMuteChanged(roomId: String, isMuted: Boolean) {
            if (_state.value.isSpectating) return
            val myUid = firebase.currentUid() ?: return
            viewModelScope.launch {
                runCatching {
                    firebase.updateRoomMemberFlag(roomId, myUid) { it.copy(isMicMuted = isMuted) }
                }
            }
        }

        override fun sendOffer(roomId: String, targetUserId: String, sdp: JSONObject) {
            if (!_state.value.isSpectating) firebase.sendVoiceSignal(roomId, targetUserId, "offer", sdp)
        }

        override fun sendAnswer(roomId: String, targetUserId: String, sdp: JSONObject) {
            if (!_state.value.isSpectating) firebase.sendVoiceSignal(roomId, targetUserId, "answer", sdp)
        }

        override fun sendIce(roomId: String, targetUserId: String, candidate: JSONObject) {
            if (!_state.value.isSpectating) firebase.sendVoiceSignal(roomId, targetUserId, "ice", candidate)
        }
    }

    val voice: VoiceChatManager = VoiceChatManager(application, voiceTransport)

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
    val speakerOn: StateFlow<Boolean> = voice.speakerOn
    val voiceStatus: StateFlow<String> = voice.voiceStatus
    val peerVoiceStates: StateFlow<Map<String, String>> = voice.peerVoiceStates
    val locallyMutedPeers: StateFlow<Set<String>> = voice.locallyMutedPeers
    val activeSpeakerIds: StateFlow<Set<String>> = voice.activeSpeakerIds
    val remoteVolumeGain: StateFlow<Float> = voice.remoteVolumeGain

    private var configListener: ListenerRegistration? = null
    private var themeListener: ListenerRegistration? = null
    private var notifListener: ListenerRegistration? = null
    private var challengeListener: ListenerRegistration? = null
    private var pendingChallengeListener: ListenerRegistration? = null
    private var roomListener: ListenerRegistration? = null
    private var roomMsgListener: ListenerRegistration? = null
    private var voiceSignalListener: ListenerRegistration? = null
    private var matchListener: ListenerRegistration? = null
    private var listenSessionListener: ListenerRegistration? = null
    private var incomingListenListener: ListenerRegistration? = null
    private var timerJob: Job? = null
    private var lastObservedTurnKey: String = ""

    init {
        com.tahaddi.aloqool.service.PerformanceMonitor.initNetworkObserver(application)
        viewModelScope.launch {
            var wasOnline = true
            com.tahaddi.aloqool.service.PerformanceMonitor.snapshot.collect { snap ->
                if (!wasOnline && snap.isNetworkOnline && voice.inVoice.value) {
                    val myUid = firebase.currentUid().orEmpty()
                    val activePeers = _state.value.activeRoom?.members
                        ?.filter { it.inVoice && it.userId != myUid }
                        ?.map { it.userId }
                        .orEmpty()
                    voice.reconnectAfterNetworkRestore(activePeers)
                }
                wasOnline = snap.isNetworkOnline
            }
        }
        configListener = firebase.observeRemoteConfig { cfg ->
            _state.update { it.copy(remoteConfig = cfg) }
            val iconKey = cfg["launcherIcon"]
            if (!iconKey.isNullOrBlank()) {
                com.tahaddi.aloqool.service.LauncherIconManager.applyIfChanged(getApplication(), iconKey)
            }
        }
        _state.update { it.copy(favoriteTemplateIds = session.getFavoriteTemplateIds()) }
        themeListener = firebase.observeThemeMedia { logo, prevLogo, bg, idVer ->
            _state.update {
                it.copy(
                    customLogoUri = logo,
                    previousLogoUri = prevLogo,
                    customBgUri = bg,
                    identityVersion = idVer
                )
            }
        }
        bootstrap()
    }

    private fun verifyAdminInBackground() {
        viewModelScope.launch {
            val verified = firebase.verifyAdminServerSide()
            _state.update { it.copy(isServerVerifiedAdmin = verified) }
        }
    }

    private fun bootstrap() {
        val uid = firebase.currentUid()
        val cached = session.getCachedUser()
        if (uid != null && cached != null && cached.id == uid) {
            // 0ms Instant Startup from local cache, then silent live sync in background!
            _state.update {
                it.copy(
                    initialized = true,
                    user = cached,
                    language = cached.language,
                    isDarkTheme = cached.theme != "light",
                    soundEnabled = cached.soundEnabled,
                    socketConnected = true
                )
            }
            com.tahaddi.aloqool.service.PerformanceMonitor.markHomeReady()
            attachUserListeners()
            verifyAdminInBackground()
            viewModelScope.launch {
                runCatching { firebase.recordPrivateSessionTelemetry() }
                runCatching { firebase.fetchMe() }.onSuccess { fresh ->
                    _state.update { it.copy(user = fresh) }
                }
                refreshHomeData()
            }
            return
        }
        viewModelScope.launch {
            if (uid != null) {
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
                        com.tahaddi.aloqool.service.PerformanceMonitor.markHomeReady()
                        attachUserListeners()
                        verifyAdminInBackground()
                        launchSafe { firebase.recordPrivateSessionTelemetry() }
                        refreshHomeData()
                    }
                    .onFailure {
                        com.tahaddi.aloqool.service.PerformanceMonitor.recordError()
                        _state.update { it.copy(initialized = true, user = null) }
                    }
            } else {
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

        incomingListenListener?.remove()
        incomingListenListener = firebase.observeIncomingListenInvites { invite ->
            _state.update { it.copy(incomingListenInvite = invite) }
        }
        incomingGameInviteListener?.remove()
        incomingGameInviteListener = firebase.observeIncomingMiniGameInvites { gInv ->
            _incomingGameInvite.value = gInv
        }

        viewModelScope.launch {
            firebase.syncCloudQuestionHistory()
            syncActiveDialectVoicePack()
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
                verifyAdminInBackground()
                launchSafe { firebase.recordPrivateSessionTelemetry() }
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

    private var lastProfileRefreshMs = 0L
    private var lastFriendsRefreshMs = 0L
    private var lastLeaderboardRefreshMs = 0L

    fun refreshHomeData() {
        refreshProfile(force = true)
        refreshCategories()
        refreshFriends(force = true)
        refreshChallenges()
        refreshPublicRooms()
        refreshLeaderboard(_state.value.leaderboardScope, force = true)
    }

    fun refreshProfile(force: Boolean = false) = launchSafe {
        val now = System.currentTimeMillis()
        if (!force && _state.value.user != null && now - lastProfileRefreshMs < 6000L) return@launchSafe
        lastProfileRefreshMs = now
        val user = firebase.fetchMe()
        val badges = firebase.getBadges(user)
        val history = runCatching { firebase.getMatchHistory() }.getOrDefault(emptyList())
        _state.update { it.copy(user = user, allBadges = badges, matchHistory = history) }
    }

    fun inspectPlayer(userId: String) = launchSafe {
        val fresh = firebase.getPublicPlayerProfile(userId) ?: return@launchSafe
        _state.update { it.copy(inspectedPlayer = fresh) }
    }

    fun dismissInspectedPlayer() {
        _state.update { it.copy(inspectedPlayer = null) }
    }

    private suspend fun syncUpdatedProfileToActiveRoom(user: UserProfile) {
        val roomId = _state.value.activeRoom?.id ?: return
        if (_state.value.isSpectating) return
        runCatching {
            firebase.updateRoomMemberFlag(roomId, user.id) {
                it.copy(
                    displayName = user.displayName,
                    username = user.username,
                    photoUrl = user.photoUrl,
                    level = user.level
                )
            }
        }
    }

    fun saveProfile(
        displayName: String,
        username: String,
        bio: String,
        birthDate: String? = null,
        navigateHomeAfter: Boolean = false
    ) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching {
                firebase.updateProfile(displayName = displayName, username = username, bio = bio, birthDate = birthDate)
            }.onSuccess { user ->
                syncUpdatedProfileToActiveRoom(user)
                lastLeaderboardRefreshMs = 0L
                lastFriendsRefreshMs = 0L
                _state.update {
                    it.copy(
                        loading = false,
                        user = user,
                        info = if (it.language == "en") "Profile updated for everyone!" else "تم حفظ التعديلات وظهورها لجميع اللاعبين!",
                        navigationTrigger = if (navigateHomeAfter) "home" else null
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(loading = false, error = err.message) }
            }
        }
    }

    fun updateAccountPassword(newPassword: String) = launchSafe {
        firebase.linkOrUpdatePassword(newPassword)
        _state.update { it.copy(info = if (it.language == "en") "Password updated securely!" else "تم حفظ وتحديث كلمة المرور بنجاح!") }
    }

    fun requestEmailChange(newEmail: String) = launchSafe {
        firebase.requestEmailChange(newEmail)
        _state.update {
            it.copy(
                info = if (it.language == "en") "Verification link sent to $newEmail"
                else "تم إرسال رابط تأكيد إلى $newEmail — اضغطه لتفعيل البريد الجديد"
            )
        }
    }

    fun enableTwoFactor(secret: String, code: String) = launchSafe {
        val updated = firebase.enableTwoFactor(secret, code)
        _state.update {
            it.copy(
                user = updated,
                info = if (it.language == "en") "2FA Authentication enabled!" else "تم تفعيل المصادقة الثنائية (2FA) لحسابك بنجاح!"
            )
        }
    }

    fun disableTwoFactor() = launchSafe {
        val updated = firebase.disableTwoFactor()
        _state.update {
            it.copy(
                user = updated,
                info = if (it.language == "en") "2FA disabled" else "تم إيقاف المصادقة الثنائية"
            )
        }
    }

    fun openAvatarCropEditor(uri: Uri) {
        _state.update { it.copy(pendingAvatarCropUri = uri, pendingAvatarEditBitmap = null) }
    }

    fun openExistingAvatarStraightener() {
        val currentUrl = _state.value.user?.photoUrl
        if (currentUrl.isNullOrBlank()) {
            _state.update { it.copy(info = "اختر صورة شخصية أولاً من المعرض لتعديلها") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val bmp = withContext(Dispatchers.IO) {
                if (currentUrl.startsWith("data:image", ignoreCase = true)) {
                    com.tahaddi.aloqool.ui.theme.IconCropMath.decodeDataUriBitmap(currentUrl)
                } else {
                    runCatching {
                        val client = okhttp3.OkHttpClient()
                        val req = okhttp3.Request.Builder().url(currentUrl).build()
                        client.newCall(req).execute().use { res ->
                            val bytes = res.body?.bytes() ?: return@use null
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }
                    }.getOrNull()
                }
            }
            if (bmp != null) {
                _state.update { it.copy(loading = false, pendingAvatarCropUri = null, pendingAvatarEditBitmap = bmp) }
            } else {
                _state.update { it.copy(loading = false, error = "تعذّر تحميل الصورة الحالية للتعديل — اخترها من المعرض") }
            }
        }
    }

    fun dismissAvatarCropEditor() {
        _state.update { it.copy(pendingAvatarCropUri = null, pendingAvatarEditBitmap = null) }
    }

    fun approveCroppedUserAvatar(cropped: Bitmap) {
        _state.update { it.copy(pendingAvatarCropUri = null, pendingAvatarEditBitmap = null, loading = true, error = null) }
        viewModelScope.launch {
            runCatching {
                val (dataUri, bmpScaled) = withContext(Dispatchers.IO) {
                    val scaled = Bitmap.createScaledBitmap(cropped, 320, 320, true)
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    val encoded = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    encoded to scaled
                }
                com.tahaddi.aloqool.ui.theme.SmartImageCache.put(dataUri, bmpScaled.asImageBitmap())
                firebase.updateProfile(photoDataUri = dataUri)
            }.onSuccess { user ->
                syncUpdatedProfileToActiveRoom(user)
                lastLeaderboardRefreshMs = 0L
                lastFriendsRefreshMs = 0L
                _state.update {
                    it.copy(
                        loading = false,
                        user = user,
                        info = if (it.language == "en") "Straightened avatar updated for everyone!" else "تم ضبط وتحديث صورتك الشخصية بوضوح واستقامة للجميع!"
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
                val (dataUri, bmpScaled) = withContext(Dispatchers.IO) {
                    val bmp = com.tahaddi.aloqool.ui.theme.IconCropMath.decodeBoundedBitmap(
                        getApplication(),
                        uri,
                        1024
                    ) ?: throw IllegalStateException("تعذّر قراءة الصورة")
                    val scaled = com.tahaddi.aloqool.ui.theme.IconCropMath.renderCroppedBitmap(
                        source = bmp,
                        zoom = 1f,
                        panXFraction = 0f,
                        panYFraction = 0f,
                        outputSizePx = 320
                    )
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    val encoded = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    encoded to scaled
                }
                com.tahaddi.aloqool.ui.theme.SmartImageCache.put(dataUri, bmpScaled.asImageBitmap())
                firebase.updateProfile(photoDataUri = dataUri)
            }.onSuccess { user ->
                syncUpdatedProfileToActiveRoom(user)
                lastLeaderboardRefreshMs = 0L
                lastFriendsRefreshMs = 0L
                _state.update {
                    it.copy(loading = false, user = user, info = if (it.language == "en") "Avatar updated for everyone!" else "تم تحديث صورتك الشخصية وظهورها للجميع!")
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

    fun refreshFriends(force: Boolean = false) = launchSafe {
        val now = System.currentTimeMillis()
        if (!force && _state.value.friendsPayload.friends.isNotEmpty() && now - lastFriendsRefreshMs < 6000L) return@launchSafe
        lastFriendsRefreshMs = now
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
                            allowEmbarrassing = draft.allowEmbarrassing,
                            allowSpectators = draft.allowSpectators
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
                            voiceEnabled = draft.voiceEnabled,
                            allowSpectators = draft.allowSpectators
                        )
                        enterRoom(room, asSpectator = false)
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
        enterRoom(room, asSpectator = false)
        _state.update { it.copy(navigationTrigger = "room_lobby") }
        refreshChallenges()
    }

    fun openAcceptedChallengeRoom(roomId: String) = launchSafe {
        val room = firebase.getRoomById(roomId) ?: throw IllegalStateException("انتهت الغرفة")
        enterRoom(room, asSpectator = false)
        _state.update { it.copy(navigationTrigger = if (room.activeMatchId != null) "match" else "room_lobby") }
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
                .onSuccess { (room, asSpectator) ->
                    enterRoom(room, asSpectator = asSpectator)
                    val dest = if (asSpectator && !room.activeMatchId.isNullOrBlank()) "match" else "room_lobby"
                    _state.update { it.copy(loading = false, navigationTrigger = dest) }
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
                    enterRoom(room, asSpectator = false)
                    _state.update { it.copy(loading = false, navigationTrigger = "room_lobby") }
                }
                .onFailure { err -> _state.update { it.copy(loading = false, error = err.message) } }
        }
    }

    fun watchRoomAsSpectator(roomId: String) {
        val me = _state.value.user ?: return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching { firebase.joinRoomAsSpectator(roomId, me) }
                .onSuccess { room ->
                    enterRoom(room, asSpectator = true)
                    val dest = if (!room.activeMatchId.isNullOrBlank()) "match" else "room_lobby"
                    _state.update {
                        it.copy(
                            loading = false,
                            info = if (it.language == "en") "Spectator mode: View only (Voice & Chat locked)" else "وضع المشاهدة فقط — الصوت والدردشة مغلقان للخصوصية",
                            navigationTrigger = dest
                        )
                    }
                }
                .onFailure { err -> _state.update { it.copy(loading = false, error = err.message) } }
        }
    }

    fun toggleAllowSpectators(allow: Boolean) {
        val room = _state.value.activeRoom ?: return
        if (room.hostId != firebase.currentUid()) return
        launchSafe {
            firebase.setAllowSpectators(room.id, allow)
            _state.update {
                it.copy(
                    info = if (allow) trSimple(it.language, "تم السماح للآخرين بالمشاهدة فقط (بدون صوت أو دردشة)", "Spectators allowed (view-only)")
                    else trSimple(it.language, "تم إغلاق المشاهدة للغرفة", "Spectators disabled")
                )
            }
        }
    }

    private fun trSimple(lang: String, ar: String, en: String) = if (lang == "en") en else ar

    private fun enterRoomById(roomId: String) {
        enterRoom(RoomDto(id = roomId), asSpectator = false)
    }

    private fun enterRoom(room: RoomDto, asSpectator: Boolean = false) {
        sounds.playJoin()
        val myUid = firebase.currentUid().orEmpty()
        voice.setLocalUserId(myUid)
        if (asSpectator) {
            voice.leaveVoiceChannel()
        }
        _state.update { it.copy(activeRoom = room, isSpectating = asSpectator, roomMessages = emptyList()) }

        roomListener?.remove()
        roomListener = firebase.observeRoom(room.id) { fresh ->
            if (fresh == null) {
                voice.leaveVoiceChannel()
                _state.update { it.copy(activeRoom = null, isSpectating = false, activeMatch = null, navigationTrigger = "home") }
                return@observeRoom
            }
            // If host turned off spectators while we are spectating, exit cleanly!
            if (_state.value.isSpectating && !fresh.allowSpectators) {
                leaveActiveRoom()
                _state.update {
                    it.copy(info = trSimple(it.language, "أغلق المضيف المشاهدة لهذه الغرفة", "Host closed spectator mode"))
                }
                return@observeRoom
            }
            val prevMatchId = _state.value.activeRoom?.activeMatchId
            _state.update { it.copy(activeRoom = fresh) }
            // Keep WebRTC mesh live-synced with joining/leaving voice players (zero duplicate or orphan PCs!)
            if (!_state.value.isSpectating && voice.inVoice.value) {
                val activeVoicePeerIds = fresh.members
                    .filter { it.inVoice && it.userId != myUid }
                    .map { it.userId }
                voice.syncRoomPeers(fresh.id, activeVoicePeerIds)
            }
            if (!fresh.activeMatchId.isNullOrBlank() && fresh.activeMatchId != prevMatchId) {
                attachMatchListener(fresh.activeMatchId)
            }
        }

        // STRICT SPECTATOR PRIVACY ISOLATION:
        // Spectators NEVER subscribe to room text chat OR WebRTC voice signals!
        roomMsgListener?.remove()
        voiceSignalListener?.remove()
        if (!asSpectator) {
            roomMsgListener = firebase.observeRoomMessages(room.id) { msgs ->
                _state.update { it.copy(roomMessages = msgs) }
            }
            voiceSignalListener = firebase.observeVoiceSignals(room.id) { fromUid, type, payload ->
                when (type) {
                    "offer" -> voice.handleIncomingOffer(room.id, fromUid, payload)
                    "answer" -> voice.handleIncomingAnswer(room.id, fromUid, payload)
                    "ice" -> voice.handleIncomingIce(room.id, fromUid, payload)
                }
            }
        }

        if (!room.activeMatchId.isNullOrBlank()) {
            attachMatchListener(room.activeMatchId)
        }
    }

    private fun attachMatchListener(matchId: String) {
        matchListener?.remove()
        lastObservedTurnKey = ""
        _state.update { it.copy(matchEnded = null, lastTurnResult = null, navigationTrigger = "match") }
        speakDialectFeedback("match_start")

        matchListener = firebase.observeMatch(matchId) { snapshot, lastRes, ended ->
            if (ended != null) {
                timerJob?.cancel()
                matchListener?.remove()
                val myId = firebase.currentUid()
                if (!_state.value.isSpectating) {
                    val winnerStanding = ended.standings.firstOrNull { it.userId == ended.winnerId }
                    if (ended.winnerId == myId) {
                        sounds.playWin()
                        if (ended.winnerAward?.leveledUp == true) {
                            speakDialectFeedback("level_up")
                        } else {
                            speakWinnerName(winnerStanding?.displayName ?: _state.value.user?.displayName.orEmpty())
                        }
                    } else {
                        sounds.playLose()
                        speakDialectFeedback("loss")
                    }
                    viewModelScope.launch {
                        runCatching { firebase.syncMyCompletedMatchStats(matchId, ended) }
                        refreshProfile()
                    }
                }
                _state.update {
                    it.copy(
                        activeMatch = null,
                        lastTurnResult = lastRes,
                        matchEnded = ended,
                        pendingOpenVote = null,
                        navigationTrigger = "match_result"
                    )
                }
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
                    val isMyTurn = !_state.value.isSpectating && turn.playerId == firebase.currentUid()
                    startCountdown(snapshot.matchId, snapshot.timeLimitSeconds, isMyTurn)
                }
            }
        }
    }

    private fun startCountdown(matchId: String, seconds: Int, isMyTurn: Boolean) {
        timerJob?.cancel()
        val initial = seconds.coerceAtLeast(1)
        _turnTimerFlow.value = initial
        timerJob = viewModelScope.launch {
            var remaining = initial
            while (remaining > 0) {
                delay(1000)
                remaining -= 1
                _turnTimerFlow.value = remaining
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
        timerJob?.cancel()
        launchSafe { firebase.leaveRoom(roomId, uid) }
        _state.update { it.copy(activeRoom = null, isSpectating = false, activeMatch = null, roomMessages = emptyList(), navigationTrigger = "home") }
    }

    fun toggleReady() {
        if (_state.value.isSpectating) return
        val room = _state.value.activeRoom ?: return
        val uid = firebase.currentUid() ?: return
        launchSafe {
            firebase.updateRoomMemberFlag(room.id, uid) { it.copy(isReady = !it.isReady) }
        }
    }

    fun inviteFriendToActiveRoom(friendUserId: String) = launchSafe {
        if (_state.value.isSpectating) return@launchSafe
        val room = _state.value.activeRoom ?: return@launchSafe
        firebase.inviteFriendToRoom(room, friendUserId, _state.value.user?.displayName ?: "لاعب")
        _state.update { it.copy(info = if (it.language == "en") "Invite sent!" else "تم إرسال الدعوة بنجاح!") }
    }

    fun sendRoomChat(
        text: String,
        replyTo: RoomChatMessage? = null,
        stickerId: String? = null
    ) {
        if (_state.value.isSpectating) return
        val roomId = _state.value.activeRoom?.id ?: return
        val me = _state.value.user ?: return
        launchSafe { firebase.sendRoomMessage(roomId, me, text, replyTo, stickerId) }
    }

    fun toggleRoomCommentReaction(messageId: String, field: String, currentlyActive: Boolean) {
        if (_state.value.isSpectating) return
        val roomId = _state.value.activeRoom?.id ?: return
        launchSafe { firebase.toggleRoomMessageReaction(roomId, messageId, field, !currentlyActive) }
    }

    fun deleteRoomComment(messageId: String) {
        val roomId = _state.value.activeRoom?.id ?: return
        launchSafe { firebase.deleteRoomMessage(roomId, messageId) }
    }

    fun reportRoomComment(msg: RoomChatMessage, reason: String = "تعليق مسيء في الغرفة") {
        submitReport("COMMENT", msg.id, reason, "بلاغ عن تعليق (${msg.displayName}): ${msg.message.take(120)}")
    }

    fun startActiveRoomMatch() {
        if (_state.value.isSpectating) return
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
        if (_state.value.isSpectating) return
        val match = _state.value.activeMatch ?: return
        timerJob?.cancel()
        val rem = _turnTimerFlow.value
        launchSafe {
            firebase.submitLiveObjectiveAnswer(match.matchId, optionIndex, rem)
        }
    }

    fun submitOpenAnswer(text: String) {
        if (_state.value.isSpectating) return
        val match = _state.value.activeMatch ?: return
        timerJob?.cancel()
        launchSafe { firebase.submitLiveOpenAnswer(match.matchId, text) }
    }

    fun submitOpenVote(scores: Map<String, Int>) {
        if (_state.value.isSpectating) return
        val vote = _state.value.pendingOpenVote ?: return
        launchSafe {
            firebase.submitLiveOpenVote(vote.matchId, scores)
            _state.update { it.copy(pendingOpenVote = null) }
        }
    }

    fun joinRoomVoice() {
        if (_state.value.isSpectating) return
        val roomId = _state.value.activeRoom?.id ?: return
        val myUid = firebase.currentUid().orEmpty()
        voice.joinVoiceChannel(roomId, myUid)
    }

    fun onReturnedToRoomFromMatch() {
        if (_state.value.isSpectating) return
        val room = _state.value.activeRoom ?: return
        val myUid = firebase.currentUid().orEmpty()
        if (voice.inVoice.value) {
            val activePeers = room.members
                .filter { it.inVoice && it.userId != myUid }
                .map { it.userId }
            voice.ensureHealthyAfterRoomReturn(room.id, activePeers)
        }
    }

    fun reconnectVoiceManually() {
        if (_state.value.isSpectating) return
        val room = _state.value.activeRoom ?: return
        val myUid = firebase.currentUid().orEmpty()
        val activePeers = room.members
            .filter { it.inVoice && it.userId != myUid }
            .map { it.userId }
        if (voice.inVoice.value) {
            voice.reconnectAfterNetworkRestore(activePeers)
        } else {
            voice.joinVoiceChannel(room.id, myUid)
        }
    }

    fun leaveRoomVoice() = voice.leaveVoiceChannel()
    fun toggleMicMute() = voice.toggleMicMute()
    fun toggleSpeakerphone() = voice.toggleSpeakerphone()
    fun toggleMutePeer(peerUserId: String) = voice.toggleMuteRemotePeer(peerUserId)
    fun setRemoteVoiceVolume(gain: Float) = voice.setRemoteVolumeGain(gain)

    fun refreshCategories(includeSensitive: Boolean? = null) {
        val allow = includeSensitive ?: (_state.value.user?.allowEmbarrassing == true)
        val filtered = firebase.questionEngine.categories.filter { allow || !it.isSensitive }
        _state.update { it.copy(categories = filtered) }
    }

    fun refreshPublicRooms() = launchSafe {
        val pub = firebase.getPublicRooms()
        val spec = runCatching { firebase.getSpectatableRooms() }.getOrDefault(emptyList())
        _state.update { it.copy(publicRooms = pub, spectatableRooms = spec) }
    }

    fun refreshLeaderboard(
        scope: String,
        categoryId: String = _state.value.leaderboardCategory,
        force: Boolean = false
    ) = launchSafe {
        val now = System.currentTimeMillis()
        if (!force && scope == _state.value.leaderboardScope && categoryId == _state.value.leaderboardCategory && _state.value.leaderboard.isNotEmpty() && now - lastLeaderboardRefreshMs < 6000L) {
            return@launchSafe
        }
        lastLeaderboardRefreshMs = now
        val list = firebase.getLeaderboard(scope, _state.value.countryIso, categoryId)
        _state.update { it.copy(leaderboardScope = scope, leaderboardCategory = categoryId, leaderboard = list) }
    }

    fun setLeaderboardTopLimit(limit: Int) {
        _state.update { it.copy(leaderboardTopLimit = limit.coerceIn(1, 100)) }
    }

    fun refreshTournaments() = launchSafe {
        val list = firebase.getTournaments()
        _state.update { it.copy(tournaments = list) }
    }

    fun joinTournament(tournamentId: String) {
        val target = _state.value.tournaments.find { it.id == tournamentId } ?: return
        launchSafe {
            firebase.joinTournament(target)
            refreshTournaments()
            _state.update { it.copy(info = "تم تسجيلك في «${target.titleAr}» بنجاح!") }
        }
    }

    fun openListenTogether() {
        _state.update { it.copy(navigationTrigger = "listen_together") }
    }

    fun refreshCloudAudioTracks() = launchSafe {
        val tracks = firebase.getLicensedCloudAudioTracks()
        _state.update { it.copy(cloudAudioTracks = tracks) }
    }

    fun inviteFriendToListenTogether(
        friend: PlayerSummary,
        track: com.tahaddi.aloqool.data.local.LicensedAudioTrack
    ) {
        val me = _state.value.user ?: return
        launchSafe {
            val sess = firebase.createListenInvite(me, friend, track)
            listenSessionListener?.remove()
            listenSessionListener = firebase.observeListenSession(sess.id) { fresh ->
                _state.update { it.copy(activeListenSession = fresh) }
            }
            _state.update {
                it.copy(
                    activeListenSession = sess,
                    info = "تم إرسال دعوة الاستماع إلى ${friend.displayName} — سيبدأ التزامن فور موافقته!"
                )
            }
        }
    }

    fun respondListenInvite(sessionId: String, accept: Boolean) = launchSafe {
        firebase.respondListenInvite(sessionId, accept)
        if (accept) {
            listenSessionListener?.remove()
            listenSessionListener = firebase.observeListenSession(sessionId) { fresh ->
                _state.update { it.copy(activeListenSession = fresh) }
            }
            _state.update { it.copy(incomingListenInvite = null, info = "تمت الموافقة — جاري مزامنة الصوت مع صديقك!") }
        } else {
            _state.update { it.copy(incomingListenInvite = null, info = "تم رفض دعوة الاستماع.") }
        }
    }

    fun syncListenPlaybackState(
        sessionId: String,
        track: com.tahaddi.aloqool.data.local.LicensedAudioTrack,
        isPlaying: Boolean,
        positionMs: Long
    ) {
        val picker = _state.value.user?.displayName.orEmpty()
        viewModelScope.launch {
            runCatching { firebase.updateListenSessionState(sessionId, track, isPlaying, positionMs, picker) }
        }
    }

    fun endListenSession(sessionId: String) {
        listenSessionListener?.remove()
        listenSessionListener = null
        _state.update { it.copy(activeListenSession = null) }
        viewModelScope.launch { firebase.endListenSession(sessionId) }
    }

    fun refreshNotifications() {}

    fun markAllNotificationsRead() = launchSafe {
        firebase.markAllNotificationsRead()
    }

    fun submitReport(targetType: String, targetId: String, reason: String, details: String) = launchSafe {
        firebase.submitReport(targetType, targetId, reason, details)
        _state.update { it.copy(info = if (it.language == "en") "Report sent" else "تم إرسال البلاغ للإدارة") }
    }

    fun dismissOptionalUpdate() {
        _state.update { it.copy(optionalUpdateDismissed = true) }
    }

    /**
     * Smart Fair Matchmaking (Skill-Banded Quick Play):
     * Joins an existing open public room whose host is close to the player's level (±10),
     * or automatically opens a fair skill-matched public arena if none is waiting!
     */
    fun startFairQuickMatch() {
        val me = _state.value.user ?: return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching {
                val publicRooms = firebase.getPublicRooms()
                val fairRoom = publicRooms
                    .filter { it.status == "WAITING" && it.members.size < it.maxPlayers && it.hostId != me.id }
                    .minByOrNull { r ->
                        val hostLevel = r.members.firstOrNull()?.level ?: me.level
                        kotlin.math.abs(hostLevel - me.level)
                    }
                if (fairRoom != null && kotlin.math.abs((fairRoom.members.firstOrNull()?.level ?: me.level) - me.level) <= 12) {
                    firebase.joinRoom(fairRoom.id, me)
                } else {
                    val bandLabel = when {
                        me.level < 5 -> "ساحة المبتدئين"
                        me.level < 20 -> "ساحة المحترفين"
                        else -> "ساحة النخبة"
                    }
                    firebase.createRoom(
                        host = me,
                        name = "$bandLabel • Lv.${me.level}",
                        visibility = "PUBLIC",
                        maxPlayers = 2,
                        categoryId = "general_culture",
                        difficulty = if (me.level >= 5) "very_hard" else "medium",
                        roundsPerPlayer = 5,
                        timeLimitSeconds = 25,
                        allowEmbarrassing = false,
                        voiceEnabled = true,
                        allowSpectators = true
                    )
                }
            }.onSuccess { room ->
                enterRoom(room, asSpectator = false)
                _state.update { it.copy(loading = false, isSpectating = false, navigationTrigger = "room_lobby") }
            }.onFailure { err ->
                com.tahaddi.aloqool.service.PerformanceMonitor.recordError()
                _state.update { it.copy(loading = false, error = err.message) }
            }
        }
    }

    // --- In-App Admin Studio Controls (Server-verified & strictly restricted to pendragonartoriasama@gmail.com) ---
    fun dismissUpdateForAdminSession() {
        if (!_state.value.isAdmin) return
        _state.update { it.copy(adminBypassedUpdateOnce = true) }
    }

    private var lastAdminLoadMs = 0L

    fun loadAdminDashboardData(force: Boolean = true) = launchSafe {
        if (!_state.value.isAdmin) return@launchSafe
        val now = System.currentTimeMillis()
        if (!force && _state.value.adminUsers.isNotEmpty() && now - lastAdminLoadMs < 15_000L) return@launchSafe
        lastAdminLoadMs = now
        kotlinx.coroutines.coroutineScope {
            val usersDef = async { firebase.adminListUsers() }
            val roomsDef = async { firebase.adminListActiveRooms() }
            val qsDef = async { firebase.adminListCustomQuestions() }
            val reportsDef = async { firebase.adminListReports() }
            val matchesDef = async { firebase.adminCountMatches() }
            val templatesDef = async { firebase.listCustomTemplates(includeHidden = true) }
            val users = usersDef.await()
            val rooms = roomsDef.await()
            val qs = qsDef.await()
            val reports = reportsDef.await()
            val matchCount = matchesDef.await()
            val templates = templatesDef.await()
            _state.update {
                it.copy(
                    adminUsers = users,
                    adminRooms = rooms,
                    adminQuestions = qs,
                    adminReports = reports,
                    adminTotalMatches = matchCount,
                    customTemplates = templates
                )
            }
        }
    }

    fun pinCurrentLogoShortcut(context: Context) {
        viewModelScope.launch {
            val customUri = _state.value.customLogoUri
            val title = _state.value.customAppTitle ?: "تحدّي العقول"
            val bmp = withContext(Dispatchers.IO) {
                if (!customUri.isNullOrBlank()) {
                    com.tahaddi.aloqool.ui.theme.IconCropMath.decodeDataUriBitmap(customUri)
                } else {
                    BitmapFactory.decodeResource(context.resources, com.tahaddi.aloqool.R.drawable.app_logo_3d)
                }
            }
            if (bmp == null) {
                _state.update { it.copy(error = "تعذّر تجهيز صورة الأيقونة للاختصار") }
                return@launch
            }
            val ok = com.tahaddi.aloqool.service.LauncherIconManager.pinCustomHomeShortcut(context, bmp, title)
            _state.update {
                if (ok) it.copy(info = "تم إرسال طلب تثبيت الأيقونة على الشاشة الرئيسية لهاتفك!")
                else it.copy(info = "واجهة هاتفك لا تدعم التثبيت المباشر — استخدم إحدى الأيقونات الثماني المدمجة بالأسفل.")
            }
        }
    }

    fun toggleFavoriteTemplate(templateKey: String) {
        val updated = session.toggleFavoriteTemplateId(templateKey)
        _state.update { it.copy(favoriteTemplateIds = updated) }
    }

    fun openIconCropEditor(uri: Uri) {
        _state.update { it.copy(pendingIconCropUri = uri) }
    }

    fun dismissIconCropEditor() {
        _state.update { it.copy(pendingIconCropUri = null) }
    }

    fun openNewTemplatePickerResult(uri: Uri) {
        _state.update { it.copy(pendingTemplatePhotoUri = uri) }
    }

    fun dismissNewTemplateDraft() {
        _state.update { it.copy(pendingTemplatePhotoUri = null) }
    }

    fun adminApproveCroppedIcon(cropped: Bitmap, notifyPlayers: Boolean = true) {
        if (!_state.value.isAdmin) return
        _state.update { it.copy(pendingIconCropUri = null, loading = true, error = null) }
        viewModelScope.launch {
            runCatching {
                val dataUri = withContext(Dispatchers.IO) {
                    val scaled = Bitmap.createScaledBitmap(cropped, 256, 256, true)
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 84, out)
                    "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                }
                com.tahaddi.aloqool.ui.theme.SmartImageCache.put(dataUri, cropped.asImageBitmap())
                val oldLogo = _state.value.customLogoUri
                _state.update {
                    it.copy(
                        previousLogoUri = oldLogo ?: it.previousLogoUri,
                        customLogoUri = dataUri,
                        identityVersion = it.identityVersion + 1
                    )
                }
                firebase.adminSaveThemeMedia(
                    logoDataUri = dataUri,
                    notifyPlayersOnBrandChange = notifyPlayers
                )
            }.onSuccess {
                _state.update {
                    it.copy(
                        loading = false,
                        info = "تم اعتماد أيقونة وشعار التطبيق ونشر الهوية الجديدة لجميع المستخدمين!"
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(loading = false, error = err.message ?: "فشل حفظ الأيقونة") }
            }
        }
    }

    fun adminRestorePreviousLogo() {
        if (!_state.value.isAdmin) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching { firebase.adminRestorePreviousLogo() }
                .onSuccess { restored ->
                    if (restored != null) {
                        _state.update {
                            it.copy(
                                loading = false,
                                customLogoUri = restored,
                                info = "تمت استعادة الأيقونة السابقة بنجاح للجميع!"
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                loading = false,
                                info = "لا توجد نسخة احتياطية سابقة — جاري استخدام الأيقونة الافتراضية"
                            )
                        }
                    }
                }
                .onFailure { err ->
                    _state.update { it.copy(loading = false, error = err.message) }
                }
        }
    }

    fun adminSaveAppName(newName: String) {
        if (!_state.value.isAdmin) return
        val clean = newName.trim()
        if (clean.length < 2) {
            _state.update { it.copy(error = "يرجى إدخال اسم صالح للعبة (حرفان على الأقل)") }
            return
        }
        adminSaveRemoteConfig(
            mapOf("appTitleAr" to clean),
            "تم تحديث اسم اللعبة إلى «$clean» في جميع الواجهات فوراً!"
        )
    }

    fun adminCreateCustomTemplate(uri: Uri, name: String, description: String, category: String) {
        if (!_state.value.isAdmin) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching {
                val (fullUri, thumbUri, fullBmp) = withContext(Dispatchers.IO) {
                    val bmp = com.tahaddi.aloqool.ui.theme.IconCropMath.decodeBoundedBitmap(
                        getApplication(),
                        uri,
                        720
                    ) ?: throw IllegalStateException("تعذّر قراءة صورة القالب")
                    val maxFull = 640
                    val ratioF = minOf(maxFull.toFloat() / bmp.width, maxFull.toFloat() / bmp.height, 1f)
                    val full = Bitmap.createScaledBitmap(
                        bmp,
                        (bmp.width * ratioF).toInt().coerceAtLeast(120),
                        (bmp.height * ratioF).toInt().coerceAtLeast(120),
                        true
                    )
                    val maxThumb = 240
                    val ratioT = minOf(maxThumb.toFloat() / bmp.width, maxThumb.toFloat() / bmp.height, 1f)
                    val thumb = Bitmap.createScaledBitmap(
                        bmp,
                        (bmp.width * ratioT).toInt().coerceAtLeast(80),
                        (bmp.height * ratioT).toInt().coerceAtLeast(80),
                        true
                    )
                    val fullOut = ByteArrayOutputStream().apply { full.compress(Bitmap.CompressFormat.JPEG, 70, this) }
                    val thumbOut = ByteArrayOutputStream().apply { thumb.compress(Bitmap.CompressFormat.JPEG, 65, this) }
                    Triple(
                        "data:image/jpeg;base64," + Base64.encodeToString(fullOut.toByteArray(), Base64.NO_WRAP),
                        "data:image/jpeg;base64," + Base64.encodeToString(thumbOut.toByteArray(), Base64.NO_WRAP),
                        full
                    )
                }
                com.tahaddi.aloqool.ui.theme.SmartImageCache.put(fullUri, fullBmp.asImageBitmap())
                firebase.adminCreateCustomTemplate(name, description, category, fullUri, thumbUri)
            }.onSuccess { created ->
                _state.update {
                    it.copy(
                        loading = false,
                        pendingTemplatePhotoUri = null,
                        customTemplates = listOf(created) + it.customTemplates,
                        info = "تم رفع ونشر القالب «${created.name}» بنجاح!"
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(loading = false, error = err.message ?: "فشل رفع القالب") }
            }
        }
    }

    fun adminToggleCustomTemplatePublished(item: CustomTemplateItem) = launchSafe {
        if (!_state.value.isAdmin) return@launchSafe
        val next = !item.isPublished
        firebase.adminUpdateCustomTemplate(item.id, item.name, item.description, next, item.sortOrder)
        _state.update { st ->
            st.copy(
                customTemplates = st.customTemplates.map { if (it.id == item.id) it.copy(isPublished = next) else it },
                info = if (next) "تم نشر القالب للمستخدمين" else "تم إخفاء القالب"
            )
        }
    }

    fun adminEditCustomTemplate(id: String, name: String, description: String, sortOrder: Int, isPublished: Boolean) = launchSafe {
        if (!_state.value.isAdmin) return@launchSafe
        firebase.adminUpdateCustomTemplate(id, name, description, isPublished, sortOrder)
        loadAdminDashboardData()
        _state.update { it.copy(info = "تم تحديث بيانات القالب بنجاح") }
    }

    fun adminDeleteCustomTemplate(id: String) = launchSafe {
        if (!_state.value.isAdmin) return@launchSafe
        firebase.adminDeleteCustomTemplate(id)
        _state.update { st ->
            st.copy(
                customTemplates = st.customTemplates.filterNot { it.id == id },
                info = "تم حذف القالب من المكتبة"
            )
        }
    }

    fun applyCustomTemplate(item: CustomTemplateItem) {
        if (!_state.value.isAdmin) return
        viewModelScope.launch {
            runCatching {
                when (item.category.uppercase()) {
                    "LOGO" -> {
                        _state.update { it.copy(customLogoUri = item.imageDataUri) }
                        firebase.adminSaveThemeMedia(logoDataUri = item.imageDataUri)
                    }
                    else -> {
                        _state.update { it.copy(customBgUri = item.imageDataUri) }
                        firebase.adminSaveThemeMedia(bgDataUri = item.imageDataUri)
                    }
                }
                firebase.incrementTemplateUsage(item.id)
                _state.update { st ->
                    st.copy(
                        customTemplates = st.customTemplates.map {
                            if (it.id == item.id) it.copy(usageCount = it.usageCount + 1) else it
                        },
                        info = "تم تطبيق القالب «${item.name}» بنجاح للجميع!"
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(error = err.message) }
            }
        }
    }

    fun adminApplyPresetNumber(num: Int) {
        if (!_state.value.isAdmin) return
        val preset = com.tahaddi.aloqool.ui.theme.DesignStudioCatalog.templateByNumber(num)
        adminSaveRemoteConfig(
            mapOf(
                "designPresetNumber" to preset.templateNumber.toString(),
                "uiTemplate" to preset.paletteKey,
                "questionTemplate" to preset.questionStyle,
                "profileTemplate" to preset.profileStyle,
                "roomTemplate" to preset.roomStyle,
                "homeStyle" to preset.homeStyle,
                "buttonStyle" to preset.buttonStyle,
                "fontStyle" to preset.fontStyle,
                "animatedBg" to preset.animatedBg,
                "launcherIcon" to preset.launcherIcon,
                "loginStyle" to preset.loginStyle,
                "resultStyle" to preset.resultStyle,
                "transitionStyle" to preset.transitionStyle,
                "logoStyle" to preset.logoStyle,
                "iosMode" to preset.isIosMode.toString()
            ),
            "تم تطبيق القالب الاحترافي #${preset.templateNumber} على جميع المستخدمين!"
        )
    }

    fun adminUndoLastDesign() {
        if (!_state.value.isAdmin) return
        val backup = _state.value.previousDesignBackup ?: return
        _state.update { it.copy(previousDesignBackup = null) }
        adminSaveRemoteConfig(backup, "تمت استعادة التصميم السابق بنجاح!")
    }

    fun adminWarnUser(uid: String, reason: String) = launchSafe {
        if (!_state.value.isAdmin) return@launchSafe
        firebase.adminWarnUser(uid, reason)
        loadAdminDashboardData()
        _state.update { it.copy(info = "تم إرسال التحذير الرسمي لحساب اللاعب!") }
    }

    fun adminDeleteUser(uid: String) = launchSafe {
        if (!_state.value.isAdmin) return@launchSafe
        firebase.adminDeleteUserAccount(uid)
        loadAdminDashboardData()
        _state.update { it.copy(info = "تم حذف حساب اللاعب نهائياً") }
    }

    fun adminResolveReport(reportId: String, status: String) = launchSafe {
        if (!_state.value.isAdmin) return@launchSafe
        firebase.adminResolveReport(reportId, status)
        loadAdminDashboardData()
        _state.update { it.copy(info = "تم تحديث حالة البلاغ") }
    }

    private val designKeys = setOf(
        "designPresetNumber", "uiTemplate", "questionTemplate", "profileTemplate",
        "roomTemplate", "homeStyle", "buttonStyle", "buttonAccentHex", "settingsStyle",
        "settingsAccentHex", "fontStyle", "animatedBg", "bgTintHex",
        "launcherIcon", "loginStyle", "resultStyle", "transitionStyle", "logoStyle", "iosMode"
    )

    fun adminSaveRemoteConfig(updates: Map<String, Any>, successMsg: String = "تم الحفظ ونشر التغييرات فوراً لجميع اللاعبين!") {
        if (!_state.value.isAdmin) return
        val isDesignUpdate = updates.keys.any { it in designKeys }
        val prevSnapshot = if (isDesignUpdate) {
            _state.value.remoteConfig.filterKeys { it in designKeys }
        } else null
        // Clear custom uploaded bg when selecting a built-in illustrated wallpaper so the chosen template is immediately visible!
        val clearBgToo = updates.containsKey("animatedBg") && !_state.value.customBgUri.isNullOrBlank()
        // Apply immediately in 0ms on UI, then sync to Firestore live for all users!
        val optimistic = updates.mapValues { it.value.toString() }
        _state.update {
            it.copy(
                remoteConfig = it.remoteConfig + optimistic,
                customBgUri = if (clearBgToo) null else it.customBgUri,
                previousDesignBackup = prevSnapshot ?: it.previousDesignBackup
            )
        }
        viewModelScope.launch {
            runCatching {
                firebase.adminSaveRemoteConfig(updates)
                if (clearBgToo) firebase.adminSaveThemeMedia(clearBg = true)
            }
                .onSuccess { _state.update { it.copy(info = successMsg) } }
                .onFailure { err ->
                    com.tahaddi.aloqool.service.PerformanceMonitor.recordError()
                    _state.update { it.copy(error = err.message ?: "فشل حفظ الإعدادات") }
                }
        }
    }

    fun adminUploadImageFromUri(uri: Uri, target: String) {
        if (!_state.value.isAdmin) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching {
                val (dataUri, scaledBmp) = withContext(Dispatchers.IO) {
                    val maxDim = if (target == "logo") 256 else 640
                    val bmp = com.tahaddi.aloqool.ui.theme.IconCropMath.decodeBoundedBitmap(
                        getApplication(),
                        uri,
                        maxDim * 2
                    ) ?: throw IllegalStateException("تعذّر قراءة الصورة")
                    val ratio = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height, 1f)
                    val w = (bmp.width * ratio).toInt().coerceAtLeast(64)
                    val h = (bmp.height * ratio).toInt().coerceAtLeast(64)
                    val scaled = Bitmap.createScaledBitmap(bmp, w, h, true)
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, if (target == "logo") 82 else 68, out)
                    val encoded = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    encoded to scaled
                }
                // Pre-warm LRU cache and apply IMMEDIATELY in 0ms!
                com.tahaddi.aloqool.ui.theme.SmartImageCache.put(dataUri, scaledBmp.asImageBitmap())
                _state.update {
                    if (target == "logo") it.copy(customLogoUri = dataUri)
                    else it.copy(customBgUri = dataUri)
                }
                if (target == "logo") firebase.adminSaveThemeMedia(logoDataUri = dataUri, notifyPlayersOnBrandChange = true)
                else firebase.adminSaveThemeMedia(bgDataUri = dataUri)
            }.onSuccess {
                _state.update {
                    it.copy(
                        loading = false,
                        info = if (target == "logo") "تم تحديث شعار الواجهة للجميع فوراً!" else "تم تحديث خلفية اللعبة للجميع فوراً!"
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(loading = false, error = err.message) }
            }
        }
    }

    fun adminClearMedia(clearLogo: Boolean = false, clearBg: Boolean = false) = launchSafe {
        if (!_state.value.isAdmin) return@launchSafe
        _state.update {
            it.copy(
                customLogoUri = if (clearLogo) null else it.customLogoUri,
                customBgUri = if (clearBg) null else it.customBgUri
            )
        }
        firebase.adminSaveThemeMedia(clearLogo = clearLogo, clearBg = clearBg)
        _state.update { it.copy(info = "تمت استعادة التصميم الافتراضي") }
    }

    fun adminToggleBan(uid: String, banned: Boolean, reason: String) = launchSafe {
        if (!_state.value.isAdmin) return@launchSafe
        firebase.adminSetBan(uid, banned, reason)
        loadAdminDashboardData()
        _state.update { it.copy(info = if (banned) "تم حظر الحساب" else "تم فك الحظر عن الحساب") }
    }

    fun adminCloseRoom(roomId: String) = launchSafe {
        if (!_state.value.isAdmin) return@launchSafe
        firebase.adminCloseRoom(roomId)
        loadAdminDashboardData()
        _state.update { it.copy(info = "تم إغلاق الغرفة فوراً") }
    }

    fun adminAddQuestion(catId: String, diff: String, textAr: String, opts: List<String>, correctIdx: Int, explanation: String) = launchSafe {
        if (!_state.value.isAdmin) return@launchSafe
        firebase.adminAddQuestion(catId, diff, textAr, opts, correctIdx, explanation)
        loadAdminDashboardData()
        _state.update { it.copy(info = "تمت إضافة السؤال ونشره للجميع!") }
    }

    fun adminDeleteQuestion(qId: String) = launchSafe {
        if (!_state.value.isAdmin) return@launchSafe
        firebase.adminDeleteQuestion(qId)
        loadAdminDashboardData()
        _state.update { it.copy(info = "تم حذف السؤال") }
    }

    fun adminBroadcast(title: String, body: String) = launchSafe {
        if (!_state.value.isAdmin) return@launchSafe
        firebase.adminBroadcastNotification(title, body)
        _state.update { it.copy(info = "تم إرسال الإشعار العام لجميع اللاعبين!") }
    }

    // --- Global Ultimate Edition: Countries, Dialect Voice, Direct 1-on-1 Chat, Private Voice Calls & Play & Learn OCR ---
    fun speakDialectFeedback(eventKey: String) {
        if (!_state.value.soundEnabled) return
        dialectVoice.activeDialectCode = _state.value.dialectCode
        dialectVoice.enabled = _state.value.soundEnabled
        dialectVoice.speakEvent(eventKey)
    }

    fun speakWinnerName(winnerName: String) {
        if (!_state.value.soundEnabled) return
        dialectVoice.activeDialectCode = _state.value.dialectCode
        dialectVoice.enabled = _state.value.soundEnabled
        dialectVoice.speakWinnerAnnouncement(winnerName, session.phoneticName.takeIf { it.isNotBlank() })
    }

    fun recordQuestionOutcome(question: com.tahaddi.aloqool.data.local.LocalQuestion, wasCorrect: Boolean) {
        viewModelScope.launch {
            firebase.recordCloudQuestionHistory(question, wasCorrect)
        }
    }

    fun syncActiveDialectVoicePack(dialectCode: String = _state.value.dialectCode) {
        viewModelScope.launch {
            runCatching {
                firebase.syncDialectVoicePack(dialectCode, dialectVoice.voicePackDir(dialectCode))
            }
        }
    }

    fun startAdminVoiceClipRecord(dialectCode: String, eventKey: String): Boolean {
        if (!_state.value.isAdmin) return false
        return dialectVoice.startStudioRecording(dialectCode, eventKey)
    }

    fun stopAndPublishAdminVoiceClip(dialectCode: String, eventKey: String) {
        if (!_state.value.isAdmin) return
        val b64 = dialectVoice.stopStudioRecording(discard = false, targetDialect = dialectCode, eventKey = eventKey)
        if (b64.isNullOrBlank()) {
            _state.update { it.copy(error = "التسجيل قصير جداً أو لم يتم التقاط صوت واضح (تأكد من إذن المايكروفون).") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            runCatching {
                firebase.publishDialectVoiceClip(dialectCode, eventKey, b64)
            }.onSuccess {
                _state.update { it.copy(loading = false, info = "تم نشر الصوت العراقي البشري الحقيقي لجميع اللاعبين!") }
            }.onFailure { err ->
                _state.update { it.copy(loading = false, error = "تعذّر نشر المقطع الصوتي: ${err.message}") }
            }
        }
    }

    fun updateCountryAndDialect(countryIso: String, dialectCode: String) {
        session.countryIso = countryIso
        session.dialectCode = dialectCode
        dialectVoice.activeDialectCode = dialectCode
        _state.update { it.copy(countryIso = countryIso, dialectCode = dialectCode) }
        syncActiveDialectVoicePack(dialectCode)
        launchSafe {
            val updated = firebase.updateCountryAndDialect(countryIso, dialectCode)
            _state.update { it.copy(user = updated, info = "تم تحديث الدولة واللهجة بنجاح!") }
        }
    }

    fun openDirectChat(peer: PlayerSummary) {
        directMsgListener?.remove()
        _state.update {
            it.copy(
                activeDirectPeer = peer,
                directMessages = emptyList(),
                navigationTrigger = "private_chat"
            )
        }
        directMsgListener = firebase.observeDirectMessages(peer.id) { msgs ->
            _state.update { it.copy(directMessages = msgs) }
        }
    }

    fun closeDirectChat() {
        directMsgListener?.remove()
        directMsgListener = null
    }

    fun sendDirectTextMessage(text: String, replyPreview: String?) {
        val peer = _state.value.activeDirectPeer ?: return
        val me = _state.value.user ?: return
        launchSafe {
            firebase.sendDirectMessage(peer.id, me, "TEXT", text, null, replyPreview)
        }
    }

    fun sendDirectSticker(stickerId: String, caption: String) {
        val peer = _state.value.activeDirectPeer ?: return
        val me = _state.value.user ?: return
        launchSafe {
            firebase.sendDirectMessage(peer.id, me, "STICKER", caption, stickerId, null)
        }
    }

    fun sendDirectVoiceNote(base64Audio: String, replyPreview: String?) {
        val peer = _state.value.activeDirectPeer ?: return
        val me = _state.value.user ?: return
        launchSafe {
            firebase.sendDirectMessage(peer.id, me, "AUDIO", "رسالة صوتية", base64Audio, replyPreview)
        }
    }

    fun sendDirectPhotoFromUri(uri: Uri) {
        val peer = _state.value.activeDirectPeer ?: return
        val me = _state.value.user ?: return
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            runCatching {
                val encoded = withContext(Dispatchers.IO) {
                    val bmp = com.tahaddi.aloqool.ui.theme.IconCropMath.decodeBoundedBitmap(
                        getApplication(),
                        uri,
                        1024
                    ) ?: throw IllegalStateException("تعذّر قراءة الصورة")
                    val ratio = minOf(640f / bmp.width, 640f / bmp.height, 1f)
                    val w = (bmp.width * ratio).toInt().coerceAtLeast(64)
                    val h = (bmp.height * ratio).toInt().coerceAtLeast(64)
                    val scaled = Bitmap.createScaledBitmap(bmp, w, h, true)
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 72, out)
                    "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                }
                firebase.sendDirectMessage(peer.id, me, "IMAGE", "", encoded, null)
            }.onSuccess {
                _state.update { it.copy(loading = false) }
            }.onFailure { err ->
                _state.update { it.copy(loading = false, error = err.message) }
            }
        }
    }

    fun deleteDirectMessage(messageId: String) {
        val peer = _state.value.activeDirectPeer ?: return
        launchSafe { firebase.deleteDirectMessage(peer.id, messageId) }
    }

    fun startPrivateVoiceCall() {
        val peer = _state.value.activeDirectPeer ?: return
        val me = _state.value.user ?: return
        val pairId = firebase.directChatPairId(me.id, peer.id)
        // Dedicated 1-on-1 private call channel (completely isolated from group room voice!)
        val callRoomId = "direct_call_$pairId"
        voice.joinVoiceChannel(callRoomId)
        launchSafe {
            firebase.sendDirectMessage(peer.id, me, "TEXT", "بدأ مكالمة صوتية خاصة — اضغط زر الاتصال للانضمام", null, null)
        }
    }

    fun endPrivateVoiceCall() {
        voice.leaveVoiceChannel()
    }

    fun setPlayLearnLessonLanguage(langCode: String) {
        _state.update { it.copy(playLearnLessonLanguage = langCode) }
    }

    fun extractPlayLearnFromImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val lessonLang = _state.value.playLearnLessonLanguage
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = true,
                    playLearnOcrWarnings = emptyList(),
                    playLearnOcrStatus = "جاري فحص وضوح وقراءة ${uris.size} صورة بمحرك Tesseract 5 العربي/الإنجليزي..."
                )
            }
            runCatching {
                com.tahaddi.aloqool.service.OcrTextExtractor.extractFromImageUris(getApplication(), uris, lessonLang)
            }.onSuccess { report ->
                val msg = if (report.extractedText.isBlank()) {
                    "فُحصت ${report.processedPages} صورة (${report.engineUsed}) — لم يتم قبول نص واضح. يرجى إعادة تصوير الصفحات بإضاءة جيدة وثبات دون اهتزاز."
                } else {
                    "تم استخراج النص بنجاح من ${report.readablePages}/${report.processedPages} صفحة عبر ${report.engineUsed}! راجع النص ثم اضغط «حوّل درسي إلى لعبة الآن»."
                }
                _state.update {
                    it.copy(
                        loading = false,
                        playLearnExtractedText = if (report.extractedText.isNotBlank()) report.extractedText else it.playLearnExtractedText,
                        playLearnOcrStatus = msg,
                        playLearnOcrWarnings = report.qualityWarningsAr
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(loading = false, playLearnOcrStatus = "تعذّر تحليل الصور: ${err.message}") }
            }
        }
    }

    fun extractPlayLearnFromPdf(uri: Uri) {
        val lessonLang = _state.value.playLearnLessonLanguage
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = true,
                    playLearnOcrWarnings = emptyList(),
                    playLearnOcrStatus = "جاري استخراج النص العربي/الإنجليزي من ملف PDF..."
                )
            }
            runCatching {
                com.tahaddi.aloqool.service.OcrTextExtractor.extractFromPdfUri(getApplication(), uri, lessonLang)
            }.onSuccess { report ->
                val msg = if (report.extractedText.isBlank()) {
                    "تمت قراءة ${report.processedPages} صفحة من PDF — الصفحات غير واضحة بما يكفي، يرجى رفع نسخة أوضح أو لصق النص."
                } else {
                    "تم استخراج النص من ${report.readablePages}/${report.processedPages} صفحة PDF عبر ${report.engineUsed} بنجاح!"
                }
                _state.update {
                    it.copy(
                        loading = false,
                        playLearnExtractedText = if (report.extractedText.isNotBlank()) report.extractedText else it.playLearnExtractedText,
                        playLearnOcrStatus = msg,
                        playLearnOcrWarnings = report.qualityWarningsAr
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(loading = false, playLearnOcrStatus = "تعذّر قراءة ملف PDF: ${err.message}") }
            }
        }
    }

    fun refreshSavedLessons() {
        viewModelScope.launch {
            runCatching { firebase.loadStudentLessons() }
                .onSuccess { list -> _state.update { it.copy(savedLessons = list) } }
        }
    }

    fun saveStudentLesson(lesson: com.tahaddi.aloqool.data.local.SavedStudentLesson) {
        viewModelScope.launch {
            runCatching { firebase.saveStudentLesson(lesson) }
                .onSuccess {
                    refreshSavedLessons()
                    _state.update { it.copy(info = "تم حفظ الدرس في حسابك الخاص بسرية تامة!") }
                }
                .onFailure { err ->
                    _state.update { it.copy(error = "تعذّر حفظ الدرس: ${err.message}") }
                }
        }
    }

    fun deleteStudentLesson(lessonId: String) {
        viewModelScope.launch {
            runCatching { firebase.deleteStudentLesson(lessonId) }
                .onSuccess {
                    refreshSavedLessons()
                    _state.update { it.copy(info = "تم حذف الدرس من حسابك نهائياً.") }
                }
                .onFailure { err ->
                    _state.update { it.copy(error = "تعذّر حذف الدرس: ${err.message}") }
                }
        }
    }

    fun createLessonStudyRoom(game: com.tahaddi.aloqool.data.local.GeneratedStudyGame) {
        val me = _state.value.user ?: return
        if (game.quizItems.isEmpty()) {
            _state.update { it.copy(error = "أضف فقرات كافية للدرس قبل إنشاء غرفة تحدّي مع صديق.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            runCatching {
                firebase.createLessonStudyRoom(me, game.title, game.quizItems)
            }.onSuccess { room ->
                enterRoom(room, asSpectator = false)
                _state.update {
                    it.copy(
                        loading = false,
                        info = "تم إنشاء غرفة دراسة صوتية خاصة لدرس «${game.title}» — شارك الكود (${room.code}) أو ادعُ صديقك من الداخل!",
                        navigationTrigger = "room_lobby"
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(loading = false, error = "تعذّر إنشاء غرفة الدرس: ${err.message}") }
            }
        }
    }

    fun logout() {
        voice.leaveVoiceChannel()
        directMsgListener?.remove()
        roomListener?.remove()
        roomMsgListener?.remove()
        voiceSignalListener?.remove()
        matchListener?.remove()
        notifListener?.remove()
        challengeListener?.remove()
        listenSessionListener?.remove()
        incomingListenListener?.remove()
        firebase.auth.signOut()
        session.clearSession()
        _state.update {
            it.copy(
                user = null,
                isServerVerifiedAdmin = false,
                adminBypassedUpdateOnce = false,
                activeRoom = null,
                activeDirectPeer = null,
                directMessages = emptyList(),
                activeListenSession = null,
                incomingListenInvite = null,
                isSpectating = false,
                activeMatch = null,
                matchEnded = null,
                navigationTrigger = "login"
            )
        }
    }

    private fun launchSafe(block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }.onFailure { err ->
                com.tahaddi.aloqool.service.PerformanceMonitor.recordError()
                _state.update { it.copy(error = err.message) }
            }
        }
    }

    private var gameRoomListener: ListenerRegistration? = null
    private var gameChatListener: ListenerRegistration? = null

    fun createOnlineMiniGameRoom(gameType: String, visibility: String, maxPlayers: Int, initialStateJson: String) {
        val me = _state.value.user ?: return
        launchSafe {
            val room = firebase.createMiniGameRoom(gameType, visibility, maxPlayers, initialStateJson, me)
            gameSessions.saveEngineState(gameType, "ONLINE", initialStateJson, room.id)
            attachMiniGameRoomListeners(room)
            _state.update { it.copy(info = "تم إنشاء غرفة ${gameType} — الكود: ${room.code}") }
        }
    }

    fun joinOnlineMiniGameRoomByCode(code: String, expectedGameType: String) {
        val me = _state.value.user ?: return
        launchSafe {
            val room = firebase.joinMiniGameRoomByCode(code, expectedGameType, me)
            gameSessions.saveEngineState(expectedGameType, "ONLINE", room.stateJson, room.id)
            attachMiniGameRoomListeners(room)
        }
    }

    fun findRandomOnlineMiniGameRoom(gameType: String, maxPlayers: Int, initialStateJson: String) {
        val me = _state.value.user ?: return
        launchSafe {
            val room = firebase.findOrCreateRandomMiniGameRoom(gameType, maxPlayers, initialStateJson, me)
            gameSessions.saveEngineState(gameType, "ONLINE", room.stateJson, room.id)
            attachMiniGameRoomListeners(room)
            _state.update {
                it.copy(
                    info = if (room.playerIds.size >= 2) "تم العثور على منافس — ابدأ اللعب الآن!"
                    else "بانتظار منافس عشوائي (كود الغرفة: ${room.code})..."
                )
            }
        }
    }

    fun recoverOnlineMiniGameRoom(gameType: String) {
        val existing = _state.value.activeGameRoom
        if (existing != null && existing.gameType.equals(gameType, ignoreCase = true)) return
        val savedRoomId = gameSessions.loadEngineRoomId(gameType) ?: return
        if (gameSessions.loadEngineMode(gameType) != "ONLINE") return
        viewModelScope.launch {
            val room = firebase.getMiniGameRoomById(savedRoomId)
            if (room != null && room.status != "FINISHED") {
                attachMiniGameRoomListeners(room)
            } else {
                gameSessions.clearEngineState(gameType)
            }
        }
    }

    fun inviteFriendToMiniGameRoom(friendUserId: String) {
        val room = _state.value.activeGameRoom ?: return
        val me = _state.value.user ?: return
        launchSafe {
            firebase.sendMiniGameInvite(room, friendUserId, me)
            _state.update { it.copy(info = "تم إرسال دعوة اللعب إلى صديقك بنجاح!") }
        }
    }

    fun respondMiniGameInvite(invite: GameInviteDto, accept: Boolean) {
        val me = _state.value.user ?: return
        launchSafe {
            firebase.respondMiniGameInvite(invite.id, accept)
            _incomingGameInvite.value = null
            if (accept && invite.roomCode.isNotBlank()) {
                val room = firebase.joinMiniGameRoomByCode(invite.roomCode, invite.gameType, me)
                gameSessions.saveEngineState(invite.gameType, "ONLINE", room.stateJson, room.id)
                attachMiniGameRoomListeners(room)
                val route = when (invite.gameType.uppercase()) {
                    "DOMINO" -> "domino"
                    "LUDO" -> "ludo"
                    "BILLIARDS" -> "billiards"
                    else -> "home"
                }
                _state.update { it.copy(navigationTrigger = route) }
            }
        }
    }

    fun pingMiniGameRoomHeartbeat(roomId: String) {
        viewModelScope.launch { firebase.pingMiniGameRoomHeartbeat(roomId) }
    }

    private fun attachMiniGameRoomListeners(room: GameRoomDto) {
        gameRoomListener?.remove()
        gameChatListener?.remove()
        _state.update { it.copy(activeGameRoom = room, miniGameMessages = emptyList()) }
        gameRoomListener = firebase.observeMiniGameRoom(room.id) { fresh ->
            if (fresh != null) {
                gameSessions.saveEngineState(fresh.gameType, "ONLINE", fresh.stateJson, fresh.id)
            }
            _state.update { it.copy(activeGameRoom = fresh) }
        }
        gameChatListener = firebase.observeMiniGameChat(room.id) { msgs ->
            _state.update { it.copy(miniGameMessages = msgs) }
        }
        pingMiniGameRoomHeartbeat(room.id)
    }

    fun pushOnlineMiniGameState(roomId: String, stateJson: String, status: String? = null, winnerId: String? = null) {
        val curType = _state.value.activeGameRoom?.gameType
        if (curType != null) {
            gameSessions.saveEngineState(curType, "ONLINE", stateJson, roomId)
        }
        viewModelScope.launch {
            runCatching { firebase.updateMiniGameRoomState(roomId, stateJson, status, winnerId) }
        }
    }

    fun sendOnlineMiniGameChat(roomId: String, text: String, replyTo: RoomChatMessage? = null, stickerId: String? = null) {
        val me = _state.value.user ?: return
        viewModelScope.launch {
            runCatching { firebase.sendMiniGameChat(roomId, me, text, replyTo, stickerId) }
        }
    }

    fun toggleOnlineMiniGameChatReaction(roomId: String, msgId: String, field: String, currentlyActive: Boolean) {
        viewModelScope.launch {
            runCatching { firebase.toggleMiniGameChatReaction(roomId, msgId, field, !currentlyActive) }
        }
    }

    fun leaveOnlineMiniGameRoom(clearSavedGameType: String? = null) {
        val gt = clearSavedGameType ?: _state.value.activeGameRoom?.gameType
        if (gt != null) gameSessions.clearEngineState(gt)
        gameRoomListener?.remove()
        gameRoomListener = null
        gameChatListener?.remove()
        gameChatListener = null
        _state.update { it.copy(activeGameRoom = null, miniGameMessages = emptyList()) }
    }

    fun recordMiniGameResult(gameType: String, won: Boolean, opponentLevel: Int = 1) {
        viewModelScope.launch {
            runCatching {
                val (xp, oldLv, newLv) = firebase.recordMiniGameOutcome(gameType, won, opponentLevel)
                if (won) {
                    sounds.playWin()
                    if (newLv > oldLv) speakDialectFeedback("level_up") else speakDialectFeedback("win")
                } else {
                    sounds.playLose()
                    speakDialectFeedback("loss")
                }
                refreshProfile()
                if (xp > 0L) {
                    _state.update {
                        it.copy(
                            info = if (newLv > oldLv) "مبارك! حصلت على +$xp XP وترقيت إلى المستوى $newLv!"
                            else if (won) "انتصار رائع! حصلت على +$xp XP!"
                            else "حصلت على +$xp XP خبرة مشاركة!"
                        )
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        configListener?.remove()
        themeListener?.remove()
        notifListener?.remove()
        challengeListener?.remove()
        pendingChallengeListener?.remove()
        directMsgListener?.remove()
        roomListener?.remove()
        roomMsgListener?.remove()
        voiceSignalListener?.remove()
        matchListener?.remove()
        listenSessionListener?.remove()
        incomingListenListener?.remove()
        incomingGameInviteListener?.remove()
        gameRoomListener?.remove()
        gameChatListener?.remove()
        voice.leaveVoiceChannel()
        sounds.release()
        gameAudio.release()
        dialectVoice.release()
    }
}

