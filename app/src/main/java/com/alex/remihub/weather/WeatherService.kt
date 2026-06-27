package com.alex.remihub.weather

import retrofit2.http.GET
import retrofit2.http.Query

data class WeatherReading(
    val timestamp: String,
    val tempF: Double?,
    val humidity: Double?,
    val windSpeedMph: Double?,
    val windGustMph: Double?,
    val maxDailyGustMph: Double?,
    val windDir: Int?,
    val uv: Double?,
    val solarRadiation: Double?,
    val hourlyRainIn: Double?,
    val dailyRainIn: Double?,
    val weeklyRainIn: Double?,
    val monthlyRainIn: Double?,
    val yearlyRainIn: Double?,
    val totalRainIn: Double?,
    val indoorTempF: Double?,
    val indoorHumidity: Double?,
    val baromRelIn: Double?,
    val baromAbsIn: Double?,
    val feelsLikeF: Double?,
    val dewPointF: Double?,
    val outdoorBatteryOk: Boolean?,
    val lastRainAt: String?
)

data class LatestWeatherResponse(
    val success: Boolean,
    val data: WeatherReading?
)

data class WeatherReadingsResponse(
    val success: Boolean,
    val data: List<WeatherReading>
)

interface WeatherService {
    @GET("/weather/getLatest")
    suspend fun getLatestWeather(): LatestWeatherResponse

    @GET("/weather/getReadingsRange")
    suspend fun getReadings(
        @Query("start") start: String,
        @Query("end") end: String
    ): WeatherReadingsResponse
}