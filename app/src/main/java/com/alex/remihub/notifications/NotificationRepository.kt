package com.alex.remihub.notifications

import android.content.Context
import android.os.Build
import android.util.Log
import com.alex.remihub.BuildConfig
import com.alex.remihub.common.RetrofitClient
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessaging
import java.util.UUID
import java.util.concurrent.TimeUnit

object NotificationRepository {

    private const val TAG = "NotificationRepository"
    private const val PREFS_NAME = "remihub_prefs"
    private const val DEVICE_ID_KEY = "device_id"
    private const val TOKEN_TIMEOUT_SECONDS = 30L

    fun getOrCreateDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(DEVICE_ID_KEY, null)

        if (existing != null) {
            return existing
        }

        val newId = UUID.randomUUID().toString()
        prefs.edit().putString(DEVICE_ID_KEY, newId).apply()
        return newId
    }

    suspend fun registerCurrentToken(context: Context) {
        if (FirebaseAuth.getInstance().currentUser == null) {
            Log.i(TAG, "FCM registration deferred until Firebase sign-in")
            return
        }

        try {
            val token = Tasks.await(
                FirebaseMessaging.getInstance().token,
                TOKEN_TIMEOUT_SECONDS,
                TimeUnit.SECONDS
            )
            registerToken(context, token)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to obtain the current FCM token", e)
        }
    }

    suspend fun registerToken(context: Context, token: String) {
        if (FirebaseAuth.getInstance().currentUser == null) {
            Log.i(TAG, "FCM token received before sign-in; registration deferred")
            return
        }

        val request = RegisterTokenRequest(
            device_id = getOrCreateDeviceId(context),
            platform = "android",
            fcm_token = token,
            device_name = "${Build.MANUFACTURER} ${Build.MODEL}",
            app_version = BuildConfig.VERSION_NAME
        )

        try {
            val response = RetrofitClient.notificationService.registerToken(request)
            Log.i(TAG, "Token registered successfully for device_id=${response.data.device_id}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register token", e)
        }
    }
}
