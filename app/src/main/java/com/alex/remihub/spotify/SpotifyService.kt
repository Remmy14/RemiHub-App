package com.alex.remihub.spotify

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

data class SpotifyTrack(
    val id: Int?,
    val spotifyTrackId: String,
    val spotifyUri: String,
    val trackName: String,
    val artists: String,
    val albumName: String,
    val albumId: String,
    val releaseDate: String = "",
    val releaseYear: Int? = null,
    val durationMs: Int?,
    val explicit: Boolean?,
    val popularity: Int?,
    val previewUrl: String,
    val artworkUrl: String,
    val spotifyUrl: String,
    val normalizedTitleArtistKey: String
)

data class SpotifyPlaylistTrack(
    val playlistRole: String,
    val position: Int?,
    val addedAt: String?,
    val track: SpotifyTrack
)

data class SpotifyReviewQueueResponse(
    val success: Boolean,
    val tracks: List<SpotifyPlaylistTrack>,
    val count: Int
)

data class SpotifySummaryResponse(
    val success: Boolean,
    val goodSongOptionsCount: Int,
    val goodSongsCount: Int,
    val thumbsUpCount: Int,
    val thumbsDownCount: Int
)

data class SpotifyVoteRequest(
    val spotifyTrackId: String? = null,
    val spotifyUri: String? = null,
    val note: String = ""
)

data class SpotifyVoteResponse(
    val success: Boolean,
    val decision: String,
    val track: SpotifyTrack?,
    val addedToGoodSongs: Boolean,
    val removedFromGoodSongOptions: Boolean,
    val errors: List<String>
)

data class SpotifyCurrentVoteRequest(
    val note: String = "",
    val skipAfterReview: Boolean = true
)

data class SpotifyCurrentVoteResponse(
    val success: Boolean,
    val decision: String,
    val track: SpotifyTrack?,
    val addedToGoodSongs: Boolean,
    val removedFromGoodSongOptions: Boolean,
    val skippedAfterReview: Boolean,
    val errors: List<String>
)

data class SpotifyDevice(
    val id: String,
    val name: String,
    val type: String,
    val isActive: Boolean,
    val isRestricted: Boolean,
    val volumePercent: Int?
)

data class SpotifyPlayerResponse(
    val success: Boolean,
    val isPlaying: Boolean,
    val progressMs: Int?,
    val device: SpotifyDevice?,
    val track: SpotifyTrack?,
    val contextUri: String,
    val currentlyPlayingType: String,
    val hasActiveDevice: Boolean,
    val message: String,
    val errors: List<String>
)

data class SpotifyDevicesResponse(
    val success: Boolean,
    val devices: List<SpotifyDevice>,
    val count: Int,
    val activeDeviceId: String?,
    val errors: List<String>
)

data class SpotifyPlayerCommandRequest(
    val deviceId: String? = null,
    val position: Int? = null,
    val spotifyUri: String? = null,
    val contextUri: String? = null,
    val positionMs: Int? = null,
    val play: Boolean? = null
)

data class SpotifyPlayerActionResponse(
    val success: Boolean,
    val action: String,
    val player: SpotifyPlayerResponse?,
    val message: String,
    val errors: List<String>
)

data class SpotifySyncPlaylistResult(
    val role: String,
    val spotifyPlaylistId: String,
    val name: String,
    val totalFetched: Int,
    val totalStored: Int,
    val snapshotId: String?
)

data class SpotifySyncResponse(
    val success: Boolean,
    val playlists: List<SpotifySyncPlaylistResult>,
    val errors: List<String>
)

data class SpotifySearchRequest(
    val trackName: String,
    val artists: String = "",
    val market: String = "US",
    val minScore: Double = 0.78
)

data class SpotifySearchResult(
    val success: Boolean,
    val resolved: Boolean,
    val score: Double,
    val reason: String,
    val track: SpotifyTrack?
)

interface RemiHubSpotifyService {
    @GET("/spotify/player")
    suspend fun getPlayer(): SpotifyPlayerResponse

    @GET("/spotify/player/devices")
    suspend fun getDevices(): SpotifyDevicesResponse

    @POST("/spotify/player/play-good-song-options")
    suspend fun playGoodSongOptions(
        @Body request: SpotifyPlayerCommandRequest = SpotifyPlayerCommandRequest()
    ): SpotifyPlayerActionResponse

    @POST("/spotify/player/play-track")
    suspend fun playTrack(
        @Body request: SpotifyPlayerCommandRequest
    ): SpotifyPlayerActionResponse

    @POST("/spotify/player/resume")
    suspend fun resume(
        @Body request: SpotifyPlayerCommandRequest = SpotifyPlayerCommandRequest()
    ): SpotifyPlayerActionResponse

    @POST("/spotify/player/pause")
    suspend fun pause(
        @Body request: SpotifyPlayerCommandRequest = SpotifyPlayerCommandRequest()
    ): SpotifyPlayerActionResponse

    @POST("/spotify/player/next")
    suspend fun next(
        @Body request: SpotifyPlayerCommandRequest = SpotifyPlayerCommandRequest()
    ): SpotifyPlayerActionResponse

    @POST("/spotify/player/previous")
    suspend fun previous(
        @Body request: SpotifyPlayerCommandRequest = SpotifyPlayerCommandRequest()
    ): SpotifyPlayerActionResponse

    @POST("/spotify/player/transfer")
    suspend fun transfer(
        @Body request: SpotifyPlayerCommandRequest
    ): SpotifyPlayerActionResponse

    @GET("/spotify/summary")
    suspend fun getSummary(): SpotifySummaryResponse

    @GET("/spotify/review-queue")
    suspend fun getReviewQueue(
        @Query("limit") limit: Int = 100
    ): SpotifyReviewQueueResponse

    @POST("/spotify/sync")
    suspend fun sync(): SpotifySyncResponse

    @POST("/spotify/thumbs-up")
    suspend fun thumbsUp(
        @Body request: SpotifyVoteRequest
    ): SpotifyVoteResponse

    @POST("/spotify/thumbs-down")
    suspend fun thumbsDown(
        @Body request: SpotifyVoteRequest
    ): SpotifyVoteResponse

    @POST("/spotify/current/thumbs-up")
    suspend fun thumbsUpCurrent(
        @Body request: SpotifyCurrentVoteRequest = SpotifyCurrentVoteRequest()
    ): SpotifyCurrentVoteResponse

    @POST("/spotify/current/thumbs-down")
    suspend fun thumbsDownCurrent(
        @Body request: SpotifyCurrentVoteRequest = SpotifyCurrentVoteRequest()
    ): SpotifyCurrentVoteResponse

    @POST("/spotify/search")
    suspend fun search(
        @Body request: SpotifySearchRequest
    ): SpotifySearchResult
}