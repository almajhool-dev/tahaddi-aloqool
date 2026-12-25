package com.tahaddi.aloqool.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.data.local.StickersCatalog
import com.tahaddi.aloqool.data.model.RoomChatMessage

/**
 * Reusable Non-Blocking Floating In-Match Live Text Chat Overlay (Phase 9).
 * - Works inside Trivia MatchScreen, LocalDuel, Domino, Ludo, and Billiards!
 * - NEVER pauses, reloads, or resets timers/turns/board state!
 * - Completely separate from the Voice Mic button (chat works even when Mic is muted or off).
 * - Supports live text messages, replies, stickers, likes, hearts, unread counter, and mute-chat-alerts toggle.
 */
@Composable
fun BoxScope.InMatchChatOverlay(
    messages: List<RoomChatMessage>,
    myUserId: String,
    language: String = "ar",
    onSendMessage: (text: String, replyTo: RoomChatMessage?, stickerId: String?) -> Unit,
    onToggleReaction: (messageId: String, field: String, currentlyActive: Boolean) -> Unit = { _, _, _ -> },
    bottomPaddingDp: Int = 14
) {
    var expanded by remember { mutableStateOf(false) }
    var mutedAlerts by remember { mutableStateOf(false) }
    var lastSeenCount by remember { mutableIntStateOf(messages.size) }
    var inputText by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<RoomChatMessage?>(null) }
    var showStickers by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, expanded) {
        if (expanded) {
            lastSeenCount = messages.size
            if (messages.isNotEmpty()) {
                listState.animateScrollToItem(messages.lastIndex)
            }
        }
    }

    val unreadCount = if (expanded || mutedAlerts) 0 else (messages.size - lastSeenCount).coerceAtLeast(0)

    // Floating Chat Pill Button (anchored cleanly in bottom-end above navigation bar, completely independent of Voice!)
    if (!expanded) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF151E3A),
            border = BorderStroke(1.5.dp, if (unreadCount > 0) RoyalGold else RoyalBlue.copy(alpha = 0.7f)),
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 14.dp, bottom = bottomPaddingDp.dp)
                .clickable {
                    expanded = true
                    lastSeenCount = messages.size
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Chat,
                    contentDescription = "دردشة المباراة",
                    tint = if (unreadCount > 0) RoyalGold else Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    if (language == "en") "Chat" else "دردشة",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp
                )
                if (unreadCount > 0) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(RoyalCrimson),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$unreadCount", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    } else {
        // Lightweight Non-Blocking Overlay Panel (game keeps running behind/above without losing focus or timer!)
        Surface(
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            color = Color(0xF510172B),
            border = BorderStroke(1.2.dp, RoyalGold.copy(alpha = 0.6f)),
            shadowElevation = 14.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .heightIn(min = 220.dp, max = 340.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(18.dp))
                        Text(
                            if (language == "en") "Live Match Chat (No Pause)" else "دردشة المباراة المباشرة",
                            color = RoyalGold,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { mutedAlerts = !mutedAlerts }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                if (mutedAlerts) Icons.Default.NotificationsOff else Icons.Default.NotificationsActive,
                                contentDescription = "كتم إشعارات الدردشة",
                                tint = if (mutedAlerts) RoyalCrimson else RoyalEmerald,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        IconButton(onClick = { expanded = false }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "إغلاق", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                if (messages.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            if (language == "en") "Send a message or sticker while playing!" else "أرسل رسالة أو ملصقاً لصديقك دون إيقاف المباراة!",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            val iLiked = msg.likedBy.contains(myUserId)
                            val iHearted = msg.heartedBy.contains(myUserId)
                            val stickerObj = msg.stickerId?.let { sid -> StickersCatalog.allStickers.find { it.id == sid } }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (msg.userId == myUserId) RoyalBlue.copy(alpha = 0.24f) else Color(0xFF1E293B),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    if (!msg.replyToName.isNullOrBlank()) {
                                        Text(
                                            "↩ ${msg.replyToName}: ${msg.replyToText.orEmpty()}",
                                            fontSize = 10.sp,
                                            color = RoyalGoldLight,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(msg.displayName, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = RoyalGold)
                                        if (msg.isVerified || msg.isOwner) {
                                            Spacer(Modifier.width(4.dp))
                                            VerifiedBadgeIcon(isVerified = msg.isVerified, isOwner = msg.isOwner, size = 13.dp)
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        if (stickerObj != null) {
                                            Surface(shape = RoundedCornerShape(8.dp), color = RoyalPurple.copy(alpha = 0.3f)) {
                                                Text(
                                                    stickerObj.titleAr,
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        } else {
                                            Text(msg.message, fontSize = 12.sp, color = Color.White, modifier = Modifier.weight(1f))
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            if (iLiked) "أعجبني (${msg.likedBy.size})" else "إعجاب${if (msg.likedBy.isNotEmpty()) " (${msg.likedBy.size})" else ""}",
                                            fontSize = 10.sp,
                                            color = if (iLiked) RoyalBlue else Color(0xFF94A3B8),
                                            modifier = Modifier.clickable { onToggleReaction(msg.id, "likedBy", iLiked) }
                                        )
                                        Text(
                                            if (iHearted) "♥ (${msg.heartedBy.size})" else "قلب${if (msg.heartedBy.isNotEmpty()) " (${msg.heartedBy.size})" else ""}",
                                            fontSize = 10.sp,
                                            color = if (iHearted) RoyalCrimson else Color(0xFF94A3B8),
                                            modifier = Modifier.clickable { onToggleReaction(msg.id, "heartedBy", iHearted) }
                                        )
                                        Text(
                                            "رد",
                                            fontSize = 10.sp,
                                            color = RoyalGold,
                                            modifier = Modifier.clickable { replyTarget = msg }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (showStickers) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                    ) {
                        items(StickersCatalog.allStickers.take(24), key = { it.id }) { st ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = RoyalPurple.copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.5f)),
                                modifier = Modifier.clickable {
                                    onSendMessage(st.titleAr, replyTarget, st.id)
                                    replyTarget = null
                                    showStickers = false
                                }
                            ) {
                                Text(
                                    st.titleAr,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                replyTarget?.let { rep ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(RoyalBlue.copy(alpha = 0.2f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("رد على ${rep.displayName}: ${rep.message.take(36)}", fontSize = 10.sp, color = RoyalGoldLight, modifier = Modifier.weight(1f), maxLines = 1)
                        Icon(
                            Icons.Default.Close,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp).clickable { replyTarget = null }
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(onClick = { showStickers = !showStickers }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = "ملصقات", tint = RoyalGold, modifier = Modifier.size(20.dp))
                    }
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it.take(250) },
                        placeholder = { Text("اكتب رسالة سريعة...", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (inputText.isNotBlank()) {
                                onSendMessage(inputText.trim(), replyTarget, null)
                                inputText = ""
                                replyTarget = null
                            }
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(RoyalGold)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال", tint = Color(0xFF0F172A), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
