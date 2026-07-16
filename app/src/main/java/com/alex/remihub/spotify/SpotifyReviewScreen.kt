package com.alex.remihub.spotify

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.alex.remihub.common.RetrofitClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

private const val PLAYER_REFRESH_MS = 2_000L

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun SpotifyReviewScreen() {
    val coroutineScope = rememberCoroutineScope()

    var player by remember { mutableStateOf<SpotifyPlayerResponse?>(null) }
    var summary by remember { mutableStateOf<SpotifySummaryResponse?>(null) }
    var deviceCount by remember { mutableStateOf<Int?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    suspend fun refreshPlayer(clearError: Boolean = false) {
        try {
            val response = RetrofitClient.spotifyService.getPlayer()
            player = response

            if (!response.success && response.errors.isNotEmpty()) {
                errorMessage = response.errors.joinToString("; ")
            } else if (clearError) {
                errorMessage = null
            }
        } catch (e: Exception) {
            errorMessage = "Failed to load Spotify player: ${e.localizedMessage}"
        }
    }

    suspend fun refreshSummary(clearError: Boolean = false) {
        try {
            summary = RetrofitClient.spotifyService.getSummary()

            if (clearError) {
                errorMessage = null
            }
        } catch (e: Exception) {
            errorMessage = "Failed to load Spotify summary: ${e.localizedMessage}"
        }
    }

    suspend fun refreshDevices() {
        try {
            deviceCount = RetrofitClient.spotifyService.getDevices().count
        } catch (_: Exception) {
            // Non-fatal. Player controls still work without the device count.
        }
    }

    suspend fun refreshAll(showSpinner: Boolean = false) {
        if (showSpinner) {
            isRefreshing = true
        }

        refreshPlayer(clearError = true)
        refreshSummary(clearError = true)
        refreshDevices()

        if (showSpinner) {
            isRefreshing = false
        }
    }

    fun runPlayerAction(
        action: String,
        call: suspend () -> SpotifyPlayerActionResponse
    ) {
        coroutineScope.launch {
            pendingAction = action
            errorMessage = null

            try {
                val response = call()

                if (response.success) {
                    player = response.player ?: player

                    delay(350)
                    refreshPlayer(clearError = true)
                } else {
                    errorMessage = response.errors.joinToString("; ").ifBlank {
                        response.message.ifBlank { "Spotify action failed." }
                    }
                }
            } catch (e: Exception) {
                errorMessage = "Spotify action failed: ${e.localizedMessage}"
            } finally {
                pendingAction = null
            }
        }
    }

    fun syncPlaylists() {
        coroutineScope.launch {
            pendingAction = "sync"
            errorMessage = null

            try {
                val response = RetrofitClient.spotifyService.sync()

                if (response.success) {
                    refreshSummary(clearError = true)
                    refreshPlayer(clearError = true)
                } else {
                    errorMessage = response.errors.joinToString("; ").ifBlank {
                        "Spotify playlist sync failed."
                    }
                }
            } catch (e: Exception) {
                errorMessage = "Spotify playlist sync failed: ${e.localizedMessage}"
            } finally {
                pendingAction = null
            }
        }
    }

    fun voteCurrent(decision: String) {
        coroutineScope.launch {
            pendingAction = decision
            errorMessage = null

            try {
                val request = SpotifyCurrentVoteRequest(
                    note = "RemiHub Android review",
                    skipAfterReview = decision == "thumbs_down"
                )

                val response = if (decision == "thumbs_up") {
                    RetrofitClient.spotifyService.thumbsUpCurrent(request)
                } else {
                    RetrofitClient.spotifyService.thumbsDownCurrent(request)
                }

                if (response.success) {
                    refreshSummary(clearError = true)

                    delay(650)
                    refreshPlayer(clearError = true)
                } else {
                    errorMessage = response.errors.joinToString("; ").ifBlank {
                        "Spotify vote failed."
                    }
                }
            } catch (e: Exception) {
                errorMessage = "Failed to save Spotify vote: ${e.localizedMessage}"
            } finally {
                pendingAction = null
            }
        }
    }

    LaunchedEffect(Unit) {
        refreshAll(showSpinner = true)
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            delay(PLAYER_REFRESH_MS)

            if (pendingAction == null && !isRefreshing) {
                refreshPlayer(clearError = false)
            }
        }
    }

    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = {
            coroutineScope.launch {
                refreshAll(showSpinner = true)
            }
        }
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pullRefresh(pullRefreshState)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text(
                text = "Spotify Review",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(16.dp))

            errorMessage?.let {
                MessageCard(text = it)
                Spacer(modifier = Modifier.height(12.dp))
            }

            NowPlayingCard(player = player)

            Spacer(modifier = Modifier.height(16.dp))

            PlaybackControls(
                player = player,
                isBusy = isRefreshing || pendingAction != null,
                pendingAction = pendingAction,
                onPlayPlaylist = {
                    runPlayerAction(
                        action = "play_good_song_options"
                    ) {
                        RetrofitClient.spotifyService.playGoodSongOptions(
                            SpotifyPlayerCommandRequest()
                        )
                    }
                },
                onPrevious = {
                    runPlayerAction(
                        action = "previous"
                    ) {
                        RetrofitClient.spotifyService.previous(
                            SpotifyPlayerCommandRequest()
                        )
                    }
                },
                onPauseResume = {
                    val shouldResume = player?.isPlaying != true

                    runPlayerAction(
                        action = if (shouldResume) "resume" else "pause"
                    ) {
                        if (shouldResume) {
                            RetrofitClient.spotifyService.resume(
                                SpotifyPlayerCommandRequest()
                            )
                        } else {
                            RetrofitClient.spotifyService.pause(
                                SpotifyPlayerCommandRequest()
                            )
                        }
                    }
                },
                onNext = {
                    runPlayerAction(
                        action = "next"
                    ) {
                        RetrofitClient.spotifyService.next(
                            SpotifyPlayerCommandRequest()
                        )
                    }
                },
                onThumbsUp = {
                    voteCurrent("thumbs_up")
                },
                onThumbsDown = {
                    voteCurrent("thumbs_down")
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            SpotifyStatusCard(
                player = player,
                summary = summary,
                deviceCount = deviceCount,
                pendingAction = pendingAction,
                onRefresh = {
                    coroutineScope.launch {
                        refreshAll(showSpinner = true)
                    }
                },
                onSync = {
                    syncPlaylists()
                }
            )

            Spacer(modifier = Modifier.height(32.dp))
        }

        PullRefreshIndicator(
            refreshing = isRefreshing,
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun NowPlayingCard(
    player: SpotifyPlayerResponse?
) {
    val track = player?.track

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (track?.artworkUrl?.isNotBlank() == true) {
                AsyncImage(
                    model = track.artworkUrl,
                    contentDescription = "Album artwork",
                    modifier = Modifier
                        .size(230.dp)
                        .clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(230.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (player?.hasActiveDevice == true) {
                            "No Artwork"
                        } else {
                            "No Active Player"
                        },
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = track?.trackName ?: "No track loaded",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (track?.artists?.isNotBlank() == true) {
                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = track.artists,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val albumLine = listOfNotNull(
                track?.albumName?.takeIf { it.isNotBlank() },
                track?.releaseYear?.toString()
            ).joinToString(" • ")

            if (albumLine.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = albumLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (track != null) {
                Spacer(modifier = Modifier.height(14.dp))

                TrackProgress(
                    progressMs = player?.progressMs,
                    durationMs = track.durationMs
                )
            }
        }
    }
}

@Composable
private fun TrackProgress(
    progressMs: Int?,
    durationMs: Int?
) {
    val progress = if (progressMs != null && durationMs != null && durationMs > 0) {
        (progressMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        LinearProgressIndicator(
            progress = progress,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(progressMs),
                style = MaterialTheme.typography.labelSmall
            )

            Text(
                text = formatDuration(durationMs),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun PlaybackControls(
    player: SpotifyPlayerResponse?,
    isBusy: Boolean,
    pendingAction: String?,
    onPlayPlaylist: () -> Unit,
    onPrevious: () -> Unit,
    onPauseResume: () -> Unit,
    onNext: () -> Unit,
    onThumbsUp: () -> Unit,
    onThumbsDown: () -> Unit
) {
    val controlsEnabled = player?.hasActiveDevice == true && !isBusy
    val canVote = player?.track != null && controlsEnabled
    val isPlaying = player?.isPlaying == true

    Button(
        onClick = onPlayPlaylist,
        enabled = controlsEnabled,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = if (pendingAction == "play_good_song_options") {
                "Starting..."
            } else {
                "Play Good Song Options"
            }
        )
    }

    Spacer(modifier = Modifier.height(12.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onPrevious,
            enabled = controlsEnabled,
            modifier = Modifier.weight(1f)
        ) {
            Text("Prev")
        }

        OutlinedButton(
            onClick = onPauseResume,
            enabled = controlsEnabled,
            modifier = Modifier.weight(1f)
        ) {
            Text(if (isPlaying) "Pause" else "Play")
        }

        OutlinedButton(
            onClick = onNext,
            enabled = controlsEnabled,
            modifier = Modifier.weight(1f)
        ) {
            Text("Next")
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = onThumbsDown,
            enabled = canVote,
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = if (pendingAction == "thumbs_down") {
                    "Saving..."
                } else {
                    "👎 Down"
                }
            )
        }

        Button(
            onClick = onThumbsUp,
            enabled = canVote,
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = if (pendingAction == "thumbs_up") {
                    "Saving..."
                } else {
                    "👍 Up"
                }
            )
        }
    }
}

@Composable
private fun SpotifyStatusCard(
    player: SpotifyPlayerResponse?,
    summary: SpotifySummaryResponse?,
    deviceCount: Int?,
    pendingAction: String?,
    onRefresh: () -> Unit,
    onSync: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Status",
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(statusText(player))

            player?.device?.let { device ->
                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = listOfNotNull(
                        device.type.takeIf { it.isNotBlank() },
                        device.volumePercent?.let { "Volume $it%" }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
            }

            if (deviceCount != null) {
                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "$deviceCount Spotify Connect devices available",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
            }

            summary?.let {
                Spacer(modifier = Modifier.height(12.dp))

                Text("Good Song Options: ${it.goodSongOptionsCount}")
                Text("Good Songs: ${it.goodSongsCount}")
                Text("Thumbs Up: ${it.thumbsUpCount}   Thumbs Down: ${it.thumbsDownCount}")
            }

            pendingAction?.let {
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = actionStatusLabel(it),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = pendingAction == null,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Refresh")
                }

                OutlinedButton(
                    onClick = onSync,
                    enabled = pendingAction == null,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Sync")
                }
            }
        }
    }
}

@Composable
private fun MessageCard(
    text: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(14.dp)
        )
    }
}

private fun statusText(
    player: SpotifyPlayerResponse?
): String = when {
    player == null -> {
        "Loading Spotify player..."
    }

    player.success && player.hasActiveDevice && player.isPlaying -> {
        "Playing on ${player.device?.name ?: "Spotify"}"
    }

    player.success && player.hasActiveDevice -> {
        "Paused on ${player.device?.name ?: "Spotify"}"
    }

    player.success -> {
        "No active Spotify device. Start Spotify somewhere, then refresh."
    }

    else -> {
        player.message.ifBlank { "Spotify player unavailable." }
    }
}

private fun actionStatusLabel(
    action: String
): String = when (action) {
    "play_good_song_options" -> "Starting Good Song Options..."
    "pause" -> "Pausing Spotify..."
    "resume" -> "Resuming Spotify..."
    "next" -> "Skipping to next track..."
    "previous" -> "Going to previous track..."
    "sync" -> "Syncing Spotify playlists..."
    "thumbs_up" -> "Saving thumbs up..."
    "thumbs_down" -> "Saving thumbs down and skipping..."
    else -> "Working..."
}

private fun formatDuration(
    milliseconds: Int?
): String {
    if (milliseconds == null || milliseconds <= 0) {
        return "0:00"
    }

    val totalSeconds = milliseconds / 1000
    return String.format(
        Locale.US,
        "%d:%02d",
        totalSeconds / 60,
        totalSeconds % 60
    )
}