package com.alex.remihub.weightlifting

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate

enum class WeightliftingTab {
    Grid,
    Exercises,
    History,
    Settings
}

data class WeightliftingCellSelection(
    val exercise: WeightliftingExercise,
    val day: WeightliftingDaySlot,
    val entry: WeightliftingEntry?
)

data class WeightliftingUiState(
    val selectedWeekStart: LocalDate = WeightliftingPresentation.normalizeWeekStart(LocalDate.now()),
    val grid: WeightliftingWeeklyGrid? = null,
    val settings: WeightliftingSettings? = null,
    val archivedExercises: List<WeightliftingExercise> = emptyList(),
    val selectedHistory: WeightliftingExerciseHistory? = null,
    val selectedCell: WeightliftingCellSelection? = null,
    val editingExercise: WeightliftingExercise? = null,
    val selectedTab: WeightliftingTab = WeightliftingTab.Grid,
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val mutationInProgress: String? = null,
    val fitnessScheduledWorkoutId: String? = null,
    val fitnessScheduledWorkoutDate: String? = null,
    val scheduledWorkoutCompleted: Boolean = false,
    val entryDialogErrorMessage: String? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

class WeightliftingViewModel(
    private val repository: WeightliftingDataSource = WeightliftingRepository()
) : ViewModel() {
    private val _uiState = MutableStateFlow(WeightliftingUiState())
    val uiState: StateFlow<WeightliftingUiState> = _uiState.asStateFlow()
    private val mutationGate = WeightliftingMutationGate()

    init {
        refresh(initial = true)
    }

    fun selectTab(tab: WeightliftingTab) {
        _uiState.value = _uiState.value.copy(
            selectedTab = tab,
            errorMessage = null,
            successMessage = null
        )
        if (tab == WeightliftingTab.Exercises) {
            refreshArchived()
        }
    }

    fun refresh(initial: Boolean = false) {
        viewModelScope.launch {
            val week = _uiState.value.selectedWeekStart
            _uiState.value = _uiState.value.copy(
                isInitialLoading = initial,
                isRefreshing = !initial,
                errorMessage = null
            )
            try {
                val settings = repository.getSettings()
                val grid = repository.getWeeklyGrid(week.toString())
                _uiState.value = _uiState.value.copy(
                    settings = settings,
                    grid = grid,
                    isInitialLoading = false,
                    isRefreshing = false
                )
            } catch (throwable: Throwable) {
                _uiState.value = _uiState.value.copy(
                    isInitialLoading = false,
                    isRefreshing = false,
                    errorMessage = repository.userMessage(throwable)
                )
            }
        }
    }

    fun previousWeek() {
        setWeek(WeightliftingPresentation.previousWeek(_uiState.value.selectedWeekStart))
    }

    fun nextWeek() {
        setWeek(WeightliftingPresentation.nextWeek(_uiState.value.selectedWeekStart))
    }

    fun currentWeek() {
        setWeek(WeightliftingPresentation.normalizeWeekStart(LocalDate.now()))
    }

    fun configureFitnessScheduledWorkout(
        fitnessScheduledWorkoutId: String?,
        scheduledDate: String?
    ) {
        if (fitnessScheduledWorkoutId.isNullOrBlank()) return
        val parsedDate = scheduledDate?.let {
            runCatching { LocalDate.parse(it) }.getOrNull()
        }
        val scheduledWeek = parsedDate?.let { WeightliftingPresentation.normalizeWeekStart(it) }
        _uiState.value = _uiState.value.copy(
            fitnessScheduledWorkoutId = fitnessScheduledWorkoutId,
            fitnessScheduledWorkoutDate = scheduledDate,
            scheduledWorkoutCompleted = false,
            selectedWeekStart = scheduledWeek ?: _uiState.value.selectedWeekStart
        )
        if (scheduledWeek != null) {
            refresh(initial = false)
        }
    }

    fun consumeScheduledWorkoutCompleted() {
        _uiState.value = _uiState.value.copy(scheduledWorkoutCompleted = false)
    }

    private fun setWeek(weekStart: LocalDate) {
        _uiState.value = _uiState.value.copy(selectedWeekStart = weekStart)
        refresh(initial = false)
    }

    fun selectCell(exercise: WeightliftingExercise, day: WeightliftingDaySlot) {
        _uiState.value = _uiState.value.copy(
            selectedCell = WeightliftingCellSelection(
                exercise = exercise,
                day = day,
                entry = WeightliftingPresentation.cellFor(exercise, day)
            ),
            entryDialogErrorMessage = null,
            errorMessage = null,
            successMessage = null
        )
    }

    fun closeCellEditor() {
        _uiState.value = _uiState.value.copy(
            selectedCell = null,
            entryDialogErrorMessage = null
        )
    }

    fun editExercise(exercise: WeightliftingExercise?) {
        _uiState.value = _uiState.value.copy(
            editingExercise = exercise,
            errorMessage = null,
            successMessage = null
        )
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    fun saveEntry(
        selection: WeightliftingCellSelection,
        weight: BigDecimal,
        reps: Int,
        sets: Int?,
        notes: String?,
        completed: Boolean
    ) {
        val weekStart = _uiState.value.selectedWeekStart.toString()
        val key = WeightliftingMutationKeys.entrySave(selection.exercise.id, selection.day.slot)
        mutate(key) {
            val fitnessScheduledWorkoutId = _uiState.value.fitnessScheduledWorkoutId
            val fitnessScheduledWorkoutDate = _uiState.value.fitnessScheduledWorkoutDate
            repository.upsertEntry(
                WeightliftingPresentation.buildEntryUpsertRequest(
                    selection = selection,
                    weekStart = weekStart,
                    weight = weight,
                    reps = reps,
                    sets = sets,
                    notes = notes,
                    completed = completed,
                    fitnessScheduledWorkoutId = fitnessScheduledWorkoutId,
                    fitnessScheduledWorkoutDate = fitnessScheduledWorkoutDate
                )
            )
            _uiState.value = _uiState.value.withEntrySaved()
            refreshGridSilentlyAsync()
        }
    }

    fun completeScheduledFitnessWorkout() {
        val scheduledWorkoutId = _uiState.value.fitnessScheduledWorkoutId ?: return
        mutate(WeightliftingMutationKeys.FitnessComplete) {
            repository.completeFitnessScheduledWorkout(scheduledWorkoutId)
            _uiState.value = _uiState.value.withScheduledFitnessWorkoutCompleted()
        }
    }

    fun clearEntry(selection: WeightliftingCellSelection) {
        val weekStart = _uiState.value.selectedWeekStart.toString()
        val key = WeightliftingMutationKeys.entryClear(selection.exercise.id, selection.day.slot)
        mutate(key) {
            repository.clearEntry(
                WeightliftingEntryClearRequest(
                    exerciseId = selection.exercise.id,
                    weekStart = weekStart,
                    workoutDaySlot = selection.day.slot
                )
            )
            _uiState.value = _uiState.value.copy(
                selectedCell = null,
                entryDialogErrorMessage = null,
                successMessage = "Workout entry cleared."
            )
            refreshGridSilentlyAsync()
        }
    }

    fun saveExercise(
        existing: WeightliftingExercise?,
        name: String,
        targetReps: Int?,
        targetSets: Int?,
        weightIncrement: BigDecimal?,
        notes: String?
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Exercise name is required.")
            return
        }
        val key = existing?.let { WeightliftingMutationKeys.exercise(it.id) }
            ?: WeightliftingMutationKeys.newExercise()
        mutate(key) {
            if (existing == null) {
                repository.createExercise(
                    WeightliftingExerciseCreateRequest(
                        name = cleanName,
                        notes = notes?.takeIf { it.isNotBlank() },
                        targetReps = targetReps,
                        targetSets = targetSets,
                        weightIncrement = weightIncrement
                    )
                )
            } else {
                repository.updateExercise(
                    existing.id,
                    WeightliftingExerciseUpdateRequest(
                        name = cleanName,
                        notes = notes?.takeIf { it.isNotBlank() },
                        targetReps = targetReps,
                        targetSets = targetSets,
                        weightIncrement = weightIncrement
                    )
                )
            }
            _uiState.value = _uiState.value.copy(
                editingExercise = null,
                successMessage = if (existing == null) "Exercise added." else "Exercise updated."
            )
            refreshGridSilently()
            refreshArchived()
        }
    }

    fun moveExercise(exerciseId: String, direction: Int) {
        val grid = _uiState.value.grid ?: return
        val active = grid.exercises.toMutableList()
        val index = active.indexOfFirst { it.id == exerciseId }
        val target = index + direction
        if (index == -1 || target !in active.indices) return
        active[index] = active[target].also { active[target] = active[index] }
        val key = WeightliftingMutationKeys.reorder(exerciseId)
        mutate(key) {
            repository.reorderExercises(WeightliftingPresentation.buildReorderRequest(active))
            _uiState.value = _uiState.value.copy(successMessage = "Exercise order updated.")
            refreshGridSilently()
        }
    }

    fun archiveExercise(exerciseId: String) {
        val key = WeightliftingMutationKeys.archive(exerciseId)
        mutate(key) {
            repository.archiveExercise(exerciseId)
            _uiState.value = _uiState.value.copy(successMessage = "Exercise archived. History remains available.")
            refreshGridSilently()
            refreshArchived()
        }
    }

    fun restoreExercise(exerciseId: String) {
        val key = WeightliftingMutationKeys.restore(exerciseId)
        mutate(key) {
            repository.restoreExercise(exerciseId)
            _uiState.value = _uiState.value.copy(successMessage = "Exercise restored.")
            refreshGridSilently()
            refreshArchived()
        }
    }

    fun loadHistory(exerciseId: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                selectedTab = WeightliftingTab.History,
                isRefreshing = true,
                errorMessage = null
            )
            try {
                _uiState.value = _uiState.value.copy(
                    selectedHistory = repository.getExerciseHistory(exerciseId),
                    isRefreshing = false
                )
            } catch (throwable: Throwable) {
                _uiState.value = _uiState.value.copy(
                    isRefreshing = false,
                    errorMessage = repository.userMessage(throwable)
                )
            }
        }
    }

    fun saveSettings(request: WeightliftingSettingsUpdateRequest) {
        if (request.days.map { it.slot }.sorted() != listOf(1, 2, 3)) {
            _uiState.value = _uiState.value.copy(errorMessage = "Exactly three workout days are required.")
            return
        }
        if (request.days.any { it.label.isBlank() }) {
            _uiState.value = _uiState.value.copy(errorMessage = "Workout day labels are required.")
            return
        }
        mutate(WeightliftingMutationKeys.Settings) {
            val settings = repository.updateSettings(request)
            _uiState.value = _uiState.value.copy(
                settings = settings,
                successMessage = "Weightlifting settings saved."
            )
            refreshGridSilently()
        }
    }

    private fun refreshArchived() {
        viewModelScope.launch {
            try {
                val archivedExercises = repository.listExercises(includeArchived = true)
                    .filterNot { it.active }
                _uiState.update { state ->
                    state.withArchivedExercises(archivedExercises)
                }
            } catch (throwable: Throwable) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = repository.userMessage(throwable)
                )
            }
        }
    }

    private suspend fun refreshGridSilently() {
        val week = _uiState.value.selectedWeekStart
        val settings = repository.getSettings()
        val grid = repository.getWeeklyGrid(week.toString())
        _uiState.update { state ->
            state.withRefreshedGrid(settings, grid)
        }
    }

    private fun refreshGridSilentlyAsync() {
        viewModelScope.launch {
            try {
                refreshGridSilently()
            } catch (throwable: Throwable) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = repository.userMessage(throwable)
                )
            }
        }
    }

    private fun mutate(key: String, operation: suspend () -> Unit) {
        if (_uiState.value.mutationInProgress != null || !mutationGate.tryStart(key)) {
            val message = "A Weightlifting update is still finishing. Try again in a moment."
            _uiState.value = _uiState.value.copy(
                entryDialogErrorMessage = message.takeIf { key.startsWith("entry:") || key.startsWith("clear:") },
                errorMessage = message
            )
            return
        }
        _uiState.value = _uiState.value.copy(
            mutationInProgress = key,
            entryDialogErrorMessage = null,
            errorMessage = null,
            successMessage = null
        )
        viewModelScope.launch {
            try {
                operation()
            } catch (throwable: Throwable) {
                val message = repository.userMessage(throwable)
                _uiState.value = _uiState.value.copy(
                    entryDialogErrorMessage = message.takeIf { key.startsWith("entry:") || key.startsWith("clear:") },
                    errorMessage = message
                )
            } finally {
                mutationGate.finish(key)
                _uiState.value = _uiState.value.copy(mutationInProgress = null)
            }
        }
    }
}

internal fun WeightliftingUiState.withRefreshedGrid(
    settings: WeightliftingSettings,
    grid: WeightliftingWeeklyGrid
): WeightliftingUiState {
    return copy(
        settings = settings,
        grid = grid
    )
}

internal fun WeightliftingUiState.withArchivedExercises(
    archivedExercises: List<WeightliftingExercise>
): WeightliftingUiState {
    return copy(archivedExercises = archivedExercises)
}

internal fun WeightliftingUiState.withEntrySaved(): WeightliftingUiState {
    return copy(
        selectedCell = null,
        entryDialogErrorMessage = null,
        scheduledWorkoutCompleted = false,
        successMessage = "Workout entry saved."
    )
}

internal fun WeightliftingUiState.withScheduledFitnessWorkoutCompleted(): WeightliftingUiState {
    return copy(
        scheduledWorkoutCompleted = true,
        successMessage = "Workout completed."
    )
}
