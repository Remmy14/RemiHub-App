package com.alex.remihub.agent

import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PacePreferenceSourceTest {
    private class FakeService : PacePreferenceService {
        var server: PacePreferenceData = PacePreferenceData(2, false)
        var failRead = false
        var failSave = false
        var lastWrite: PaceWriteRequest? = null
        override suspend fun load(includePace: Boolean): PacePreferenceResponse {
            if (failRead) error("read unavailable")
            assertTrue(includePace)
            return PacePreferenceResponse(server)
        }
        override suspend fun save(request: PaceWriteRequest): PacePreferenceResponse {
            if (failSave) error("save unavailable")
            lastWrite = request
            if (request.importIfUnset != true || server.isSet != true)
                server = PacePreferenceData(request.points, true)
            return PacePreferenceResponse(server)
        }
    }

    @Test fun serverFirstImportReturnsWinnerAndSendsNoShortcuts() = runBlocking {
        val api = FakeService()
        val source = ServerPacePreferenceSource(api, { 4 }, "account-a")
        source.refresh()
        assertEquals(2, source.state.value.points)
        assertFalse(source.state.value.isSet)
        assertEquals(4, source.state.value.legacyCandidate)
        api.server = PacePreferenceData(7, true) // Another client saved after the read.
        assertEquals(7, requireNotNull(source.save(4, importIfUnset = true)))
        assertEquals(7, source.state.value.points)
        assertEquals(true, api.lastWrite?.importIfUnset)
        val json = Gson().toJson(api.lastWrite)
        assertTrue(json.contains("pace_tolerance_points"))
        assertTrue(json.contains("import_if_unset"))
        assertFalse(json.contains("shortcuts"))
        assertNull(source.save(4, importIfUnset = true)) // A later import is a local no-op.
    }

    @Test fun failedRereadAndSavePreserveConfirmedValue() = runBlocking {
        val api = FakeService().also { it.server = PacePreferenceData(6, true) }
        val source = ServerPacePreferenceSource(api, { 4 }, "account-a")
        source.refresh()
        api.failRead = true
        source.refresh()
        assertEquals(6, source.state.value.points)
        assertTrue(source.state.value.confirmed)
        assertFalse(source.state.value.paceReady)
        api.failRead = false
        source.refresh()
        assertTrue(source.state.value.paceReady)
        api.failSave = true
        assertNull(source.save(9))
        assertEquals(6, source.state.value.points)
        assertTrue(source.state.value.error != null)
    }

    @Test fun signedInSourcesDoNotShareStateOrUnownedLegacyAutomatically() = runBlocking {
        val firstApi = FakeService().also { it.server = PacePreferenceData(8, true) }
        val secondApi = FakeService()
        val first = ServerPacePreferenceSource(firstApi, { 5 }, "account-a")
        val second = ServerPacePreferenceSource(secondApi, { 5 }, "account-b")
        first.refresh(); second.refresh()
        assertEquals(8, first.state.value.points)
        assertEquals(2, second.state.value.points)
        assertEquals(5, second.state.value.legacyCandidate)
        assertNull(secondApi.lastWrite)
        assertFalse(second.state.value.isSet)
        second.save(3)
        assertEquals(3, second.state.value.points)
        assertEquals(8, first.state.value.points)
        assertNull(secondApi.lastWrite?.importIfUnset)
    }

    @Test fun invalidLegacyCandidateCannotBeImported() = runBlocking {
        val api = FakeService()
        val source = ServerPacePreferenceSource(api, { 101 }, "account-a")
        source.refresh()
        assertNull(source.state.value.legacyCandidate)
        assertNull(api.lastWrite)
    }
}
