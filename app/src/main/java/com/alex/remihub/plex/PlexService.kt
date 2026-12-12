package com.alex.remihub.plex

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

data class PlexSubmissionRequest(val name: String, val urls: String, val library: String, val archive_password: String? = null)
data class PlexSubmissionResult(val id: String, val job_id: String?, val outcome: String, val message: String?)
data class PlexPage<T>(val data: List<T>, val limit: Int, val offset: Int, val has_more: Boolean)
data class PlexDetailResponse(val data: PlexSubmission)
data class PlexProgress(
    val total_files: Int, val finished_files: Int, val bytes_loaded: Long?, val bytes_total: Long?,
    val percent: Double?, val speed_bytes_per_second: Long
)
data class PlexFile(
    val id: String, val name: String, val bytes_loaded: Long?, val bytes_total: Long?,
    val speed_bytes_per_second: Long?, val eta_seconds: Long?, val finished: Boolean,
    val enabled: Boolean, val extraction_successful: Boolean
)
data class PlexPackage(val id: String, val name: String, val progress: PlexProgress, val files: List<PlexFile>)
data class PlexLive(val available: Boolean, val state: String, val progress: PlexProgress?, val packages: List<PlexPackage>?)
data class PlexProcessing(
    val phase: String?, val current_file: String?, val error: String?,
    val updated_at: String?, val stale: Boolean
)
data class PlexSubmission(
    val id: String, val library: String, val name: String, val outcome: String, val job_id: String?,
    val state: String, val contains_archives: Boolean, val created_at: String, val completed_at: String?,
    val jd2_removed_at: String?, val placed_files: Int, val known_download_files: Int,
    val expected_archive_media: Int?, val live: PlexLive?,
    val latest_placement_at: String? = null, val processing: PlexProcessing? = null
)
data class PlexPlacement(
    val id: String, val submission_id: String?, val library: String, val source_name: String,
    val destination_name: String, val size_bytes: Long, val replaced_existing: Boolean,
    val reused_existing: Boolean, val recorded_at: String
)
data class PlexHistory(
    val id: String, val submission_id: String?, val job_id: String?, val package_id: String?,
    val name: String, val historical_import: Boolean, val archived_at: String,
    val removal_confirmed_at: String?
)

interface PlexServerService {
    @POST("plex/v2/submissions")
    suspend fun submit(@Body request: PlexSubmissionRequest): PlexSubmissionResult

    @GET("plex/v2/submissions")
    suspend fun submissions(
        @Query("state") state: String,
        @Query("limit") limit: Int,
        @Query("offset") offset: Int,
        @Query("include_live") includeLive: Boolean,
        @Query("completed_window") completedWindow: String = "all"
    ): PlexPage<PlexSubmission>

    @GET("plex/v2/submissions/{id}")
    suspend fun detail(@Path("id") id: String): PlexDetailResponse

    @GET("plex/v2/placements")
    suspend fun placements(
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0,
        @Query("submission_id") submissionId: String? = null
    ): PlexPage<PlexPlacement>

    @GET("plex/v2/history")
    suspend fun history(@Query("limit") limit: Int = 50, @Query("offset") offset: Int = 0): PlexPage<PlexHistory>
}
