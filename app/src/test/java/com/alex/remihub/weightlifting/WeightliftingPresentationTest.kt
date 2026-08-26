package com.alex.remihub.weightlifting

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class WeightliftingPresentationTest {
    private val gson = Gson()

    @Test
    fun weekNavigationDoesNotLimitHistory() {
        val week = LocalDate.of(2026, 8, 3)

        assertEquals(LocalDate.of(2026, 7, 27), WeightliftingPresentation.previousWeek(week))
        assertEquals(LocalDate.of(2026, 8, 10), WeightliftingPresentation.nextWeek(week))
        assertEquals(LocalDate.of(2026, 8, 3), WeightliftingPresentation.normalizeWeekStart(LocalDate.of(2026, 8, 5)))
    }

    @Test
    fun recommendationReasonCodesHaveUserFacingLabels() {
        assertEquals(
            "Target met. Increase weight next time.",
            WeightliftingPresentation.recommendationLabel("target_met_increase")
        )
        assertEquals(
            "Repeat this weight until the target is met.",
            WeightliftingPresentation.recommendationLabel("target_not_met_repeat")
        )
        assertEquals(
            "No completed workout yet. Start with your planned weight.",
            WeightliftingPresentation.recommendationLabel("no_history")
        )
    }

    @Test
    fun targetResultLabelComparesCompletedEntryToConfiguredTargets() {
        assertEquals(
            "Target met",
            WeightliftingPresentation.targetResultLabel(
                reps = 12,
                sets = 3,
                targetReps = 12,
                targetSets = 3
            )
        )
        assertEquals(
            "Target not met",
            WeightliftingPresentation.targetResultLabel(
                reps = 10,
                sets = 3,
                targetReps = 12,
                targetSets = 3
            )
        )
    }

    @Test
    fun exercisePayloadsSupportAddEditAndReorder() {
        val create = WeightliftingExerciseCreateRequest(
            name = "Bench Press",
            targetReps = 12,
            targetSets = 3,
            weightIncrement = BigDecimal("2.5"),
            notes = "Main lift"
        )
        val edit = WeightliftingExerciseUpdateRequest(
            name = "Dumbbell Bench Press",
            targetReps = 10,
            targetSets = 4,
            weightIncrement = BigDecimal("5"),
            notes = "Incline next month"
        )
        val reorder = WeightliftingPresentation.buildReorderRequest(
            listOf(
                WeightliftingExercise(id = "a", name = "A"),
                WeightliftingExercise(id = "b", name = "B")
            )
        )

        assertEquals("Bench Press", create.name)
        assertEquals(BigDecimal("5"), edit.weightIncrement)
        assertEquals(1, reorder.exercises[0].displayOrder)
        assertEquals(2, reorder.exercises[1].displayOrder)
    }

    @Test
    fun clearRequestUsesExerciseWeekAndSlot() {
        val update = WeightliftingEntryUpdateRequest(
            workoutDate = "2026-08-04",
            weight = BigDecimal("45.5"),
            reps = 11,
            sets = 3,
            notes = "Edited",
            completed = true
        )
        val request = WeightliftingEntryClearRequest(
            exerciseId = "exercise-1",
            weekStart = "2026-08-03",
            workoutDaySlot = 2
        )

        assertEquals(BigDecimal("45.5"), update.weight)
        assertEquals(11, update.reps)
        assertEquals("exercise-1", request.exerciseId)
        assertEquals("2026-08-03", request.weekStart)
        assertEquals(2, request.workoutDaySlot)
    }

    @Test
    fun archiveLanguageDoesNotPresentHistoryDeletion() {
        assertEquals(
            "Archive exercise. History stays available.",
            WeightliftingPresentation.archiveLabel(active = true)
        )
        assertEquals("Restore exercise", WeightliftingPresentation.archiveLabel(active = false))
    }

    @Test
    fun mutationGatePreventsDuplicateSubmissionsUntilFinished() {
        val gate = WeightliftingMutationGate()

        assertTrue(gate.tryStart("save:exercise:1"))
        assertFalse(gate.tryStart("save:exercise:1"))
        assertTrue(gate.isRunning("save:exercise:1"))
        gate.finish("save:exercise:1")
        assertTrue(gate.tryStart("save:exercise:1"))
    }

    @Test
    fun weekGridExerciseHeaderAndCellsShareEffectiveColumnBoundary() {
        assertEquals(
            WeightliftingGridLayout.ExerciseColumnWidth - WeightliftingGridLayout.ColumnGap,
            WeightliftingGridLayout.EffectiveExerciseColumnWidth
        )
        assertEquals(120, WeightliftingGridLayout.EffectiveExerciseColumnWidth)
        assertEquals(118, WeightliftingGridLayout.DayColumnWidth)
    }

    @Test
    fun exerciseArchiveControlKeepsPhoneUsableIconButtonDimensions() {
        assertEquals(48, WeightliftingExerciseActionsLayout.ArchiveButtonSize)
        assertEquals(24, WeightliftingExerciseActionsLayout.ArchiveIconSize)
        assertTrue(
            WeightliftingExerciseActionsLayout.ArchiveButtonSize >=
                WeightliftingExerciseActionsLayout.ArchiveIconSize * 2
        )
    }

    @Test
    fun entryMutationStateIsScopedToSelectedExerciseAndDay() {
        val selected = WeightliftingCellSelection(
            exercise = WeightliftingExercise(id = "bench", name = "Bench Press"),
            day = WeightliftingDaySlot(slot = 1, label = "Day 1"),
            entry = null
        )
        val otherDay = selected.copy(day = WeightliftingDaySlot(slot = 2, label = "Day 2"))
        val otherExercise = selected.copy(exercise = WeightliftingExercise(id = "squat", name = "Squat"))

        val savingSelected = WeightliftingUiState(
            mutationInProgress = WeightliftingMutationKeys.entrySave("bench", 1)
        )

        assertTrue(savingSelected.isEntrySaveInProgress(selected))
        assertFalse(savingSelected.isEntrySaveInProgress(otherDay))
        assertFalse(savingSelected.isEntrySaveInProgress(otherExercise))
        assertFalse(savingSelected.isEntryClearInProgress(selected))
    }

    @Test
    fun failedEntryMutationCanReturnToIdleAndRetry() {
        val key = WeightliftingMutationKeys.entrySave("bench", 1)
        val gate = WeightliftingMutationGate()

        assertTrue(gate.tryStart(key))
        gate.finish(key)

        val recoveredState = WeightliftingUiState(
            selectedCell = WeightliftingCellSelection(
                exercise = WeightliftingExercise(id = "bench", name = "Bench Press"),
                day = WeightliftingDaySlot(slot = 1, label = "Day 1"),
                entry = null
            ),
            mutationInProgress = null,
            entryDialogErrorMessage = "Unable to reach RemiHub",
            errorMessage = "Unable to reach RemiHub"
        )

        assertFalse(recoveredState.isEntrySaveInProgress(recoveredState.selectedCell!!))
        assertEquals("Unable to reach RemiHub", recoveredState.entryDialogErrorMessage)
        assertTrue(gate.tryStart(key))
    }

    @Test
    fun successfulEntryMutationClearsDialogErrorAndSelection() {
        val savedState = WeightliftingUiState(
            selectedCell = null,
            mutationInProgress = null,
            entryDialogErrorMessage = null,
            successMessage = "Workout entry saved."
        )

        assertNull(savedState.selectedCell)
        assertNull(savedState.entryDialogErrorMessage)
        assertEquals("Workout entry saved.", savedState.successMessage)
    }

    @Test
    fun scheduledLiftingEntryRequestCarriesFitnessScheduledWorkoutId() {
        val selection = WeightliftingCellSelection(
            exercise = WeightliftingExercise(id = "bench", name = "Bench Press"),
            day = WeightliftingDaySlot(slot = 3, label = "Friday", date = "2026-08-28"),
            entry = null
        )

        val request = WeightliftingPresentation.buildEntryUpsertRequest(
            selection = selection,
            weekStart = "2026-08-24",
            weight = BigDecimal("50"),
            reps = 12,
            sets = 3,
            notes = " ",
            completed = true,
            fitnessScheduledWorkoutId = "scheduled-1",
            fitnessScheduledWorkoutDate = "2026-08-28"
        )

        assertEquals("bench", request.exerciseId)
        assertEquals("2026-08-28", request.workoutDate)
        assertEquals("scheduled-1", request.fitnessScheduledWorkoutId)
        assertNull(request.notes)
        assertTrue(WeightliftingPresentation.isScheduledFitnessContext("scheduled-1"))

        val savedState = WeightliftingUiState(
            fitnessScheduledWorkoutId = "scheduled-1",
            scheduledWorkoutCompleted = false
        ).withEntrySaved()

        assertFalse(savedState.scheduledWorkoutCompleted)
    }

    @Test
    fun unscheduledLiftingEntryRequestDoesNotRequireFitnessId() {
        val selection = WeightliftingCellSelection(
            exercise = WeightliftingExercise(id = "bench", name = "Bench Press"),
            day = WeightliftingDaySlot(slot = 1, label = "Day 1"),
            entry = null
        )

        val request = WeightliftingPresentation.buildEntryUpsertRequest(
            selection = selection,
            weekStart = "2026-08-24",
            weight = BigDecimal("50"),
            reps = 12,
            sets = 3,
            notes = "Done",
            completed = true,
            fitnessScheduledWorkoutId = null,
            fitnessScheduledWorkoutDate = null
        )

        assertNull(request.fitnessScheduledWorkoutId)
        assertFalse(WeightliftingPresentation.isScheduledFitnessContext(null))
        assertFalse(request.fitnessScheduledWorkoutId != null)
    }

    @Test
    fun scheduledLiftingEntryRequestOmitsFitnessIdForAnotherDayOrWeek() {
        val matchingExercise = WeightliftingExercise(id = "bench", name = "Bench Press")
        val anotherDaySelection = WeightliftingCellSelection(
            exercise = matchingExercise,
            day = WeightliftingDaySlot(slot = 2, label = "Wednesday", date = "2026-08-27"),
            entry = null
        )
        val anotherWeekSelection = WeightliftingCellSelection(
            exercise = matchingExercise,
            day = WeightliftingDaySlot(slot = 3, label = "Friday", date = "2026-09-04"),
            entry = null
        )

        val anotherDayRequest = WeightliftingPresentation.buildEntryUpsertRequest(
            selection = anotherDaySelection,
            weekStart = "2026-08-24",
            weight = BigDecimal("50"),
            reps = 12,
            sets = 3,
            notes = null,
            completed = true,
            fitnessScheduledWorkoutId = "scheduled-1",
            fitnessScheduledWorkoutDate = "2026-08-28"
        )
        val anotherWeekRequest = WeightliftingPresentation.buildEntryUpsertRequest(
            selection = anotherWeekSelection,
            weekStart = "2026-08-31",
            weight = BigDecimal("50"),
            reps = 12,
            sets = 3,
            notes = null,
            completed = true,
            fitnessScheduledWorkoutId = "scheduled-1",
            fitnessScheduledWorkoutDate = "2026-08-28"
        )

        assertNull(anotherDayRequest.fitnessScheduledWorkoutId)
        assertNull(anotherWeekRequest.fitnessScheduledWorkoutId)
        assertNull(
            WeightliftingPresentation.scheduledLinkageForWorkoutDate(
                fitnessScheduledWorkoutId = "scheduled-1",
                fitnessScheduledWorkoutDate = "2026-08-28",
                workoutDate = "2026-08-27"
            )
        )
    }

    @Test
    fun explicitScheduledFitnessCompletionEmitsNavigationSignalOnlyAfterSuccess() {
        val scheduledState = WeightliftingUiState(
            fitnessScheduledWorkoutId = "scheduled-1",
            scheduledWorkoutCompleted = false
        )

        val completedState = scheduledState.withScheduledFitnessWorkoutCompleted()
        val failedCompletionState = scheduledState.copy(errorMessage = "Fitness request failed")

        assertTrue(completedState.scheduledWorkoutCompleted)
        assertEquals("Workout completed.", completedState.successMessage)
        assertFalse(failedCompletionState.scheduledWorkoutCompleted)
    }

    @Test
    fun gridRefreshResultDoesNotRestartCompletedEntryMutation() {
        val settings = WeightliftingSettings(
            weightUnit = "lb",
            defaultWeightIncrement = BigDecimal("5"),
            defaultTargetReps = 12,
            defaultSets = 3,
            days = listOf(
                WeightliftingDaySlot(slot = 1, label = "Push"),
                WeightliftingDaySlot(slot = 2, label = "Pull"),
                WeightliftingDaySlot(slot = 3, label = "Legs")
            )
        )
        val grid = WeightliftingWeeklyGrid(
            weekStart = "2026-08-03",
            weightUnit = "lb",
            days = settings.days,
            exercises = listOf(WeightliftingExercise(id = "bench", name = "Bench Press"))
        )
        val idleAfterSave = WeightliftingUiState(
            mutationInProgress = null,
            successMessage = "Workout entry saved."
        )

        val refreshed = idleAfterSave.withRefreshedGrid(settings, grid)

        assertNull(refreshed.mutationInProgress)
        assertEquals("Workout entry saved.", refreshed.successMessage)
        assertEquals(settings, refreshed.settings)
        assertEquals(grid, refreshed.grid)
    }

    @Test
    fun archivedExerciseRefreshDoesNotRestartCompletedMutation() {
        val idleAfterArchive = WeightliftingUiState(
            mutationInProgress = null,
            successMessage = "Exercise archived."
        )
        val archivedExercises = listOf(
            WeightliftingExercise(id = "press", name = "Shoulder Press", active = false)
        )

        val refreshed = idleAfterArchive.withArchivedExercises(archivedExercises)

        assertNull(refreshed.mutationInProgress)
        assertEquals("Exercise archived.", refreshed.successMessage)
        assertEquals(archivedExercises, refreshed.archivedExercises)
    }

    @Test
    fun uiStateRepresentsLoadingEmptyAndErrorStates() {
        val loading = WeightliftingUiState(isInitialLoading = true)
        val empty = WeightliftingUiState(
            isInitialLoading = false,
            grid = WeightliftingWeeklyGrid(
                weekStart = "2026-08-03",
                days = listOf(
                    WeightliftingDaySlot(slot = 1, label = "A"),
                    WeightliftingDaySlot(slot = 2, label = "B"),
                    WeightliftingDaySlot(slot = 3, label = "C")
                ),
                exercises = emptyList()
            )
        )
        val error = WeightliftingUiState(
            isInitialLoading = false,
            errorMessage = "Unable to reach RemiHub"
        )

        assertTrue(loading.isInitialLoading)
        assertTrue(empty.grid!!.exercises.isEmpty())
        assertEquals("Unable to reach RemiHub", error.errorMessage)
    }

    @Test
    fun settingsUpdateSendsOnlyEditableDaySlotFields() {
        val request = WeightliftingSettingsUpdateRequest(
            weightUnit = "lb",
            defaultWeightIncrement = BigDecimal("5"),
            defaultTargetReps = 12,
            defaultSets = 3,
            days = listOf(
                WeightliftingDaySlotUpdateRequest(slot = 1, label = "Push", weekday = "monday"),
                WeightliftingDaySlotUpdateRequest(slot = 2, label = "Pull", weekday = "wednesday"),
                WeightliftingDaySlotUpdateRequest(slot = 3, label = "Legs", weekday = "friday")
            )
        )

        val json = gson.toJson(request)

        assertTrue(json.contains("\"weight_unit\""))
        assertTrue(json.contains("\"default_weight_increment\""))
        assertTrue(json.contains("\"weekday\""))
        assertFalse(json.contains("\"date\""))
    }
}
