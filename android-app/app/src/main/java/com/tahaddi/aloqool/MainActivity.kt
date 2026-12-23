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
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.tahaddi.aloqool.service.NotificationHelper
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.screens.*
import com.tahaddi.aloqool.ui.theme.ForceUpdateOverlay3D
import com.tahaddi.aloqool.ui.theme.MaintenanceOverlay3D
import com.tahaddi.aloqool.ui.theme.TahaddiTheme
import com.tahaddi.aloqool.ui.theme.tr

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureChannel(this)

        setContent {
            val vm: GameViewModel = viewModel()
            val state by vm.state.collectAsState()
            val navController = rememberNavController()
            val snackbarHostState = remember { SnackbarHostState() }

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

            // Handle reactive navigation triggers from ViewModel (challenge accepted, match started, match ended, logout)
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

            TahaddiTheme(darkTheme = state.isDarkTheme, language = state.language) {
                if (state.forceUpdateRequired) {
                    val lang = state.language
                    ForceUpdateOverlay3D(
                        language = lang,
                        latestVersion = state.remoteConfig["appLatestVersionName"] ?: "2.0.0",
                        message = if (lang == "en") state.remoteConfig["appUpdateMessageEn"].orEmpty()
                        else state.remoteConfig["appUpdateMessageAr"].orEmpty(),
                        updateUrl = state.remoteConfig["appUpdateUrl"].orEmpty()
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

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (showBottomBar) {
                            val lang = state.language
                            NavigationBar {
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
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                ) { padding ->
                    Box(Modifier.padding(padding)) {
                        NavHost(navController = navController, startDestination = "splash") {
                            composable("splash") { SplashScreen(state.language) }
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
                            composable("settings") { SettingsScreen(state, vm) { navController.popBackStack() } }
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
                                                allowEmbarrassing = r.allowEmbarrassing
                                            )
                                        }
                                        navController.navigate("category_select")
                                    }
                                )
                            }
                            composable("match") { MatchScreen(state, vm) }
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
            }
        }
    }
}
