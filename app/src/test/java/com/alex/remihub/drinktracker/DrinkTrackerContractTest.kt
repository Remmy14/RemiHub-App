package com.alex.remihub.drinktracker

import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy
import java.time.LocalDate
import java.time.ZoneId

class DrinkTrackerContractTest {
    @Test fun v2ModelsDecodeSnapshotsLinksAndSummary() {
        val gson = Gson()
        val consumption = gson.fromJson("""{"id":"c","drink_id":"d","consumed_at":"2026-12-10T20:00:00-05:00","quantity":"1.50","quantity_unit":"oz","notes":null,"drink_snapshot":{"name":"Beer","brand":null,"drink_type":null,"abv":"5.25","ingredients":[],"mixers":[],"notes":null},"reaction_state":"reaction","reaction_count":2}""", Consumption::class.java)
        val reaction = gson.fromJson("""{"id":"r","occurred_at":"2026-12-10T21:00:00-05:00","severity":7,"onset_at":null,"duration_minutes":20,"body_areas":["face"],"treatment":null,"notes":null,"symptom_ids":["s1","s2"],"consumption_ids":["c"]}""", Reaction::class.java)
        val summary = gson.fromJson("""{"start_date":"2026-12-01","end_date":"2026-12-10","drink_count":2,"drinking_days":1,"reaction_count":1,"drinks_with_reaction":1,"explicit_no_reaction_count":0,"not_recorded_count":1,"average_recorded_severity":7.0,"maximum_recorded_severity":7}""", TrackerSummary::class.java)
        assertEquals("5.25", consumption.drink_snapshot.abv)
        assertEquals(2, consumption.reaction_count)
        assertEquals(listOf("s1", "s2"), reaction.symptom_ids)
        assertEquals(listOf("c"), reaction.consumption_ids)
        assertEquals(1, summary.not_recorded_count)
    }

    @Test fun journalSortsByActualInstantAcrossOffsets() {
        val snapshot = DrinkSnapshot("Beer", null, null, null, emptyList(), emptyList(), null)
        val c = Consumption("c", "d", "2026-12-10T23:30:00-05:00", "1", "serving", null, snapshot, "not_recorded", 0)
        val r = Reaction("r", "2026-12-11T03:00:00Z", 3, null, null, emptyList(), null, null, emptyList(), emptyList())
        assertEquals(listOf("c", "r"), journalEntries(listOf(c), listOf(r)).map { it.id })
    }

    @Test fun bodyPreservesExplicitNullAndLocalOffset() {
        val body = trackerBody("notes" to null, "symptom_ids" to listOf("s"))
        assertTrue(body.has("notes"))
        assertTrue(body.get("notes").isJsonNull)
        assertEquals("2026-12-10T20:30:00-05:00", offsetTimestamp("2026-12-10T20:30", ZoneId.of("America/New_York")))
    }

    @Test fun repositoryPagesCatalogWithBackendOffsets() = runBlocking {
        val offsets = mutableListOf<Int>()
        val drink = Drink("d", "Beer", null, null, null, emptyList(), emptyList(), null, null)
        val api = Proxy.newProxyInstance(DrinkTrackerService::class.java.classLoader, arrayOf(DrinkTrackerService::class.java)) { _, method, args ->
            if (method.name == "drinks") {
                val offset = args!![2] as Int
                offsets += offset
                TrackerEnvelope(true, TrackerPage(if (offset == 0) listOf(drink) else listOf(drink.copy(id = "e")), 2, 100, offset))
            } else throw AssertionError(method.name)
        } as DrinkTrackerService
        assertEquals(listOf("d", "e"), DrinkTrackerRepository(api).drinks().map { it.id })
        assertEquals(listOf(0, 1), offsets)
    }

    @Test fun dateFilteringSendsLocalDatesAndZone() = runBlocking {
        val calls = mutableListOf<List<Any?>>()
        val api = Proxy.newProxyInstance(DrinkTrackerService::class.java.classLoader, arrayOf(DrinkTrackerService::class.java)) { _, method, args ->
            if (method.name == "consumptions") {
                calls += args!!.take(5)
                TrackerEnvelope(true, TrackerPage(emptyList<Consumption>(), 0, 100, 0))
            } else throw AssertionError(method.name)
        } as DrinkTrackerService
        DrinkTrackerRepository(api).consumptions(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-11"))
        assertEquals("2026-12-01", calls.single()[0])
        assertEquals("2026-12-11", calls.single()[1])
        assertEquals(ZoneId.systemDefault().id, calls.single()[2])
    }
}
