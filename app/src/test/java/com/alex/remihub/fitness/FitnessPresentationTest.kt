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
    fun fitnessActivityTabsExposeOnlyV1Destinations() {
        assertEquals(
            listOf(
                FitnessActivityTab.Today,
                FitnessActivityTab.Weightlifting,
                FitnessActivityTab.Running
            ),
            FitnessPresentation.activityTabs()
        )
        assertEquals("Today", FitnessActivityTab.Today.label)
        assertEquals("Weightlifting", FitnessActivityTab.Weightlifting.label)
        assertEquals("Running", FitnessActivityTab.Running.label)
        assertEquals(3, FitnessPresentation.activityTabs().size)
        assertEquals(FitnessActivityTab.Today, initialFitnessState(LocalDate.of(2026, 8, 26)).selectedActivityTab)
    }

    @Test
    fun weekNavigationUsesMondayAnchoredVisibleRange() {
        val selected = LocalDate.of(2026, 8, 26)
        val weekStart = FitnessPresentation.weekStart(selected)

        assertEquals(LocalDate.of(2026, 8, 24), weekStart)
        assertEquals(LocalDate.of(2026, 8, 30), FitnessPresentation.weekEnd(weekStart))
        assertEquals(LocalDate.of(2026, 8, 17), FitnessPresentation.previousWeek(weekStart))
        assertEquals(LocalDate.of(2026, 8, 31), FitnessPresentation.nextWeek(weekStart))
        assertEquals("Aug 24 - Aug 30", FitnessPresentation.weekRangeLabel(weekStart))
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
    fun runningFilterIncludesRunningAndPreservesStatuses() {
        val plannedRun = workout(
            id = "run-planned",
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Planned
        )
        val completedRun = workout(
            id = "run-completed",
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Completed
        )
        val skippedRun = workout(
            id = "run-skipped",
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Skipped
        )
        val rescheduledRun = workout(
            id = "run-rescheduled",
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Rescheduled
        )
        val lift = workout(
            id = "lift-planned",
            type = FitnessWorkoutTypes.Lifting,
            status = FitnessScheduledWorkoutStatuses.Planned
        )

        val running = FitnessPresentation.runningWorkoutsOnly(
            listOf(plannedRun, completedRun, skippedRun, rescheduledRun, lift)
        )

        assertEquals(listOf("run-planned", "run-completed", "run-skipped", "run-rescheduled"), running.map { it.id })
        assertEquals(
            listOf(
                FitnessScheduledWorkoutStatuses.Planned,
                FitnessScheduledWorkoutStatuses.Completed,
                FitnessScheduledWorkoutStatuses.Skipped,
                FitnessScheduledWorkoutStatuses.Rescheduled
            ),
            running.map { it.status }
        )
    }

    @Test
    fun runningRangeLoadUsesGenerationGuardAndFiltersToRunning() {
        val weekA = LocalDate.of(2026, 8, 24)
        val weekB = LocalDate.of(2026, 8, 31)
        val runA = workout(id = "run-a", type = FitnessWorkoutTypes.Running, status = FitnessScheduledWorkoutStatuses.Planned)
        val runB = workout(id = "run-b", type = FitnessWorkoutTypes.Running, status = FitnessScheduledWorkoutStatuses.Completed)
        val lift = workout(id = "lift", type = FitnessWorkoutTypes.Lifting, status = FitnessScheduledWorkoutStatuses.Planned)

        val requestedA = initialFitnessState(LocalDate.of(2026, 8, 26))
            .withRunningRangeLoading(weekA, initial = true)
        val requestedB = requestedA.withRunningRangeLoading(weekB, initial = false)
        val bCompletedFirst = requestedB.withRunningRangeLoadSuccessIfCurrent(
            weekStart = weekB,
            loadedWorkouts = listOf(runB, lift),
            responseGeneration = 2,
            currentGeneration = 2
        )
        val ignoredA = bCompletedFirst.withRunningRangeLoadSuccessIfCurrent(
            weekStart = weekA,
            loadedWorkouts = listOf(runA),
            responseGeneration = 1,
            currentGeneration = 2
        )

        assertEquals(weekB, ignoredA.runningWeekStart)
        assertEquals(listOf(runB), ignoredA.runningWorkouts)
        assertTrue(ignoredA.runningRangeLoaded)
    }

    @Test
    fun activityTabSelectionIsIndependentFromMutationState() {
        val mutating = FitnessUiState(
            selectedActivityTab = FitnessActivityTab.Today,
            isInitialLoading = false,
            mutationInProgress = FitnessMutationKeys.runningComplete("run-1")
        )

        val switched = mutating.copy(selectedActivityTab = FitnessActivityTab.Running)

        assertEquals(FitnessActivityTab.Running, switched.selectedActivityTab)
        assertFalse(FitnessPresentation.canStartMutation(switched))
    }

    @Test
    fun scheduledLiftingHandoffCarriesExactIdAndDateThenClearsToToday() {
        val launched = FitnessUiState().withScheduledLiftingHandoff(
            workout(
                id = "scheduled-lift-1",
                type = FitnessWorkoutTypes.Lifting,
                status = FitnessScheduledWorkoutStatuses.Planned,
                scheduledDate = "2026-08-26"
            )
        )
        val completed = launched.withScheduledLiftingHandoffCompleted()

        assertEquals("scheduled-lift-1", launched.scheduledLiftingContext!!.scheduledWorkoutId)
        assertEquals("2026-08-26", launched.scheduledLiftingContext!!.scheduledDate)
        assertEquals(FitnessActivityTab.Today, completed.selectedActivityTab)
        assertNull(completed.scheduledLiftingContext)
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
    fun authoritativeMutationResultAlsoReconcilesRunningRangeWorkout() {
        val plannedRun = workout(
            id = "run-1",
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Planned
        )
        val completedRun = plannedRun.copy(status = FitnessScheduledWorkoutStatuses.Completed)
        val state = FitnessUiState(
            runningWorkouts = listOf(plannedRun),
            selectedRunningWorkoutId = plannedRun.id,
            runningRangeLoaded = true
        )

        val reconciled = state.withReconciledWorkout(completedRun)

        assertEquals(FitnessScheduledWorkoutStatuses.Completed, reconciled.runningWorkouts.single().status)
        assertEquals(plannedRun.id, reconciled.selectedRunningWorkoutId)
    }

    @Test
    fun garminCompletedResultInstallsAuthoritativeWorkoutAndClearsDialogs() {
        val plannedRun = workout(
            id = "run-1",
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Planned
        )
        val completedRun = plannedRun.copy(
            status = FitnessScheduledWorkoutStatuses.Completed,
            runningResult = FitnessRunningResult(
                completedDistanceMiles = BigDecimal("3.12"),
                durationSeconds = 1502,
                externalProvider = "GARMIN"
            )
        )
        val state = FitnessUiState(
            workouts = listOf(plannedRun),
            garminCompletion = FitnessGarminCompletionUiState(
                scheduledWorkoutId = plannedRun.id,
                workout = plannedRun,
                status = FitnessGarminUiStatuses.Lookup
            ),
            runningWorkout = plannedRun
        )

        val completed = state.withGarminCompleted(completedRun)

        assertEquals(FitnessScheduledWorkoutStatuses.Completed, completed.workouts.single().status)
        assertEquals("GARMIN", completed.workouts.single().runningResult!!.externalProvider)
        assertNull(completed.garminCompletion)
        assertNull(completed.runningWorkout)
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
    fun garminDialogStateKeepsScheduledWorkoutIdForRecoverableStates() {
        val plannedRun = workout(
            id = "run-1",
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Planned
        )
        val state = FitnessUiState(workouts = listOf(plannedRun), isInitialLoading = false)

        val noMatch = state.withGarminNoMatch(plannedRun)
        assertEquals("run-1", noMatch.garminCompletion!!.scheduledWorkoutId)
        assertEquals(FitnessGarminUiStatuses.NoMatch, noMatch.garminCompletion!!.status)

        val error = state.withGarminError(plannedRun, FitnessPresentation.garminRecoverableErrorMessage())
        assertEquals("run-1", error.garminCompletion!!.scheduledWorkoutId)
        assertEquals(FitnessGarminUiStatuses.Error, error.garminCompletion!!.status)
        assertEquals("Couldn't retrieve this run from Garmin.", error.garminCompletion!!.message)
    }

    @Test
    fun ambiguousGarminStateRequiresExplicitSelectionAndPreservesExactId() {
        val plannedRun = workout(
            id = "run-1",
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Planned
        )
        val candidate = FitnessGarminActivityCandidate(
            activityId = "24161999923",
            activityName = "Liberty - C25k Week 3",
            startTimeLocal = "2026-08-29 11:00:39",
            distance = BigDecimal("2737.04"),
            duration = 1502
        )
        val state = FitnessUiState(workouts = listOf(plannedRun))
            .withGarminAmbiguous(plannedRun, listOf(candidate))

        assertEquals(FitnessGarminUiStatuses.AmbiguousMatch, state.garminCompletion!!.status)
        assertNull(state.garminCompletion!!.selectedActivityId)

        val selected = state.withSelectedGarminCandidate("24161999923")

        assertEquals("24161999923", selected.garminCompletion!!.selectedActivityId)
    }

    @Test
    fun garminDialogClearsWhenWorkoutDisappearsOrStopsBeingPlannedRunning() {
        val plannedRun = workout(
            id = "run-1",
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Planned
        )
        val base = FitnessUiState(workouts = listOf(plannedRun)).withGarminNoMatch(plannedRun)

        assertNull(base.withDateLoadSuccess(base.selectedDate, emptyList()).garminCompletion)
        assertNull(
            base.withDateLoadSuccess(
                base.selectedDate,
                listOf(plannedRun.copy(status = FitnessScheduledWorkoutStatuses.Completed))
            ).garminCompletion
        )
        assertNull(
            base.withDateLoadSuccess(
                base.selectedDate,
                listOf(plannedRun.copy(type = FitnessWorkoutTypes.Lifting))
            ).garminCompletion
        )
    }

    @Test
    fun dateChangeClearsGarminDialogState() {
        val plannedRun = workout(
            id = "run-1",
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Planned
        )
        val state = FitnessUiState(
            selectedDate = LocalDate.of(2026, 8, 26),
            workouts = listOf(plannedRun)
        ).withGarminNoMatch(plannedRun)

        val loadingNextDay = state.withDateLoading(LocalDate.of(2026, 8, 27), initial = false)

        assertNull(loadingNextDay.garminCompletion)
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

    @Test
    fun garminMutationKeysAreDistinctAndGateBlocksDuplicates() {
        val gate = FitnessMutationGate()
        val lookup = FitnessMutationKeys.garminComplete("scheduled-1")
        val selection = FitnessMutationKeys.garminSelection("scheduled-1")

        assertEquals("garmin:scheduled-1", lookup)
        assertEquals("garmin-selection:scheduled-1", selection)
        assertTrue(gate.tryStart(lookup))
        assertFalse(gate.tryStart(lookup))
        assertTrue(gate.tryStart(selection))
    }

    @Test
    fun runDetailPresentationFormatsGarminMetricsWithoutFloatingPointNoise() {
        val completedRun = workout(
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Completed
        ).copy(
            runningResult = FitnessRunningResult(
                completedDistanceMiles = BigDecimal("3.10"),
                durationSeconds = 1860,
                averageSpeedMetersPerSecond = BigDecimal("2.68"),
                averageHr = BigDecimal("149.4"),
                averageCadenceSpm = BigDecimal("164.2"),
                averagePowerWatts = BigDecimal("231"),
                averageStrideLengthMeters = BigDecimal("0.8809000244140626"),
                trainingLoad = BigDecimal("66.4"),
                aerobicTrainingEffect = BigDecimal("3.5999999046325684"),
                trainingEffectLabel = "TEMPO"
            )
        )

        val metrics = FitnessPresentation.runningDetailSections(completedRun)
            .flatMap { it.metrics }
            .associate { it.label to it.value }

        assertEquals("3.1 mi", metrics["Distance"])
        assertEquals("31:00", metrics["Duration"])
        assertEquals("10:00 / mi", metrics["Average pace"])
        assertEquals("6 mph", metrics["Average speed"])
        assertEquals("149 bpm", metrics["Average HR"])
        assertEquals("164 spm", metrics["Average cadence"])
        assertEquals("231 W", metrics["Average power"])
        assertEquals("0.88 m", metrics["Stride length"])
        assertEquals("66.4", metrics["Training load"])
        assertEquals("3.6", metrics["Aerobic effect"])
        assertEquals("Tempo", metrics["Training effect"])
    }

    @Test
    fun nullGarminMetricsAreOmittedInsteadOfRenderedAsZeroes() {
        val completedRun = workout(
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Completed
        ).copy(
            runningResult = FitnessRunningResult(
                completedDistanceMiles = BigDecimal("3.0"),
                durationSeconds = 1800
            )
        )

        val metrics = FitnessPresentation.runningDetailSections(completedRun)
            .flatMap { it.metrics }
            .associate { it.label to it.value }

        assertEquals("3 mi", metrics["Distance"])
        assertEquals("30:00", metrics["Duration"])
        assertFalse(metrics.containsKey("Average HR"))
        assertFalse(metrics.containsValue("0 bpm"))
    }

    @Test
    fun manualCompletedRunStillHasBasicResultPresentation() {
        val completedRun = workout(
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Completed
        ).copy(
            runningResult = FitnessRunningResult(
                plannedDistanceMiles = BigDecimal("3.00"),
                completedDistanceMiles = BigDecimal("3.10"),
                durationSeconds = 1865,
                notes = "Felt good"
            )
        )

        val metrics = FitnessPresentation.runningDetailSections(completedRun)
            .flatMap { it.metrics }
            .associate { it.label to it.value }

        assertEquals("3.1 mi", metrics["Distance"])
        assertEquals("31:05", metrics["Duration"])
        assertEquals("10:02 / mi", metrics["Average pace"])
        assertEquals("Felt good", completedRun.runningResult!!.notes)
    }

    @Test
    fun completedLiftingResultRendersExerciseRowsFromScheduledWorkoutPayload() {
        val completedLift = workout(
            type = FitnessWorkoutTypes.Lifting,
            status = FitnessScheduledWorkoutStatuses.Completed,
            id = "scheduled-lift"
        ).copy(
            workoutName = "Regular Lifting Day",
            liftingResult = FitnessLiftingResult(
                fitnessScheduledWorkoutId = "scheduled-lift",
                entries = listOf(
                    liftingEntry(
                        exerciseName = "Bench Press",
                        weight = BigDecimal("135.00"),
                        reps = 10,
                        sets = 3,
                        notes = "Controlled reps"
                    ),
                    liftingEntry(
                        exerciseName = "Lat Pulldown",
                        weight = BigDecimal("120.0"),
                        reps = 10,
                        sets = 3
                    )
                )
            )
        )

        val items = FitnessPresentation.liftingResultItems(completedLift)

        assertEquals(2, items.size)
        assertEquals("Bench Press", items[0].exerciseName)
        assertEquals("3 sets x 10 reps @ 135 lb", items[0].summary)
        assertEquals("Controlled reps", items[0].notes)
        assertEquals("Lat Pulldown", items[1].exerciseName)
        assertEquals("3 sets x 10 reps @ 120 lb", items[1].summary)
        assertNull(items[1].notes)
    }

    @Test
    fun liftingResultSummaryKeepsAggregateEntryAndDoesNotFabricateSetRows() {
        val summary = FitnessPresentation.formatLiftingResultSummary(
            liftingEntry(weight = BigDecimal("55.00"), reps = 8, sets = 3)
        )

        assertEquals("3 sets x 8 reps @ 55 lb", summary)
        assertFalse(requireNotNull(summary).contains("Set 1"))
        assertFalse(summary.contains("Set 2"))
        assertFalse(summary.contains("Set 3"))
    }

    @Test
    fun completedLiftingWithoutResultDataRendersAsNoResultItems() {
        val withoutResult = workout(
            type = FitnessWorkoutTypes.Lifting,
            status = FitnessScheduledWorkoutStatuses.Completed
        )
        val emptyResult = withoutResult.copy(
            liftingResult = FitnessLiftingResult(entries = emptyList())
        )

        assertTrue(FitnessPresentation.liftingResultItems(withoutResult).isEmpty())
        assertTrue(FitnessPresentation.liftingResultItems(emptyResult).isEmpty())
    }

    @Test
    fun plannedWorkoutsDoNotRenderResultItems() {
        val plannedLift = workout(
            type = FitnessWorkoutTypes.Lifting,
            status = FitnessScheduledWorkoutStatuses.Planned
        ).copy(
            liftingResult = FitnessLiftingResult(
                entries = listOf(liftingEntry(exerciseName = "Bench Press"))
            )
        )
        val plannedRun = workout(
            type = FitnessWorkoutTypes.Running,
            status = FitnessScheduledWorkoutStatuses.Planned
        )

        assertTrue(FitnessPresentation.liftingResultItems(plannedLift).isEmpty())
        assertTrue(FitnessPresentation.runningDetailSections(plannedRun).isEmpty())
        assertTrue(FitnessPresentation.canExecute(plannedLift))
        assertTrue(FitnessPresentation.canExecute(plannedRun))
    }

    @Test
    fun liftingResultsAreDrivenByPayloadInsteadOfWorkoutNameOrDateInference() {
        val matchingNameWithoutPayload = workout(
            type = FitnessWorkoutTypes.Lifting,
            status = FitnessScheduledWorkoutStatuses.Completed,
            scheduledDate = "2026-08-31"
        ).copy(workoutName = "Bench Press")
        val payloadWithDifferentExercise = matchingNameWithoutPayload.copy(
            liftingResult = FitnessLiftingResult(
                fitnessScheduledWorkoutId = "scheduled-lift",
                entries = listOf(
                    liftingEntry(
                        scheduledWorkoutId = "payload-scheduled-id",
                        exerciseName = "Shoulder Press",
                        weight = BigDecimal("55"),
                        reps = 8,
                        sets = 3
                    )
                )
            )
        )

        val items = FitnessPresentation.liftingResultItems(payloadWithDifferentExercise)

        assertTrue(FitnessPresentation.liftingResultItems(matchingNameWithoutPayload).isEmpty())
        assertEquals("Shoulder Press", items.single().exerciseName)
        assertEquals("3 sets x 8 reps @ 55 lb", items.single().summary)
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

    private fun liftingEntry(
        scheduledWorkoutId: String = "scheduled-lift",
        exerciseName: String = "Shoulder Press",
        weight: BigDecimal = BigDecimal("135"),
        reps: Int = 10,
        sets: Int? = 3,
        notes: String? = null,
        weightUnit: String? = "lb"
    ): FitnessLiftingResultEntry {
        return FitnessLiftingResultEntry(
            scheduledWorkoutId = scheduledWorkoutId,
            id = "entry-$exerciseName",
            exerciseId = "exercise-$exerciseName",
            exerciseName = exerciseName,
            weightUnit = weightUnit,
            weight = weight,
            reps = reps,
            sets = sets,
            notes = notes,
            completed = true
        )
    }
}
