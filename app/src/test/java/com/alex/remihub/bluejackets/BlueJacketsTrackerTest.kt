package com.alex.remihub.bluejackets

import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class BlueJacketsTrackerTest {
    private val gson = Gson()

    @Test
    fun backendSummaryKeepsPendingSeparateAndMissingShotsUnavailable() {
        val json = """{
          "success":true,"data":{"season":null,"games_attended":2,"pending_attended_games":1,
          "wins":1,"regulation_losses":0,"ot_shootout_losses":1,"win_percentage":50.0,
          "goals_for":5,"goals_against":6,"goal_differential":-1,
          "shots_for":null,"shots_against":null,
          "averages":{"goals_for":2.5,"goals_against":3.0,"shots_for":null,"shots_against":null},
          "available_game_counts":{"goals_for":2,"goals_against":2,"shots_for":1,"shots_against":1},
          "by_opponent":{},
          "regular_season":{"games_attended":1,"pending_attended_games":1,"wins":1,
            "regulation_losses":0,"ot_shootout_losses":0,"win_percentage":100.0,
            "goals_for":3,"goals_against":2,"goal_differential":1,"shots_for":null,"shots_against":null,
            "averages":{"goals_for":3.0,"goals_against":2.0,"shots_for":null,"shots_against":null},
            "available_game_counts":{"goals_for":1,"goals_against":1,"shots_for":0,"shots_against":0}},
          "playoffs":{"games_attended":1,"pending_attended_games":0,"wins":0,
            "regulation_losses":0,"ot_shootout_losses":1,"win_percentage":0.0,
            "goals_for":2,"goals_against":4,"goal_differential":-2,"shots_for":null,"shots_against":null,
            "averages":{"goals_for":2.0,"goals_against":4.0,"shots_for":null,"shots_against":null},
            "available_game_counts":{"goals_for":1,"goals_against":1,"shots_for":1,"shots_against":1}}
          }}""".trimIndent()
        val data = gson.fromJson(json, JacketsResponse::class.java).data
        val summary = gson.fromJson(gson.toJson(data), JacketsSummary::class.java)

        assertEquals(3, summary.combined.totalAttended)
        assertEquals(2, summary.combined.gamesAttended)
        assertEquals(1, summary.combined.pendingAttendedGames)
        assertNull(summary.combined.shotsFor)
        assertNull(summary.combined.averages.shotsFor)
        assertEquals(2, summary.totalsFor(JacketsView.Regular).totalAttended)
        assertEquals(1, summary.totalsFor(JacketsView.Playoffs).otShootoutLosses)
    }

    @Test
    fun seasonAndGameFiltersSupportPlayoffsAndEightyFourGameSeasons() {
        val clock = Clock.fixed(Instant.parse("2026-11-03T12:00:00Z"), ZoneOffset.UTC)
        assertEquals(2026, currentSeasonStartYear(clock))
        assertEquals(20262027, seasonId(2026))
        assertEquals("2021–22", seasonLabel(20212022))
        val regular = game(1, 2, "2026-10-10", "NYR")
        val playoff = game(2, 3, "2027-04-20", "NYR").copy(attendanceStatus = "attended")
        val games = List(84) { regular.copy(id = it.toLong() + 10) } + playoff

        assertEquals(84, filterGames(games, JacketsView.Regular, "", "", "", null).size)
        assertEquals(listOf(playoff), filterGames(games, JacketsView.Playoffs, "NYR", "2027-04-01", "2027-04-30", "attended"))
        assertTrue(filterGames(games, JacketsView.Playoffs, "", "", "", "going").isEmpty())
    }

    @Test
    fun savedAttendanceSurvivesStatisticsReloadFailure() {
        val source = FakeSource()
        val vm = BlueJacketsViewModel(source, CoroutineScope(Dispatchers.Unconfined), 2021)
        val original = vm.uiState.value.games.single()

        source.failGames = true
        vm.setAttendance(original, "attended")

        assertEquals("attended", vm.uiState.value.games.single().attendanceStatus)
        assertFalse(vm.uiState.value.games.single().statsAvailable)
        assertTrue(vm.uiState.value.scheduleError != null)
        assertEquals(1, source.attendanceChanges)
        source.failGames = false
        vm.refresh()
        assertEquals("attended", vm.uiState.value.games.single().attendanceStatus)
        vm.removeAttendance(vm.uiState.value.games.single())
        assertNull(vm.uiState.value.games.single().attendanceStatus)
    }

    private fun game(id: Long, type: Int, date: String, opponent: String) = JacketsGame(
        id, 20262027, type, date, null, opponent, true, "FUT", null, null, false
    )

    private class FakeSource : BlueJacketsDataSource {
        private var status: String? = null
        var failGames = false
        var attendanceChanges = 0

        override suspend fun games(season: Int): List<JacketsGame> {
            if (failGames) throw IllegalStateException("Schedule failed")
            return listOf(JacketsGame(99, season, 2, "2021-10-01", null, "NYR", true,
                "FUT", status, null, false))
        }

        override suspend fun summary(season: Int?): JacketsSummary {
            val averages = JacketsAverages(null, null, null, null)
            val counts = JacketsAvailableGameCounts(0, 0, 0, 0)
            val totals = JacketsTotals(0, if (status == "attended") 1 else 0, 0, 0, 0,
                null, null, null, null, null, null, averages, counts)
            return JacketsSummary(season, totals.gamesAttended, totals.pendingAttendedGames,
                0, 0, 0, null, null, null, null, null, null,
                averages, counts, emptyMap(), totals, totals)
        }

        override suspend fun setAttendance(gameId: Long, status: String) {
            this.status = status
            attendanceChanges++
        }
        override suspend fun removeAttendance(gameId: Long) { status = null }
        override suspend fun gameStats(gameId: Long): JacketsGameStats =
            JacketsGameStats(gameId, "pending", null, null, null, null, null, null, null, 0, null)
        override suspend fun refreshGameStats(gameId: Long): JacketsGameStats = gameStats(gameId)
        override fun userMessage(error: Throwable): String = error.message ?: "Error"
    }
}
