package com.alex.remihub.fitness

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FitnessScreenWeightTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun weightInitialLoadEmptyFirstSaveRangeReminderAndTabReturnStayComposed() {
        val repository = RecordingFitnessDataSource()
        val viewModel = FitnessViewModel(
            repository = repository,
            todayProvider = { LocalDate.of(2026, 9, 22) },
            coroutineScope = CoroutineScope(Dispatchers.Unconfined)
        )

        composeRule.setContent {
            MaterialTheme {
                FitnessScreen(
                    viewModel = viewModel,
                    initialTab = FitnessActivityTab.Weight
                )
            }
        }

        composeRule.onNodeWithText("Loading Weight").assertIsDisplayed()

        repository.completeInitialWeightLoad()

        composeRule.waitUntil {
            viewModel.uiState.value.weightLoaded &&
                !viewModel.uiState.value.isWeightInitialLoading
        }
        composeRule.onNodeWithText("No weight yet").assertIsDisplayed()
        composeRule.onNodeWithText("No weight entries yet.").assertIsDisplayed()

        composeRule.onNode(hasSetTextAction()).performTextInput("238.6")
        composeRule.onNodeWithText("Save").performClick()

        composeRule.waitUntil {
            viewModel.uiState.value.weightMeasurements.isNotEmpty() &&
                viewModel.uiState.value.mutationInProgress == null
        }
        composeRule.onAllNodesWithText("238.6 lb").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("Sep 22").assertIsDisplayed()

        composeRule.onNodeWithText("7D").performClick()
        composeRule.waitUntil {
            viewModel.uiState.value.selectedWeightRange == FitnessWeightRange.SevenDays &&
                !viewModel.uiState.value.isWeightRefreshing
        }
        composeRule.onAllNodesWithText("238.6 lb").onFirst().assertIsDisplayed()

        composeRule.onNodeWithTag("WeightContentList").performScrollToNode(hasText("Daily Reminder"))
        composeRule.onNodeWithText("Daily Reminder").assertIsDisplayed()
        composeRule.onNodeWithText("9:00 AM").performClick()
        composeRule.onNodeWithText("Reminder Time").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()

        composeRule.onAllNodesWithText("Today").onFirst().performClick()
        composeRule.waitUntil { viewModel.uiState.value.selectedActivityTab == FitnessActivityTab.Today }
        composeRule.onAllNodesWithText("Weight").onFirst().performClick()
        composeRule.waitUntil { viewModel.uiState.value.selectedActivityTab == FitnessActivityTab.Weight }
        composeRule.onAllNodesWithText("238.6 lb").onFirst().assertIsDisplayed()

        assertEquals(1, repository.weightUpserts.size)
        assertEquals(BigDecimal("238.6"), repository.weightUpserts.single().weight)
    }

    private class RecordingFitnessDataSource : FitnessDataSource {
        private val measurements = mutableListOf<FitnessWeightMeasurement>()
        private val initialWeightLoad = CompletableDeferred<Unit>()
        private var shouldDelayInitialWeightLoad = true
        private var reminder = FitnessWeightReminderSettings(enabled = true, reminderTime = "09:00")
        val weightUpserts = mutableListOf<FitnessWeightMeasurementUpsertRequest>()

        fun completeInitialWeightLoad() {
            initialWeightLoad.complete(Unit)
        }

        override suspend fun todayWorkouts(date: String): List<FitnessScheduledWorkout> {
            return emptyList()
        }

        override suspend fun listWeightMeasurements(
            startDate: String?,
            endDate: String?
        ): List<FitnessWeightMeasurement> {
            if (shouldDelayInitialWeightLoad) {
                shouldDelayInitialWeightLoad = false
                initialWeightLoad.await()
            }
            return measurements.toList()
        }

        override suspend fun getLatestWeightMeasurement(): FitnessWeightMeasurement? {
            return measurements.maxByOrNull { it.date }
        }

        override suspend fun getWeightReminderSettings(): FitnessWeightReminderSettings {
            return reminder
        }

        override suspend fun upsertWeightMeasurement(
            request: FitnessWeightMeasurementUpsertRequest
        ): FitnessWeightMeasurement {
            weightUpserts += request
            measurements.removeAll { it.date == request.date }
            val saved = FitnessWeightMeasurement(
                id = "weight-${request.date}",
                date = request.date,
                weight = request.weight,
                unit = "lb"
            )
            measurements += saved
            return saved
        }

        override suspend fun updateWeightReminderSettings(
            request: FitnessWeightReminderUpdateRequest
        ): FitnessWeightReminderSettings {
            reminder = reminder.copy(
                enabled = request.enabled ?: reminder.enabled,
                reminderTime = request.reminderTime ?: reminder.reminderTime,
                timezone = request.timezone ?: reminder.timezone
            )
            return reminder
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
            return HistoricalEffortsData()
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
