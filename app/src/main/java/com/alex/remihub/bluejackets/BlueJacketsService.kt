package com.alex.remihub.bluejackets

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface BlueJacketsService {
    @GET("blue-jackets/games")
    suspend fun games(
        @Query("season") season: Int,
        @Query("attendance") attendance: String? = null
    ): JacketsResponse<List<JacketsGame>>

    @PUT("blue-jackets/games/{game_id}/attendance")
    suspend fun setAttendance(
        @Path("game_id") gameId: Long,
        @Body request: JacketsAttendanceRequest
    ): JacketsResponse<JacketsAttendance>

    @DELETE("blue-jackets/games/{game_id}/attendance")
    suspend fun removeAttendance(@Path("game_id") gameId: Long)

    @GET("blue-jackets/games/{game_id}/stats")
    suspend fun gameStats(@Path("game_id") gameId: Long): JacketsResponse<JacketsGameStats>

    @POST("blue-jackets/games/{game_id}/stats/refresh")
    suspend fun refreshGameStats(@Path("game_id") gameId: Long): JacketsResponse<JacketsGameStats>

    @GET("blue-jackets/stats")
    suspend fun summary(@Query("season") season: Int? = null): JacketsResponse<JacketsSummary>
}
