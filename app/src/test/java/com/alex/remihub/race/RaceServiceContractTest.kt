package com.alex.remihub.race

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import java.lang.reflect.Method

class RaceServiceContractTest {
    @Test
    fun poolServiceKeepsExistingEndpointsAndModels() {
        val createPool = PoolService::class.java.methodNamed("createPool")
        assertEquals("/race/createPool", createPool.getAnnotation(POST::class.java)?.value)
        assertNotNull(createPool.firstParameterAnnotation<Body>())

        val getPools = PoolService::class.java.methodNamed("getPools")
        assertEquals("/race/getPools", getPools.getAnnotation(GET::class.java)?.value)

        val request = CreatePoolRequest(name = "Indy", participantCount = 10)
        val response = CreatePoolResponse(success = true, id = 7, name = "Indy")
        val summary = PoolSummary(id = 7, name = "Indy", participantCount = 10)
        assertEquals("Indy", request.name)
        assertEquals(10, request.participantCount)
        assertEquals(7, response.id)
        assertEquals(10, summary.participantCount)
    }

    @Test
    fun draftServiceKeepsExistingEndpointsAndModels() {
        assertPostEndpoint("submitDraftOrder", "/race/submitDraftOrder")
        assertGetEndpoint("getDraftOrder", "/race/getDraftOrder")
        assertPostEndpoint("startDraftNow", "/race/startDraftNow")
        assertGetEndpoint("getDraftStatus", "/race/getDraftStatus")
        assertGetEndpoint("getStartingGridStatus", "/race/getStartingGridStatus")
        assertGetEndpoint("getPoolAssignments", "/race/getPoolAssignments")
        assertGetEndpoint("getRecentPicks", "/race/getRecentPicks")
        val recentPicks = DraftService::class.java.methodNamed("getRecentPicks")
        assertEquals("pool_id", recentPicks.parameterAnnotations[0].filterIsInstance<Query>().single().value)
        assertEquals("limit", recentPicks.parameterAnnotations[1].filterIsInstance<Query>().single().value)
        assertPostEndpoint("submitPick", "/race/submitPick")
        assertPostEndpoint("startRace", "/race/startRace")
        assertPostEndpoint("endRace", "/race/stopRace")
        assertPostEndpoint("resetStatus", "/race/resetStatus")

        val slot = DraftSlot(name = "Alex", position = 1)
        val status = DraftStatus(
            status = "DRAFT_ACTIVE",
            current_picker = "Alex",
            on_deck = listOf("Sam"),
            total_picks = 33
        )
        assertEquals(1, slot.position)
        assertEquals("Alex", status.current_picker)
        assertEquals(listOf("Sam"), status.on_deck)
    }

    @Test
    fun leaderboardServiceKeepsExistingEndpointAndModels() {
        val method = LeaderboardService::class.java.methodNamed("getLeaderboard")
        assertEquals("/race/getLeaderboard", method.getAnnotation(GET::class.java)?.value)
        assertEquals("pool_id", method.firstParameterAnnotation<Query>()?.value)

        val entry = LeaderboardEntry(
            name = "Alex",
            drivers = listOf(DriverStanding(name = "Driver", number = "3", position = 1)),
            average_position = 1.0f
        )
        val response = LeaderboardResponse(success = true, standings = listOf(entry), updatedAt = "now")
        assertEquals("Driver", response.standings?.single()?.drivers?.single()?.name)
    }

    @Test
    fun raceArchiveServiceKeepsExistingEndpointsAndModels() {
        val archives = RaceArchiveService::class.java.methodNamed("getArchives")
        assertEquals("/race/getArchives", archives.getAnnotation(GET::class.java)?.value)

        val entries = RaceArchiveService::class.java.methodNamed("getArchiveEntries")
        assertEquals("/race/getArchiveEntries", entries.getAnnotation(GET::class.java)?.value)
        assertEquals("archive_id", entries.firstParameterAnnotation<Query>()?.value)

        val archive = RaceArchiveSummary(
            id = 1,
            year = 2026,
            race_name = "Indianapolis 500",
            pool_id = 7,
            pool_name = "Indy",
            archived_at = null,
            notes = null
        )
        val entry = RaceArchiveEntry(
            participant_name = "Alex",
            car_number = "3",
            driver_name = "Driver",
            pick_number = 1,
            starting_position = 2,
            finishing_position = 1,
            final_status = "Running",
            laps_completed = 200
        )
        assertEquals(2026, RaceArchivesResponse(success = true, archives = listOf(archive)).archives.single().year)
        assertEquals(1, RaceArchiveEntriesResponse(success = true, entries = listOf(entry)).entries?.single()?.finishing_position)
    }

    private fun assertGetEndpoint(
        methodName: String,
        path: String,
    ) {
        val method = DraftService::class.java.methodNamed(methodName)
        assertEquals(path, method.getAnnotation(GET::class.java)?.value)
    }

    private fun assertPostEndpoint(
        methodName: String,
        path: String,
    ) {
        val method = DraftService::class.java.methodNamed(methodName)
        assertEquals(path, method.getAnnotation(POST::class.java)?.value)
    }

    private fun Class<*>.methodNamed(name: String): Method {
        return declaredMethods.single { it.name == name }
    }

    private inline fun <reified T : Annotation> Method.firstParameterAnnotation(): T? {
        return parameterAnnotations
            .asSequence()
            .flatMap { it.asSequence() }
            .filterIsInstance<T>()
            .firstOrNull()
    }
}
