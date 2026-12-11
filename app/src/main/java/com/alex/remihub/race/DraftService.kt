package com.alex.remihub.race

import retrofit2.http.Body
import retrofit2.http.Query
import retrofit2.http.POST
import retrofit2.http.GET


data class DraftSlot(
    val name: String,
    val position: Int
)

data class DraftStatus(
    val status: String,
    val current_picker: String,
    val on_deck: List<String>,
    val total_picks: Int,
    val participants: List<String> = emptyList()
)

data class RecentPick(
    val participant: String,
    val driver_name: String,
    val car_number: String,
    val pick_number: Int
)

data class AssignedDriver(val number: String, val name: String)
typealias PoolAssignments = Map<String, List<AssignedDriver>>

interface DraftService {
    @POST("/race/submitDraftOrder")
    suspend fun submitDraftOrder(
        @Query("pool_id") poolId: Int,
        @Body order: List<DraftSlot>
    )

    @GET("/race/getDraftOrder")
    suspend fun getDraftOrder(@Query("pool_id") poolId: Int): List<DraftSlot>

    @POST("/race/startDraftNow")
    suspend fun startDraftNow(@Query("pool_id") poolId: Int)

    @GET("/race/getDraftStatus")
    suspend fun getDraftStatus(@Query("pool_id") poolId: Int): DraftStatus

    @GET("/race/getStartingGridStatus")
    suspend fun getStartingGridStatus(@Query("pool_id") poolId: Int): List<Driver>

    @GET("/race/getPoolAssignments")
    suspend fun getPoolAssignments(@Query("pool_id") poolId: Int): PoolAssignments

    @GET("/race/getRecentPicks")
    suspend fun getRecentPicks(
        @Query("pool_id") poolId: Int,
        @Query("limit") limit: Int
    ): List<RecentPick>

    @POST("/race/submitPick")
    suspend fun submitPick(@Query("pool_id") poolId: Int, @Body pick: String)

    @POST("/race/startRace")
    suspend fun startRace()

    @POST("/race/stopRace")
    suspend fun endRace()

    @POST("/race/resetStatus")
    suspend fun resetStatus()
}


