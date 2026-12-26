package com.tahaddi.aloqool.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tahaddi.aloqool.R
import com.tahaddi.aloqool.service.PerformanceMonitor
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(language: String, customLogoUri: String? = null, customTitle: String? = null) {
    val infiniteTransition = rememberInfiniteTransition(label = "splash")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse),
        label = "pulse"
    )
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(modifier = Modifier.scale(pulse)) {
                AppLogo3D(size = 132.dp, customLogoUri = customLogoUri)
            }
            Spacer(Modifier.height(22.dp))
            Text(
                text = customTitle ?: tr(language, "تحدّي العقول", "Mind Challenge"),
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = tr(language, "ساحة الذكاء والمنافسة 3D", "3D Live Mind Arena"),
                color = RoyalGoldLight,
                fontSize = 14.sp
            )
            Spacer(Modifier.height(28.dp))
            CircularProgressIndicator(color = RoyalGold, strokeWidth = 3.dp)
        }
    }
}

@Composable
fun LoginScreen(state: UiState, vm: GameViewModel, onOpenInstantLocal: () -> Unit = {}) {
    val context = LocalContext.current
    val lang = state.language
    val loginStyle = state.designConfig.loginStyle
    val loginAccent = when (loginStyle) {
        "CYBER_PORTAL" -> Color(0xFF22D3EE)
        "IOS_MINIMAL" -> IosBlue
        "ESPORTS_GATE" -> Color(0xFFF43F5E)
        "COSMIC_WELCOME" -> Color(0xFFA855F7)
        else -> RoyalGold
    }
    val loginBannerRes = when (loginStyle) {
        "CYBER_PORTAL" -> R.drawable.tpl_bg_cyber
        "IOS_MINIMAL" -> R.drawable.tpl_bg_arctic_glass
        "ESPORTS_GATE" -> R.drawable.tpl_bg_crimson_duel
        "COSMIC_WELCOME" -> R.drawable.tpl_bg_space
        "GOLD_VIP" -> R.drawable.tpl_bg_golden_arena
        else -> R.drawable.tpl_bg_royal_palace
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        GameCard3D(accent = loginAccent, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.2.dp, loginAccent.copy(alpha = 0.6f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(loginBannerRes),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                    AppLogo3D(size = 96.dp, customLogoUri = state.customLogoUri)
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = state.customAppTitle ?: tr(lang, "تحدّي العقول", "Mind Challenge"),
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = tr(
                        lang,
                        "تحدّ أصدقاءك بالصوت والأسئلة الاحترافية وارتقِ للمستوى 100",
                        "Challenge friends with voice & pro trivia up to Level 100"
                    ),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 6.dp, bottom = 26.dp)
                )

                GameButton3D(
                    text = if (state.loading) tr(lang, "جاري الاتصال...", "Signing in...")
                    else tr(lang, "تسجيل الدخول بواسطة Google", "Sign in with Google"),
                    icon = Icons.Default.AccountCircle,
                    topColor = Color(0xFFFBBF24),
                    bottomColor = Color(0xFFD97706),
                    lipColor = Color(0xFF92400E),
                    textColor = Color(0xFF111827),
                    enabled = !state.loading,
                    onClick = { vm.signInWithGoogle(context) },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(14.dp))

                GameButton3D(
                    text = tr(lang, "العب الآن — تحدّي العقول 3D", "Play Now — 3D Arena"),
                    icon = Icons.Default.PlayArrow,
                    topColor = Color(0xFF34D399),
                    bottomColor = Color(0xFF059669),
                    lipColor = Color(0xFF065F46),
                    textColor = Color.White,
                    onClick = onOpenInstantLocal,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(20.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilterChip(
                        selected = lang == "ar",
                        onClick = { vm.updatePreferences(language = "ar") },
                        label = { Text("العربية", fontWeight = FontWeight.Bold) }
                    )
                    FilterChip(
                        selected = lang == "en",
                        onClick = { vm.updatePreferences(language = "en") },
                        label = { Text("English", fontWeight = FontWeight.Bold) }
                    )
                }
            }
        }
    }
}

