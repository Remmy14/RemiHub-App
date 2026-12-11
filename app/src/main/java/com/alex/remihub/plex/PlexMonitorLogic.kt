package com.alex.remihub.plex

import com.google.gson.JsonParser
import java.io.IOException
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException

internal const val PLEX_POLL_MS = 30_000L
internal val PLEX_LIBRARIES = listOf("Movies", "TV", "Concerts")
internal val PLEX_HISTORY_WINDOWS = linkedMapOf(
    "1" to "Last hour", "2" to "Last 2 hours", "6" to "Last 6 hours",
    "12" to "Last 12 hours", "24" to "Last 24 hours", "all" to "All history", "none" to "Hide completed"
)

internal fun canSubmitPlexDownload(urls: String, name: String, library: String): Boolean =
    name.trim().isNotEmpty() && name.trim().length <= 250 &&
        urls.trim().isNotEmpty() && urls.trim().length <= 200_000 && library in PLEX_LIBRARIES

internal suspend fun submitPlexDownload(
    service: PlexServerService, urls: String, name: String, library: String
): PlexSubmissionResult? {
    if (!canSubmitPlexDownload(urls, name, library)) return null
    return service.submit(PlexSubmissionRequest(name.trim(), urls.trim(), library))
}

internal fun displayState(item: PlexSubmission): String =
    if (item.state == "active") item.live?.state ?: item.state else item.state

internal fun plexStatusLabel(state: String): String = when (state) {
    "active" -> "Active"
    "discovering" -> "Discovering links"
    "downloading" -> "Downloading"
    "extraction_active" -> "Extraction in progress"
    "awaiting_extraction" -> "Awaiting extraction"
    "awaiting_worker" -> "Awaiting media processor"
    "evidence_unavailable" -> "JD2 status unavailable"
    "attention_required" -> "Attention required"
    "completed" -> "Completed"
    else -> "Status unavailable"
}

internal fun classifyActive(items: List<PlexSubmission>): Triple<List<PlexSubmission>, List<PlexSubmission>, List<PlexSubmission>> =
    Triple(
        items.filter { it.state != "awaiting_worker" && it.state != "evidence_unavailable" },
        items.filter { it.state == "awaiting_worker" },
        items.filter { it.state == "evidence_unavailable" }
    )

internal fun submissionMessage(result: PlexSubmissionResult): String = when (result.outcome) {
    "succeeded" -> "Submission ${result.id} accepted by JDownloader."
    "failed" -> "Submission ${result.id} was not accepted. Check Attention required."
    "unknown" -> "Submission ${result.id} outcome is unknown. Check the monitor and JD2 before retrying."
    "not_attempted" -> "Submission ${result.id} was not sent to JD2. Check the monitor before retrying."
    else -> "Submission ${result.id} returned an unrecognized outcome. Check the monitor before retrying."
}

internal fun requiresRetryCheck(outcome: String): Boolean = outcome != "succeeded" && outcome != "failed"
internal fun requiresRetryCheck(error: Throwable): Boolean =
    error !is HttpException || error.code() !in setOf(400, 401, 403, 422, 503)

internal fun plexError(error: Throwable): String {
    if (error is CancellationException) throw error
    if (error is HttpException) {
        val detail = runCatching {
            error.response()?.errorBody()?.string()?.let { body ->
                val value = JsonParser.parseString(body).asJsonObject.get("detail")
                if (value?.isJsonPrimitive == true && value.asJsonPrimitive.isString) value.asString else null
            }
        }.getOrNull()
        return when (error.code()) {
            401 -> "Session expired. Sign in again."
            403 -> "This account does not have Plex access."
            503 -> "Plex Monitor V2 is unavailable or submissions are paused. Try again later."
            400, 422 -> detail?.takeIf { it.isNotBlank() } ?: "Check the submission values."
            else -> "Plex request failed (${error.code()})."
        }
    }
    return if (error is IOException) "Unable to reach Plex Monitor. Check your connection." else "Plex request failed."
}
