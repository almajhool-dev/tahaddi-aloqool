package com.tahaddi.aloqool.service

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.tahaddi.aloqool.data.local.SessionStore

/**
 * Production Firebase Cloud Messaging Service (Section 5 & Section 6):
 * - Fixes v10 dead ApiClient bug: persists refreshed FCM tokens directly to Firestore `users/{uid}`!
 * - Routes incoming Push data payloads (`INCOMING_CALL`, `DIRECT_MESSAGE`, `FRIEND_REQUEST`,
 *   `GAME_INVITE`, `ROOM_INVITE`, `ACHIEVEMENT`, `OTA_UPDATE`) to dedicated Android Notification
 *   Channels with direct Deep-Link opening!
 */
class TahaddiFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val store = SessionStore(applicationContext)
        store.fcmToken = token
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (!uid.isNullOrBlank()) {
            runCatching {
                FirebaseFirestore.getInstance()
                    .collection("users")
                    .document(uid)
                    .set(
                        mapOf(
                            "fcmToken" to token,
                            "fcmUpdatedAtMs" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    )
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val type = (data["type"] ?: "GENERAL").uppercase()
        val title = message.notification?.title ?: data["title"] ?: "تحدّي العقول"
        val body = message.notification?.body ?: data["body"] ?: ""
        val route = data["route"] ?: defaultRouteForType(type)
        val targetId = data["targetId"] ?: data["peerId"] ?: data["roomCode"]
        val callId = data["callId"]
        val senderName = data["senderName"] ?: title

        if (type == "INCOMING_CALL" && !callId.isNullOrBlank()) {
            NotificationHelper.showIncomingCallNotification(applicationContext, callId, senderName)
            return
        }

        NotificationHelper.showTypedNotification(
            context = applicationContext,
            type = type,
            title = title,
            body = body,
            route = route,
            targetId = targetId,
            dedupeKey = data["dedupeId"] ?: message.messageId
        )
    }

    private fun defaultRouteForType(type: String): String = when (type) {
        "DIRECT_MESSAGE", "CHAT_REPLY" -> "friends"
        "FRIEND_REQUEST", "FRIEND_ACCEPTED" -> "friends"
        "GAME_INVITE", "CHALLENGE_REQUEST" -> "challenges"
        "ROOM_INVITE" -> "rooms_browser"
        "INCOMING_CALL" -> "incoming_call"
        else -> "home"
    }
}
