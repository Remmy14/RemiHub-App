package com.alex.remihub.appupdate

import retrofit2.http.GET
import retrofit2.http.Query

data class AppUpdateResponse(
    val success: Boolean,
    val data: AppReleaseInfo
)

data class AppReleaseInfo(
    val id: Int,
    val platform: String,
    val version_code: Int,
    val version_name: String,
    val apk_filename: String,
    val apk_relative_path: String,
    val apk_sha256: String,
    val file_size_bytes: Long,
    val created_at: String,
    val is_active: Boolean,
    val download_url: String
)

interface AppUpdateService {
    @GET("app-update/latest")
    suspend fun getLatestRelease(
        @Query("platform") platform: String = "android"
    ): AppUpdateResponse
}
