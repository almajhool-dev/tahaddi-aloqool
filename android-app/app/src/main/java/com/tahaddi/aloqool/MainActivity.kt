package com.tahaddi.aloqool

import android.Manifest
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        NotificationHelper.ensureChannel(this)
        val tamperViolation = SecurityGuard.verifyIntegrity(this)
        val initialDeepLink = intent?.data

        setContent {
            val vm: GameViewModel = viewModel()
            val state by vm.state.collectAsState()
            val designConfig = remember(state.remoteConfig) { state.designConfig }
            val navController = rememberNavController()
            val snackbarHostState = remember { SnackbarHostState() }

            /**
             * Zero-lag direct navigation:
             * - No artificial 280ms lockout blocking fast taps.
             * - Jumping to "home" pops directly to the existing Home entry in O(1) without saveState stalls.
             * - Other primary tabs switch instantaneously with singleTop and lightweight state preservation.
             */
            fun navigateTopLevel(dest: String) {
                val cur = navController.currentDestination?.route
                if (cur == dest) return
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

            // Handle reactive navigation triggers from ViewModel
            LaunchedEffect(state.navigationTrigger) {
                val target = state.navigationTrigger ?: return@LaunchedEffect
                navController.navigate(target) {
                    if (target == "home" || target == "login") {
                        popUpTo(0) { inclusive = true }
                    }
                    launchSingleTop = true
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

            // Persistent Bottom Navigation Bar shown across ALL primary & browse sections so 1-tap switching ALWAYS works!
            val showBottomBar = route in setOf(
                "home", "play_learn", "friends", "challenges", "leaderboard", "profile",
                "rooms_browser", "settings", "founder_credits", "listen_together"
            )

            LaunchedEffect(route) {
                val t0 = System.currentTimeMillis()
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

                    Scaffold(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            if (showBottomBar) {
                                val lang = state.language
                                val isIos = designConfig.isIosMode
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (isIos) 0.90f else 0.96f),
                                    tonalElevation = if (isIos) 0.dp else 4.dp
                                ) {
                                    val items = listOf(
                                        Triple("home", LocalizationEngine.t(lang, "nav_home", "الرئيسية"), Icons.Default.Home),
                                        Triple("play_learn", LocalizationEngine.t(lang, "nav_learn", "تعلّم"), Icons.Default.School),
                                        Triple("friends", LocalizationEngine.t(lang, "nav_friends", "الأصدقاء"), Icons.Default.Group),
                                        Triple("challenges", LocalizationEngine.t(lang, "nav_duels", "التحديات"), Icons.Default.FlashOn),
                                        Triple("profile", LocalizationEngine.t(lang, "nav_profile", "حسابي"), Icons.Default.Person)
                                    )
                                    items.forEach { (r, label, icon) ->
                                        NavigationBarItem(
                                            selected = route == r,
                                            onClick = { navigateTopLevel(r) },
                                            icon = { Icon(icon, contentDescription = label) },
                                            label = { Text(label, fontSize = 10.sp, maxLines = 1) }
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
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
                                    LocalDuelScreen(state.language, vm) {
                                        safeBack()
                                    }
                                }
                                composable("profile_setup") { ProfileSetupScreen(state, vm) }
                                composable("home") {
                                    HomeScreen(state, vm) { dest ->
                                        if (dest in setOf("home", "play_learn", "friends", "challenges", "profile")) {
                                            navigateTopLevel(dest)
                                        } else {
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
                                composable("domino") {
                                    DominoScreen(
                                        state = state,
                                        vm = vm,
                                        onBack = { safeBack() }
                                    )
                                }
                                composable("ludo") {
                                    LudoScreen(
                                        state = state,
                                        vm = vm,
                                        onBack = { safeBack() }
                                    )
                                }
                                composable("billiards") {
                                    BilliardsScreen(
                                        state = state,
                                        vm = vm,
                                        onBack = { safeBack() }
                                    )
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
                                        onOpenFounderCredits = { navController.navigate("founder_credits") { launchSingleTop = true } }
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
                }
            }
        }
    }
}
