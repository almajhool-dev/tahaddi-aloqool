package com.tahaddi.aloqool.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.tahaddi.aloqool.MainActivity
import com.tahaddi.aloqool.R

/**
 * Global Multi-Channel Android Notification Helper (Sections 2, 5 & 6):
 * - Dedicated Channels:
 *   1. `tahaddi_calls` (IMPORTANCE_MAX + Ringtone + Vibration + Full-Screen Intent for Incoming Calls!)
 *   2. `tahaddi_messages` (IMPORTANCE_HIGH — Direct Chat Messages & Replies)
 *   3. `tahaddi_social` (IMPORTANCE_HIGH — Friend Requests, Match/Game Invites, Room Invites)
 *   4. `tahaddi_general` (IMPORTANCE_DEFAULT — Achievements, Level Up, Updates, Support)
 *   5. `tahaddi_media` (IMPORTANCE_LOW — Ongoing Music Mini-Player / Lock-Screen Controls)
 * - Deep-Link intent routing so tapping ANY notification opens the exact target screen directly!
 * - Deduplication via stable notification keys + user mute toggles per notification type!
 */
object NotificationHelper {
    const val CHANNEL_CALLS = "tahaddi_calls_v2"
    const val CHANNEL_MESSAGES = "tahaddi_messages_v2"
    const val CHANNEL_SOCIAL = "tahaddi_social_v2"
    const val CHANNEL_GENERAL = "tahaddi_alerts"
    const val CHANNEL_MEDIA = "tahaddi_media_v2"
    const val CHANNEL_ID = CHANNEL_GENERAL

    const val CALL_NOTIF_ID = 99001
    const val MEDIA_NOTIF_ID = 99002

