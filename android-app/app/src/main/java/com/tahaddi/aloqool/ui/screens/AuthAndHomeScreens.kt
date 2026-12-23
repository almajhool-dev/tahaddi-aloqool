package com.tahaddi.aloqool.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AppLogo3D(size = 114.dp, customLogoUri = state.customLogoUri)
                Spacer(Modifier.height(18.dp))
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
    var showJoinDialog by remember { mutableStateOf(false) }
    var showNotifSheet by remember { mutableStateOf(false) }
    var roomCodeInput by remember { mutableStateOf("") }
    val unreadCount = state.notifications.count { !it.isRead }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppLogo3D(size = 32.dp, customLogoUri = state.customLogoUri)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = state.customAppTitle ?: tr(lang, "تحدّي العقول", "Mind Challenge"),
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (state.socketConnected) RoyalEmerald else RoyalCrimson)
                        )
                    }
                },
                actions = {
                    if (state.isAdmin) {
                        IconButton(onClick = { onNavigate("admin_studio") }) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = "Admin Studio", tint = RoyalGold)
                        }
                    }
                    IconButton(onClick = {
                        vm.refreshNotifications()
                        showNotifSheet = true
                    }) {
                        BadgedBox(badge = {
                            if (unreadCount > 0) Badge { Text("$unreadCount") }
                        }) {
                            Icon(Icons.Default.Notifications, contentDescription = null)
                        }
                    }
                    IconButton(onClick = { onNavigate("settings") }) {
                        Icon(Icons.Default.Settings, contentDescription = null)
                    }
                }
            )
        }
    ) { padding ->
        val announcement = if (lang == "en") state.remoteConfig["liveAnnouncementEn"].orEmpty()
        else state.remoteConfig["liveAnnouncementAr"].orEmpty()
        val pendingIncoming = state.challenges.count { it.direction == "INCOMING" && it.status == "PENDING" }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            // Official Admin Warning Banner if player received a warning
            if ((user?.warningsCount ?: 0) > 0 && !user?.lastWarning.isNullOrBlank()) {
                item(key = "user_warning_banner") {
                    GameCard3D(accent = RoyalCrimson, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = RoyalCrimson)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("⚠️ تنبيه رسمي من الإدارة (${user?.warningsCount})", fontWeight = FontWeight.ExtraBold, color = RoyalCrimson, fontSize = 13.sp)
                                Text(user?.lastWarning.orEmpty(), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Admin-only 1-tap In-App OTA Update Banner (when a newer version is live, even Admin can update in-app without being locked out)
            if (state.isAdmin && state.updateAvailableNow) {
                item(key = "admin_ota_update_card") {
                    val ctx = LocalContext.current
                    val scope = rememberCoroutineScope()
                    var downloading by remember { mutableStateOf(false) }
                    var progress by remember { mutableIntStateOf(0) }
                    var statusLabel by remember { mutableStateOf("") }
                    var otaErr by remember { mutableStateOf<String?>(null) }
                    val latestName = state.remoteConfig["appLatestVersionName"].orEmpty().ifBlank { "جديد" }
                    val targetUrl = state.remoteConfig["appUpdateUrl"].orEmpty()
                        .ifBlank { "https://almajhool-dev.github.io/tahaddi-aloqool/tahaddi-v5.0.1.apk" }
                    GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = RoyalEmerald, modifier = Modifier.size(28.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("🚀 تحديث جاهز ($latestName)", fontWeight = FontWeight.ExtraBold, color = RoyalEmerald, fontSize = 14.sp)
                                    Text("اضغط للتنزيل والتثبيت المباشر من داخل التطبيق", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (downloading || progress > 0) {
                                LinearProgressIndicator(
                                    progress = { (progress / 100f).coerceIn(0f, 1f) },
                                    color = RoyalEmerald,
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp))
                                )
                                Text(statusLabel.ifBlank { "جاري التنزيل... $progress%" }, fontSize = 12.sp, color = RoyalGold, fontWeight = FontWeight.Bold)
                            }
                            if (!otaErr.isNullOrBlank()) {
                                Text(otaErr!!, fontSize = 11.sp, color = RoyalCrimson)
                            }
                            GameButton3D(
                                text = when {
                                    downloading -> "جاري التنزيل ($progress%)..."
                                    progress == 100 -> "تثبيت التحديث الآن ($latestName)"
                                    else -> "تحديث التطبيق الآن ($latestName)"
                                },
                                icon = Icons.Default.Download,
                                enabled = !downloading,
                                topColor = Color(0xFF34D399),
                                bottomColor = Color(0xFF059669),
                                lipColor = Color(0xFF065F46),
                                textColor = Color.White,
                                onClick = {
                                    downloading = true
                                    otaErr = null
                                    scope.launch {
                                        val res = com.tahaddi.aloqool.service.InAppUpdater.downloadAndInstall(ctx, targetUrl) { pct, label ->
                                            progress = pct
                                            statusLabel = label
                                        }
                                        downloading = false
                                        res.onFailure { otaErr = it.message ?: "تعذّر التحديث المباشر" }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // Admin-only quick entry & maintenance/update bar (100% invisible to regular players!)
            if (state.isAdmin) {
                item(key = "admin_quick_bar") {
                    GameCard3D(accent = if (state.rawMaintenanceEnabled) RoyalCrimson else RoyalGold, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onNavigate("admin_studio") },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("👑 استوديو المدير (1,000 قالب + iOS + مستخدمين)", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 13.sp)
                                Text(
                                    if (state.rawMaintenanceEnabled) "🔒 اللعبة مغلقة حالياً على اللاعبين — اضغط لإدارتها"
                                    else "إغلاق/تحديث OTA، الأيقونة، الـ 1000 قالب، الـ IP والبلاغات",
                                    fontSize = 11.sp,
                                    color = if (state.rawMaintenanceEnabled) RoyalCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.Default.ArrowForward, contentDescription = null, tint = RoyalGold)
                        }
                    }
                }
            }

            // Dynamic sections ordered live by Admin Studio (state.homeSectionOrder)
            state.homeSectionOrder.forEach { sectionKey ->
                when (sectionKey) {
                    "ANNOUNCEMENT" -> {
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
                    }
                    "PROFILE" -> {
                        item(key = "sec_profile") {
                            Card(
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigate("profile") }
                            ) {
                                Column(modifier = Modifier.padding(18.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        PlayerAvatar(photoUrl = user?.photoUrl, name = user?.displayName ?: "?", size = 60)
                                        Spacer(Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(user?.displayName ?: "", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                                            Text("@${user?.username ?: "..."}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = RoyalGold.copy(alpha = 0.2f),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, RoyalGold)
                                        ) {
                                            Text(
                                                text = "Lv.${user?.level ?: 1}",
                                                color = RoyalGold,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    LinearProgressIndicator(
                                        progress = { (user?.levelProgressPercent ?: 0) / 100f },
                                        color = RoyalGold,
                                        trackColor = RoyalNavy.copy(alpha = 0.35f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${tr(lang, "انتصارات", "Wins")}: ${user?.wins ?: 0}", fontSize = 12.sp, color = RoyalEmerald, fontWeight = FontWeight.Bold)
                                        Text("${tr(lang, "الترتيب العالمي", "Global Rank")}: #${user?.globalRank ?: 1}", fontSize = 12.sp, color = RoyalGold, fontWeight = FontWeight.Bold)
                                        Text("${user?.xp ?: 0} XP", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    "ARENA" -> {
                        item(key = "sec_arena_row1") {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                                ArenaActionCard(
                                    title = tr(lang, "إنشاء غرفة خاصة", "Private Room"),
                                    subtitle = tr(lang, "العب مع أصدقائك بكود", "Play with friends by code"),
                                    icon = Icons.Default.Lock,
                                    accent = RoyalGold,
                                    modifier = Modifier.weight(1f),
                                    onClick = { vm.startCreateRoomFlow("PRIVATE") }
                                )
                                ArenaActionCard(
                                    title = tr(lang, "انضمام بكود", "Join by Code"),
                                    subtitle = tr(lang, "أدخل كود الغرفة", "Enter 6-char room code"),
                                    icon = Icons.Default.Pin,
                                    accent = RoyalBlue,
                                    modifier = Modifier.weight(1f),
                                    onClick = { showJoinDialog = true }
                                )
                            }
                        }
                        item(key = "sec_arena_row2") {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                                ArenaActionCard(
                                    title = tr(lang, "تحدّي صديق", "Challenge Friend"),
                                    subtitle = tr(lang, "مواجهة 1 ضد 1 بلا تعادل", "1v1 No-Tie Duel"),
                                    icon = Icons.Default.FlashOn,
                                    accent = RoyalCrimson,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onNavigate("friends") }
                                )
                                ArenaActionCard(
                                    title = tr(lang, "الغرف والمشاهدة الحية", "Live Rooms & Watch"),
                                    subtitle = tr(lang, "صوت HD ومشاهدة المباريات", "HD Voice & Spectate"),
                                    icon = Icons.Default.RecordVoiceOver,
                                    accent = RoyalEmerald,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        vm.refreshPublicRooms()
                                        onNavigate("rooms_browser")
                                    }
                                )
                            }
                        }
                    }
                    "SPECTATE" -> {
                        if (state.spectatableRooms.isNotEmpty()) {
                            item(key = "sec_spectate") {
                                GameCard3D(accent = RoyalPurple, modifier = Modifier.fillMaxWidth()) {
                                    Text(tr(lang, "👁 مباريات متاحة للمشاهدة الآن (بلا صوت/دردشة)", "👁 Live Matches to Watch (View-Only)"), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = RoyalGold)
                                    Spacer(Modifier.height(8.dp))
                                    state.spectatableRooms.take(3).forEach { r ->
                                        Row(
                                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(r.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                Text("${r.members.size} لاعب • 👁 ${r.spectatorIds.size}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            OutlinedButton(
                                                onClick = { vm.watchRoomAsSpectator(r.id) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text(tr(lang, "مشاهدة", "Watch"), fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "CHALLENGES" -> {
                        if (pendingIncoming > 0) {
                            item(key = "sec_challenges") {
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = RoyalCrimson.copy(alpha = 0.24f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onNavigate("challenges") }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = RoyalGold)
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            text = tr(
                                                lang,
                                                "لديك $pendingIncoming طلب تحدي بانتظار ردك الآن!",
                                                "You have $pendingIncoming incoming challenge(s)!"
                                            ),
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(Icons.Default.ArrowForward, contentDescription = null)
                                    }
                                }
                            }
                        }
                        if (state.activeRoom != null) {
                            item(key = "sec_active_room") {
                                Button(
                                    onClick = { onNavigate(if (state.activeMatch != null) "match" else "room_lobby") },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        tr(lang, "العودة إلى الغرفة النشطة (${state.activeRoom.code})", "Return to Active Room (${state.activeRoom.code})"),
                                        fontWeight = FontWeight.Bold
                                    )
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
fun ArenaActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, accent.copy(alpha = 0.55f)),
        modifier = modifier
            .height(142.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(26.dp))
            }
            Column {
                Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1)
                Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
        }
    }
}

@Composable
fun PlayerAvatar(photoUrl: String?, name: String, size: Int = 48) {
    val letterFallback: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(size.dp)
                .clip(CircleShape)
                .background(RoyalBlue.copy(alpha = 0.35f))
                .border(2.dp, RoyalGold, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = name.trim().take(1).uppercase().ifBlank { "?" },
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size / 2.4).sp,
                color = Color.White
            )
        }
    }
    if (!photoUrl.isNullOrBlank()) {
        SmartImage(
            source = photoUrl,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size.dp)
                .clip(CircleShape)
                .border(2.dp, RoyalGold, CircleShape),
            fallback = letterFallback
        )
    } else {
        letterFallback()
    }
}
