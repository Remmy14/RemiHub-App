package com.alex.remihub.poolmonitor

import retrofit2.http.GET
import retrofit2.http.Query

data class PoolReading(
    val timestamp: String,
    val inletTemp: Double,
    val setTemp: Double ?,
    val airTemp: Double
)

data class LatestTempResponse(
    val success: Boolean,
    val data: PoolReading
)

data class ReadingsResponse(
    val success: Boolean,
    val data: List<PoolReading>
)

interface PoolMonitorService {
    @GET("/pool/getLatestTemp")
    suspend fun getLatestTemp(): LatestTempResponse

    @GET("/pool/getTempsRange")
    suspend fun getReadings(
        @Query("start") start: String,
        @Query("end") end: String
    ): ReadingsResponse
}

