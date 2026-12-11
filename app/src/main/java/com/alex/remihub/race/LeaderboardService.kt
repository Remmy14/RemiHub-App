package com.alex.remihub.race
import retrofit2.http.GET
import retrofit2.http.Query


interface LeaderboardService {
    @GET("/race/getLeaderboard")
    suspend fun getLeaderboard(@Query("pool_id") poolId: Int): LeaderboardResponse
}

data class LeaderboardResponse(
    val success: Boolean,
    val message: String? = null,
    val standings: List<LeaderboardEntry>? = null,
    val updatedAt: String? = null,
    val race_status: String? = null
)

// A single "card" such as Alex --> drivers (scott dixon, etc...)
data class LeaderboardEntry(
    val name: String,
    val drivers: List<DriverStanding>,
    val average_position: Float,
    val original_average_position: Float? = null
)

// A list of the drivers and their standings
data class DriverStanding(
    val name: String,
    val number: String,
    val position: Int,
    val starting_position: Int? = null
)
