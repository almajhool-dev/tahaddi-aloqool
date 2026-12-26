package com.tahaddi.aloqool.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.data.model.GameRoomDto
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.RoyalEmerald
import com.tahaddi.aloqool.ui.theme.RoyalGold

/**
 * Shared Multiplayer Presence Dot & Friend Invite Dialog for Domino, Ludo, and 8-Ball Billiards.
 */
@Composable
fun OnlinePresenceDot(lastHeartbeatMs: Long, modifier: Modifier = Modifier) {
    val now = System.currentTimeMillis()
    val ageMs = if (lastHeartbeatMs <= 0L) Long.MAX_VALUE else (now - lastHeartbeatMs).coerceAtLeast(0L)
    val dotColor = when {
        ageMs < 25_000L -> Color(0xFF22C55E) // Live connected
        ageMs < 75_000L -> Color(0xFFF59E0B) // Idle / reconnecting
        else -> Color(0xFF64748B) // Offline
    }
    Box(
        modifier = modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(dotColor)
    )
}

/**
 * Live Offline / Reconnecting Banner shown inside active multiplayer matches without resetting or losing state.
 */
@Composable
fun MiniGameConnectionBanner(
    isOnline: Boolean,
    networkType: String,
    modifier: Modifier = Modifier
) {
    if (isOnline) return
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF7F1D1D).copy(alpha = 0.92f),
        border = BorderStroke(1.dp, Color(0xFFF87171)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.WifiOff, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(18.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "انقطع اتصال الإنترنت ($networkType)",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp
                )
                Text(
                    "تم حفظ حالتك ولن تُفقد — جاري انتظار عودة الاتصال لإعادة المزامنة تلقائياً...",
                    color = Color(0xFFFECACA),
                    fontSize = 10.sp
                )
            }
        }
    }
}

/**
 * Clean Recovery / Ended / Retryable Error Card shown whenever an Online match is reconnecting from Firestore
 * so the game NEVER freezes on a null room and NEVER silently kicks the player to Home!
 */
@Composable
fun MiniGameRecoveryOverlay(
    gameNameAr: String,
    status: String, // RECOVERING | ENDED | ERROR | IDLE
    message: String?,
    onRetry: () -> Unit,
    onBackToMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF0E1B2E),
        border = BorderStroke(1.2.dp, if (status == "ERROR") Color(0xFFF59E0B) else RoyalGold.copy(alpha = 0.7f)),
        modifier = modifier.fillMaxWidth().padding(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (status) {
                "RECOVERING", "IDLE" -> {
                    CircularProgressIndicator(color = RoyalGold, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                    Text(
                        "جاري استعادة مباراة $gameNameAr من السيرفر...",
                        color = RoyalGold,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                    Text(
                        message ?: "نسترجع آخر حالة مؤكدة للأحجار والنقاط والأدوار",
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp
                    )
                }
                "ERROR" -> {
                    Icon(Icons.Default.CloudOff, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(36.dp))
                    Text(
                        "تعذّر الاتصال بالسيرفر مؤقتاً",
                        color = Color(0xFFFBBF24),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                    Text(
                        message ?: "حالة مباراتك محفوظة بأمان. اضغط إعادة المحاولة لاستكمال اللعب.",
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp
                    )
                }
                else -> {
                    Icon(Icons.Default.Info, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(36.dp))
                    Text(
                        "انتهت المباراة السابقة",
                        color = RoyalGold,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                    Text(
                        message ?: "هذه الغرفة انتهت أو تم إغلاقها على السيرفر. يمكنك بدء مباراة جديدة الآن.",
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (status == "ERROR" || status == "RECOVERING") {
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald, contentColor = Color.White),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إعادة المحاولة", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                }
                OutlinedButton(
                    onClick = onBackToMenu,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("قائمة $gameNameAr", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun MiniGameFriendInviteDialog(
    room: GameRoomDto,
    state: UiState,
    vm: GameViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val friends = state.friendsPayload.friends
    var invitedIds by remember { mutableStateOf(setOf<String>()) }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (friends.isEmpty()) vm.refreshFriends(force = true)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0F1B2E),
        titleContentColor = RoyalGold,
        textContentColor = Color.White,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, tint = RoyalGold)
                Text("دعوة صديق للغرفة", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RoyalGold.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("كود الغرفة السريع", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                            Text(room.code, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = RoyalGold)
                        }
                        Button(
                            onClick = {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cb.setPrimaryClip(ClipData.newPlainText("Tahaddi Game Code", room.code))
                                copied = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color.Black),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(if (copied) Icons.Default.Check else Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (copied) "تم النسخ" else "نسخ", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                        }
                    }
                }

                if (friends.isEmpty()) {
                    Text(
                        "لا يوجد أصدقاء مضافون حالياً. يمكنك مشاركة الكود أعلاه مع أي صديق للانضمام فوراً!",
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8)
                    )
                } else {
                    Text("أصدقاؤك (${friends.size}):", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFCBD5E1))
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(friends, key = { it.id }) { friend ->
                            val alreadyInRoom = friend.id in room.playerIds
                            val isInvited = friend.id in invitedIds
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF17253B),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            friend.displayName.ifBlank { friend.username ?: "لاعب" },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text("المستوى ${friend.level}", fontSize = 10.sp, color = Color(0xFF94A3B8))
                                    }
                                    Button(
                                        enabled = !alreadyInRoom && !isInvited,
                                        onClick = {
                                            invitedIds = invitedIds + friend.id
                                            vm.inviteFriendToMiniGameRoom(friend.id)
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isInvited || alreadyInRoom) Color(0xFF334155) else RoyalEmerald,
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            when {
                                                alreadyInRoom -> "بالغرفة"
                                                isInvited -> "تمت الدعوة"
                                                else -> "دعوة"
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق", color = RoyalGold, fontWeight = FontWeight.Bold) }
        }
    )
}
