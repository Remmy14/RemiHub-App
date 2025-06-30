package com.alex.remihub.plex

import retrofit2.http.POST
import retrofit2.http.GET
import retrofit2.http.Body

data class PlexDownloadRequest(
    val url: String,
    val name: String,
    val category: String
)

data class ApiResponse(
    val success: Boolean,
    val message: String
)

data class RecentDownloadResponse(
    val success: Boolean,
    val data: List<DownloadEntry>
)

data class DownloadEntry(
    val id: String,
    val url: String,
    val name: String,
    val category: String,
    val requested_at: String?
)

interface PlexServerService {
    @POST("plex/addDownload")
    suspend fun sendDownloadToBackend(@Body request: PlexDownloadRequest): ApiResponse

    @GET("plex/recentRequests")
    suspend fun getRecentPlexRequests(): RecentDownloadResponse
}
