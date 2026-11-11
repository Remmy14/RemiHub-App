package com.alex.remihub.bluejackets

import com.alex.remihub.common.RetrofitClient
import com.google.gson.Gson
import retrofit2.HttpException
import java.io.IOException

interface BlueJacketsDataSource {
    suspend fun games(season: Int): List<JacketsGame>
    suspend fun attendedGames(season: Int): List<JacketsGame> =
        games(season).filter { it.attendanceStatus == "attended" }
    suspend fun summary(season: Int? = null): JacketsSummary
    suspend fun setAttendance(gameId: Long, status: String)
    suspend fun removeAttendance(gameId: Long)
    suspend fun gameStats(gameId: Long): JacketsGameStats
    suspend fun refreshGameStats(gameId: Long): JacketsGameStats
    fun userMessage(error: Throwable): String
}

class BlueJacketsRepository(
    private val service: BlueJacketsService = RetrofitClient.blueJacketsService,
    private val gson: Gson = Gson()
) : BlueJacketsDataSource {
    override suspend fun games(season: Int): List<JacketsGame> = service.games(season).data

    override suspend fun attendedGames(season: Int): List<JacketsGame> =
        service.games(season, "attended").data

    override suspend fun summary(season: Int?): JacketsSummary = service.summary(season).data

    override suspend fun setAttendance(gameId: Long, status: String) {
        require(status == "going" || status == "attended")
        service.setAttendance(gameId, JacketsAttendanceRequest(status))
    }

    override suspend fun removeAttendance(gameId: Long) {
        // The endpoint returns 204 with no response body.
        service.removeAttendance(gameId)
    }

    override suspend fun gameStats(gameId: Long): JacketsGameStats = service.gameStats(gameId).data

    override suspend fun refreshGameStats(gameId: Long): JacketsGameStats =
        service.refreshGameStats(gameId).data

    override fun userMessage(error: Throwable): String = when (error) {
        is HttpException -> {
            val detail = runCatching {
                error.response()?.errorBody()?.string()?.let { body ->
                    gson.fromJson(body, JacketsError::class.java)?.detail
                }
            }.getOrNull()
            detail?.takeIf { it.isNotBlank() } ?: when (error.code()) {
                401 -> "Sign in again to use Blue Jackets."
                403 -> "This account cannot access Blue Jackets."
                404 -> "This game is not available for your attendance history."
                503 -> "NHL data is temporarily unavailable. Retry later."
                else -> "Blue Jackets request failed (${error.code()})."
            }
        }
        is IOException -> "Network unavailable. Check your connection and retry."
        else -> error.message?.takeIf { it.isNotBlank() } ?: "Unable to load Blue Jackets data."
    }
}

private data class JacketsError(val detail: String?)
