package com.alex.remihub.fitness

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FitnessScreenHistoricalEffortsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun historicalEffortsOpensRendersAndReturnsWithoutTerminatingComposition() {
        val repository = RecordingFitnessDataSource()
        val viewModel = FitnessViewModel(
            repository = repository,
            todayProvider = { LocalDate.of(2026, 9, 3) },
            coroutineScope = CoroutineScope(Dispatchers.Unconfined)
        )

        composeRule.setContent {
            MaterialTheme {
                FitnessScreen(viewModel = viewModel)
            }
        }

        composeRule.onNodeWithText("Tempo Run").assertIsDisplayed()
        composeRule.onAllNodesWithText("Historical Efforts").onFirst().performClick()

        composeRule.waitUntil {
            repository.historicalEffortsRequests == listOf(HistoricalEffortsRequest("scheduled-run", "5"))
        }
        composeRule.onNodeWithText("2 efforts").assertIsDisplayed()
        composeRule.onNodeWithText("Pace").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Back to workouts").performClick()
        composeRule.onNodeWithText("Tempo Run").assertIsDisplayed()

        assertEquals(
            listOf(HistoricalEffortsRequest("scheduled-run", "5")),
            repository.historicalEffortsRequests
        )
    }

    private data class HistoricalEffortsRequest(
        val scheduledWorkoutId: String,
        val limit: String
    )

    private class RecordingFitnessDataSource : FitnessDataSource {
        val historicalEffortsRequests = mutableListOf<HistoricalEffortsRequest>()

        override suspend fun todayWorkouts(date: String): List<FitnessScheduledWorkout> {
            return listOf(
                FitnessScheduledWorkout(
                    id = "scheduled-run",
                    workoutTemplateId = "template-run",
                    scheduledDate = date,
                    status = FitnessScheduledWorkoutStatuses.Completed,
                    workoutName = "Tempo Run",
                    type = FitnessWorkoutTypes.Running,
                    runningResult = FitnessRunningResult(
                        completedDistanceMiles = BigDecimal("3.10"),
                        durationSeconds = 1500
                    )
                )
            )
        }

        override suspend fun listScheduledWorkouts(
            startDate: String,
            endDate: String
        ): List<FitnessScheduledWorkout> {
            return emptyList()
        }

        override suspend fun getScheduledWorkout(scheduledWorkoutId: String): FitnessScheduledWorkout {
            return FitnessScheduledWorkout(id = scheduledWorkoutId)
        }

        override suspend fun getHistoricalEfforts(
            scheduledWorkoutId: String,
            limit: String
        ): HistoricalEffortsData {
            historicalEffortsRequests += HistoricalEffortsRequest(scheduledWorkoutId, limit)
            return HistoricalEffortsData(
                workout = HistoricalWorkoutSummary(
                    workoutTemplateId = "template-run",
                    workoutType = FitnessWorkoutTypes.Running,
                    workoutName = "Tempo Run"
                ),
                totalEfforts = 2,
                metrics = listOf(
                    HistoricalMetricDefinition(
                        key = "pace",
                        label = "Pace",
                        format = "PACE_PER_MILE",
                        lowerIsBetter = true
                    )
                ),
                efforts = listOf(
                    HistoricalEffort(
                        scheduledWorkoutId = "effort-new",
                        scheduledDate = "2026-09-03",
                        status = FitnessScheduledWorkoutStatuses.Completed,
                        values = mapOf("pace" to BigDecimal("480"))
                    ),
                    HistoricalEffort(
                        scheduledWorkoutId = "effort-old",
                        scheduledDate = "2026-08-27",
                        status = FitnessScheduledWorkoutStatuses.Completed,
                        values = mapOf("pace" to BigDecimal("500"))
                    )
                )
            )
        }

        override suspend fun completeScheduledWorkout(
            scheduledWorkoutId: String,
            request: FitnessWorkoutCompleteRequest
        ): FitnessScheduledWorkout {
            return FitnessScheduledWorkout(id = scheduledWorkoutId)
        }

        override suspend fun completeScheduledWorkoutWithGarmin(
            scheduledWorkoutId: String
        ): FitnessGarminCompletionResponse {
            return FitnessGarminCompletionResponse()
        }

        override suspend fun completeScheduledWorkoutWithGarminSelection(
            scheduledWorkoutId: String,
            request: FitnessGarminActivitySelectionRequest
        ): FitnessGarminCompletionResponse {
            return FitnessGarminCompletionResponse()
        }

        override suspend fun skipScheduledWorkout(scheduledWorkoutId: String): FitnessScheduledWorkout {
            return FitnessScheduledWorkout(id = scheduledWorkoutId)
        }

        override fun userMessage(throwable: Throwable): String {
            return throwable.message ?: "Unexpected Fitness error"
        }
    }
}
