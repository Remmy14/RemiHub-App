package com.alex.remihub.plex

import com.google.gson.JsonParser
import java.io.IOException
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException

internal const val PLEX_POLL_MS = 30_000L
internal const val PLEX_SUMMARY_POLL_MS = 5_000L
internal val PLEX_LIBRARIES = listOf("Movies", "TV", "Concerts")
internal val PLEX_HISTORY_WINDOWS = linkedMapOf(
    "1" to "Last hour", "2" to "Last 2 hours", "6" to "Last 6 hours",
    "12" to "Last 12 hours", "24" to "Last 24 hours", "all" to "All history", "none" to "Hide completed"
)
internal fun completedWindowOrDefault(value: String?): String = value?.takeIf { it in PLEX_HISTORY_WINDOWS } ?: "12"

internal fun canSubmitPlexDownload(urls: String, name: String, library: String): Boolean =
    name.trim().isNotEmpty() && name.trim().length <= 250 &&
        urls.trim().isNotEmpty() && urls.trim().length <= 200_000 && library in PLEX_LIBRARIES

internal suspend fun submitPlexDownload(
    service: PlexServerService, urls: String, name: String, library: String, archivePassword: String = ""
): PlexSubmissionResult? {
    if (!canSubmitPlexDownload(urls, name, library)) return null
    return service.submit(PlexSubmissionRequest(name.trim(), urls.trim(), library, archivePassword.ifEmpty { null }))
}

internal fun displayState(item: PlexSubmission): String {
    if (item.completed_at != null) return "completed"
    if (item.outcome != "succeeded") return "attention_required"
    val phase = item.processing?.phase
    if (phase == "error") return "processing_error"
    if (item.processing?.stale == true && phase in setOf("processing", "finalizing")) return "processing_stale"
    if (phase == "processing" || phase == "finalizing") return phase
    val live = item.live?.state ?: item.state
    return if (live == "awaiting_worker") "awaiting_processing" else live
}

internal fun plexStatusLabel(state: String): String = when (state) {
    "active" -> "Active"
    "checking" -> "Loading details"
    "discovering" -> "Discovering links"
    "downloading" -> "Downloading"
    "extraction_active" -> "Extraction in progress"
    "awaiting_extraction" -> "Awaiting extraction"
    "awaiting_worker" -> "Awaiting media processor"
    "awaiting_processing" -> "Awaiting media processor"
    "processing" -> "Processing media"
    "finalizing" -> "Finalizing"
    "processing_error" -> "Processing error"
    "processing_stale" -> "Processing status unconfirmed"
    "evidence_unavailable" -> "JD2 status unavailable"
    "detail_unavailable" -> "Details unavailable"
    "attention_required" -> "Attention required"
    "completed" -> "Completed"
    else -> "Status unavailable"
}

internal fun classifyActive(items: List<PlexSubmission>): Triple<List<PlexSubmission>, List<PlexSubmission>, List<PlexSubmission>> =
    Triple(
        items.filter { displayState(it) !in setOf("awaiting_processing", "processing", "finalizing", "processing_stale", "evidence_unavailable", "processing_error") },
        items.filter { displayState(it) in setOf("awaiting_processing", "processing", "finalizing", "processing_stale") },
        items.filter { displayState(it) in setOf("evidence_unavailable", "processing_error") }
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
