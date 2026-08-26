package com.alex.remihub.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class FitnessPresentationTest {
    @Test
    fun todayNavigationMovesOneDayAtATime() {
        val selected = LocalDate.of(2026, 8, 26)

        assertEquals(selected, initialFitnessState(selected).selectedDate)
        assertEquals(LocalDate.of(2026, 8, 25), FitnessPresentation.previousDay(selected))
        assertEquals(LocalDate.of(2026, 8, 27), FitnessPresentation.nextDay(selected))
        assertTrue(FitnessPresentation.isTodaySelected(selected, LocalDate.of(2026, 8, 26)))
        assertFalse(FitnessPresentation.isTodaySelected(selected, LocalDate.of(2026, 8, 27)))
    }

    @Test
    fun changingDateClearsPriorDayWorkoutsWhileLoading() {
        val plannedRun = workout(type = FitnessWorkoutTypes.Running, status = FitnessScheduledWorkoutStatuses.Planned)
        val state = FitnessUiState(
            selectedDate = LocalDate.of(2026, 8, 26),
            workouts = listOf(plannedRun),
            isInitialLoading = false
        )

        val loadingNextDay = state.withDateLoading(LocalDate.of(2026, 8, 27), initial = false)

        assertEquals(LocalDate.of(2026, 8, 27), loadingNextDay.selectedDate)
        assertTrue(loadingNextDay.workouts.isEmpty())
        assertTrue(loadingNextDay.isRefreshing)
    }

    @Test
    fun staleDateLoadResultCannotOverwriteCurrentSelectedDate() {
        val dateA = LocalDate.of(2026, 8, 26)
        val dateB = LocalDate.of(2026, 8, 27)
        val workoutA = workout(
            id = "a",
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Planned,
            scheduledDate = "2026-08-26"
        )
        val workoutB = workout(
            id = "b",
            type = FitnessWorkoutTypes.Lifting,
            status = FitnessScheduledWorkoutStatuses.Planned,
            scheduledDate = "2026-08-27"
        )

        val requestedA = initialFitnessState(dateA).withDateLoading(dateA, initial = true)
        val requestedB = requestedA.withDateLoading(dateB, initial = false)
        val bCompletedFirst = requestedB.withDateLoadSuccess(dateB, listOf(workoutB))
        val aCompletedAfterward = bCompletedFirst.withDateLoadSuccess(dateA, listOf(workoutA))

        assertEquals(dateB, aCompletedAfterward.selectedDate)
        assertEquals(listOf(workoutB), aCompletedAfterward.workouts)
    }

    @Test
    fun sameDateStaleLoadGenerationCannotOverwriteAuthoritativeMutationState() {
        val date = LocalDate.of(2026, 8, 26)
        val olderPlanned = workout(
            id = "run-1",
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Planned,
            scheduledDate = "2026-08-26"
        )
        val completed = olderPlanned.copy(status = FitnessScheduledWorkoutStatuses.Completed)
        val stateAfterMutation = FitnessUiState(
            selectedDate = date,
            workouts = listOf(olderPlanned)
        ).withReconciledWorkout(completed)

        assertEquals(FitnessScheduledWorkoutStatuses.Completed, stateAfterMutation.workouts.single().status)

        val ignoredOldLoad = stateAfterMutation.withDateLoadSuccessIfCurrent(
            date = date,
            loadedWorkouts = listOf(olderPlanned),
            responseGeneration = 1,
            currentGeneration = 2
        )

        assertEquals(date, ignoredOldLoad.selectedDate)
        assertEquals(FitnessScheduledWorkoutStatuses.Completed, ignoredOldLoad.workouts.single().status)
    }

    @Test
    fun onlyPlannedRunningAndLiftingAreExecutable() {
        val plannedRun = workout(type = FitnessWorkoutTypes.Running, status = FitnessScheduledWorkoutStatuses.Planned)
        val plannedLift = workout(type = FitnessWorkoutTypes.Lifting, status = FitnessScheduledWorkoutStatuses.Planned)
        val completedRun = workout(type = FitnessWorkoutTypes.Running, status = FitnessScheduledWorkoutStatuses.Completed)
        val skippedLift = workout(type = FitnessWorkoutTypes.Lifting, status = FitnessScheduledWorkoutStatuses.Skipped)
        val rescheduledLift = workout(type = FitnessWorkoutTypes.Lifting, status = FitnessScheduledWorkoutStatuses.Rescheduled)

        assertTrue(FitnessPresentation.canExecute(plannedRun))
        assertTrue(FitnessPresentation.canExecute(plannedLift))
        assertFalse(FitnessPresentation.canExecute(completedRun))
        assertFalse(FitnessPresentation.canExecute(skippedLift))
        assertFalse(FitnessPresentation.canExecute(rescheduledLift))
    }

    @Test
    fun scheduledLiftingLaunchMustStillBelongToSelectedDate() {
        val plannedLift = workout(type = FitnessWorkoutTypes.Lifting, status = FitnessScheduledWorkoutStatuses.Planned)
        val movedLift = plannedLift.copy(scheduledDate = "2026-08-27")

        assertTrue(FitnessPresentation.canLaunchScheduledLifting(plannedLift, LocalDate.of(2026, 8, 26)))
        assertFalse(FitnessPresentation.canLaunchScheduledLifting(movedLift, LocalDate.of(2026, 8, 26)))
    }

    @Test
    fun fitnessActionsCannotStartWhileRefreshOrMutationIsActive() {
        val idle = FitnessUiState(isInitialLoading = false, isRefreshing = false, mutationInProgress = null)
        val loading = idle.copy(isInitialLoading = true)
        val refreshing = idle.copy(isRefreshing = true)
        val mutating = idle.copy(mutationInProgress = FitnessMutationKeys.skip("scheduled-1"))

        assertTrue(FitnessPresentation.canStartMutation(idle))
        assertFalse(FitnessPresentation.canStartMutation(loading))
        assertFalse(FitnessPresentation.canStartMutation(refreshing))
        assertFalse(FitnessPresentation.canStartMutation(mutating))
    }

    @Test
    fun authoritativeMutationResultReplacesMatchingWorkoutImmediately() {
        val plannedRun = workout(
            id = "run-1",
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Planned
        )
        val completedRun = plannedRun.copy(
            status = FitnessScheduledWorkoutStatuses.Completed,
            runningResult = FitnessRunningResult(completedDistanceMiles = BigDecimal("5.1"), durationSeconds = 1860)
        )
        val state = FitnessUiState(workouts = listOf(plannedRun))

        val reconciled = state.withReconciledWorkout(completedRun)

        assertEquals(FitnessScheduledWorkoutStatuses.Completed, reconciled.workouts.single().status)
        assertEquals(BigDecimal("5.1"), reconciled.workouts.single().runningResult!!.completedDistanceMiles)
    }

    @Test
    fun successfulMutationRefreshFailurePreservesAuthoritativeResult() {
        val plannedLift = workout(
            id = "lift-1",
            type = FitnessWorkoutTypes.Lifting,
            status = FitnessScheduledWorkoutStatuses.Planned
        )
        val skippedLift = plannedLift.copy(status = FitnessScheduledWorkoutStatuses.Skipped)
        val state = FitnessUiState(workouts = listOf(plannedLift))

        val refreshFailed = state.withReconciledWorkout(skippedLift).copy(
            errorMessage = "Unable to reach RemiHub"
        )

        assertEquals(FitnessScheduledWorkoutStatuses.Skipped, refreshFailed.workouts.single().status)
        assertEquals("Unable to reach RemiHub", refreshFailed.errorMessage)
    }

    @Test
    fun failedMutationPreservesPlannedWorkoutUntilAuthoritativeRefreshArrives() {
        val plannedRun = workout(
            id = "run-1",
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Planned
        )
        val completedRun = plannedRun.copy(status = FitnessScheduledWorkoutStatuses.Completed)
        val failedState = FitnessUiState(workouts = listOf(plannedRun)).copy(
            errorMessage = "Only planned workouts can be completed"
        )

        assertEquals(FitnessScheduledWorkoutStatuses.Planned, failedState.workouts.single().status)

        val refreshedAfterConflict = failedState.withDateLoadSuccess(
            failedState.selectedDate,
            listOf(completedRun)
        )

        assertEquals(FitnessScheduledWorkoutStatuses.Completed, refreshedAfterConflict.workouts.single().status)
    }

    @Test
    fun staleRunningAndSkipDialogsCloseWhenAuthoritativeStateIsNoLongerPlanned() {
        val plannedRun = workout(
            id = "run-1",
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Planned
        )
        val plannedLift = workout(
            id = "lift-1",
            type = FitnessWorkoutTypes.Lifting,
            status = FitnessScheduledWorkoutStatuses.Planned
        )
        val state = FitnessUiState(
            workouts = listOf(plannedRun, plannedLift),
            runningWorkout = plannedRun,
            skipWorkout = plannedLift,
            runningDialogErrorMessage = "Only planned workouts can be completed"
        )

        val reconciled = state.withDateLoadSuccess(
            state.selectedDate,
            listOf(
                plannedRun.copy(status = FitnessScheduledWorkoutStatuses.Completed),
                plannedLift.copy(status = FitnessScheduledWorkoutStatuses.Skipped)
            )
        )

        assertNull(reconciled.runningWorkout)
        assertNull(reconciled.runningDialogErrorMessage)
        assertNull(reconciled.skipWorkout)
    }

    @Test
    fun runningCompletionValidationMatchesV1BackendBounds() {
        assertEquals(
            "Completed distance is required.",
            FitnessPresentation.validateRunningCompletion(null, 1200, "")
        )
        assertEquals(
            "Duration is required.",
            FitnessPresentation.validateRunningCompletion(BigDecimal("3.1"), null, "")
        )
        assertEquals(
            "Duration is too long.",
            FitnessPresentation.validateRunningCompletion(BigDecimal("3.1"), 864001, "")
        )
        assertNull(FitnessPresentation.validateRunningCompletion(BigDecimal("3.1"), 1200, "done"))
    }

    @Test
    fun durationParserRequiresSecondsInsideMinute() {
        assertEquals(1865, FitnessPresentation.parseDurationSeconds("31", "5"))
        assertEquals(1800, FitnessPresentation.parseDurationSeconds("30", ""))
        assertNull(FitnessPresentation.parseDurationSeconds("", ""))
        assertNull(FitnessPresentation.parseDurationSeconds("30", "61"))
    }

    @Test
    fun mutationGatePreventsDuplicateSubmissionsUntilFinished() {
        val gate = FitnessMutationGate()
        val key = FitnessMutationKeys.skip("scheduled-1")

        assertTrue(gate.tryStart(key))
        assertFalse(gate.tryStart(key))
        assertTrue(gate.isRunning(key))
        gate.finish(key)
        assertTrue(gate.tryStart(key))
        assertEquals("lifting:scheduled-1", FitnessMutationKeys.liftingStart("scheduled-1"))
    }

    private fun workout(
        type: String,
        status: String,
        id: String = "scheduled-$type-$status",
        scheduledDate: String = "2026-08-26"
    ): FitnessScheduledWorkout {
        return FitnessScheduledWorkout(
            id = id,
            workoutTemplateId = "template",
            scheduledDate = scheduledDate,
            status = status,
            workoutName = "Workout",
            type = type
        )
    }
}
