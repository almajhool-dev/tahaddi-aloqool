package com.tahaddi.aloqool.service

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.tahaddi.aloqool.data.local.SessionStore
import com.tahaddi.aloqool.data.network.ApiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TahaddiFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val store = SessionStore(applicationContext)
        store.fcmToken = token
        val api = ApiClient(store)
        CoroutineScope(Dispatchers.IO).launch {
            api.registerFcmToken(token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val title = message.notification?.title ?: message.data["title"] ?: "تحدّي العقول"
        val body = message.notification?.body ?: message.data["body"] ?: ""
        NotificationHelper.showNotification(applicationContext, title, body)
    }
}
