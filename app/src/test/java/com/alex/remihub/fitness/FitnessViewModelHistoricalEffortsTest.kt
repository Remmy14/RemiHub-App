package com.alex.remihub.fitness

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class FitnessViewModelHistoricalEffortsTest {
    @Test
    fun completedRunningHistoricalEffortsOpensAndLoadsWithExactScheduledWorkoutId() {
        val repository = RecordingFitnessDataSource()
        val viewModel = fitnessViewModel(repository)
        val workout = completedWorkout(
            id = "11111111-1111-4111-8111-111111111111",
            type = FitnessWorkoutTypes.Running
        )

        viewModel.openHistoricalEfforts(workout)

        assertEquals(
            listOf(HistoricalEffortsRequest(workout.id, "5")),
            repository.historicalEffortsRequests
        )
        assertEquals(workout.id, viewModel.uiState.value.historicalEfforts!!.referenceScheduledWorkoutId)
        assertNotNull(viewModel.uiState.value.historicalEfforts!!.data)

        viewModel.closeHistoricalEfforts()

        assertNull(viewModel.uiState.value.historicalEfforts)
    }

    @Test
    fun completedCyclingHistoricalEffortsUsesSamePreNetworkPathAndExactScheduledWorkoutId() {
        val repository = RecordingFitnessDataSource()
        val viewModel = fitnessViewModel(repository)
        val workout = completedWorkout(
            id = "22222222-2222-4222-8222-222222222222",
            type = FitnessWorkoutTypes.Cycling
        )

        viewModel.openHistoricalEfforts(workout)

        assertEquals(
            listOf(HistoricalEffortsRequest(workout.id, "5")),
            repository.historicalEffortsRequests
        )
        assertEquals(workout.id, viewModel.uiState.value.historicalEfforts!!.referenceScheduledWorkoutId)
        assertNotNull(viewModel.uiState.value.historicalEfforts!!.data)
    }

    private fun fitnessViewModel(repository: RecordingFitnessDataSource): FitnessViewModel {
        return FitnessViewModel(
            repository = repository,
            todayProvider = { LocalDate.of(2026, 9, 3) },
            coroutineScope = CoroutineScope(Dispatchers.Unconfined)
        )
    }

    private fun completedWorkout(id: String, type: String): FitnessScheduledWorkout {
        return FitnessScheduledWorkout(
            id = id,
            workoutTemplateId = "template",
            scheduledDate = "2026-09-03",
            status = FitnessScheduledWorkoutStatuses.Completed,
            workoutName = "Workout",
            type = type
        )
    }

    private data class HistoricalEffortsRequest(
        val scheduledWorkoutId: String,
        val limit: String
    )

    private class RecordingFitnessDataSource : FitnessDataSource {
        val historicalEffortsRequests = mutableListOf<HistoricalEffortsRequest>()

        override suspend fun todayWorkouts(date: String): List<FitnessScheduledWorkout> {
            return emptyList()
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
                    workoutTemplateId = "template",
                    workoutType = FitnessWorkoutTypes.Running,
                    workoutName = "Workout"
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
