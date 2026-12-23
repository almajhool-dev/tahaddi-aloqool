package com.tahaddi.aloqool

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.tahaddi.aloqool.service.NotificationHelper
import com.tahaddi.aloqool.service.SecurityGuard
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.screens.*
import com.tahaddi.aloqool.ui.theme.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureChannel(this)
        val tamperViolation = SecurityGuard.verifyIntegrity(this)

        setContent {
            val vm: GameViewModel = viewModel()
            val state by vm.state.collectAsState()
            val navController = rememberNavController()
            val snackbarHostState = remember { SnackbarHostState() }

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

            val photoPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) vm.uploadAvatarFromUri(uri)
            }

            val adminLogoPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) vm.adminUploadImageFromUri(uri, "logo")
            }

            val adminBgPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) vm.adminUploadImageFromUri(uri, "bg")
            }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            // Route automatically once Splash finishes initializing
            LaunchedEffect(state.initialized, state.user?.id) {
                if (!state.initialized) return@LaunchedEffect
                val current = navController.currentDestination?.route
                if (current == "splash") {
                    val dest = when {
                        state.user == null -> "login"
                        state.user?.needsProfileSetup == true -> "profile_setup"
                        else -> "home"
                    }
                    navController.navigate(dest) {
                        popUpTo("splash") { inclusive = true }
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
            val showBottomBar = route in setOf("home", "friends", "challenges", "leaderboard", "profile")

            LaunchedEffect(route) {
                val t0 = System.currentTimeMillis()
                com.tahaddi.aloqool.service.PerformanceMonitor.recordScreenTransition(route, System.currentTimeMillis() - t0)
            }

            TahaddiTheme(
                darkTheme = state.isDarkTheme,
                language = state.language,
                designConfig = state.designConfig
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
                    // Hardware-accelerated Background / Custom Admin Background across the entire app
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
                                val isIos = state.designConfig.isIosMode
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (isIos) 0.88f else 0.94f),
                                    tonalElevation = if (isIos) 0.dp else 3.dp
                                ) {
                                    val items = listOf(
                                        Triple("home", tr(lang, "الرئيسية", "Home"), Icons.Default.Home),
                                        Triple("friends", tr(lang, "الأصدقاء", "Friends"), Icons.Default.Group),
                                        Triple("challenges", tr(lang, "التحديات", "Duels"), Icons.Default.FlashOn),
                                        Triple("leaderboard", tr(lang, "الترتيب", "Ranks"), Icons.Default.Leaderboard),
                                        Triple("profile", tr(lang, "حسابي", "Profile"), Icons.Default.Person)
                                    )
                                    items.forEach { (r, label, icon) ->
                                        NavigationBarItem(
                                            selected = route == r,
                                            onClick = {
                                                navController.navigate(r) {
                                                    popUpTo("home") { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = { Icon(icon, contentDescription = label) },
                                            label = { Text(label, maxLines = 1) }
                                        )
                                    }
                                }
                            }
                        }
                    ) { padding ->
                        Box(Modifier.padding(padding)) {
                            // Silky 150ms Facebook / Instagram / iOS-style fluid navigation transitions
                            val fastSpec = androidx.compose.animation.core.tween<Float>(
                                durationMillis = 150,
                                easing = androidx.compose.animation.core.FastOutSlowInEasing
                            )
                            val slideSpec = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(
                                durationMillis = 170,
                                easing = androidx.compose.animation.core.FastOutSlowInEasing
                            )
                            NavHost(
                                navController = navController,
                                startDestination = "splash",
                                enterTransition = {
                                    androidx.compose.animation.fadeIn(fastSpec) +
                                        androidx.compose.animation.slideInHorizontally(slideSpec) { it / 14 }
                                },
                                exitTransition = {
                                    androidx.compose.animation.fadeOut(fastSpec)
                                },
                                popEnterTransition = {
                                    androidx.compose.animation.fadeIn(fastSpec) +
                                        androidx.compose.animation.slideInHorizontally(slideSpec) { -it / 14 }
                                },
                                popExitTransition = {
                                    androidx.compose.animation.fadeOut(fastSpec)
                                }
                            ) {
                                composable("splash") {
                                    SplashScreen(state.language, state.customLogoUri, state.customAppTitle)
                                }
                                composable("login") {
                                    LoginScreen(state, vm) {
                                        navController.navigate("local_duel")
                                    }
                                }
                                composable("local_duel") {
                                    LocalDuelScreen(state.language, vm) {
                                        navController.popBackStack()
                                    }
                                }
                                composable("profile_setup") { ProfileSetupScreen(state, vm) }
                                composable("home") { HomeScreen(state, vm) { navController.navigate(it) } }
                                composable("friends") { FriendsScreen(state, vm) }
                                composable("challenges") { ChallengesScreen(state, vm) { navController.navigate(it) } }
                                composable("challenge_waiting") { ChallengeWaitingScreen(state) { navController.popBackStack() } }
                                composable("leaderboard") { LeaderboardScreen(state, vm) }
                                composable("profile") {
                                    ProfileScreen(state, vm) {
                                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }
                                }
                                composable("settings") {
                                    SettingsScreen(
                                        state = state,
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onOpenAdmin = { navController.navigate("admin_studio") }
                                    )
                                }
                                composable("admin_studio") {
                                    AdminStudioScreen(
                                        state = state,
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onPickHeroLogo = {
                                            adminLogoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        onPickBackgroundImage = {
                                            adminBgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        }
                                    )
                                }
                                composable("rooms_browser") { RoomsBrowserScreen(state, vm) { navController.popBackStack() } }
                                composable("category_select") {
                                    CategorySelectionScreen(
                                        state = state,
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onNext = { navController.navigate("difficulty_setup") }
                                    )
                                }
                                composable("difficulty_setup") {
                                    DifficultySetupScreen(state, vm) { navController.popBackStack() }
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
                                            navController.navigate("category_select")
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
                                            navController.navigate("room_lobby") {
                                                popUpTo("home")
                                                launchSingleTop = true
                                            }
                                        },
                                        onBackHome = {
                                            navController.navigate("home") {
                                                popUpTo(0) { inclusive = true }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Optional In-App OTA Update Modal (when Admin publishes an OPTIONAL update)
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
                }
            }
        }
    }
}
