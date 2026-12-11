package com.alex.remihub.plex

import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.POST

class PlexMonitorTest {
    @Test fun retrofitUsesV2Routes() {
        val methods = PlexServerService::class.java.methods
        assertEquals("plex/v2/submissions", methods.first { it.name == "submit" }.getAnnotation(POST::class.java).value)
        assertEquals("plex/v2/submissions", methods.first { it.name == "submissions" }.getAnnotation(GET::class.java).value)
        assertEquals("plex/v2/placements", methods.first { it.name == "placements" }.getAnnotation(GET::class.java).value)
        assertEquals("plex/v2/history", methods.first { it.name == "history" }.getAnnotation(GET::class.java).value)
    }

    @Test fun multiLineSubmissionUsesOneV2RequestAndConcertsLibrary() = runBlocking {
        val service = RecordingService()
        val result = submitPlexDownload(service, "  https://example.test/one\nhttps://example.test/two  ", "  Concert  ", "Concerts")
        assertEquals("succeeded", result?.outcome)
        assertEquals(1, service.requests.size)
        assertEquals("https://example.test/one\nhttps://example.test/two", service.requests.single().urls)
        assertEquals("Concert", service.requests.single().name)
        assertEquals("Concerts", service.requests.single().library)
    }

    @Test fun invalidValuesNeverReachTheService() = runBlocking {
        val service = RecordingService()
        assertNull(submitPlexDownload(service, " \n ", "Title", "Movies"))
        assertNull(submitPlexDownload(service, "link", " ", "TV"))
        assertNull(submitPlexDownload(service, "link", "Title", "Other"))
        assertFalse(canSubmitPlexDownload("link", "x".repeat(251), "Movies"))
        assertFalse(canSubmitPlexDownload("x".repeat(200_001), "Title", "Movies"))
        assertEquals(0, service.requests.size)
        assertTrue(PLEX_LIBRARIES.containsAll(listOf("Movies", "TV", "Concerts")))
    }

    @Test fun outcomesRequireExplicitCheckWhenUncertain() {
        assertFalse(requiresRetryCheck("succeeded"))
        assertFalse(requiresRetryCheck("failed"))
        assertTrue(requiresRetryCheck("unknown"))
        assertTrue(requiresRetryCheck("not_attempted"))
        assertTrue(submissionMessage(PlexSubmissionResult("id", null, "unknown", null)).contains("before retrying"))
    }

    @Test fun backendStatesDriveDashboardGroups() {
        val active = listOf(
            submission("one", "downloading"), submission("two", "awaiting_worker"),
            submission("three", "evidence_unavailable")
        )
        val (downloads, processing, unavailable) = classifyActive(active)
        assertEquals(listOf("one"), downloads.map { it.id })
        assertEquals(listOf("two"), processing.map { it.id })
        assertEquals(listOf("three"), unavailable.map { it.id })
        assertEquals("Awaiting extraction", plexStatusLabel("awaiting_extraction"))
        assertEquals("Completed", plexStatusLabel("completed"))
    }

    @Test fun v2LiveProjectionKeepsNullableProgressAndNestedPackages() {
        val json = """{
            "id":"submission-1","library":"TV","name":"Season","outcome":"succeeded",
            "job_id":"9","state":"downloading","contains_archives":true,
            "created_at":"2026-01-01T00:00:00Z","completed_at":null,"jd2_removed_at":null,
            "placed_files":1,"known_download_files":2,"expected_archive_media":3,
            "live":{"available":true,"state":"downloading","progress":{
              "total_files":2,"finished_files":1,"bytes_loaded":null,"bytes_total":null,
              "percent":null,"speed_bytes_per_second":0},
              "packages":[{"id":"package-1","name":"Season files","progress":{
                "total_files":1,"finished_files":1,"bytes_loaded":100,"bytes_total":100,
                "percent":100.0,"speed_bytes_per_second":0},"files":[{
                  "id":"file-1","name":"episode","bytes_loaded":100,"bytes_total":100,
                  "speed_bytes_per_second":0,"eta_seconds":0,"finished":true,
                  "enabled":true,"extraction_successful":false}]}]}}
        """.trimIndent()
        val item = Gson().fromJson(json, PlexSubmission::class.java)
        assertNull(item.live?.progress?.percent)
        assertEquals(1, item.live?.packages?.size)
        assertEquals("package-1", item.live?.packages?.single()?.id)
        assertEquals(1, item.placed_files)
        assertEquals(3, item.expected_archive_media)
    }

    @Test fun serviceErrorsKeepPermissionsAndUnavailableStatesDistinct() {
        fun error(code: Int) = HttpException(Response.error<Any>(code, "{}".toResponseBody()))
        assertTrue(plexError(error(503)).contains("unavailable"))
        assertTrue(plexError(error(403)).contains("does not have Plex access"))
        assertTrue(plexError(error(401)).contains("Sign in again"))
        assertTrue(plexError(error(422)).contains("Check the submission values"))
        assertFalse(requiresRetryCheck(error(503)))
        assertTrue(requiresRetryCheck(error(500)))
    }

    private fun submission(id: String, state: String) = PlexSubmission(
        id, "Movies", id, "succeeded", null, state, false, "2026-01-01T00:00:00Z",
        null, null, 0, 0, null, null
    )

    private class RecordingService : PlexServerService {
        val requests = mutableListOf<PlexSubmissionRequest>()
        override suspend fun submit(request: PlexSubmissionRequest): PlexSubmissionResult {
            requests += request
            return PlexSubmissionResult("id", "42", "succeeded", "Accepted")
        }
        override suspend fun submissions(state: String, limit: Int, offset: Int, includeLive: Boolean, completedWindow: String): PlexPage<PlexSubmission> = PlexPage(emptyList(), limit, offset, false)
        override suspend fun detail(id: String): PlexDetailResponse = error("unused")
        override suspend fun placements(limit: Int, offset: Int, submissionId: String?): PlexPage<PlexPlacement> = PlexPage(emptyList(), limit, offset, false)
        override suspend fun history(limit: Int, offset: Int): PlexPage<PlexHistory> = PlexPage(emptyList(), limit, offset, false)
    }
}