    const val EXTRA_ROUTE = "notif_route"
    const val EXTRA_TARGET_ID = "notif_target_id"
    const val EXTRA_CALL_ID = "notif_call_id"
    const val EXTRA_CALL_ACTION = "notif_call_action" // ACCEPT | REJECT

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val callAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channels = listOf(
            NotificationChannel(CHANNEL_CALLS, "المكالمات الواردة", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "إشعارات ورنين المكالمات الصوتية الواردة من الأصدقاء"
                setSound(ringtoneUri, callAttrs)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 600, 400, 600, 400, 600)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
            NotificationChannel(CHANNEL_MESSAGES, "الرسائل والمحادثات", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "رسائل الأصدقاء الخاصة والردود والإشارات"
                enableVibration(true)
            },
            NotificationChannel(CHANNEL_SOCIAL, "الأصدقاء والدعوات", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "طلبات الصداقة، دعوات الدومنة واللودو والبليارد، ودعوات الغرف"
                enableVibration(true)
            },
            NotificationChannel(CHANNEL_GENERAL, "تحدّي العقول — الإنجازات والتحديثات", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "إشعارات ارتفاع المستوى والإنجازات والبطولات وتحديثات التطبيق"
            },
            NotificationChannel(CHANNEL_MEDIA, "مشغّل الموسيقى والصوتيات", NotificationManager.IMPORTANCE_LOW).apply {
                description = "التحكم بتشغيل الصوتيات الكاملة من شريط الإشعارات وشاشة القفل"
                setShowBadge(false)
            }
        )
        channels.forEach { nm.createNotificationChannel(it) }
    }

    fun isCategoryMuted(context: Context, categoryKey: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences("tahaddi_notif_prefs_v11", Context.MODE_PRIVATE)
        return prefs.getBoolean("mute_$categoryKey", false)
    }

    fun setCategoryMuted(context: Context, categoryKey: String, muted: Boolean) {
        context.applicationContext.getSharedPreferences("tahaddi_notif_prefs_v11", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("mute_$categoryKey", muted)
            .apply()
    }

    fun showNotification(
        context: Context,
        title: String,
        body: String,
        id: Int = System.currentTimeMillis().toInt()
    ) = showTypedNotification(context, type = "GENERAL", title = title, body = body, route = "home", dedupeKey = id.toString())

    fun showTypedNotification(
        context: Context,
        type: String,
        title: String,
        body: String,
        route: String = "home",
        targetId: String? = null,
        dedupeKey: String? = null
    ) {
        val upper = type.uppercase()
        val muteCategory = when {
            upper.contains("CALL") -> "calls"
            upper.contains("MESSAGE") || upper.contains("CHAT") || upper.contains("REPLY") -> "messages"
            upper.contains("FRIEND") || upper.contains("INVITE") || upper.contains("CHALLENGE") -> "social"
            else -> "general"
        }
        if (isCategoryMuted(context, muteCategory)) return

        ensureChannel(context)
        val channelId = when (muteCategory) {
            "calls" -> CHANNEL_CALLS
            "messages" -> CHANNEL_MESSAGES
            "social" -> CHANNEL_SOCIAL
            else -> CHANNEL_GENERAL
        }
        val notifId = dedupeKey?.hashCode() ?: System.currentTimeMillis().toInt()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_ROUTE, route)
            if (!targetId.isNullOrBlank()) putExtra(EXTRA_TARGET_ID, targetId)
        }
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (channelId == CHANNEL_GENERAL) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (muteCategory == "messages") NotificationCompat.CATEGORY_MESSAGE else NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching { NotificationManagerCompat.from(context).notify(notifId, notif) }
    }

    /**
     * High-Priority Incoming Private Call Notification with Accept / Decline actions & Full-Screen Intent.
     */
    fun showIncomingCallNotification(context: Context, callId: String, callerName: String) {
        if (isCategoryMuted(context, "calls")) return
        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_ROUTE, "incoming_call")
        }
        val openPi = PendingIntent.getActivity(
            context, CALL_NOTIF_ID, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val acceptIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_CALL_ACTION, "ACCEPT")
        }
        val acceptPi = PendingIntent.getActivity(
            context, CALL_NOTIF_ID + 1, acceptIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val rejectIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_CALL_ACTION, "REJECT")
        }
        val rejectPi = PendingIntent.getActivity(
            context, CALL_NOTIF_ID + 2, rejectIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("مكالمة صوتية واردة — تحدّي العقول")
            .setContentText("$callerName يتصل بك الآن...")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(true)
            .setFullScreenIntent(openPi, true)
            .setContentIntent(openPi)
            .addAction(0, "قبول", acceptPi)
            .addAction(0, "رفض", rejectPi)
            .build()

        runCatching { NotificationManagerCompat.from(context).notify(CALL_NOTIF_ID, notif) }
    }

    fun cancelIncomingCallNotification(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(CALL_NOTIF_ID) }
    }

    /**
     * Lock-screen & Notification-shade Media Playback Notification (Play/Pause, Next, Prev, Stop).
     */
    fun showMediaPlaybackNotification(
        context: Context,
        title: String,
        artist: String,
        isPlaying: Boolean,
        mediaActionIntent: (String) -> PendingIntent
    ) {
        ensureChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_ROUTE, "listen_together")
        }
        val openPi = PendingIntent.getActivity(
            context, MEDIA_NOTIF_ID, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_MEDIA)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(artist)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(isPlaying)
            .setContentIntent(openPi)
            .addAction(0, "السابق", mediaActionIntent("PREV"))
            .addAction(0, if (isPlaying) "إيقاف" else "تشغيل", mediaActionIntent("TOGGLE"))
            .addAction(0, "التالي", mediaActionIntent("NEXT"))
            .addAction(0, "إغلاق", mediaActionIntent("STOP"))
            .build()

        runCatching { NotificationManagerCompat.from(context).notify(MEDIA_NOTIF_ID, notif) }
    }

    fun cancelMediaNotification(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(MEDIA_NOTIF_ID) }
    }
}
