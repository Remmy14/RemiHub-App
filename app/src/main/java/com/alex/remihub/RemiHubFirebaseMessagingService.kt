package com.alex.remihub

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class RemiHubFirebaseMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)

        val title = message.notification?.title ?: "No title"
        val body = message.notification?.body ?: "No message"
        Log.d("FCM", "Foreground message received: $title - $body")

        // Optionally show a notification using NotificationManager here
    }
}