package com.alex.remihub.plex

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlexDownloadSubmissionTest {
    @Test
    fun oneLinkIsSubmittedInOneRequest() = runBlocking {
        val service = RecordingPlexServerService()
        val url = "https://example.test/one"

        val success = submitPlexDownload(service, url, "Example", "Movies")

        assertTrue(success)
        assertEquals(1, service.submittedRequests.size)
        assertEquals(url, service.submittedRequests.single().url)
    }

    @Test
    fun multipleNewlineSeparatedLinksAreSubmittedAsOnePayload() = runBlocking {
        val service = RecordingPlexServerService()
        val url = "https://example.test/one\nhttps://example.test/two"

        val success = submitPlexDownload(service, url, "Example", "Movies")

        assertTrue(success)
        assertEquals(1, service.submittedRequests.size)
        assertEquals(url, service.submittedRequests.single().url)
    }

    @Test
    fun blankLinesBetweenLinksArePreservedUntilSubmission() = runBlocking {
        val service = RecordingPlexServerService()
        val url = "https://example.test/one\n\n   \nhttps://example.test/two"

        val success = submitPlexDownload(service, url, "Example", "Movies")

        assertTrue(success)
        assertEquals(1, service.submittedRequests.size)
        assertEquals(url, service.submittedRequests.single().url)
    }

    @Test
    fun leadingAndTrailingWhitespaceIsSubmittedUnchanged() = runBlocking {
        val service = RecordingPlexServerService()
        val url = "  \n https://example.test/one \nhttps://example.test/two\t\n  "

        val success = submitPlexDownload(service, url, "Example", "Movies")

        assertTrue(success)
        assertEquals(1, service.submittedRequests.size)
        assertEquals(url, service.submittedRequests.single().url)
    }

    @Test
    fun emptyInputIsRejectedWithoutSubmitting() = runBlocking {
        val service = RecordingPlexServerService()

        val success = submitPlexDownload(service, "", "Example", "Movies")

        assertFalse(success)
        assertEquals(emptyList<PlexDownloadRequest>(), service.submittedRequests)
    }

    @Test
    fun whitespaceOnlyInputIsRejectedWithoutSubmitting() = runBlocking {
        val service = RecordingPlexServerService()

        val success = submitPlexDownload(service, " \n\t \n ", "Example", "Movies")

        assertFalse(success)
        assertEquals(emptyList<PlexDownloadRequest>(), service.submittedRequests)
    }

    @Test
    fun submitValidationAllowsMultipleNonblankLines() {
        assertTrue(
            canSubmitPlexDownload(
                "https://example.test/one\n\nhttps://example.test/two",
                "Example"
            )
        )
    }

    private class RecordingPlexServerService : PlexServerService {
        val submittedRequests = mutableListOf<PlexDownloadRequest>()

        override suspend fun sendDownloadToBackend(request: PlexDownloadRequest): ApiResponse {
            submittedRequests += request
            return ApiResponse(success = true, message = "ok")
        }

        override suspend fun getRecentPlexRequests(): RecentDownloadResponse {
            return RecentDownloadResponse(success = true, data = emptyList())
        }
    }
}
