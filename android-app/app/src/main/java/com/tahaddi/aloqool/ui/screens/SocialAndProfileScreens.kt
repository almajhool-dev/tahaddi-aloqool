package com.tahaddi.aloqool.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.data.model.LeaderboardLogic
import com.tahaddi.aloqool.service.Totp2FAHelper
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*

@Composable
fun FriendsScreen(state: UiState, vm: GameViewModel) {
    val lang = state.language
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { vm.refreshFriends() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(tr(lang, "الأصدقاء والبحث", "Friends & Search"), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                vm.searchUsers(it)
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text(tr(lang, "ابحث باسم اللاعب أو @username...", "Search by name or @username...")) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 115.dp)
        ) {
            if (query.trim().length >= 2) {
                item {
                    Text(tr(lang, "نتائج البحث", "Search Results"), fontWeight = FontWeight.Bold, color = RoyalGold)
                }
                items(state.searchResults, key = { it.id }) { player ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().clickable { vm.inspectPlayer(player.id) }
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            PlayerAvatar(player.photoUrl, player.displayName, 44)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(player.displayName, fontWeight = FontWeight.Bold, maxLines = 1)
                                    VerifiedBadgeIcon(isVerified = player.isVerified, isOwner = player.isOwner, size = 15.dp)
                                }
                                Text("@${player.username ?: "..."} • Lv.${player.level}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (player.bio.isNotBlank()) {
                                    Text(player.bio, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                            }
                            Button(onClick = { vm.sendFriendRequest(player.id) }) {
                                Text(tr(lang, "إضافة", "Add"))
                            }
                        }
                    }
                }
            }

            if (state.friendsPayload.incomingRequests.isNotEmpty()) {
                item {
                    Text(tr(lang, "طلبات صداقة واردة", "Incoming Friend Requests"), fontWeight = FontWeight.Bold, color = RoyalEmerald)
                }
                items(state.friendsPayload.incomingRequests, key = { it.friendshipId }) { req ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().clickable { vm.inspectPlayer(req.userId) }
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            PlayerAvatar(req.photoUrl, req.displayName, 42)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(req.displayName, fontWeight = FontWeight.Bold)
                                Text("@${req.username ?: "..."} • Lv.${req.level}", fontSize = 12.sp, color = RoyalGold)
                            }
                            IconButton(onClick = { vm.acceptFriend(req.friendshipId) }) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = RoyalEmerald)
                            }
                            IconButton(onClick = { vm.rejectFriend(req.friendshipId) }) {
                                Icon(Icons.Default.Cancel, contentDescription = null, tint = RoyalCrimson)
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "${tr(lang, "قائمة أصدقائك", "Your Friends")} (${state.friendsPayload.friends.size})",
                    fontWeight = FontWeight.Bold,
                    color = RoyalGold
                )
            }

            if (state.friendsPayload.friends.isEmpty()) {
                item {
                    Text(
                        tr(lang, "لا يوجد أصدقاء بعد — ابحث عن أصدقائك وأضفهم لتحديهم!", "No friends yet — search and add friends to challenge them!"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            } else {
                items(state.friendsPayload.friends, key = { it.id }) { friend ->
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth().clickable { vm.inspectPlayer(friend.id) }
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            PlayerAvatar(friend.photoUrl, friend.displayName, 48)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(friend.displayName, fontWeight = FontWeight.Bold, maxLines = 1)
                                    VerifiedBadgeIcon(isVerified = friend.isVerified, isOwner = friend.isOwner, size = 15.dp)
                                }
                                Text(
                                    "@${friend.username ?: "..."} • Lv.${friend.level} • ${friend.wins}W/${friend.losses}L",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (friend.bio.isNotBlank()) {
                                    Text(friend.bio, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                            }
                            IconButton(
                                onClick = { vm.openListenTogether() }
                            ) {
                                Icon(Icons.Default.Headphones, contentDescription = "استمع مع صديقك", tint = RoyalPurple)
                            }
                            IconButton(
                                onClick = { vm.openDirectChat(friend) }
                            ) {
                                Icon(Icons.Default.Chat, contentDescription = "محادثة ومكالمة", tint = RoyalEmerald)
                            }
                            Button(
                                onClick = { vm.startChallengeFlow(friend) },
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color(0xFF111827)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.FlashOn, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr(lang, "تحدّي", "Duel"), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChallengesScreen(state: UiState, vm: GameViewModel, onNavigate: (String) -> Unit) {
    val lang = state.language
    var tabIndex by remember { mutableIntStateOf(0) } // 0 = 1v1 Challenges, 1 = Tournaments
    LaunchedEffect(Unit) {
        vm.refreshChallenges()
        vm.refreshTournaments()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(tr(lang, "التحديات والبطولات", "Challenges & Tournaments"), fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            IconButton(onClick = { vm.refreshChallenges(); vm.refreshTournaments() }) {
                Icon(Icons.Default.Refresh, contentDescription = null)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilterChip(
                selected = tabIndex == 0,
                onClick = { tabIndex = 0 },
                label = { Text(tr(lang, "تحدّيات الأصدقاء (${state.challenges.size})", "1v1 Duels (${state.challenges.size})"), fontWeight = FontWeight.Bold) },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = tabIndex == 1,
                onClick = { tabIndex = 1 },
                label = { Text(tr(lang, "البطولات (${state.tournaments.size})", "Tournaments (${state.tournaments.size})"), fontWeight = FontWeight.Bold) },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(10.dp))

        if (tabIndex == 1) {
            val myUid = state.user?.id.orEmpty()
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.tournaments, key = { it.id }) { t ->
                    val joined = myUid in t.participantIds
                    val full = t.participantIds.size >= t.maxParticipants
                    val typeLabel = when (t.type) {
                        "DAILY" -> "بطولة يومية"
                        "WEEKLY" -> "بطولة أسبوعية"
                        "GLOBAL" -> "بطولة عالمية"
                        "CATEGORY" -> "بطولة تصنيف"
                        "DIFFICULTY" -> "بطولة مستوى"
                        else -> t.type
                    }
                    GameCard3D(accent = if (joined) RoyalEmerald else RoyalGold, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(if (lang == "en") t.titleEn else t.titleAr, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RoyalGold, modifier = Modifier.weight(1f))
                            Surface(shape = RoundedCornerShape(8.dp), color = RoyalBlue.copy(alpha = 0.22f)) {
                                Text(typeLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = RoyalGold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${DesignStudioCatalog.arabicCategoryName(t.categoryId)} • ${DesignStudioCatalog.arabicDifficultyName(t.difficulty)} • ${t.scheduleLabelAr}",
                            fontSize = 11.sp,
                            color = RoyalEmerald,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("القواعد: ${t.rulesAr}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("الجائزة: ${t.prizeAr}", fontSize = 11.sp, color = RoyalGold, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("المشاركون: ${t.participantIds.size}/${t.maxParticipants}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Button(
                                onClick = { vm.joinTournament(t.id) },
                                enabled = !joined && !full,
                                colors = ButtonDefaults.buttonColors(containerColor = if (joined) RoyalEmerald else RoyalGold, contentColor = Color(0xFF111827)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    when {
                                        joined -> "مسجّل في البطولة ✓"
                                        full -> "اكتمل العدد"
                                        else -> "انضمام للبطولة"
                                    },
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        } else if (state.challenges.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(tr(lang, "لا توجد تحديات حالياً", "No challenges yet"))
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { onNavigate("friends") }) {
                        Text(tr(lang, "اختر صديقاً وتحدّاه الآن", "Challenge a Friend"))
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.challenges) { ch ->
                    val other = if (ch.direction == "INCOMING") ch.sender else ch.receiver
                    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PlayerAvatar(other?.photoUrl, other?.displayName ?: "?", 44)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(other?.displayName ?: "", fontWeight = FontWeight.Bold)
                                    Text(
                                        "${DesignStudioCatalog.arabicCategoryName(ch.categoryId)} • ${DesignStudioCatalog.arabicDifficultyName(ch.difficulty)} • ${ch.roundsPerPlayer} ${tr(lang, "جولات", "rds")}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    ch.status,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when (ch.status) {
                                        "ACCEPTED" -> RoyalEmerald
                                        "REJECTED" -> RoyalCrimson
                                        else -> RoyalGold
                                    }
                                )
                            }
                            if (ch.direction == "INCOMING" && ch.status == "PENDING") {
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { vm.acceptChallenge(ch.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(tr(lang, "قبول التحدي", "Accept"))
                                    }
                                    OutlinedButton(
                                        onClick = { vm.rejectChallenge(ch.id) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(tr(lang, "رفض", "Decline"))
                                    }
                                }
                            } else if (ch.status == "ACCEPTED" && !ch.roomId.isNullOrBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Button(
                                    onClick = { vm.openAcceptedChallengeRoom(ch.roomId) },
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color(0xFF111827)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(tr(lang, "دخول غرفة التحدي الآن", "Enter Challenge Room"), fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChallengeWaitingScreen(state: UiState, onCancel: () -> Unit) {
    val lang = state.language
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = RoyalGold, strokeWidth = 4.dp)
                Spacer(Modifier.height(20.dp))
                Text(
                    tr(lang, "بانتظار قبول التحدي...", "Waiting for Friend to Accept..."),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 20.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    tr(
                        lang,
                        "سيتم فتح الغرفة الخاصة تلقائياً فور موافقة صديقك ${state.setupDraft.targetFriendName ?: ""}",
                        "Your private room will open automatically as soon as ${state.setupDraft.targetFriendName ?: "your friend"} accepts."
                    ),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(20.dp))
                OutlinedButton(onClick = onCancel) {
                    Text(tr(lang, "العودة", "Back"))
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(state: UiState, vm: GameViewModel, onPickAvatar: () -> Unit) {
    val lang = state.language
    val user = state.user ?: return
    var editing by remember { mutableStateOf(false) }
    var nameInput by remember(user.displayName) { mutableStateOf(user.displayName) }
    var usernameInput by remember(user.username) { mutableStateOf(user.username ?: "") }
    var bioInput by remember(user.bio) { mutableStateOf(user.bio) }

    LaunchedEffect(Unit) { vm.refreshProfile() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            val profStyle = state.designConfig.profileStyle
            val profAccent = when (profStyle) {
                "ESPORTS_CARD" -> Color(0xFFF43F5E)
                "NEON_GAMER" -> Color(0xFF22D3EE)
                "IOS_CONTACT" -> IosBlue
                "GLASS_HERO" -> RoyalPurple
                else -> RoyalGold
            }
            val bannerTopColor = when (profStyle) {
                "GOLD_VIP" -> Color(0xFF352408)
                "ESPORTS_CARD" -> Color(0xFF380D1B)
                "NEON_GAMER" -> Color(0xFF0A2438)
                "IOS_CONTACT" -> Color(0xFF0E213E)
                "ROYAL_BANNER" -> Color(0xFF102A28)
                else -> Color(0xFF161A36)
            }
            val bannerMidColor = when (profStyle) {
                "GOLD_VIP" -> Color(0xFF1E170A)
                "ESPORTS_CARD" -> Color(0xFF1C101A)
                "NEON_GAMER" -> Color(0xFF0F172A)
                "IOS_CONTACT" -> Color(0xFF131D30)
                "ROYAL_BANNER" -> Color(0xFF0E1D24)
                else -> Color(0xFF131A30)
            }
            Card(
                shape = RoundedCornerShape(24.dp),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, profAccent.copy(alpha = 0.55f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    // 100% level, symmetrical horizontal studio header (zero diagonal ribbons!)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .background(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    listOf(bannerTopColor, bannerMidColor)
                                )
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .background(
                                    androidx.compose.ui.graphics.Brush.radialGradient(
                                        colors = listOf(profAccent.copy(alpha = 0.24f), Color.Transparent),
                                        radius = 420f
                                    )
                                )
                        )
                        // Crisp 1dp horizontal level hairline separating banner from card body
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .align(Alignment.BottomCenter)
                                .background(profAccent.copy(alpha = 0.5f))
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.height(32.dp))
                        Box(
                            modifier = Modifier.size(108.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            PlayerAvatar(
                                photoUrl = user.photoUrl,
                                name = user.displayName,
                                size = 108,
                                borderColor = profAccent
                            )
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .align(Alignment.BottomEnd)
                                    .clip(CircleShape)
                                    .background(profAccent)
                                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                    .clickable { onPickAvatar() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.PhotoCamera,
                                    contentDescription = tr(lang, "تغيير الصورة", "Change Photo"),
                                    tint = Color(0xFF0F172A),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(user.displayName, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, textAlign = TextAlign.Center)
                            if (user.isVerified || user.isOwner) {
                                Spacer(Modifier.width(6.dp))
                                VerifiedBadgeIcon(isVerified = user.isVerified, isOwner = user.isOwner, size = 20.dp)
                            }
                        }
                        if (user.isVerified || user.isOwner) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = if (user.isOwner) "حساب موثّق رسمياً داخل تحدّي العقول • المالك والمؤسّس"
                                else "حساب موثّق داخل تحدّي العقول ✓",
                                fontSize = 11.sp,
                                color = Color(0xFF38BDF8),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text("\u200E@${user.username ?: "..."}", fontSize = 13.sp, color = profAccent, fontWeight = FontWeight.Bold)

                        // Quick Photo Actions: Change Photo & One-Tap Straighten/Clarify Current Photo
                        Spacer(Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!user.photoUrl.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = profAccent.copy(alpha = 0.14f),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, profAccent.copy(alpha = 0.5f)),
                                    modifier = Modifier.clickable { vm.openExistingAvatarStraightener() }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(Icons.Default.CropRotate, contentDescription = null, tint = profAccent, modifier = Modifier.size(14.dp))
                                        Text(
                                            tr(lang, "ضبط واستقامة الصورة", "Straighten Photo"),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = profAccent
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)),
                                modifier = Modifier.clickable { onPickAvatar() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Text(
                                        tr(lang, "تغيير الصورة", "Change Photo"),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (!user.email.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.padding(top = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = RoyalEmerald, modifier = Modifier.size(12.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "\u200E${user.email} (${tr(lang, "خاص بك فقط", "Private — Only You")})",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (user.bio.isNotBlank()) {
                            Text(user.bio, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp), fontSize = 14.sp)
                        }
                        val tierColor = DesignStudioCatalog.parseHexColor(user.levelTierColorHex, RoyalGold)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = tierColor.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, tierColor.copy(alpha = 0.7f)),
                            modifier = Modifier.padding(top = 8.dp)
                        ) {
                            Text(
                                "${user.levelTitleAr} • Lv.${user.level}",
                                color = tierColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            StatBadge(tr(lang, "المستوى", "Level"), "\u200ELv.${user.level} ∞", tierColor)
                            StatBadge(tr(lang, "فوز", "Wins"), "${user.wins}", RoyalEmerald)
                            StatBadge(tr(lang, "خسارة", "Losses"), "${user.losses}", RoyalCrimson)
                            StatBadge(tr(lang, "التصنيف", "Rank"), "\u200E#${user.globalRank}", RoyalBlue)
                        }
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { user.levelProgressPercent / 100f },
                            color = tierColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Text(
                            "\u200E${user.currentLevelXp} / ${user.nextLevelXp} XP (المستوى التالي: ${user.level + 1})",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = { editing = !editing }) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr(lang, if (editing) "إغلاق التعديل" else "تعديل الملف الشخصي", if (editing) "Close Editor" else "Edit Profile"))
                        }
                    }
                }
            }
        }

        if (editing) {
            item {
                Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, label = { Text(tr(lang, "الاسم", "Display Name")) }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = usernameInput, onValueChange = { usernameInput = it.lowercase() }, label = { Text("Username") }, prefix = { Text("@") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = bioInput, onValueChange = { bioInput = it }, label = { Text(tr(lang, "النبذة", "Bio")) }, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                vm.saveProfile(nameInput, usernameInput, bioInput)
                                editing = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(tr(lang, "حفظ التغييرات", "Save Changes"))
                        }
                    }
                }
            }
        }

        item {
            Text(
                tr(lang, "الأوسمة والإنجازات", "Badges & Achievements"),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.allBadges, key = { it.code }) { b ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (b.unlocked) RoyalGold.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier.width(140.dp)
                    ) {
                        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                if (b.unlocked) Icons.Default.WorkspacePremium else Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (b.unlocked) RoyalGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (lang == "en") b.nameEn else b.nameAr,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(b.tier, fontSize = 10.sp, color = RoyalGold)
                        }
                    }
                }
            }
        }

        item {
            Text(
                tr(lang, "سجل المباريات الأخيرة", "Recent Matches"),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        items(state.matchHistory, key = { it.matchId }) { m ->
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (m.isWinner) RoyalEmerald else RoyalCrimson)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (lang == "en") m.categoryNameEn else m.categoryNameAr, fontWeight = FontWeight.Bold)
                        Text(
                            "${m.difficulty} • ${m.score} pts${if (m.tieBreakerRounds > 0) " • Tie-Breaker" else ""}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        if (m.isWinner) "+${m.xpEarned} XP" else tr(lang, "خسارة", "Loss"),
                        color = if (m.isWinner) RoyalEmerald else RoyalCrimson,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
private fun StatBadge(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = color)
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun PublicPlayerProfileDialog(
    player: com.tahaddi.aloqool.data.model.PlayerSummary,
    language: String,
    isMe: Boolean = false,
    onReportUser: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var showReportBox by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            if (showReportBox) {
                Button(
                    onClick = {
                        if (reportReason.trim().length >= 3) {
                            onReportUser?.invoke(reportReason.trim())
                            showReportBox = false
                            reportReason = ""
                            onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalCrimson)
                ) {
                    Text(tr(language, "إرسال البلاغ", "Send Report"), color = Color.White, fontWeight = FontWeight.Bold)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(tr(language, "إغلاق", "Close"), fontWeight = FontWeight.Bold, color = RoyalGold)
                }
            }
        },
        dismissButton = {
            if (!isMe && onReportUser != null) {
                TextButton(onClick = { showReportBox = !showReportBox }) {
                    Text(
                        if (showReportBox) tr(language, "رجوع", "Back")
                        else tr(language, "🚩 إبلاغ عن الحساب", "🚩 Report Account"),
                        color = RoyalCrimson,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                listOf(Color(0xFF10203F), Color(0xFF151C33))
                            )
                        )
                        .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    PlayerAvatar(player.photoUrl, player.displayName, 96, RoyalGold)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(player.displayName, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, textAlign = TextAlign.Center)
                    if (player.isVerified || player.isOwner) {
                        Spacer(Modifier.width(5.dp))
                        VerifiedBadgeIcon(isVerified = player.isVerified, isOwner = player.isOwner, size = 18.dp)
                    }
                }
                if (player.isVerified || player.isOwner) {
                    Text(
                        text = if (player.isOwner) "حساب موثّق • المالك والمؤسّس" else "حساب موثّق داخل تحدّي العقول ✓",
                        fontSize = 11.sp,
                        color = Color(0xFF38BDF8),
                        fontWeight = FontWeight.Bold
                    )
                }
                Text("\u200E@${player.username ?: "..."}", fontSize = 13.sp, color = RoyalGold, fontWeight = FontWeight.Bold)
                if (player.bio.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        player.bio,
                        textAlign = TextAlign.Center,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    StatBadge(tr(language, "المستوى", "Level"), "\u200ELv.${player.level}", RoyalGold)
                    StatBadge(tr(language, "فوز", "Wins"), "${player.wins}", RoyalEmerald)
                    StatBadge(tr(language, "خسارة", "Losses"), "${player.losses}", RoyalCrimson)
                    StatBadge(tr(language, "النقاط", "Score"), "${player.rankScore}", RoyalBlue)
                }
                if (showReportBox) {
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = reportReason,
                        onValueChange = { reportReason = it },
                        label = { Text(tr(language, "سبب الإبلاغ عن هذا الحساب", "Reason for reporting this account")) },
                        singleLine = false,
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    )
}

@Composable
fun LeaderboardScreen(state: UiState, vm: GameViewModel) {
    val lang = state.language
    LaunchedEffect(Unit) { vm.refreshLeaderboard(state.leaderboardScope, force = true) }

    val sliced = remember(state.leaderboard, state.leaderboardTopLimit) {
        LeaderboardLogic.sliceTop(state.leaderboard, state.leaderboardTopLimit)
    }

    val scopes = listOf(
        "global" to tr(lang, "العالم", "World"),
        "regional" to tr(lang, "إقليمي", "Regional"),
        "country" to tr(lang, "دولتي", "My Country"),
        "friends" to tr(lang, "الأصدقاء", "Friends"),
        "weekly" to tr(lang, "الأسبوع", "Weekly"),
        "monthly" to tr(lang, "الشهر", "Monthly"),
        "category" to tr(lang, "التصنيف", "Category")
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 120.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(tr(lang, "التصنيفات العالمية — TOP 100", "Global Rankings — TOP 100"), fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                    Text("منافسة عادلة حسب النقاط، الانتصارات، ومعدل الفوز", fontSize = 11.sp, color = RoyalGold)
                }
                IconButton(onClick = { vm.refreshLeaderboard(state.leaderboardScope, force = true) }) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                }
            }
        }

        // 7 Scopes Selector (Global / Regional / Country / Friends / Weekly / Monthly / Category)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(scopes) { (key, lbl) ->
                    FilterChip(
                        selected = state.leaderboardScope == key,
                        onClick = { vm.refreshLeaderboard(key, force = true) },
                        label = { Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                }
            }
        }

        // Category & Multi-Game sub-filter when "category" scope is active
        if (state.leaderboardScope == "category") {
            item {
                val rankingCats = remember {
                    listOf("domino", "ludo", "billiards") + vm.firebase.questionEngine.categories.map { it.id }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(rankingCats) { catId ->
                        FilterChip(
                            selected = state.leaderboardCategory == catId,
                            onClick = { vm.refreshLeaderboard("category", categoryId = catId, force = true) },
                            label = { Text(DesignStudioCatalog.arabicCategoryName(catId), fontSize = 10.sp) }
                        )
                    }
                }
            }
        }

        // Dedicated TOP 1 / TOP 3 / TOP 4 / TOP 10 / TOP 100 Tabs
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(LeaderboardLogic.TOP_TIERS) { tierN ->
                    FilterChip(
                        selected = state.leaderboardTopLimit == tierN,
                        onClick = { vm.setLeaderboardTopLimit(tierN) },
                        label = {
                            Text(
                                "TOP $tierN",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (state.leaderboardTopLimit == tierN) RoyalGold else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    )
                }
            }
        }

        // Champion Spotlight Card for TOP 1 when entries exist
        val top1 = sliced.firstOrNull()
        if (top1 != null) {
            item {
                val cInfo = com.tahaddi.aloqool.data.local.GlobalCountriesCatalog.byIso(top1.countryIso)
                GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth().clickable { vm.inspectPlayer(top1.userId) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PlayerAvatar(top1.photoUrl, top1.displayName, 58, borderColor = RoyalGold)
                        Column(Modifier.weight(1f)) {
                            Text("TOP 1 • بطل الصدارة", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = RoyalGold)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${cInfo.flag} ${top1.displayName}", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, maxLines = 1)
                                VerifiedBadgeIcon(isVerified = top1.isVerified, isOwner = top1.isOwner, size = 16.dp)
                            }
                            Text(
                                "المستوى ${top1.level} • ${top1.wins} فوز • نسبة الفوز ${top1.winRate}%",
                                fontSize = 11.sp,
                                color = RoyalEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            val scoreVal = when (state.leaderboardScope) {
                                "weekly" -> top1.weeklyScore
                                "monthly" -> top1.monthlyScore
                                "category" -> top1.categoryScore
                                else -> top1.rankScore
                            }
                            Text("$scoreVal", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = RoyalGold)
                            Text("نقطة", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Ranked Players List (TOP 1 / TOP 3 / TOP 4 / TOP 10 / TOP 100)
        items(sliced, key = { it.userId }) { entry ->
            val cInfo = com.tahaddi.aloqool.data.local.GlobalCountriesCatalog.byIso(entry.countryIso)
            val displayPoints = when (state.leaderboardScope) {
                "weekly" -> entry.weeklyScore
                "monthly" -> entry.monthlyScore
                "category" -> entry.categoryScore
                else -> entry.rankScore
            }
            val rankBadgeColor = when (entry.rank) {
                1 -> RoyalGold
                2 -> Color(0xFFE2E8F0)
                3 -> Color(0xFFCD7F32)
                4 -> RoyalEmerald
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Card(
                shape = RoundedCornerShape(16.dp),
                border = if (entry.rank <= 4) BorderStroke(1.2.dp, rankBadgeColor.copy(alpha = 0.7f)) else null,
                colors = CardDefaults.cardColors(
                    containerColor = if (entry.isCurrentUser) RoyalGold.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.inspectPlayer(entry.userId) }
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "#${entry.rank}",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = rankBadgeColor,
                        modifier = Modifier.width(42.dp)
                    )
                    PlayerAvatar(entry.photoUrl, entry.displayName, 42, borderColor = rankBadgeColor)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${cInfo.flag} ${entry.displayName}", fontWeight = FontWeight.Bold, maxLines = 1)
                            VerifiedBadgeIcon(isVerified = entry.isVerified, isOwner = entry.isOwner, size = 14.dp)
                        }
                        Text(
                            "@${entry.username ?: "..."} • Lv.${entry.level} • ${entry.wins}W/${entry.losses}L • ${entry.winRate}%",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("$displayPoints", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    state: UiState,
    vm: GameViewModel,
    onBack: () -> Unit,
    onOpenAdmin: (() -> Unit)? = null,
    onOpenFounderCredits: (() -> Unit)? = null,
    onOpenRoute: (String) -> Unit = {}
) {
    val lang = state.language
    val user = state.user
    val clipboard = LocalClipboardManager.current

    var reportReason by remember { mutableStateOf("") }
    var reportDetails by remember { mutableStateOf("") }
    var showReportDialog by remember { mutableStateOf(false) }
    var showCountryDialog by remember { mutableStateOf(false) }
    var countryQuery by remember { mutableStateOf("") }

    // Account Security Dialogs (Password, Email Change, RFC-6238 TOTP 2FA)
    var showPasswordDialog by remember { mutableStateOf(false) }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    var showEmailDialog by remember { mutableStateOf(false) }
    var newEmail by remember { mutableStateOf("") }

    var show2FADialog by remember { mutableStateOf(false) }
    var pending2FASecret by remember { mutableStateOf("") }
    var totpCodeInput by remember { mutableStateOf("") }
    var copiedSecret by remember { mutableStateOf(false) }

    val activeCountry = remember(state.countryIso) { com.tahaddi.aloqool.data.local.GlobalCountriesCatalog.byIso(state.countryIso) }
    val activeDialect = remember(state.dialectCode) { com.tahaddi.aloqool.service.DialectVoiceManager.packByCode(state.dialectCode) }
    val settingsAccent = remember(state.designConfig.settingsAccentHex, state.designConfig.paletteKey) {
        DesignStudioCatalog.parseHexColor(state.designConfig.settingsAccentHex, RoyalGold)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 125.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                Text(LocalizationEngine.t(lang, "settings_title", "الإعدادات والأمان"), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        // v11.0.0 Studio, SFX, Wallpapers & Global Servers/Privacy Hub
        item {
            GameCard3D(accent = Color(0xFF38BDF8), modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("استوديو الأصوات، الخلفيات، والسيرفرات العالمية", fontWeight = FontWeight.ExtraBold, color = Color(0xFF38BDF8), fontSize = 14.sp)
                    OutlinedButton(onClick = { onOpenRoute("voice_studio") }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("VOICE STUDIO — تخصيص أصواتك الحقيقية (11 حدثاً)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { onOpenRoute("sfx_library") }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("مكتبة 150 مؤثر صوتي للأزرار والألعاب", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { onOpenRoute("chat_wallpapers") }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("مكتبة 150 خلفية للمحادثات + صورة من المعرض", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { onOpenRoute("global_servers") }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("السيرفرات العالمية، فحص Ping، الإشعارات والخصوصية", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        // Protected Server-Verified Admin Portal (strictly invisible to all non-admin users & removed from Home Screen!)
        if (state.isAdmin && onOpenAdmin != null) {
            item {
                GameCard3D(accent = settingsAccent, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = settingsAccent, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("لوحة تحكم المالك والمدير المحمية", fontWeight = FontWeight.ExtraBold, color = settingsAccent, fontSize = 15.sp)
                                Text("الهوية، 520 قالباً، التحديثات OTA، الإحصائيات، المستخدمون والبلاغات", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        GameButton3D(
                            text = "فتح لوحة التحكم الإدارية",
                            icon = Icons.Default.Dashboard,
                            onClick = onOpenAdmin,
                            modifier = Modifier.fillMaxWidth(),
                            height = 48.dp
                        )
                    }
                }
            }
        }

        // Global Language (6 Languages) + Country (195 Countries) + Dialect Voice Feedback
        item {
            GameCard3D(accent = settingsAccent, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tr(lang, "اللغة، الدولة، واللهجة الصوتية", "Global Language, Country & Dialect"), fontWeight = FontWeight.ExtraBold, color = settingsAccent, fontSize = 14.sp)

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(com.tahaddi.aloqool.data.local.GlobalCountriesCatalog.supportedLanguages) { (code, nativeName, _) ->
                            FilterChip(
                                selected = lang == code,
                                onClick = { vm.updatePreferences(language = code) },
                                label = { Text(nativeName, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { countryQuery = ""; showCountryDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("${LocalizationEngine.t(lang, "country_label", "الدولة")}: ${activeCountry.flag} ${activeCountry.nameAr} (${activeCountry.iso})", fontWeight = FontWeight.Bold)
                    }

                    Text(LocalizationEngine.t(lang, "dialect_voice", "صوت التعليقات واللهجة"), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(com.tahaddi.aloqool.service.DialectVoiceManager.dialects) { d ->
                            FilterChip(
                                selected = state.dialectCode == d.code,
                                onClick = { vm.updateCountryAndDialect(state.countryIso, d.code) },
                                label = { Text(d.labelAr, fontSize = 11.sp) }
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (vm.dialectVoice.hasAuthenticHumanPack(state.dialectCode)) RoyalEmerald.copy(alpha = 0.16f) else RoyalGold.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            vm.dialectVoice.honestStatusBadgeAr(state.dialectCode),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (vm.dialectVoice.hasAuthenticHumanPack(state.dialectCode)) RoyalEmerald else RoyalGold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    var phoneticInput by remember { mutableStateOf(vm.session.phoneticName) }
                    OutlinedTextField(
                        value = phoneticInput,
                        onValueChange = {
                            phoneticInput = it.take(30)
                            vm.session.phoneticName = phoneticInput
                        },
                        label = { Text("النطق الصوتي لاسمك عند الفوز (اختياري للأسماء المزخرفة)", fontSize = 11.sp) },
                        placeholder = { Text("مثال: محمد أو سارة") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val samples = listOf(
                            "correct" to "صحيح",
                            "wrong" to "خطأ",
                            "win" to "فوز + اسمي",
                            "loss" to "خسارة",
                            "match_start" to "بداية",
                            "level_up" to "مستوى جديد"
                        )
                        items(samples) { (evKey, lbl) ->
                            OutlinedButton(
                                onClick = {
                                    if (evKey == "win") {
                                        vm.speakWinnerName(user?.displayName ?: "البطل")
                                    } else {
                                        vm.speakDialectFeedback(evKey)
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("▶ $lbl", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr(lang, "الوضع الليلي", "Dark Mode"), fontWeight = FontWeight.Bold)
                        Switch(checked = state.isDarkTheme, onCheckedChange = { vm.updatePreferences(isDarkTheme = it) })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr(lang, "المؤثرات والأصوات", "Sound & Voice"), fontWeight = FontWeight.Bold)
                        Switch(checked = state.soundEnabled, onCheckedChange = { vm.updatePreferences(soundEnabled = it) })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr(lang, "الأسئلة المحرجة", "Bold Debate Questions"), fontWeight = FontWeight.Bold)
                        Switch(
                            checked = user?.allowEmbarrassing == true,
                            onCheckedChange = { vm.updatePreferences(allowEmbarrassing = it) }
                        )
                    }
                }
            }
        }

        if (onOpenFounderCredits != null) {
            item {
                OutlinedButton(
                    onClick = onOpenFounderCredits,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Verified, contentDescription = null, tint = settingsAccent)
                    Spacer(Modifier.width(8.dp))
                    Text("المبرمج المجهول (محمد حمزه هاشم) • المطورون والخصوصية", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Direct Official WhatsApp Owner Support («تواصل مع مالك اللعبة» — +966598052773)
        item {
            OwnerWhatsAppSupportCard(language = lang)
        }

        // Account Security Center: Password, Email Change, Real TOTP 2FA
        item {
            GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = RoyalEmerald)
                        Spacer(Modifier.width(8.dp))
                        Text(tr(lang, "مركز أمان الحساب", "Account Security Center"), fontWeight = FontWeight.ExtraBold, color = RoyalEmerald, fontSize = 15.sp)
                    }
                    if (!user?.email.isNullOrBlank()) {
                        Text(
                            tr(lang, "بريدك الخاص (مخفي عن الجميع): ${user?.email}", "Your private email (hidden from others): ${user?.email}"),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!user?.birthDate.isNullOrBlank()) {
                        Text(
                            tr(lang, "تاريخ الميلاد الموثّق: ${user?.birthDate}", "Verified Birth Date: ${user?.birthDate}"),
                            fontSize = 12.sp,
                            color = RoyalGold,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            newPassword = ""
                            confirmPassword = ""
                            showPasswordDialog = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr(lang, "تعيين أو تغيير كلمة المرور", "Set or Change Password"))
                    }

                    OutlinedButton(
                        onClick = {
                            newEmail = ""
                            showEmailDialog = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr(lang, "تغيير البريد الإلكتروني", "Change Email Address"))
                    }

                    val twoFactorOn = user?.twoFactorEnabled == true
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (twoFactorOn) RoyalEmerald.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (twoFactorOn) Icons.Default.VerifiedUser else Icons.Default.PhonelinkLock,
                                contentDescription = null,
                                tint = if (twoFactorOn) RoyalEmerald else RoyalGold
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    tr(lang, "المصادقة الثنائية (2FA)", "Two-Factor Auth (2FA)"),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    if (twoFactorOn) tr(lang, "مفعّلة عبر تطبيق Google Authenticator", "Active via Google Authenticator")
                                    else tr(lang, "حماية إضافية برمز 6 أرقام متغيّر", "Extra 6-digit authenticator protection"),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (twoFactorOn) {
                                TextButton(onClick = { vm.disableTwoFactor() }) {
                                    Text(tr(lang, "إيقاف", "Disable"), color = RoyalCrimson, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Button(
                                    onClick = {
                                        pending2FASecret = Totp2FAHelper.generateSecret()
                                        totpCodeInput = ""
                                        copiedSecret = false
                                        show2FADialog = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald)
                                ) {
                                    Text(tr(lang, "تفعيل", "Enable"), color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(onClick = { showReportDialog = true }, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Flag, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr(lang, "إرسال بلاغ للإدارة", "Send Report to Admin"))
            }
        }

        item {
            GameButton3D(
                text = tr(lang, "تسجيل الخروج", "Sign Out"),
                icon = Icons.Default.Logout,
                topColor = Color(0xFFF87171),
                bottomColor = Color(0xFFDC2626),
                lipColor = Color(0xFF7F1D1D),
                textColor = Color.White,
                onClick = { vm.logout() },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showCountryDialog) {
        val matches = remember(countryQuery) { com.tahaddi.aloqool.data.local.GlobalCountriesCatalog.search(countryQuery) }
        AlertDialog(
            onDismissRequest = { showCountryDialog = false },
            title = { Text("اختر دولتك (195 دولة)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = countryQuery,
                        onValueChange = { countryQuery = it },
                        placeholder = { Text("ابحث باسم الدولة أو ISO...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.height(280.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(matches, key = { it.iso }) { c ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (c.iso == state.countryIso) settingsAccent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    val autoDialect = com.tahaddi.aloqool.service.DialectVoiceManager.defaultDialectForCountry(c.iso)
                                    vm.updateCountryAndDialect(c.iso, autoDialect)
                                    showCountryDialog = false
                                }
                            ) {
                                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${c.flag}  ${c.nameAr} (${c.nameEn})", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    Text(c.iso, fontSize = 11.sp, color = settingsAccent, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCountryDialog = false }) { Text("إغلاق") } }
        )
    }

    if (showPasswordDialog) {
        val pwdValid = newPassword.length >= 6 && newPassword == confirmPassword
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = { Text(tr(lang, "تغيير كلمة المرور", "Change Password")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        tr(lang, "أدخل كلمة مرور جديدة (6 أحرف أو أرقام على الأقل):", "Enter a new password (min 6 characters):"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = { Text(tr(lang, "كلمة المرور الجديدة", "New Password")) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text(tr(lang, "تأكيد كلمة المرور", "Confirm Password")) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (confirmPassword.isNotEmpty() && newPassword != confirmPassword) {
                        Text(tr(lang, "كلمتا المرور غير متطابقتين", "Passwords do not match"), color = RoyalCrimson, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = pwdValid,
                    onClick = {
                        vm.updateAccountPassword(newPassword)
                        showPasswordDialog = false
                    }
                ) { Text(tr(lang, "حفظ", "Save")) }
            },
            dismissButton = {
                TextButton(onClick = { showPasswordDialog = false }) { Text(tr(lang, "إلغاء", "Cancel")) }
            }
        )
    }

    if (showEmailDialog) {
        val emailValid = newEmail.trim().contains("@") && newEmail.trim().contains(".")
        AlertDialog(
            onDismissRequest = { showEmailDialog = false },
            title = { Text(tr(lang, "تغيير البريد الإلكتروني", "Change Email Address")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        tr(lang, "سنرسل رابط تأكيد رسمي إلى البريد الجديد لتفعيله بأمان:", "We'll send an official verification link to your new email:"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newEmail,
                        onValueChange = { newEmail = it },
                        label = { Text(tr(lang, "البريد الإلكتروني الجديد", "New Email")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = emailValid,
                    onClick = {
                        vm.requestEmailChange(newEmail.trim())
                        showEmailDialog = false
                    }
                ) { Text(tr(lang, "إرسال التأكيد", "Send Verification")) }
            },
            dismissButton = {
                TextButton(onClick = { showEmailDialog = false }) { Text(tr(lang, "إلغاء", "Cancel")) }
            }
        )
    }

    if (show2FADialog) {
        AlertDialog(
            onDismissRequest = { show2FADialog = false },
            title = { Text(tr(lang, "تفعيل المصادقة الثنائية (2FA)", "Enable 2FA (Authenticator)")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        tr(
                            lang,
                            "1. انسخ المفتاح السري التالي وأضفه في تطبيق Google Authenticator أو Authy:\n2. ثم أدخل الرمز المكوّن من 6 أرقام لتفعيل الحماية فوراً.",
                            "1. Copy this secret key into Google Authenticator or Authy.\n2. Enter the generated 6-digit code below to activate."
                        ),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                pending2FASecret,
                                fontWeight = FontWeight.ExtraBold,
                                color = RoyalGold,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(pending2FASecret))
                                copiedSecret = true
                            }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = RoyalEmerald)
                            }
                        }
                    }
                    if (copiedSecret) {
                        Text(tr(lang, "✅ تم نسخ المفتاح السري!", "✅ Secret key copied!"), fontSize = 11.sp, color = RoyalEmerald)
                    }
                    OutlinedTextField(
                        value = totpCodeInput,
                        onValueChange = { v -> totpCodeInput = v.filter { it.isDigit() }.take(6) },
                        label = { Text(tr(lang, "رمز التحقق (6 أرقام)", "6-Digit Code")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = totpCodeInput.length == 6,
                    onClick = {
                        vm.enableTwoFactor(pending2FASecret, totpCodeInput)
                        show2FADialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald)
                ) { Text(tr(lang, "تحقق وتفعيل", "Verify & Enable"), color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { show2FADialog = false }) { Text(tr(lang, "إلغاء", "Cancel")) }
            }
        )
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text(tr(lang, "إرسال بلاغ", "Submit Report")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = reportReason, onValueChange = { reportReason = it }, label = { Text(tr(lang, "سبب البلاغ", "Reason")) })
                    OutlinedTextField(value = reportDetails, onValueChange = { reportDetails = it }, label = { Text(tr(lang, "التفاصيل", "Details")) })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (reportReason.trim().length >= 3) {
                        vm.submitReport("ROOM", state.activeRoom?.id ?: "general", reportReason, reportDetails)
                        showReportDialog = false
                        reportReason = ""
                        reportDetails = ""
                    }
                }) { Text(tr(lang, "إرسال", "Send")) }
            },
            dismissButton = { TextButton(onClick = { showReportDialog = false }) { Text(tr(lang, "إلغاء", "Cancel")) } }
        )
    }
}
