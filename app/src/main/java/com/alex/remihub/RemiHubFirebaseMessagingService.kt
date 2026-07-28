package com.alex.remihub

import android.util.Log
import com.alex.remihub.notifications.NotificationRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class RemiHubFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)

        Log.i("FCM", "Received new FCM token")

        if (FirebaseAuth.getInstance().currentUser == null) {
            Log.i("FCM", "FCM registration deferred until Firebase sign-in")
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            NotificationRepository.registerToken(applicationContext, token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)

        val title = message.notification?.title ?: "No title"
        val body = message.notification?.body ?: "No message"
        Log.d("FCM", "Foreground message received: $title - $body")
    }
}
