package com.tahaddi.aloqool

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.tahaddi.aloqool.service.NotificationHelper
import com.tahaddi.aloqool.service.PerformanceMonitor
import com.tahaddi.aloqool.service.SecurityGuard
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.screens.*
import com.tahaddi.aloqool.ui.theme.*
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val latestNotificationIntent = MutableStateFlow<Intent?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        latestNotificationIntent.value = intent
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // ROOT IME & EDGE-TO-EDGE FIX (Section 7): Ensures Jetpack Compose `WindowInsets.ime` ALWAYS delivers exact keyboard height across Android 10-15!
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        NotificationHelper.ensureChannel(this)
        val tamperViolation = SecurityGuard.verifyIntegrity(this)
        val initialDeepLink = intent?.data
        latestNotificationIntent.value = intent

        setContent {
            val vm: GameViewModel = viewModel()
            val state by vm.state.collectAsState()
            val audioState by vm.globalAudio.state.collectAsState()
            val dcMicMuted by vm.directCallMicMuted.collectAsState()
            val dcSpeakerOn by vm.directCallSpeakerOn.collectAsState()
            val dcVoiceStatus by vm.directCallVoiceStatus.collectAsState()
            val pendingNotifIntent by latestNotificationIntent.collectAsState()

            val designConfig = remember(state.remoteConfig) { state.designConfig }
            val navController = rememberNavController()
            val snackbarHostState = remember { SnackbarHostState() }

            // Dynamic context holders for file/audio/wallpaper pickers
            var pendingVoiceStudioTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
            var pendingWallpaperPairId by remember { mutableStateOf<String?>(null) }
            var activeWallpaperGalleryPairId by remember { mutableStateOf<String?>(null) }

            fun navigateTopLevel(dest: String) {
                val cur = navController.currentDestination?.route
                if (cur == dest) return
                vm.sfx150.playAction("page_open")
                if (dest == "home") {
                    if (!navController.popBackStack("home", inclusive = false)) {
                        navController.navigate("home") {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                    return
                }
                navController.navigate(dest) {
                    popUpTo("home") {
                        saveState = true
                        inclusive = false
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }

            fun safeBack() {
                val cur = navController.currentDestination?.route
                if (cur !in setOf("home", "login", "splash")) {
                    if (!navController.popBackStack()) {
                        navigateTopLevel("home")
                    }
                }
            }

            if (tamperViolation != null) {
                TahaddiTheme(darkTheme = true, language = state.language) {
                    SecurityTamperOverlay3D(language = state.language, reason = tamperViolation)
                }
                return@setContent
            }

            val notifPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) {}

            val micPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) vm.joinRoomVoice()
            }

            val privateCallMicLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) vm.startPrivateVoiceCall()
            }

            val acceptCallMicLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) vm.acceptIncomingDirectCall()
            }

            val photoPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) vm.openAvatarCropEditor(uri)
            }

            val directChatPhotoPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) vm.sendDirectPhotoFromUri(uri)
            }

            val directChatFilePicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) vm.sendDirectFileFromUri(uri)
            }

            val chatWallpaperPhotoPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) vm.applyCustomChatWallpaperFromUri(uri, pendingWallpaperPairId)
            }

            val voiceStudioAudioPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                val target = pendingVoiceStudioTarget
                if (uri != null && target != null) {
                    val uid = state.user?.id.orEmpty()
                    vm.voiceStudio.importAudioFromUri(uid, target.first, target.second, uri)
                    vm.notifyVoiceStudioChanged()
                }
            }

            val playLearnImagesPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.PickMultipleVisualMedia(10)
            ) { uris ->
                if (uris.isNotEmpty()) vm.extractPlayLearnFromImages(uris)
            }

            val playLearnPdfPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) vm.extractPlayLearnFromPdf(uri)
            }

            val adminLogoPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) vm.openIconCropEditor(uri)
            }

            val adminBgPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) vm.adminUploadImageFromUri(uri, "bg")
            }

            val adminTemplatePhotoPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) vm.openNewTemplatePickerResult(uri)
            }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            // Route automatically once Splash finishes initializing (+ Deep Link support!)
            LaunchedEffect(state.initialized, state.user?.id) {
                if (!state.initialized) return@LaunchedEffect
                val current = navController.currentDestination?.route
                if (current == "splash") {
                    val dest = when {
                        state.user == null -> "login"
                        state.user?.needsProfileSetup == true -> "profile_setup"
                        initialDeepLink?.host == "play_learn" -> "play_learn"
                        initialDeepLink?.host == "friends" -> "friends"
                        initialDeepLink?.host == "profile" -> "profile"
                        initialDeepLink?.host == "founder" -> "founder_credits"
                        else -> "home"
                    }
                    navController.navigate(dest) {
                        popUpTo("splash") { inclusive = true }
                    }
                    if (state.user != null && initialDeepLink?.host == "room") {
                        val code = initialDeepLink.lastPathSegment
                        if (!code.isNullOrBlank()) vm.joinRoomByCode(code)
                    }
                }
            }

            // Forward Notification Deep-Link / Call Actions on Launch or Warm Resume
            LaunchedEffect(pendingNotifIntent, state.initialized, state.user?.id) {
                val itn = pendingNotifIntent ?: return@LaunchedEffect
                if (!state.initialized || state.user == null) return@LaunchedEffect
                val nRoute = itn.getStringExtra(NotificationHelper.EXTRA_ROUTE)
                val nTarget = itn.getStringExtra(NotificationHelper.EXTRA_TARGET_ID)
                val nCallId = itn.getStringExtra(NotificationHelper.EXTRA_CALL_ID)
                val nCallAction = itn.getStringExtra(NotificationHelper.EXTRA_CALL_ACTION)
                if (!nRoute.isNullOrBlank() || !nCallId.isNullOrBlank()) {
                    vm.handleNotificationDeepLink(nRoute, nTarget, nCallId, nCallAction)
                    latestNotificationIntent.value = null
                }
            }

            // Handle reactive navigation triggers from ViewModel safely (never crashes on rapid triggers)
            LaunchedEffect(state.navigationTrigger) {
                val target = state.navigationTrigger ?: return@LaunchedEffect
                runCatching {
                    navController.navigate(target) {
                        if (target == "home" || target == "login") {
                            popUpTo(0) { inclusive = true }
                        }
                        launchSingleTop = true
                    }
                }.onFailure { err ->
                    com.tahaddi.aloqool.service.GlobalGameHealthEngine.recordEvent(
                        severity = "ERROR",
                        category = "SCREEN_ERROR",
                        screen = target,
                        reason = "خطأ أثناء الانتقال إلى الشاشة ($target)",
                        throwable = err,
                        recoveryAction = "استهلاك أمر الانتقال بأمان دون إغلاق التطبيق"
                    )
                }
                vm.consumeNavigationTrigger()
            }

            // Surface errors & info via Snackbar
            LaunchedEffect(state.error, state.info) {
                val msg = state.error ?: state.info
                if (!msg.isNullOrBlank()) {
                    snackbarHostState.showSnackbar(msg)
                    vm.clearBanner()
                }
            }

            val backStack by navController.currentBackStackEntryAsState()
            val route = backStack?.destination?.route ?: "splash"

            val density = LocalDensity.current
            val imeVisible = WindowInsets.ime.getBottom(density) > 0

            // Translucent Floating Bottom Navigation Bar shown ONLY on browse/primary tabs AND hidden when keyboard is open!
            val showBottomBar = !imeVisible && route in setOf(
                "home", "play_learn", "friends", "challenges", "leaderboard", "profile",
                "rooms_browser", "settings", "founder_credits", "listen_together",
                "voice_studio", "sfx_library", "chat_wallpapers", "global_servers"
            )

            LaunchedEffect(route) {
                val t0 = System.currentTimeMillis()
                com.tahaddi.aloqool.service.GlobalGameHealthEngine.updateScreenContext(route)
                PerformanceMonitor.recordScreenTransition(route, System.currentTimeMillis() - t0)
            }

            TahaddiTheme(
                darkTheme = state.isDarkTheme,
                language = state.language,
                designConfig = designConfig
            ) {
                val ota = state.otaConfig
                if (state.forceUpdateRequired) {
                    val lang = state.language
                    ForceUpdateOverlay3D(
                        language = lang,
                        currentVersion = BuildConfig.VERSION_NAME,
                        latestVersion = ota.latestVersionName.ifBlank { BuildConfig.VERSION_NAME },
                        releaseDate = ota.releaseDate,
                        message = if (lang == "en") ota.changelogEn else ota.changelogAr,
                        updateUrl = ota.apkUrl,
                        expectedSha256 = ota.sha256,
                        isMandatory = true,
                        isAdmin = state.isAdmin,
                        onAdminBypass = { vm.dismissUpdateForAdminSession() }
                    )
                    return@TahaddiTheme
                }
                if (state.maintenanceMode) {
                    val lang = state.language
                    MaintenanceOverlay3D(
                        language = lang,
                        message = if (lang == "en") state.remoteConfig["maintenanceMessageEn"].orEmpty()
                        else state.remoteConfig["maintenanceMessageAr"].orEmpty()
                    )
                    return@TahaddiTheme
                }

                Box(Modifier.fillMaxSize()) {
                    AnimatedGameBackground(
                        style = state.animatedBgStyle,
                        customBgUri = state.customBgUri
                    )

                    // Zero contentWindowInsets so child chat screens receive raw full WindowInsets.ime!
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        snackbarHost = {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier
                                    .navigationBarsPadding()
                                    .padding(bottom = if (showBottomBar) 82.dp else 12.dp)
                            )
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .padding(innerPadding)
                        ) {
                            val trStyle = designConfig.transitionStyle
                            NavHost(
                                navController = navController,
                                startDestination = "splash",
                                enterTransition = {
                                    when (trStyle) {
                                        "INSTANT_FAST" -> EnterTransition.None
                                        "IOS_SPRING" -> fadeIn(tween(140, easing = FastOutSlowInEasing)) +
                                            slideInHorizontally(tween(150, easing = FastOutSlowInEasing)) { it / 14 }
                                        "ZOOM_FADE" -> fadeIn(tween(120)) + androidx.compose.animation.scaleIn(tween(120), initialScale = 0.96f)
                                        "VERTICAL_RISE" -> fadeIn(tween(110)) + androidx.compose.animation.slideInVertically(tween(120)) { it / 14 }
                                        else -> fadeIn(animationSpec = tween(90, easing = FastOutSlowInEasing))
                                    }
                                },
                                exitTransition = {
                                    if (trStyle == "INSTANT_FAST") ExitTransition.None
                                    else fadeOut(animationSpec = tween(75))
                                },
                                popEnterTransition = {
                                    when (trStyle) {
                                        "INSTANT_FAST" -> EnterTransition.None
                                        "IOS_SPRING" -> fadeIn(tween(120, easing = FastOutSlowInEasing)) +
                                            slideInHorizontally(tween(130, easing = FastOutSlowInEasing)) { -it / 16 }
                                        else -> fadeIn(animationSpec = tween(90, easing = FastOutSlowInEasing))
                                    }
                                },
                                popExitTransition = {
                                    when (trStyle) {
                                        "INSTANT_FAST" -> ExitTransition.None
                                        "IOS_SPRING" -> fadeOut(tween(90)) +
                                            slideOutHorizontally(tween(120)) { it / 16 }
                                        else -> fadeOut(animationSpec = tween(75))
                                    }
                                }
                            ) {
                                composable("splash") {
                                    SplashScreen(state.language, state.customLogoUri, state.customAppTitle)
                                }
                                composable("login") {
                                    LoginScreen(state, vm) {
                                        navController.navigate("local_duel") { launchSingleTop = true }
                                    }
                                }
                                composable("local_duel") {
                                    LocalDuelScreen(state.language, vm) { safeBack() }
                                }
                                composable("profile_setup") { ProfileSetupScreen(state, vm) }
                                composable("home") {
                                    HomeScreen(state, vm) { dest ->
                                        if (dest in setOf("home", "play_learn", "friends", "challenges", "profile")) {
                                            navigateTopLevel(dest)
                                        } else {
                                            if (dest == "chat_wallpapers") activeWallpaperGalleryPairId = null
                                            navController.navigate(dest) { launchSingleTop = true }
                                        }
                                    }
                                }
                                composable("play_learn") {
                                    PlayLearnScreen(
                                        state = state,
                                        vm = vm,
                                        onPickLessonImages = {
                                            playLearnImagesPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        onPickLessonPdf = {
                                            playLearnPdfPicker.launch(arrayOf("application/pdf"))
                                        }
                                    )
                                }
                                composable("friends") { FriendsScreen(state, vm) }
                                composable("private_chat") {
                                    PrivateChatScreen(
                                        state = state,
                                        vm = vm,
                                        onBack = {
                                            vm.closeDirectChat()
                                            safeBack()
                                        },
                                        onPickChatPhoto = {
                                            directChatPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        onPickChatFile = {
                                            directChatFilePicker.launch(arrayOf("*/*"))
                                        },
                                        onOpenWallpaperGallery = { pairId ->
                                            activeWallpaperGalleryPairId = pairId
                                            navController.navigate("chat_wallpapers") { launchSingleTop = true }
                                        },
                                        onRequestMicForCall = {
                                            privateCallMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    )
                                }
                                composable("challenges") {
                                    ChallengesScreen(state, vm) { navController.navigate(it) { launchSingleTop = true } }
                                }
                                composable("challenge_waiting") { ChallengeWaitingScreen(state) { safeBack() } }
                                composable("leaderboard") { LeaderboardScreen(state, vm) }
                                composable("listen_together") {
                                    ListenTogetherScreen(
                                        state = state,
                                        vm = vm,
                                        onBack = { safeBack() }
                                    )
                                }
                                composable("voice_studio") {
                                    VoiceStudioScreen(
                                        vm = vm,
                                        onPickAudioFile = { scopeKey, evId ->
                                            pendingVoiceStudioTarget = scopeKey to evId
                                            voiceStudioAudioPicker.launch(arrayOf("audio/*"))
                                        },
                                        onBack = { safeBack() }
                                    )
                                }
                                composable("sfx_library") {
                                    Sfx150LibraryScreen(vm = vm, onBack = { safeBack() })
                                }
                                composable("chat_wallpapers") {
                                    ChatWallpaperGalleryScreen(
                                        vm = vm,
                                        targetPairId = activeWallpaperGalleryPairId,
                                        onPickCustomPhoto = { pid ->
                                            pendingWallpaperPairId = pid
                                            chatWallpaperPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        onBack = { safeBack() }
                                    )
                                }
                                composable("global_servers") {
                                    GlobalServersAndPrivacyScreen(vm = vm, onBack = { safeBack() })
                                }
                                composable("domino") {
                                    DominoScreen(state = state, vm = vm, onBack = { safeBack() })
                                }
                                composable("ludo") {
                                    LudoScreen(state = state, vm = vm, onBack = { safeBack() })
                                }
                                composable("billiards") {
                                    BilliardsScreen(state = state, vm = vm, onBack = { safeBack() })
                                }
                                composable("profile") {
                                    ProfileScreen(state, vm) {
                                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }
                                }
                                composable("settings") {
                                    SettingsScreen(
                                        state = state,
                                        vm = vm,
                                        onBack = { safeBack() },
                                        onOpenAdmin = { navController.navigate("admin_studio") { launchSingleTop = true } },
                                        onOpenFounderCredits = { navController.navigate("founder_credits") { launchSingleTop = true } },
                                        onOpenRoute = { dest ->
                                            if (dest == "chat_wallpapers") activeWallpaperGalleryPairId = null
                                            navController.navigate(dest) { launchSingleTop = true }
                                        }
                                    )
                                }
                                composable("founder_credits") {
                                    FounderCreditsScreen(
                                        language = state.language,
                                        customLogoUri = state.customLogoUri,
                                        onBack = { safeBack() }
                                    )
                                }
                                composable("admin_studio") {
                                    AdminStudioScreen(
                                        state = state,
                                        vm = vm,
                                        onBack = { safeBack() },
                                        onPickHeroLogoForCrop = {
                                            adminLogoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        onPickBackgroundImage = {
                                            adminBgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        onPickNewTemplatePhoto = {
                                            adminTemplatePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        }
                                    )
                                }
                                composable("rooms_browser") { RoomsBrowserScreen(state, vm) { safeBack() } }
                                composable("category_select") {
                                    CategorySelectionScreen(
                                        state = state,
                                        vm = vm,
                                        onBack = { safeBack() },
                                        onNext = { navController.navigate("difficulty_setup") { launchSingleTop = true } }
                                    )
                                }
                                composable("difficulty_setup") {
                                    DifficultySetupScreen(state, vm) { safeBack() }
                                }
                                composable("room_lobby") {
                                    RoomLobbyScreen(
                                        state = state,
                                        vm = vm,
                                        onRequestMicPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                        onEditSettings = {
                                            val r = state.activeRoom ?: return@RoomLobbyScreen
                                            vm.updateSetupDraft {
                                                it.copy(
                                                    mode = "EDIT_ROOM",
                                                    editingRoomId = r.id,
                                                    categoryId = r.categoryId ?: "general_culture",
                                                    difficulty = r.difficulty,
                                                    roundsPerPlayer = r.roundsPerPlayer,
                                                    timeLimitSeconds = r.timeLimitSeconds,
                                                    allowEmbarrassing = r.allowEmbarrassing,
                                                    allowSpectators = r.allowSpectators
                                                )
                                            }
                                            navController.navigate("category_select") { launchSingleTop = true }
                                        }
                                    )
                                }
                                composable("match") {
                                    MatchScreen(
                                        state = state,
                                        vm = vm,
                                        onRequestMicPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                                    )
                                }
                                composable("match_result") {
                                    MatchResultScreen(
                                        state = state,
                                        onBackToRoom = {
                                            vm.onReturnedToRoomFromMatch()
                                            navController.navigate("room_lobby") {
                                                popUpTo("home")
                                                launchSingleTop = true
                                            }
                                        },
                                        onBackHome = {
                                            vm.leaveActiveRoom()
                                            navigateTopLevel("home")
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Dock: Persistent Audio Mini-Player + Translucent Floating Glass Bottom Bar (Sections 2 & 13)
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    ) {
                        if (audioState.currentTrack != null && route != "listen_together" && !imeVisible) {
                            PersistentAudioMiniPlayer(
                                audioState = audioState,
                                onTogglePlay = { vm.globalAudio.togglePlayPause() },
                                onNext = { vm.globalAudio.playNext() },
                                onPrev = { vm.globalAudio.playPrevious() },
                                onClose = { vm.globalAudio.stopAndClear() },
                                onOpenFullPlayer = { navController.navigate("listen_together") { launchSingleTop = true } }
                            )
                        }

                        if (showBottomBar) {
                            val lang = state.language
                            val navTabs = listOf(
                                Triple("home", LocalizationEngine.t(lang, "nav_home", "الرئيسية"), Icons.Default.Home),
                                Triple("friends", LocalizationEngine.t(lang, "nav_friends", "الأصدقاء"), Icons.Default.Group),
                                Triple("challenges", LocalizationEngine.t(lang, "nav_duels", "التحديات"), Icons.Default.FlashOn),
                                Triple("play_learn", tr(lang, "العب وتعلم", "Play & Learn"), Icons.Default.School),
                                Triple("profile", LocalizationEngine.t(lang, "nav_profile", "حسابي"), Icons.Default.Person)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .shadow(16.dp, RoundedCornerShape(26.dp), ambientColor = Color.Black, spotColor = Color(0xFF38BDF8))
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                Color(0xD40A1024),
                                                Color(0xDE101B38),
                                                Color(0xD40A1024)
                                            )
                                        )
                                    )
                                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(26.dp))
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceAround,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    navTabs.forEach { (r, label, icon) ->
                                        val selected = route == r
                                        val tint = if (selected) RoyalGold else Color(0xFFB4C2DB)
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(18.dp))
                                                .background(if (selected) RoyalGold.copy(alpha = 0.15f) else Color.Transparent)
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) { navigateTopLevel(r) }
                                                .padding(vertical = 6.dp, horizontal = 2.dp)
                                        ) {
                                            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = label,
                                                color = tint,
                                                fontSize = 9.5.sp,
                                                fontWeight = if (selected) FontWeight.Black else FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Optional In-App OTA Update Modal
                    if (state.showOptionalUpdateDialog) {
                        val lang = state.language
                        ForceUpdateOverlay3D(
                            language = lang,
                            currentVersion = BuildConfig.VERSION_NAME,
                            latestVersion = ota.latestVersionName.ifBlank { BuildConfig.VERSION_NAME },
                            releaseDate = ota.releaseDate,
                            message = if (lang == "en") ota.changelogEn else ota.changelogAr,
                            updateUrl = ota.apkUrl,
                            expectedSha256 = ota.sha256,
                            isMandatory = false,
                            isAdmin = state.isAdmin,
                            onDismissOptional = { vm.dismissOptionalUpdate() }
                        )
                    }

                    state.inspectedPlayer?.let { player ->
                        PublicPlayerProfileDialog(
                            player = player,
                            language = state.language,
                            isMe = player.id == state.user?.id,
                            onReportUser = { reason ->
                                vm.submitReport("USER", player.id, reason, "بلاغ عن اللاعب ${player.displayName} (@${player.username ?: ""})")
                                vm.dismissInspectedPlayer()
                            },
                            onDismiss = { vm.dismissInspectedPlayer() }
                        )
                    }

                    if (state.pendingAvatarCropUri != null || state.pendingAvatarEditBitmap != null) {
                        IconCropEditorDialog(
                            sourceUri = state.pendingAvatarCropUri,
                            initialBitmap = state.pendingAvatarEditBitmap,
                            appTitle = state.customAppTitle ?: "تحدّي العقول",
                            isAvatarMode = true,
                            onApprove = { cropped -> vm.approveCroppedUserAvatar(cropped) },
                            onCancel = { vm.dismissAvatarCropEditor() }
                        )
                    }

                    // Top Z-Order Full-Screen 1-on-1 Incoming & Active Private Voice Call Overlay!
                    if (state.incomingDirectCall != null || state.activeDirectCall != null) {
                        IncomingAndActiveDirectCallOverlay(
                            incomingCall = state.incomingDirectCall,
                            activeCall = state.activeDirectCall,
                            myUserId = state.user?.id.orEmpty(),
                            micMuted = dcMicMuted,
                            speakerOn = dcSpeakerOn,
                            voiceStatus = dcVoiceStatus,
                            onAccept = { acceptCallMicLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            onReject = { vm.rejectIncomingDirectCall() },
                            onEnd = { vm.endPrivateVoiceCall() },
                            onToggleMute = { vm.toggleDirectCallMicMute() },
                            onToggleSpeaker = { vm.toggleDirectCallSpeaker() }
                        )
                    }
                }
            }
        }
    }
}
