package com.alex.remihub.poolmonitor

import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

data class PoolReading(
    val timestamp: String,
    val inletTemp: Double,
    val setTemp: Double?,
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

data class PoolDashboardResponse(
    val success: Boolean,
    val data: PoolDashboard?
)

data class PoolModeData(
    val summerMode: Boolean?,
    val updatedAt: String? = null
)

data class PoolModeResponse(
    val success: Boolean,
    val data: PoolModeData?
)

data class PoolDashboard(
    val latest: PoolReading,
    val readings: List<PoolReading>,
    val summary: PoolDashboardSummary
)

data class PoolDashboardSummary(
    val rangeChanges: Map<String, Double?>,
    val trend: PoolTrend,
    val predictedPeak: PoolPredictedPeak
)

data class PoolTrend(
    val degreesPerHour: Double?,
    val label: String,
    val windowHours: Int,
    val sampleCount: Int
)

data class PoolPredictedPeak(
    val temp: Double?,
    val time: String?,
    val label: String,
    val peakReached: Boolean,
    val confidence: String?,
    val historicalSampleCount: Int?
)

interface PoolMonitorService {
    @GET("/pool/getMode")
    suspend fun getMode(): PoolModeResponse

    @POST("/pool/setMode")
    suspend fun setMode(@Query("summerMode") summerMode: Boolean): PoolModeResponse

    @GET("/pool/getLatestTemp")
    suspend fun getLatestTemp(): LatestTempResponse

    @GET("/pool/getTempsRange")
    suspend fun getReadings(
        @Query("start") start: String,
        @Query("end") end: String
    ): ReadingsResponse

    @GET("/pool/getDashboard")
    suspend fun getDashboard(): PoolDashboardResponse
}
