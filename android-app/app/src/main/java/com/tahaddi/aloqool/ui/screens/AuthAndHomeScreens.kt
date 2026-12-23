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

@Composable
fun SplashScreen(language: String) {
    val infiniteTransition = rememberInfiniteTransition(label = "splash")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(RoyalNavy, Color(0xFF1E3A8A), RoyalNavy))),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .scale(pulse)
                    .clip(CircleShape)
                    .background(RoyalGold.copy(alpha = 0.18f))
                    .border(3.dp, RoyalGold, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(62.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = tr(language, "تحدّي العقول", "Mind Challenge"),
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = tr(language, "ساحة الذكاء والمنافسة الاجتماعية المباشرة", "Live Social Trivia & Mind Battles"),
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
    var showServerBox by remember { mutableStateOf(false) }
    var serverInput by remember(state.serverUrl) { mutableStateOf(state.serverUrl) }
    var customClientId by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(RoyalNavy, Color(0xFF172554), RoyalNavy)))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(RoyalGold.copy(alpha = 0.2f))
                        .border(2.dp, RoyalGold, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Psychology, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(48.dp))
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = tr(lang, "تحدّي العقول", "Mind Challenge"),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = tr(
                        lang,
                        "تحدّ أصدقاءك في غرف مباشرة بالصوت والأسئلة غير المحدودة ∞ وارتقِ حتى المستوى 100",
                        "Challenge friends in live voice rooms with unlimited questions ∞ and climb to Level 100"
                    ),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 6.dp, bottom = 20.dp)
                )

                Button(
                    onClick = { vm.signInWithGoogle(context, customClientId.ifBlank { null }) },
                    enabled = !state.loading,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color(0xFF111827)),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                ) {
                    if (state.loading) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.AccountCircle, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tr(lang, "تسجيل الدخول بـ Google (أونلاين)", "Sign in with Google (Online)"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onOpenInstantLocal,
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, RoyalEmerald),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                ) {
                    Icon(Icons.Default.AllInclusive, contentDescription = null, tint = RoyalEmerald)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = tr(lang, "العب الآن مباشرة (أسئلة غير محدودة ∞)", "Play Instantly Now (Unlimited ∞)"),
                        color = RoyalEmerald,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        maxLines = 1
                    )
                }

                Spacer(Modifier.height(16.dp))
                TextButton(onClick = { showServerBox = !showServerBox }) {
                    Icon(Icons.Default.SettingsEthernet, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr(lang, "إعدادات اتصال السيرفر و Google Client ID", "Server & Google Client Settings"))
                }

                if (showServerBox) {
                    OutlinedTextField(
                        value = serverInput,
                        onValueChange = { serverInput = it },
                        label = { Text(tr(lang, "رابط السيرفر (Server URL)", "Backend Server URL")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customClientId,
                        onValueChange = { customClientId = it },
                        label = { Text("Google Web Client ID (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { vm.updateServerUrl(serverInput) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(tr(lang, "حفظ رابط السيرفر", "Save Server URL"))
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilterChip(
                        selected = lang == "ar",
                        onClick = { vm.updatePreferences(language = "ar") },
                        label = { Text("العربية") }
                    )
                    FilterChip(
                        selected = lang == "en",
                        onClick = { vm.updatePreferences(language = "en") },
                        label = { Text("English") }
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = tr(lang, "أكمل ملفك الشخصي", "Complete Your Profile"),
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = tr(lang, "اختر اسمك واسم مستخدم فريد ليجدك أصدقاؤك بسهولة", "Choose your display name and unique username"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 20.dp)
        )

        OutlinedTextField(
            value = displayName,
            onValueChange = { displayName = it },
            label = { Text(tr(lang, "اسم اللاعب", "Display Name")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = username,
            onValueChange = { username = it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' } },
            label = { Text(tr(lang, "اسم المستخدم الفريد (Username)", "Unique Username")) },
            prefix = { Text("@") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = bio,
            onValueChange = { bio = it },
            label = { Text(tr(lang, "نبذة عنك (Bio)", "Bio")) },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { vm.saveProfile(displayName, username, bio, navigateHomeAfter = true) },
            enabled = displayName.trim().length >= 2 && username.trim().length >= 3 && !state.loading,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text(tr(lang, "حفظ والانطلاق للساحة", "Save & Enter Arena"), fontWeight = FontWeight.Bold)
        }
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
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = tr(lang, "تحدّي العقول", "Mind Challenge"),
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            // Player Royal Header Card
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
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
                            Text(
                                "${tr(lang, "انتصارات", "Wins")}: ${user?.wins ?: 0}",
                                fontSize = 12.sp,
                                color = RoyalEmerald,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${tr(lang, "الترتيب العالمي", "Global Rank")}: #${user?.globalRank ?: 1}",
                                fontSize = 12.sp,
                                color = RoyalGold,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${user?.xp ?: 0} XP",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Ludo King-Style 2x2 Action Arena Grid
            item {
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

            item {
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
                        title = tr(lang, "الغرف الصوتية العامة", "Public Voice Rooms"),
                        subtitle = tr(lang, "غرف جماعية ودردشة صوتية", "Group & Live Voice"),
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

            // Active Challenges Quick Banner
            val pendingIncoming = state.challenges.count { it.direction == "INCOMING" && it.status == "PENDING" }
            if (pendingIncoming > 0) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = RoyalCrimson.copy(alpha = 0.2f)),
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

            // Active Room Resume Banner
            if (state.activeRoom != null) {
                item {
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
    if (!photoUrl.isNullOrBlank()) {
        AsyncImage(
            model = photoUrl,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size.dp)
                .clip(CircleShape)
                .border(2.dp, RoyalGold, CircleShape)
        )
    } else {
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
}
