package com.alex.remihub.race

import retrofit2.http.GET
import retrofit2.http.Query

data class RaceArchivesResponse(
    val success: Boolean,
    val archives: List<RaceArchiveSummary>
)

data class RaceArchiveSummary(
    val id: Int,
    val year: Int,
    val race_name: String,
    val pool_id: Int,
    val pool_name: String,
    val archived_at: String?,
    val notes: String?
)

data class RaceArchiveEntriesResponse(
    val success: Boolean,
    val message: String? = null,
    val archive: RaceArchiveSummary? = null,
    val entries: List<RaceArchiveEntry>? = null
)

data class RaceArchiveEntry(
    val participant_name: String,
    val car_number: String,
    val driver_name: String,
    val pick_number: Int?,
    val starting_position: Int?,
    val finishing_position: Int?,
    val final_status: String?,
    val laps_completed: Int?
)

interface RaceArchiveService {
    @GET("/race/getArchives")
    suspend fun getArchives(): RaceArchivesResponse

    @GET("/race/getArchiveEntries")
    suspend fun getArchiveEntries(
        @Query("archive_id") archiveId: Int
    ): RaceArchiveEntriesResponse
}
