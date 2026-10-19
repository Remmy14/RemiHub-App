package com.alex.remihub.poolmonitor

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

class PoolModeRepositoryTest {
    @Test
    fun retrofitContractMatchesBackend() {
        val get = PoolMonitorService::class.java.getMethod("getMode", kotlin.coroutines.Continuation::class.java)
        val set = PoolMonitorService::class.java.getMethod(
            "setMode", java.lang.Boolean.TYPE, kotlin.coroutines.Continuation::class.java
        )
        assertEquals("/pool/getMode", get.getAnnotation(GET::class.java).value)
        assertEquals("/pool/setMode", set.getAnnotation(POST::class.java).value)
        assertEquals("summerMode", set.parameterAnnotations[0].filterIsInstance<Query>().single().value)
    }

    @Test
    fun readsWinterAndUsesServerReplyAfterSave() = runBlocking {
        val service = FakeService()
        val repository = PoolModeRepository(service)
        assertEquals(false, repository.getMode())
        assertEquals(true, repository.setMode(false))
        assertEquals(false, service.requestedMode)
    }

    @Test
    fun failedOrEmptyRepliesCannotBeDisplayedAsSummerOrWinter() {
        val service = FakeService()
        val repository = PoolModeRepository(service)
        service.readReply = PoolModeResponse(false, PoolModeData(true))
        assertThrows(IllegalStateException::class.java) { runBlocking { repository.getMode() } }
        service.readReply = PoolModeResponse(true, PoolModeData(null))
        assertThrows(IllegalStateException::class.java) { runBlocking { repository.getMode() } }
        service.saveReply = PoolModeResponse(false, PoolModeData(false))
        assertThrows(IllegalStateException::class.java) { runBlocking { repository.setMode(false) } }
    }

    private class FakeService : PoolMonitorService {
        var readReply = PoolModeResponse(true, PoolModeData(false))
        var saveReply = PoolModeResponse(true, PoolModeData(true))
        var requestedMode: Boolean? = null

        override suspend fun getMode() = readReply
        override suspend fun setMode(summerMode: Boolean): PoolModeResponse {
            requestedMode = summerMode
            return saveReply
        }
        override suspend fun getLatestTemp(): LatestTempResponse = error("unused")
        override suspend fun getReadings(start: String, end: String): ReadingsResponse = error("unused")
        override suspend fun getDashboard(): PoolDashboardResponse = error("unused")
    }
}
