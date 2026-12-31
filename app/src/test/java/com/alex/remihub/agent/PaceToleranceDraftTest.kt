package com.alex.remihub.agent

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaceToleranceDraftTest {
    @Test fun delayedRereadPreservesAnEditAndShowsNewConfirmedValueSeparately() = runBlocking {
        val response = CompletableDeferred<PacePreferenceResponse>()
        val started = CompletableDeferred<Unit>()
        val service = object : PacePreferenceService {
            override suspend fun load(includePace: Boolean): PacePreferenceResponse {
                started.complete(Unit)
                return response.await()
            }
            override suspend fun save(request: PaceWriteRequest) = error("Unexpected write")
        }
        val source = ServerPacePreferenceSource(service, { null }, "account-a")
        val pending = async { source.refresh() }
        started.await()
        var draft = PaceToleranceDraft("2").edited("9")

        response.complete(PacePreferenceResponse(PacePreferenceData(7, true)))
        pending.await()
        draft = draft.confirmedRead(source.state.value.points)

        assertEquals("9", draft.text)
        assertTrue(draft.dirty)
        assertEquals(7, source.state.value.points)
        assertTrue(source.state.value.confirmed)
    }

    @Test fun untouchedFieldFollowsTheConfirmedReread() = runBlocking {
        val response = CompletableDeferred<PacePreferenceResponse>()
        val started = CompletableDeferred<Unit>()
        val service = object : PacePreferenceService {
            override suspend fun load(includePace: Boolean): PacePreferenceResponse {
                started.complete(Unit)
                return response.await()
            }
            override suspend fun save(request: PaceWriteRequest) = error("Unexpected write")
        }
        val source = ServerPacePreferenceSource(service, { null }, "account-a")
        val pending = async { source.refresh() }
        started.await()
        response.complete(PacePreferenceResponse(PacePreferenceData(7, true)))
        pending.await()

        val draft = PaceToleranceDraft("2").confirmedRead(source.state.value.points)
        assertEquals("7", draft.text)
        assertFalse(draft.dirty)
    }

    @Test fun confirmedWriteUsesReturnedWinnerRatherThanSubmittedValue() = runBlocking {
        val service = object : PacePreferenceService {
            override suspend fun load(includePace: Boolean) =
                PacePreferenceResponse(PacePreferenceData(2, true))
            override suspend fun save(request: PaceWriteRequest): PacePreferenceResponse {
                assertEquals(4, request.points)
                return PacePreferenceResponse(PacePreferenceData(6, true))
            }
        }
        val source = ServerPacePreferenceSource(service, { null }, "account-a")
        source.refresh()
        var draft = PaceToleranceDraft("2").edited("4")
        val startedAtRevision = draft.revision

        val winner = requireNotNull(source.save(4))
        draft = draft.confirmedRead(source.state.value.points)
        draft = draft.confirmedWrite(winner, source.state.value, startedAtRevision)

        assertEquals(6, winner)
        assertEquals(6, source.state.value.points)
        assertEquals("6", draft.text)
        assertFalse(draft.dirty)
    }

    @Test fun typingAfterWriteStartsSurvivesItsLateResponse() = runBlocking {
        val response = CompletableDeferred<PacePreferenceResponse>()
        val started = CompletableDeferred<Unit>()
        val service = object : PacePreferenceService {
            override suspend fun load(includePace: Boolean) =
                PacePreferenceResponse(PacePreferenceData(2, true))
            override suspend fun save(request: PaceWriteRequest): PacePreferenceResponse {
                started.complete(Unit)
                return response.await()
            }
        }
        val source = ServerPacePreferenceSource(service, { null }, "account-a")
        source.refresh()
        var draft = PaceToleranceDraft("2").edited("4")
        val startedAtRevision = draft.revision
        val pending = async { source.save(4) }
        started.await()
        draft = draft.edited("8")

        response.complete(PacePreferenceResponse(PacePreferenceData(6, true)))
        val winner = requireNotNull(pending.await())
        draft = draft.confirmedRead(source.state.value.points)
        draft = draft.confirmedWrite(winner, source.state.value, startedAtRevision)

        assertEquals(6, source.state.value.points)
        assertEquals("8", draft.text)
        assertTrue(draft.dirty)
    }

    @Test fun newerConfirmedRereadWinsOverAnOlderWriteResponse() {
        val draft = PaceToleranceDraft("2").edited("4")
        val latest = PacePreferenceState(points = 8, confirmed = true, isSet = true)

        val reconciled = draft.confirmedWrite(6, latest, draft.revision)

        assertEquals("8", reconciled.text)
        assertFalse(reconciled.dirty)
    }
}
