package com.alex.remihub.speedtest

import retrofit2.http.GET
import retrofit2.http.Query

data class SpeedTestReading(
    val id: Int,
    val recorded_at: String,
    val ping_ms: Double,
    val download_mbps: Double,
    val upload_mbps: Double,
    val server_name: String?,
    val server_sponsor: String?,
    val server_id: String?,
    val server_distance_km: Double?,
    val client_ip: String?,
    val client_isp: String?,
    val raw_timestamp: String?
)

data class LatestSpeedTestResponse(
    val success: Boolean,
    val data: SpeedTestReading
)

data class SpeedTestReadingsResponse(
    val success: Boolean,
    val data: List<SpeedTestReading>
)

interface SpeedTestService {
    @GET("/speedtest/latest")
    suspend fun getLatestSpeedTest(): LatestSpeedTestResponse

    @GET("/speedtest/readings")
    suspend fun getReadings(
        @Query("start") start: String,
        @Query("end") end: String
    ): SpeedTestReadingsResponse
}