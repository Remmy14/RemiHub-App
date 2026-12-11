package com.alex.remihub.race

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class RaceComparisonsTest {
    @Test fun optionalComparisonFieldsRemainBackwardCompatible() {
        val response = Gson().fromJson(
            """{"success":true,"standings":[{"name":"Alex","average_position":4.0,"drivers":[{"name":"One","number":"1","position":4}]}]}""",
            LeaderboardResponse::class.java
        )
        assertNull(response.race_status)
        assertNull(response.standings?.single()?.original_average_position)
        assertNull(response.standings?.single()?.drivers?.single()?.starting_position)
    }

    @Test fun movementRequiresBothPositions() {
        assertEquals("+4", positionMovement(7, 3))
        assertEquals("-2", positionMovement(3, 5))
        assertEquals("0", positionMovement(3, 3))
        assertNull(positionMovement(null, 3))
        assertNull(positionMovement(0, 3))
        assertNull(positionMovement(3, null))
    }

    @Test fun averagesRequireCompletedRaceAndValidBaseline() {
        assertNull(averageComparison("RACE_ACTIVE", 8.0, 5.0))
        assertNull(averageComparison("RACE_COMPLETED", null, 5.0))
        assertNull(averageComparison("RACE_COMPLETED", Double.NaN, 5.0))
        assertNull(averageComparison("RACE_COMPLETED", -1.0, 5.0))
        assertEquals(AverageComparison("8.00", "5.00", "3.00", "better"),
            averageComparison("RACE_COMPLETED", 8.0, 5.0))
        assertEquals("worse", averageComparison("RACE_COMPLETED", 5.0, 8.0)?.direction)
        assertEquals("equal", averageComparison("RACE_COMPLETED", 5.0, 5.0)?.direction)
    }

    @Test fun companionFiltersAndOrdersPicks() {
        val drivers = listOf(
            Driver("1", "One", 1, null, ""),
            Driver("2", "Two", 2, "Alex", "")
        )
        assertEquals(listOf("1"), savedAvailableDrivers(drivers, setOf("1", "2")).map { it.number })
        assertEquals("Draft setup pending", draftOverviewLabel(null))
        assertEquals("Draft setup pending", draftOverviewLabel(DraftStatus("NOT_INITIALIZED", "", emptyList(), 0)))
        val status = DraftStatus("PRE_RACE", "", emptyList(), 0, listOf("Alex", "Sam"))
        val assignments: PoolAssignments = mapOf("Alex" to listOf(AssignedDriver("2", "Two")), "Pat" to emptyList())
        assertEquals(listOf("Alex", "Sam", "Pat"), companionParticipants(status, assignments))
        val ready = DraftStatus("DRAFT_READY", "", emptyList(), 0)
        assertEquals("Draft ready", draftOverviewLabel(ready))
        val order = listOf(DraftSlot("Sam", 2), DraftSlot("Alex", 1))
        assertEquals(listOf("Alex", "Sam"), companionParticipants(ready, emptyMap(), order))
        assertEquals(listOf("Alex", "Sam", "Pat"), companionParticipants(ready, mapOf("Pat" to emptyList()), order))
        val picks = listOf(RecentPick("Sam", "Two", "2", 2), RecentPick("Alex", "One", "1", 1))
        assertEquals(listOf(1, 2), orderedRecentPicks(status, picks).map { it.pick_number })
        assertEquals(listOf(2, 1), orderedRecentPicks(status.copy(status = "DRAFT_ACTIVE"), picks).map { it.pick_number })
    }
}
