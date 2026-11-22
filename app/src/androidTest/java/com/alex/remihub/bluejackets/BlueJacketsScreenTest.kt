package com.alex.remihub.bluejackets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertTrue

class BlueJacketsScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun seasonSectionPrecedesOpponentSection() {
        showScreen(oversized = true)
        val seasonTop = composeRule.onNodeWithText("Season by season")
            .fetchSemanticsNode().boundsInRoot.top
        val opponentTop = composeRule.onNodeWithText("Record by opponent")
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue(seasonTop < opponentTop)
    }

    @Test fun seasonRowsExpandCollapseAndOpenCorrectGame() {
        showScreen()
        composeRule.onNodeWithText("Season by season").assertExists()
        composeRule.onNodeWithText("2022–23").performScrollTo().performClick()
        composeRule.onNodeWithText("vs Detroit Red Wings").assertExists()
        composeRule.onNodeWithText("vs Detroit Red Wings").performClick()
        composeRule.onNodeWithText("Game recap").assertExists()
        composeRule.onNodeWithText("Nov 4, 2022 · 2022–23").assertExists()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("vs Detroit Red Wings").performScrollTo().assertExists()
        composeRule.onNodeWithText("2022–23").performScrollTo().performClick()
        composeRule.onNodeWithText("vs Detroit Red Wings").assertDoesNotExist()
    }

    @Test fun zeroAttendanceSeasonShowsEmptyStateAndOpponentNavigationStillWorks() {
        showScreen()
        composeRule.onNodeWithText("2021–22").performScrollTo().performClick()
        composeRule.onNodeWithText("No attended games in this competition.").assertExists()
        composeRule.onNodeWithText("Record by opponent").performScrollTo()
        composeRule.onNodeWithText("Detroit Red Wings").performClick()
        composeRule.onNodeWithText("Your record against DET").assertExists()
    }

    @Test fun scheduleDefaultsToAttendedOnlyAndToggleRestoresFullSchedule() {
        showScreen()
        composeRule.onNodeWithText("Schedule").performClick()
        composeRule.onNodeWithText("Show only attended").assertIsOn()
        composeRule.onNodeWithText("vs Detroit Red Wings").assertExists()
        composeRule.onNodeWithText("vs New York Rangers").assertDoesNotExist()
        composeRule.onNodeWithText("Show only attended").performClick()
        composeRule.onNodeWithText("Show only attended").assertIsOff()
        composeRule.onNodeWithText("vs New York Rangers").performScrollTo().assertExists()
    }

    private fun showScreen(oversized: Boolean = false) {
        val vm = BlueJacketsViewModel(Source(), CoroutineScope(Dispatchers.Unconfined), 2022)
        composeRule.setContent {
            if (oversized) Box(Modifier.requiredHeight(1800.dp)) { BlueJacketsScreen(vm) }
            else BlueJacketsScreen(vm)
        }
    }

    private class Source : BlueJacketsDataSource {
        private val attended = JacketsGame(21, 20222023, 3, "2022-11-04", null,
            "DET", true, "OFF", "attended", "OFF", true)
        private val unselected = JacketsGame(22, 20222023, 2, "2022-12-01", null,
            "NYR", true, "FUT", null, null, false)

        override suspend fun games(season: Int): List<JacketsGame> =
            if (season == 20222023) listOf(attended, unselected) else emptyList()
        override suspend fun summary(season: Int?): JacketsSummary {
            val averages = JacketsAverages(null, null, null, null)
            val counts = JacketsAvailableGameCounts(0, 0, 0, 0)
            val empty = JacketsTotals(0, 0, 0, 0, 0, null, null, null, null,
                null, null, averages, counts)
            val one = empty.copy(gamesAttended = 1, wins = 1)
            val total = if (season == 20212022) empty else one
            return JacketsSummary(season, total.gamesAttended, 0, total.wins, 0, 0,
                null, null, null, null, null, null, averages, counts,
                mapOf("DET" to one), empty, total)
        }
        override suspend fun setAttendance(gameId: Long, status: String) = Unit
        override suspend fun removeAttendance(gameId: Long) = Unit
        override suspend fun gameStats(gameId: Long): JacketsGameStats = JacketsGameStats(
            gameId, "OFF", 3, 2, null, null, "W", "2022-11-05T00:00:00Z", null, 0, null)
        override suspend fun refreshGameStats(gameId: Long) = gameStats(gameId)
        override fun userMessage(error: Throwable) = error.message ?: "Error"
    }
}
