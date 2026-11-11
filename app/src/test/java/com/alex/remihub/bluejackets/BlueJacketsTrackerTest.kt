package com.alex.remihub.bluejackets

import com.google.gson.Gson
import kotlinx.coroutines.CompletableDeferred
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

    @Test
    fun parsesCompetitionOpponentMapsWithoutInventingMissingMetrics() {
        val totals = """{"games_attended":1,"pending_attended_games":0,"wins":1,
            "regulation_losses":0,"ot_shootout_losses":0,"win_percentage":100.0,
            "goals_for":3,"goals_against":0,"goal_differential":3,
            "shots_for":null,"shots_against":null,
            "averages":{"goals_for":3.0,"goals_against":0.0,"shots_for":null,"shots_against":null},
            "available_game_counts":{"goals_for":1,"goals_against":1,"shots_for":0,"shots_against":0}}"""
        val json = """{"season":null,"games_attended":1,"pending_attended_games":0,"wins":1,
            "regulation_losses":0,"ot_shootout_losses":0,"win_percentage":100.0,
            "goals_for":3,"goals_against":0,"goal_differential":3,"shots_for":null,"shots_against":null,
            "averages":{"goals_for":3.0,"goals_against":0.0,"shots_for":null,"shots_against":null},
            "available_game_counts":{"goals_for":1,"goals_against":1,"shots_for":0,"shots_against":0},
            "by_opponent":{"DET":$totals},"by_opponent_regular_season":{"DET":$totals},
            "by_opponent_playoffs":{},"regular_season":$totals,"playoffs":$totals}"""
        val summary = gson.fromJson(json, JacketsSummary::class.java)

        assertEquals(1, summary.opponentsFor(JacketsView.Combined)["DET"]?.wins)
        assertEquals(100.0, summary.opponentsFor(JacketsView.Regular)["DET"]?.winPercentage)
        assertTrue(summary.opponentsFor(JacketsView.Playoffs).isEmpty())
        assertNull(summary.opponentsFor(JacketsView.Regular)["DET"]?.shotsFor)
        assertEquals(0, summary.opponentsFor(JacketsView.Regular)["DET"]?.goalsAgainst)
    }

    @Test
    fun opponentDrillDownUsesAttendedScheduleAndFetchesDetailsOnlyOnOpen() {
        val source = OpponentSource()
        val vm = BlueJacketsViewModel(source, CoroutineScope(Dispatchers.Unconfined), 2022)
        vm.openOpponent("DET")

        val overall = vm.uiState.value.opponentGames()
        assertEquals(listOf(11L, 21L), overall.map { it.id })
        assertEquals(listOf("2021-11-03", "2022-11-04"), overall.map { it.gameDate })
        assertEquals(listOf(false, true), overall.map { it.cbjHome })
        assertEquals(0, source.detailCalls)

        vm.selectView(JacketsView.Regular)
        assertEquals(listOf(11L), vm.uiState.value.opponentGames().map { it.id })
        vm.selectView(JacketsView.Playoffs)
        assertEquals(listOf(21L), vm.uiState.value.opponentGames().map { it.id })
        assertEquals(0, source.detailCalls)

        vm.openGame(vm.uiState.value.opponentGames().single())
        assertEquals(21L, vm.uiState.value.selectedGame?.id)
        assertEquals(1, source.detailCalls)
        assertEquals("2–3", gameScore(vm.uiState.value.selectedStats))
        vm.closeGame()
        vm.openGame(vm.uiState.value.opponentGames().single())
        assertEquals(1, source.detailCalls)
        assertEquals("2–3", gameScore(vm.uiState.value.selectedStats))
    }

    @Test
    fun incompleteGameStatisticsNeverDisplayAsFinalScore() {
        val complete = JacketsGameStats(1, "OFF", 0, 2, null, null, "L",
            "2026-11-11T10:00:00Z", null, 1, null)
        assertEquals("0–2", gameScore(complete))
        assertNull(gameScore(complete.copy(goalsAgainst = null)))
        assertNull(gameScore(complete.copy(fetchedAt = null)))
        assertNull(gameScore(complete.copy(result = null)))
    }

    @Test
    fun finalizedPartialStatisticsKeepAvailableShotsWithoutRepeatedFetches() {
        val source = OpponentSource().apply { missingFinalGoal = true }
        val vm = BlueJacketsViewModel(source, CoroutineScope(Dispatchers.Unconfined), 2022)
        val game = vm.uiState.value.games.single()

        vm.openGame(game)
        val partial = vm.uiState.value.selectedStats
        assertNull(gameScore(partial))
        assertNull(finalizedGameStats(partial)?.goalsFor)
        assertEquals(30, finalizedGameStats(partial)?.shotsFor)
        assertEquals(1, source.detailCalls)

        vm.closeGame()
        vm.openGame(game)
        vm.refresh()
        assertEquals(1, source.detailCalls)
        assertEquals(30, finalizedGameStats(vm.uiState.value.selectedStats)?.shotsFor)
    }

    @Test
    fun reopeningPendingAttendedGameRechecksDetailAndFindsFinalScore() {
        val source = OpponentSource().apply { finalAvailable = false }
        val vm = BlueJacketsViewModel(source, CoroutineScope(Dispatchers.Unconfined), 2022)
        val game = vm.uiState.value.games.single()

        vm.openGame(game)
        assertEquals(1, source.detailCalls)
        assertNull(gameScore(vm.uiState.value.selectedStats))
        vm.closeGame()

        source.finalAvailable = true
        vm.openGame(game)
        assertEquals(2, source.detailCalls)
        assertEquals("2–3", gameScore(vm.uiState.value.selectedStats))
        vm.closeGame()
        vm.openGame(game)
        assertEquals(2, source.detailCalls)
    }

    @Test
    fun refreshingOpenPendingRecapRechecksDetail() {
        val source = OpponentSource().apply { finalAvailable = false }
        val vm = BlueJacketsViewModel(source, CoroutineScope(Dispatchers.Unconfined), 2022)
        vm.openGame(vm.uiState.value.games.single())
        assertNull(gameScore(vm.uiState.value.selectedStats))

        source.finalAvailable = true
        vm.refresh()
        assertEquals(2, source.detailCalls)
        assertEquals("2–3", gameScore(vm.uiState.value.selectedStats))
    }

    @Test
    fun externalAttendanceChangeEvictsCachedScoreOnScheduleReload() {
        val source = OpponentSource()
        val vm = BlueJacketsViewModel(source, CoroutineScope(Dispatchers.Unconfined), 2022)
        vm.openGame(vm.uiState.value.games.single())
        assertEquals("2–3", gameScore(vm.uiState.value.selectedStats))
        assertEquals(1, source.detailCalls)

        source.currentStatus = "going"
        vm.refresh()
        assertEquals("going", vm.uiState.value.games.single().attendanceStatus)
        assertEquals("going", vm.uiState.value.selectedGame?.attendanceStatus)
        assertNull(vm.uiState.value.selectedStats)
        assertNull(vm.uiState.value.statsByGame[21L])

        vm.closeGame()
        vm.openGame(vm.uiState.value.games.single())
        assertNull(vm.uiState.value.selectedStats)
        assertEquals(1, source.detailCalls)
    }

    @Test
    fun dashboardRefreshRevalidatesHistoricalOpponentGamesAndEvictsRemovedScore() {
        val source = OpponentSource()
        val vm = BlueJacketsViewModel(source, CoroutineScope(Dispatchers.Unconfined), 2022)
        vm.openOpponent("DET")
        val historical = vm.uiState.value.opponentGames().first { it.id == 11L }
        vm.openGame(historical)
        assertEquals("2–3", gameScore(vm.uiState.value.statsByGame[11L]))
        vm.closeGame()
        vm.closeOpponent()
        assertEquals(1, source.historicalAttendanceQueries)

        source.historicalStatus = "going"
        vm.refresh()
        assertFalse(20212022 in vm.uiState.value.loadedAttendedSeasons)
        assertEquals(1, source.historicalAttendanceQueries)

        vm.openOpponent("DET")
        assertEquals(2, source.historicalAttendanceQueries)
        assertEquals(listOf(21L), vm.uiState.value.opponentGames().map { it.id })
        assertNull(vm.uiState.value.statsByGame[11L])
        assertEquals(1, source.detailCalls)
    }

    @Test
    fun refreshDiscardsInFlightHistoricalOpponentResponse() {
        val source = OpponentSource()
        val vm = BlueJacketsViewModel(source, CoroutineScope(Dispatchers.Unconfined), 2022)
        vm.openOpponent("DET")
        vm.openGame(vm.uiState.value.opponentGames().first { it.id == 11L })
        assertEquals("2–3", gameScore(vm.uiState.value.statsByGame[11L]))
        vm.closeGame()

        val gate = CompletableDeferred<Unit>()
        source.historicalFetchGate = gate
        vm.refresh()
        assertTrue(vm.uiState.value.opponentLoading)
        assertEquals(2, source.historicalAttendanceQueries)

        vm.closeOpponent()
        source.historicalStatus = "going"
        vm.refresh()
        gate.complete(Unit)
        assertFalse(20212022 in vm.uiState.value.loadedAttendedSeasons)
        assertFalse(vm.uiState.value.opponentLoading)

        vm.openOpponent("DET")
        assertEquals(3, source.historicalAttendanceQueries)
        assertEquals(listOf(21L), vm.uiState.value.opponentGames().map { it.id })
        assertNull(vm.uiState.value.statsByGame[11L])
        assertEquals(1, source.detailCalls)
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

    private class OpponentSource : BlueJacketsDataSource {
        var detailCalls = 0
        var finalAvailable = true
        var missingFinalGoal = false
        var currentStatus: String? = "attended"
        var historicalStatus: String? = "attended"
        var historicalAttendanceQueries = 0
        var historicalFetchGate: CompletableDeferred<Unit>? = null
        private val regular = JacketsGame(11, 20212022, 2, "2021-11-03", null,
            "DET", false, "OFF", "attended", "OFF", true)
        private val playoff = JacketsGame(21, 20222023, 3, "2022-11-04", null,
            "DET", true, "OFF", "attended", "OFF", true)
        private val going = regular.copy(id = 12, attendanceStatus = "going")
        private val other = regular.copy(id = 13, opponent = "NYR")
        override suspend fun games(season: Int): List<JacketsGame> =
            if (season == 20212022) listOf(regular.copy(
                attendanceStatus = historicalStatus,
                statsAvailable = historicalStatus == "attended",
                detailState = if (historicalStatus == "attended") "OFF" else null
            ), going, other)
            else listOf(playoff.copy(
                attendanceStatus = currentStatus,
                statsAvailable = currentStatus == "attended",
                detailState = if (currentStatus == "attended") "OFF" else null
            ))
        override suspend fun attendedGames(season: Int): List<JacketsGame> {
            val snapshot = games(season).filter { it.attendanceStatus == "attended" }
            if (season == 20212022) historicalAttendanceQueries++
            if (season == 20212022) {
                val gate = historicalFetchGate
                historicalFetchGate = null
                gate?.await()
            }
            return snapshot
        }
        override suspend fun summary(season: Int?): JacketsSummary {
            val avg = JacketsAverages(null, null, null, null)
            val counts = JacketsAvailableGameCounts(0, 0, 0, 0)
            val totals = JacketsTotals(0, 0, 0, 0, 0, null, null, null, null,
                null, null, avg, counts)
            return JacketsSummary(season, 0, 0, 0, 0, 0, null, null, null, null,
                null, null, avg, counts, emptyMap(), totals, totals)
        }
        override suspend fun setAttendance(gameId: Long, status: String) = Unit
        override suspend fun removeAttendance(gameId: Long) = Unit
        override suspend fun gameStats(gameId: Long): JacketsGameStats {
            detailCalls++
            return if (finalAvailable) JacketsGameStats(gameId, "OFF",
                if (missingFinalGoal) null else 2, 3, 30, 32, "OTL",
                "2026-11-11T10:00:00Z", null, 1, null)
            else JacketsGameStats(gameId, "pending", null, null, null, null, null,
                null, null, 0, null)
        }
        override suspend fun refreshGameStats(gameId: Long): JacketsGameStats = gameStats(gameId)
        override fun userMessage(error: Throwable): String = error.message ?: "Error"
    }
}
