package com.alex.remihub.fitness

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class FitnessWeightViewModelTest {
    @Test
    fun selectingWeightLoadsInitialDashboardAndPopulatesTodaysEntry() {
        val repository = RecordingFitnessDataSource(
            measurements = mutableListOf(
                weight("2026-09-21", "239.1"),
                weight("2026-09-22", "238.6")
            )
        )
        val viewModel = fitnessViewModel(repository)

        viewModel.selectActivityTab(FitnessActivityTab.Weight)

        val state = viewModel.uiState.value
        assertEquals(FitnessActivityTab.Weight, state.selectedActivityTab)
        assertTrue(state.weightLoaded)
        assertEquals("238.6", state.todayWeightInput)
        assertEquals("2026-08-24", repository.weightHistoryRequests.single().startDate)
        assertEquals("2026-09-22", repository.weightHistoryRequests.single().endDate)
    }

    @Test
    fun emptyWeightHistoryStillAllowsSeedingFirstMeasurementWhenLatestIsMissing() {
        val repository = RecordingFitnessDataSource(
            latestFailure = NoSuchElementException("No latest weight")
        )
        val viewModel = fitnessViewModel(repository)

        viewModel.selectActivityTab(FitnessActivityTab.Weight)

        val emptyState = viewModel.uiState.value
        assertEquals(FitnessActivityTab.Weight, emptyState.selectedActivityTab)
        assertTrue(emptyState.weightLoaded)
        assertTrue(emptyState.weightMeasurements.isEmpty())
        assertNull(emptyState.latestWeightMeasurement)
        assertEquals("", emptyState.todayWeightInput)
        assertNull(emptyState.weightErrorMessage)

        viewModel.updateTodayWeightInput("238.6")
        viewModel.saveTodayWeight()

        val seededState = viewModel.uiState.value
        assertEquals(1, repository.weightUpserts.size)
        assertEquals("2026-09-22", repository.weightUpserts.single().date)
        assertEquals(BigDecimal("238.6"), repository.weightUpserts.single().weight)
        assertEquals("238.6", seededState.todayWeightInput)
        assertEquals(BigDecimal("238.6"), seededState.latestWeightMeasurement!!.weight)
        assertNull(seededState.weightErrorMessage)
    }

    @Test
    fun savingNewAndExistingTodayWeightUsesUpsertAndReconcilesState() {
        val repository = RecordingFitnessDataSource()
        val viewModel = fitnessViewModel(repository)
        viewModel.selectActivityTab(FitnessActivityTab.Weight)

        viewModel.updateTodayWeightInput("238.6")
        viewModel.saveTodayWeight()

        assertEquals(1, repository.weightUpserts.size)
        assertEquals("2026-09-22", repository.weightUpserts.single().date)
        assertEquals(BigDecimal("238.6"), repository.weightUpserts.single().weight)
        assertEquals("238.6", viewModel.uiState.value.todayWeightInput)

        viewModel.updateTodayWeightInput("238.1")
        viewModel.saveTodayWeight()

        assertEquals(2, repository.weightUpserts.size)
        assertEquals(BigDecimal("238.1"), viewModel.uiState.value.latestWeightMeasurement!!.weight)
    }

    @Test
    fun saveFailurePreservesEnteredValueAndSurfacesError() {
        val repository = RecordingFitnessDataSource(upsertFailure = IllegalStateException("Nope"))
        val viewModel = fitnessViewModel(repository)
        viewModel.selectActivityTab(FitnessActivityTab.Weight)

        viewModel.updateTodayWeightInput("238.6")
        viewModel.saveTodayWeight()

        assertEquals("238.6", viewModel.uiState.value.todayWeightInput)
        assertEquals("Nope", viewModel.uiState.value.weightEntryErrorMessage)
    }

    @Test
    fun editingHistoricalMeasurementUsesSameUpsertSemantics() {
        val repository = RecordingFitnessDataSource(
            measurements = mutableListOf(weight("2026-09-19", "239.4"))
        )
        val viewModel = fitnessViewModel(repository)
        viewModel.selectActivityTab(FitnessActivityTab.Weight)

        viewModel.openWeightEdit(viewModel.uiState.value.weightMeasurements.single())
        viewModel.updateWeightEditInput("239.0")
        viewModel.saveWeightEdit()

        assertNull(viewModel.uiState.value.weightEditDialog)
        assertEquals("2026-09-19", repository.weightUpserts.single().date)
        assertEquals(BigDecimal("239.0"), repository.weightUpserts.single().weight)
    }

    @Test
    fun reminderMutationsSendEnabledTimeAndTimezone() {
        val repository = RecordingFitnessDataSource()
        val viewModel = fitnessViewModel(repository)
        viewModel.selectActivityTab(FitnessActivityTab.Weight)

        viewModel.setWeightReminderEnabled(false)
        viewModel.setWeightReminderTime("06:30")

        assertEquals(false, repository.reminderUpdates[0].enabled)
        assertTrue(repository.reminderUpdates[0].timezone!!.isNotBlank())
        assertEquals("06:30", repository.reminderUpdates[1].reminderTime)
    }

    private fun fitnessViewModel(repository: RecordingFitnessDataSource): FitnessViewModel {
        return FitnessViewModel(
            repository = repository,
            todayProvider = { LocalDate.of(2026, 9, 22) },
            coroutineScope = CoroutineScope(Dispatchers.Unconfined)
        )
    }

    private data class WeightHistoryRequest(val startDate: String?, val endDate: String?)

    private class RecordingFitnessDataSource(
        private val measurements: MutableList<FitnessWeightMeasurement> = mutableListOf(),
        private val upsertFailure: Throwable? = null,
        latestFailure: Throwable? = null
    ) : FitnessDataSource {
        val weightHistoryRequests = mutableListOf<WeightHistoryRequest>()
        val weightUpserts = mutableListOf<FitnessWeightMeasurementUpsertRequest>()
        val reminderUpdates = mutableListOf<FitnessWeightReminderUpdateRequest>()
        private var pendingLatestFailure = latestFailure
        private var reminder = FitnessWeightReminderSettings(enabled = true, reminderTime = "09:00")

        override suspend fun upsertWeightMeasurement(request: FitnessWeightMeasurementUpsertRequest): FitnessWeightMeasurement {
            upsertFailure?.let { throw it }
            weightUpserts += request
            measurements.removeAll { it.date == request.date }
            val saved = weight(request.date, request.weight.toPlainString())
            measurements += saved
            return saved
        }

        override suspend fun listWeightMeasurements(startDate: String?, endDate: String?): List<FitnessWeightMeasurement> {
            weightHistoryRequests += WeightHistoryRequest(startDate, endDate)
            return measurements.toList()
        }

        override suspend fun getLatestWeightMeasurement(): FitnessWeightMeasurement? {
            pendingLatestFailure?.let {
                pendingLatestFailure = null
                throw it
            }
            return measurements.maxByOrNull { it.date }
        }

        override suspend fun getWeightReminderSettings(): FitnessWeightReminderSettings {
            return reminder
        }

        override suspend fun updateWeightReminderSettings(request: FitnessWeightReminderUpdateRequest): FitnessWeightReminderSettings {
            reminderUpdates += request
            reminder = reminder.copy(
                enabled = request.enabled ?: reminder.enabled,
                reminderTime = request.reminderTime ?: reminder.reminderTime,
                timezone = request.timezone ?: reminder.timezone
            )
            return reminder
        }

        override suspend fun todayWorkouts(date: String): List<FitnessScheduledWorkout> = emptyList()

        override suspend fun listScheduledWorkouts(startDate: String, endDate: String): List<FitnessScheduledWorkout> = emptyList()

        override suspend fun getScheduledWorkout(scheduledWorkoutId: String): FitnessScheduledWorkout {
            return FitnessScheduledWorkout(id = scheduledWorkoutId)
        }

        override suspend fun getHistoricalEfforts(scheduledWorkoutId: String, limit: String): HistoricalEffortsData {
            return HistoricalEffortsData()
        }

        override suspend fun completeScheduledWorkout(
            scheduledWorkoutId: String,
            request: FitnessWorkoutCompleteRequest
        ): FitnessScheduledWorkout {
            return FitnessScheduledWorkout(id = scheduledWorkoutId)
        }

        override suspend fun completeScheduledWorkoutWithGarmin(scheduledWorkoutId: String): FitnessGarminCompletionResponse {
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

private fun weight(date: String, weight: String): FitnessWeightMeasurement {
    return FitnessWeightMeasurement(
        id = "weight-$date",
        date = date,
        weight = BigDecimal(weight),
        unit = "lb"
    )
}
