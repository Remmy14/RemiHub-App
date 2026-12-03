package com.alex.remihub.settings

import com.google.gson.annotations.SerializedName

data class SettingsResponse<T>(val success: Boolean, val data: T)

data class LandingPageSettings(
    @SerializedName("show_race_center") val showRaceCenter: Boolean,
    @SerializedName("show_race_draft") val showRaceDraft: Boolean
)

data class EnrolledUser(
    val id: String,
    @SerializedName("firebase_uid") val firebaseUid: String,
    val email: String,
    @SerializedName("display_name") val displayName: String?,
    val role: String,
    @SerializedName("is_active") val isActive: Boolean,
    val modules: List<String>,
    @SerializedName("last_login_at") val lastLoginAt: String?
)

data class EnrollMemberRequest(
    @SerializedName("firebase_uid") val firebaseUid: String,
    val email: String
)

data class UpdateMemberAccessRequest(
    @SerializedName("is_active") val isActive: Boolean,
    val modules: List<String>
)
