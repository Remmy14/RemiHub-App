package com.alex.remihub.notifications

import android.content.Context
import android.os.Build
import android.util.Log
import com.alex.remihub.BuildConfig
import com.alex.remihub.common.RetrofitClient
import java.util.UUID

object NotificationRepository {

    private const val TAG = "NotificationRepository"
    private const val PREFS_NAME = "remihub_prefs"
    private const val DEVICE_ID_KEY = "device_id"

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

    suspend fun registerToken(context: Context, token: String) {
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