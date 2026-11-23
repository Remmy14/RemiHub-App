package com.alex.remihub

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.alex.remihub.notifications.NotificationRepository
import com.alex.remihub.notifications.NotificationRouting
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class RemiHubFirebaseMessagingService : FirebaseMessagingService() {
    private val channelId = "remihub_notifications"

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

        val fitnessTab = NotificationRouting.fitnessInitialTabForPayload(message.data)
        if (fitnessTab == NotificationRouting.FitnessWeightTab) {
            showNotification(
                title = title,
                body = body,
                fitnessInitialTab = fitnessTab
            )
        } else if (NotificationRouting.isFinanceHealthPayload(message.data)) {
            showNotification(title = title, body = body, financeHealth = true)
        }
    }

    private fun showNotification(title: String, body: String,
                                 fitnessInitialTab: String? = null, financeHealth: Boolean = false) {
        ensureNotificationChannel()
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            fitnessInitialTab?.let {
                putExtra(NotificationRouting.ExtraFitnessInitialTab, it)
            }
            if (financeHealth) putExtra(NotificationRouting.ExtraFinanceHealth, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            if (financeHealth) 1210 else 1209,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(if (financeHealth) R.drawable.finance_icon else R.drawable.fitness_icon)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        try {
            NotificationManagerCompat.from(this).notify(if (financeHealth) 1210 else 1209, notification)
        } catch (securityException: SecurityException) {
            Log.w("FCM", "Notification permission is not granted", securityException)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            channelId,
            "RemiHub Notifications",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }
}