@Composable
fun ProfileSetupScreen(state: UiState, vm: GameViewModel) {
    val lang = state.language
    var displayName by remember { mutableStateOf(state.user?.displayName ?: "") }
    var username by remember { mutableStateOf(state.user?.username ?: "") }
    var bio by remember { mutableStateOf(state.user?.bio ?: "") }
    var birthYear by remember { mutableStateOf("") }
    var birthMonth by remember { mutableStateOf("") }
    var birthDay by remember { mutableStateOf("") }
    val birthDateValid = (birthYear.toIntOrNull() in 1920..2013) &&
        (birthMonth.toIntOrNull() in 1..12) &&
        (birthDay.toIntOrNull() in 1..31)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = tr(lang, "أكمل ملفك الشخصي وتحقق من العمر", "Complete Profile & Age Check"),
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = tr(lang, "اختر اسمك واسم مستخدم فريد وتاريخ ميلادك (13 سنة فأكثر)", "Choose your name, unique username, and birth date (13+)"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 4.dp, bottom = 18.dp)
        )

        OutlinedTextField(
            value = displayName,
            onValueChange = { displayName = it },
            label = { Text(tr(lang, "اسم اللاعب", "Display Name")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = username,
            onValueChange = { username = it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' } },
            label = { Text(tr(lang, "اسم المستخدم الفريد (Username)", "Unique Username")) },
            prefix = { Text("@") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        Text(tr(lang, "🎂 تاريخ الميلاد (إلزامي للتحقق من العمر)", "🎂 Date of Birth (Required)"), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = RoyalGold)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = birthDay,
                onValueChange = { birthDay = it.filter { c -> c.isDigit() }.take(2) },
                label = { Text(tr(lang, "اليوم", "Day")) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = birthMonth,
                onValueChange = { birthMonth = it.filter { c -> c.isDigit() }.take(2) },
                label = { Text(tr(lang, "الشهر", "Month")) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = birthYear,
                onValueChange = { birthYear = it.filter { c -> c.isDigit() }.take(4) },
                label = { Text(tr(lang, "السنة", "Year")) },
                singleLine = true,
                modifier = Modifier.weight(1.4f)
            )
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = bio,
            onValueChange = { bio = it },
            label = { Text(tr(lang, "نبذة عنك (اختياري)", "Bio (optional)")) },
            maxLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(22.dp))
        GameButton3D(
            text = tr(lang, "تأكيد العمر والدخول للساحة", "Verify Age & Enter Arena"),
            enabled = displayName.trim().length >= 2 && username.trim().length >= 3 && birthDateValid && !state.loading,
            onClick = {
                val dob = "${birthYear.trim()}-${birthMonth.trim().padStart(2, '0')}-${birthDay.trim().padStart(2, '0')}"
                vm.saveProfile(displayName, username, bio, birthDate = dob, navigateHomeAfter = true)
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: UiState,
    vm: GameViewModel,
    onNavigate: (String) -> Unit
) {
    val lang = state.language
    val user = state.user
    val perf by PerformanceMonitor.snapshot.collectAsState()
    var showJoinDialog by remember { mutableStateOf(false) }
    var showNotifSheet by remember { mutableStateOf(false) }
    var roomCodeInput by remember { mutableStateOf("") }
    val unreadCount = state.notifications.count { !it.isRead }
    val pendingIncoming = state.challenges.count { it.direction == "INCOMING" && it.status == "PENDING" }
    val announcement = if (lang == "en") state.remoteConfig["liveAnnouncementEn"].orEmpty()
    else state.remoteConfig["liveAnnouncementAr"].orEmpty()

    // Determine unlocked player title & frame ring from real player stats
    val playerWins = user?.wins ?: 0
    val playerLevel = user?.level ?: 1
    val earnedTitle = DesignStudioCatalog.unlockableTitles.lastOrNull { playerWins >= it.minWins }
        ?: DesignStudioCatalog.unlockableTitles.first()
    val earnedFrame = DesignStudioCatalog.unlockableFrames.lastOrNull { playerLevel >= it.minLevel }
        ?: DesignStudioCatalog.unlockableFrames.first()

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppLogo3D(size = 34.dp, customLogoUri = state.customLogoUri)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = state.customAppTitle ?: tr(lang, "تحدّي العقول", "Mind Challenge"),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            maxLines = 1
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        vm.refreshNotifications()
                        showNotifSheet = true
                    }) {
                        BadgedBox(badge = {
                            if (unreadCount > 0) Badge { Text("$unreadCount") }
                        }) {
                            Icon(Icons.Default.Notifications, contentDescription = "الإشعارات")
                        }
                    }
                    IconButton(onClick = { onNavigate("settings") }) {
                        Icon(Icons.Default.Settings, contentDescription = "الإعدادات")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 120.dp)
        ) {
            // Official Admin Warning Banner if player received a moderation warning
            if ((user?.warningsCount ?: 0) > 0 && !user?.lastWarning.isNullOrBlank()) {
                item(key = "user_warning_banner") {
                    GameCard3D(accent = RoyalCrimson, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = RoyalCrimson)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(tr(lang, "تنبيه رسمي من الإدارة (${user?.warningsCount})", "Official Notice (${user?.warningsCount})"), fontWeight = FontWeight.ExtraBold, color = RoyalCrimson, fontSize = 13.sp)
                                Text(user?.lastWarning.orEmpty(), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            if (announcement.isNotBlank()) {
                item(key = "sec_announcement") {
                    GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Campaign, contentDescription = null, tint = RoyalGold)
                            Spacer(Modifier.width(10.dp))
                            Text(announcement, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }

            // 1. Return to Active Room Banner (if player is currently in a live room/match)
            if (state.activeRoom != null) {
                item(key = "sec_active_room") {
                    GameButton3D(
                        text = tr(lang, "العودة إلى الغرفة النشطة (${state.activeRoom.code})", "Return to Active Room (${state.activeRoom.code})"),
                        icon = Icons.Default.PlayArrow,
                        topColor = Color(0xFF34D399),
                        bottomColor = Color(0xFF059669),
                        lipColor = Color(0xFF065F46),
                        textColor = Color.White,
                        onClick = { onNavigate(if (state.activeMatch != null) "match" else "room_lobby") },
                        modifier = Modifier.fillMaxWidth(),
                        height = 50.dp
                    )
                }
            }

            // 1b. Incoming Live Friend Game Invite (Domino / Ludo / Billiards)
            item(key = "sec_incoming_minigame_invite") {
                val incomingInvite by vm.incomingGameInvite.collectAsState()
                val inv = incomingInvite
                if (inv != null) {
                    val gameLabel = when (inv.gameType.uppercase()) {
                        "DOMINO" -> tr(lang, "الدومنة الملكية", "Domino Pro")
                        "LUDO" -> tr(lang, "اللودو الملكية", "Ludo Pro")
                        "BILLIARDS" -> tr(lang, "البليارد 8-Ball", "8-Ball Billiards")
                        else -> inv.gameType
                    }
                    GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.SportsEsports, contentDescription = null, tint = RoyalGold)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        tr(lang, "دعوة لعب مباشرة من ${inv.senderName}", "Live Game Invite from ${inv.senderName}"),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp,
                                        color = RoyalGold
                                    )
                                    Text(
                                        tr(lang, "يدعوك للعب «$gameLabel» • كود: ${inv.roomCode}", "Invites you to '$gameLabel' • Code: ${inv.roomCode}"),
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { vm.respondMiniGameInvite(inv, accept = true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald, contentColor = Color.White),
                                    modifier = Modifier.weight(1f)
                                ) { Text(tr(lang, "قبول واللعب الآن", "Accept & Play"), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp) }
                                OutlinedButton(
                                    onClick = { vm.respondMiniGameInvite(inv, accept = false) },
                                    modifier = Modifier.weight(0.6f)
                                ) { Text(tr(lang, "رفض", "Decline"), fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }

            // 1c. Active Mini-Game Session Recovery Banner (Domino / Ludo / Billiards — strictly non-finished valid matches!)
            val activeMiniType = state.activeGameRoom?.takeIf { it.status != "FINISHED" }?.gameType
                ?: listOf("DOMINO", "LUDO", "BILLIARDS").firstOrNull { vm.gameSessions.hasActiveSavedMatch(it) }
            if (activeMiniType != null) {
                item(key = "sec_active_minigame_recovery") {
                    val (label, route) = when (activeMiniType.uppercase()) {
                        "DOMINO" -> tr(lang, "استكمال مباراة الدومنة الجارية", "Resume Active Domino Match") to "domino"
                        "LUDO" -> tr(lang, "استكمال مباراة اللودو الجارية", "Resume Active Ludo Match") to "ludo"
                        else -> tr(lang, "استكمال مباراة البليارد الجارية", "Resume Active Billiards Match") to "billiards"
                    }
                    GameButton3D(
                        text = label,
                        icon = Icons.Default.Replay,
                        topColor = Color(0xFF60A5FA),
                        bottomColor = Color(0xFF2563EB),
                        lipColor = Color(0xFF1E3A8A),
                        textColor = Color.White,
                        onClick = { onNavigate(route) },
                        modifier = Modifier.fillMaxWidth(),
                        height = 48.dp
                    )
                }
            }

            // 2. Player Hero HUD Card — 100% solid opaque, level, symmetrically balanced (zero bleed-through!)
            item(key = "hero_player_hud") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF151E3A), Color(0xFF0F162C))
                            )
                        )
                        .border(1.5.dp, earnedFrame.ringColor.copy(alpha = 0.72f), RoundedCornerShape(22.dp))
                        .clickable { onNavigate("profile") }
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(62.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                PlayerAvatar(
                                    photoUrl = user?.photoUrl,
                                    name = user?.displayName ?: "?",
                                    size = 62,
                                    borderColor = earnedFrame.ringColor
                                )
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .align(Alignment.BottomEnd)
                                        .clip(CircleShape)
                                        .background(earnedFrame.ringColor)
                                        .border(1.5.dp, Color(0xFF0F162C), CircleShape)
                                        .clickable {
                                            if (!user?.photoUrl.isNullOrBlank()) vm.openExistingAvatarStraightener()
                                            else onNavigate("profile")
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.CropRotate,
                                        contentDescription = tr(lang, "ضبط الصورة", "Straighten"),
                                        tint = Color(0xFF0F172A),
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(
                                        user?.displayName ?: "",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 18.sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    VerifiedBadgeIcon(
                                        isVerified = user?.isVerified == true,
                                        isOwner = user?.isOwner == true,
                                        size = 17.dp
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        "\u200E@${user?.username ?: "..."}",
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = DesignStudioCatalog.parseHexColor(user?.levelTierColorHex, earnedTitle.badgeColor).copy(alpha = 0.22f)
                                    ) {
                                        Text(
                                            if (lang == "en") earnedTitle.labelEn else (user?.levelTitleAr?.takeIf { it.isNotBlank() } ?: earnedTitle.labelAr),
                                            color = DesignStudioCatalog.parseHexColor(user?.levelTierColorHex, earnedTitle.badgeColor),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = RoyalGold.copy(alpha = 0.16f),
                                border = BorderStroke(1.2.dp, RoyalGold),
                                modifier = Modifier.size(width = 72.dp, height = 56.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text("\u200ELv.$playerLevel", color = RoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1)
                                    Text("\u200E${user?.xp ?: 0} XP", fontSize = 9.sp, color = Color(0xFFCBD5E1), maxLines = 1)
                                }
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 1.dp)

                        // Sleek XP Progress Bar + Wins / Rank Stats Row
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                progress = { (user?.levelProgressPercent ?: 0) / 100f },
                                color = RoyalGold,
                                trackColor = Color(0xFF263354),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = RoyalEmerald, modifier = Modifier.size(14.dp))
                                    Text("${tr(lang, "الانتصارات", "Wins")}: $playerWins", fontSize = 12.sp, color = RoyalEmerald, fontWeight = FontWeight.Bold)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.Leaderboard, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(14.dp))
                                    Text("${tr(lang, "الترتيب العالمي", "Rank")}: \u200E#${user?.globalRank ?: 1}", fontSize = 12.sp, color = RoyalGold, fontWeight = FontWeight.Bold)
                                }
                                Text("\u200E${user?.levelProgressPercent ?: 0}%", fontSize = 11.sp, color = Color(0xFFCBD5E1), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // 3. Fair Matchmaking Instant Quick Play Button
            item(key = "quick_play_cta") {
                GameButton3D(
                    text = tr(lang, "مباراة سريعة عادلة (حسب مستواك)", "Fair Quick Match (Skill Matched)"),
                    icon = Icons.Default.Bolt,
                    loading = state.loading,
                    onClick = { vm.startFairQuickMatch() },
                    modifier = Modifier.fillMaxWidth(),
                    height = 54.dp
                )
            }

            // 4. Pending Incoming Challenges Alert (Compact & Interactive)
            if (pendingIncoming > 0) {
                item(key = "sec_challenges_alert") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = RoyalCrimson.copy(alpha = 0.22f),
                        border = BorderStroke(1.2.dp, RoyalCrimson.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigate("challenges") }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = RoyalGold)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = tr(lang, "لديك $pendingIncoming طلب تحدي بانتظار ردك الآن!", "$pendingIncoming incoming challenge(s) waiting!"),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = RoyalGold)
                        }
                    }
                }
            }

            // 4b. GLOBAL MULTI-GAME ARENA (Domino • Ludo • 8-Ball Billiards — Bespoke AAA Original Art!)
            item(key = "global_games_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        tr(lang, "منصة الألعاب العالمية", "Global Games Arena"),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = RoyalGold
                    )
                    Text(
                        tr(lang, "أونلاين + ذكاء اصطناعي", "Online + Smart AI"),
                        fontSize = 11.sp,
                        color = RoyalEmerald,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            item(key = "global_games_row_1") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    IllustratedGameCard(
                        title = tr(lang, "الدومنة — DOMINO", "DOMINO"),
                        subtitle = tr(lang, "Double-Six أونلاين وAI", "Double-Six Online & AI"),
                        artworkRes = R.drawable.art_game_domino,
                        accent = RoyalEmerald,
                        badgeText = "NEW",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate("domino") }
                    )
                    IllustratedGameCard(
                        title = tr(lang, "اللودو — LUDO", "LUDO"),
                        subtitle = tr(lang, "2–4 لاعبين • نرد عادل", "2–4 Players • Fair Dice"),
                        artworkRes = R.drawable.art_game_ludo,
                        accent = RoyalGold,
                        badgeText = "NEW",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate("ludo") }
                    )
                }
            }

            item(key = "global_games_row_2") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    IllustratedGameCard(
                        title = tr(lang, "البليارد — 8-BALL", "8-BALL BILLIARDS"),
                        subtitle = tr(lang, "فيزياء 2D حقيقية 60FPS", "Real 2D Pool Physics"),
                        artworkRes = R.drawable.art_game_billiards,
                        accent = Color(0xFF38BDF8),
                        badgeText = "NEW",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate("billiards") }
                    )
                    IllustratedGameCard(
                        title = tr(lang, "تحدّي الأسئلة ∞", "Trivia Duel ∞"),
                        subtitle = tr(lang, "20 قسماً • بلا تكرار", "20 Locked Specialties"),
                        artworkRes = R.drawable.art_challenge_duel,
                        accent = RoyalCrimson,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate("local_duel") }
                    )
                }
            }

            // 5. Primary 2x2 Illustrated Rooms & Social Arena Grid (Bespoke AAA Game Artwork — Zero Emojis!)
            item(key = "arena_grid_row_1") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    IllustratedGameCard(
                        title = tr(lang, "إنشاء غرفة خاصة", "Private Room"),
                        subtitle = tr(lang, "غرفة مغلقة بكود للأصدقاء", "Play with friends by code"),
                        artworkRes = R.drawable.art_private_room,
                        accent = RoyalGold,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.startCreateRoomFlow("PRIVATE") }
                    )
                    IllustratedGameCard(
                        title = tr(lang, "الانضمام إلى غرفة", "Join Room"),
                        subtitle = tr(lang, "أدخل كود الغرفة فوراً", "Enter room invite code"),
                        artworkRes = R.drawable.art_join_room,
                        accent = Color(0xFF38BDF8),
                        modifier = Modifier.weight(1f),
                        onClick = { showJoinDialog = true }
                    )
                }
            }

            item(key = "arena_grid_row_2") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    IllustratedGameCard(
                        title = tr(lang, "تحدّي صديق", "Challenge Friend"),
                        subtitle = tr(lang, "مواجهة 1 ضد 1 بلا تعادل", "1v1 No-Tie Duel"),
                        artworkRes = R.drawable.art_challenge_duel,
                        accent = RoyalCrimson,
                        badgeText = if (pendingIncoming > 0) "$pendingIncoming" else null,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate("friends") }
                    )
                    IllustratedGameCard(
                        title = tr(lang, "الغرف الصوتية", "Voice Rooms"),
                        subtitle = tr(lang, "صوت HD مباشر ومشاهدة", "HD Voice & Spectate"),
                        artworkRes = R.drawable.art_public_rooms,
                        accent = RoyalEmerald,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            vm.refreshPublicRooms()
                            onNavigate("rooms_browser")
                        }
                    )
                }
            }

            // 6. Illustrated Social & Global Ranking Row (Friends + Leaderboard)
            item(key = "social_grid_row") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    IllustratedBannerTile(
                        title = tr(lang, "الأصدقاء", "Friends"),
                        subtitle = tr(lang, "${state.friendsPayload.friends.size} صديق", "${state.friendsPayload.friends.size} friends"),
                        artworkRes = R.drawable.art_friends_squad,
                        accent = RoyalBlue,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate("friends") }
                    )
                    IllustratedBannerTile(
                        title = tr(lang, "ترتيب اللاعبين", "Leaderboard"),
                        subtitle = tr(lang, "عالمي • دومنة • لودو • بليارد", "Global • Domino • Ludo • Pool"),
                        artworkRes = R.drawable.art_leaderboard_trophy,
                        accent = RoyalGold,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate("leaderboard") }
                    )
                }
            }

            // 6b. «MUSIC & AUDIO CENTER — استمع مع صديق» (Multi-Provider Global Audio + Consent-Gated Sync)
            item(key = "listen_together_home_card") {
                val incListen = state.incomingListenInvite
                GameCard3D(
                    accent = if (incListen != null) RoyalGold else RoyalPurple,
                    modifier = Modifier.fillMaxWidth().clickable { onNavigate("listen_together") }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.linearGradient(listOf(RoyalPurple, RoyalBlue))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Headphones, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                tr(lang, "MUSIC & AUDIO CENTER — استمع مع صديق", "MUSIC & AUDIO CENTER"),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                color = RoyalGold
                            )
                            Text(
                                if (incListen != null) "صديقك ${incListen.hostName} يريد الاستماع معك الآن!"
                                else tr(lang, "بحث صوتي عالمي (لطميات، أغاني، أناشيد، موسيقى) + استماع متزامن", "Global legal audio search & friend-synced player"),
                                fontSize = 11.sp,
                                color = if (incListen != null) RoyalEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = RoyalGold)
                    }
                }
            }

            // 6c. Quick Studio & Global Platform Tiles (Voice Studio, 150 SFX, 150 Chat Wallpapers, Global Servers)
            item(key = "v11_studio_quick_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xCC141E38),
                            border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1f).clickable { onNavigate("voice_studio") }
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Mic, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                                Column {
                                    Text("VOICE STUDIO", fontWeight = FontWeight.Black, fontSize = 12.sp, color = Color.White)
                                    Text("أصواتك الحقيقية", fontSize = 10.sp, color = Color(0xFF94A3B8))
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xCC141E38),
                            border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1f).clickable { onNavigate("sfx_library") }
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(20.dp))
                                Column {
                                    Text("150 مؤثر صوتي", fontWeight = FontWeight.Black, fontSize = 12.sp, color = Color.White)
                                    Text("أزرار وألعاب", fontSize = 10.sp, color = Color(0xFF94A3B8))
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xCC141E38),
                            border = BorderStroke(1.dp, RoyalPurple.copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1f).clickable { onNavigate("chat_wallpapers") }
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Wallpaper, contentDescription = null, tint = RoyalPurple, modifier = Modifier.size(20.dp))
                                Column {
                                    Text("150 خلفية شات", fontWeight = FontWeight.Black, fontSize = 12.sp, color = Color.White)
                                    Text("معاينة فورية", fontSize = 10.sp, color = Color(0xFF94A3B8))
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xCC141E38),
                            border = BorderStroke(1.dp, RoyalEmerald.copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1f).clickable { onNavigate("global_servers") }
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Public, contentDescription = null, tint = RoyalEmerald, modifier = Modifier.size(20.dp))
                                Column {
                                    Text("السيرفرات والخصوصية", fontWeight = FontWeight.Black, fontSize = 11.sp, color = Color.White, maxLines = 1)
                                    Text("Ping مباشر وإشعارات", fontSize = 10.sp, color = Color(0xFF94A3B8))
                                }
                            }
                        }
                    }
                }
            }

            // 7. Live Spectatable Matches Card (Only when active live matches allow spectators)
            if (state.spectatableRooms.isNotEmpty()) {
                item(key = "sec_spectate_live") {
                    GameCard3D(accent = RoyalPurple, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Visibility, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(18.dp))
                            Text(tr(lang, "مباريات متاحة للمشاهدة الحية الآن", "Live Matches Available to Watch"), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = RoyalGold)
                        }
                        Spacer(Modifier.height(8.dp))
                        state.spectatableRooms.take(3).forEach { r ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(r.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${r.members.size} لاعب • ${r.spectatorIds.size} مشاهد", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                OutlinedButton(
                                    onClick = { vm.watchRoomAsSpectator(r.id) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text(tr(lang, "مشاهدة", "Watch"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showJoinDialog) {
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            title = { Text(tr(lang, "الانضمام بكود الغرفة", "Join Room by Code")) },
            text = {
                OutlinedTextField(
                    value = roomCodeInput,
                    onValueChange = { roomCodeInput = it.uppercase().take(8) },
                    label = { Text(tr(lang, "كود الغرفة (مثال: A7K9P2)", "Room Code")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    showJoinDialog = false
                    vm.joinRoomByCode(roomCodeInput)
                }) {
                    Text(tr(lang, "انضمام", "Join"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinDialog = false }) {
                    Text(tr(lang, "إلغاء", "Cancel"))
                }
            }
        )
    }

    if (showNotifSheet) {
        ModalBottomSheet(onDismissRequest = { showNotifSheet = false }) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(lang, "الإشعارات", "Notifications"), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    TextButton(onClick = { vm.markAllNotificationsRead() }) {
                        Text(tr(lang, "تحديد الكل كمقروء", "Mark all read"))
                    }
                }
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.notifications) { n ->
                        Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(if (lang == "en") n.titleEn else n.titleAr, fontWeight = FontWeight.Bold)
                                Text(if (lang == "en") n.bodyEn else n.bodyAr, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
fun IllustratedGameCard(
    title: String,
    subtitle: String,
    artworkRes: Int,
    accent: Color,
    badgeText: String? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(targetValue = if (pressed) 0.96f else 1f, label = "cardScale")

    Box(
        modifier = modifier
            .height(152.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(22.dp))
            .border(1.5.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
    ) {
        Image(
            painter = painterResource(id = artworkRes),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.08f),
                        0.45f to Color.Black.copy(alpha = 0.25f),
                        1.0f to Color(0xFF060B1E).copy(alpha = 0.94f)
                    )
                )
        )
        if (!badgeText.isNullOrBlank()) {
            Surface(
                shape = CircleShape,
                color = RoyalCrimson,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                Text(
                    badgeText,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Text(
                title,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                color = Color(0xFFE2E8F0),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun IllustratedBannerTile(
    title: String,
    subtitle: String,
    artworkRes: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(targetValue = if (pressed) 0.96f else 1f, label = "bannerScale")

    Box(
        modifier = modifier
            .height(94.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(20.dp))
            .border(1.3.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
    ) {
        Image(
            painter = painterResource(id = artworkRes),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.12f),
                        1.0f to Color(0xFF060B1E).copy(alpha = 0.90f)
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Text(title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, maxLines = 1)
            Text(subtitle, color = accent, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
fun PlayerAvatar(photoUrl: String?, name: String, size: Int = 48, borderColor: Color = RoyalGold) {
    val outerStrokeDp = if (size >= 80) 3.dp else 2.dp
    val gapDp = if (size >= 80) 3.dp else 2.dp
    val totalInsetDp = outerStrokeDp + gapDp
    val letterFallback: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(RoyalBlue.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = name.trim().take(1).uppercase().ifBlank { "?" },
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size / 2.5).sp,
                color = Color.White
            )
        }
    }
    Box(
        modifier = Modifier
            .size(size.dp)
            .drawWithContent {
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val maxR = this.size.minDimension / 2f
                val outerStrokePx = outerStrokeDp.toPx()
                val gapPx = gapDp.toPx()
                val hairlinePx = 1.dp.toPx()
                // Exact solid dark backing circle so transparent/dark images never bleed diagonally
                drawCircle(color = Color(0xFF10182F), radius = maxR, center = center)
                drawContent()
                // Inner crisp uniform 360° hairline
                drawCircle(
                    color = Color.White.copy(alpha = 0.28f),
                    radius = (maxR - outerStrokePx - gapPx).coerceAtLeast(1f),
                    center = center,
                    style = Stroke(width = hairlinePx)
                )
                // Outer mathematically centered uniform 360° ring (zero wobble/tilt on any DPI)
                drawCircle(
                    color = borderColor,
                    radius = (maxR - outerStrokePx / 2f).coerceAtLeast(1f),
                    center = center,
                    style = Stroke(width = outerStrokePx)
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(totalInsetDp)
                .clip(CircleShape)
                .background(Color(0xFF1B264B)),
            contentAlignment = Alignment.Center
        ) {
            if (!photoUrl.isNullOrBlank()) {
                SmartImage(
                    source = photoUrl,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                    fallback = letterFallback
                )
            } else {
                letterFallback()
            }
        }
    }
}
