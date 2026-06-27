package com.alex.remihub.notifications

import retrofit2.http.Body
import retrofit2.http.POST

data class RegisterTokenRequest(
    val device_id: String,
    val platform: String,
    val fcm_token: String,
    val device_name: String? = null,
    val app_version: String? = null
)

data class RegisterTokenResponse(
    val success: Boolean,
    val data: RegisteredDeviceToken
)

data class RegisteredDeviceToken(
    val id: Int,
    val device_id: String,
    val platform: String,
    val device_name: String?,
    val app_version: String?,
    val is_active: Boolean,
    val last_seen_at: String?,
    val created_at: String?,
    val updated_at: String?
)

interface NotificationService {
    @POST("notifications/register-token")
    suspend fun registerToken(@Body request: RegisterTokenRequest): RegisterTokenResponse
}
