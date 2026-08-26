package com.alex.remihub.fitness

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate

data class FitnessUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val workouts: List<FitnessScheduledWorkout> = emptyList(),
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val mutationInProgress: String? = null,
    val runningWorkout: FitnessScheduledWorkout? = null,
    val skipWorkout: FitnessScheduledWorkout? = null,
    val runningDialogErrorMessage: String? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

class FitnessViewModel(
    private val repository: FitnessDataSource = FitnessRepository(),
    private val todayProvider: () -> LocalDate = { LocalDate.now() }
) : ViewModel() {
    private val _uiState = MutableStateFlow(initialFitnessState(todayProvider()))
    val uiState: StateFlow<FitnessUiState> = _uiState.asStateFlow()
    private val mutationGate = FitnessMutationGate()
    private var loadJob: Job? = null
    private var loadGeneration: Int = 0

    init {
        refresh(initial = true)
    }

    fun refresh(initial: Boolean = false) {
        loadDate(_uiState.value.selectedDate, initial)
    }

    fun previousDay() {
        if (_uiState.value.mutationInProgress != null) return
        loadDate(FitnessPresentation.previousDay(_uiState.value.selectedDate), initial = false)
    }

    fun nextDay() {
        if (_uiState.value.mutationInProgress != null) return
        loadDate(FitnessPresentation.nextDay(_uiState.value.selectedDate), initial = false)
    }

    fun today() {
        if (_uiState.value.mutationInProgress != null) return
        loadDate(todayProvider(), initial = false)
    }

    fun openRunningCompletion(workout: FitnessScheduledWorkout) {
        if (!FitnessPresentation.canStartMutation(_uiState.value)) return
        if (!FitnessPresentation.canExecute(workout) || workout.type != FitnessWorkoutTypes.Running) {
            return
        }
        _uiState.value = _uiState.value.copy(
            runningWorkout = workout,
            runningDialogErrorMessage = null,
            errorMessage = null,
            successMessage = null
        )
    }

    fun closeRunningCompletion() {
        _uiState.value = _uiState.value.copy(
            runningWorkout = null,
            runningDialogErrorMessage = null
        )
    }

    fun startScheduledLifting(
        workout: FitnessScheduledWorkout,
        onReady: (String, String) -> Unit
    ) {
        if (!FitnessPresentation.canStartMutation(_uiState.value)) return
        if (!FitnessPresentation.canExecute(workout) || workout.type != FitnessWorkoutTypes.Lifting) {
            return
        }
        val key = FitnessMutationKeys.liftingStart(workout.id)
        mutate(key, dialogError = false, refreshOnFailure = true) {
            val authoritative = repository.getScheduledWorkout(workout.id)
            if (!FitnessPresentation.isPlanned(authoritative)) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = "This workout changed on the server.",
                    successMessage = null
                )
                refreshAuthoritative()
                return@mutate
            }
            if (!FitnessPresentation.canLaunchScheduledLifting(authoritative, _uiState.value.selectedDate)) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = "This workout moved to another day.",
                    successMessage = null
                )
                refreshAuthoritative()
                return@mutate
            }
            onReady(authoritative.id, authoritative.scheduledDate)
        }
    }

    fun confirmSkip(workout: FitnessScheduledWorkout) {
        if (!FitnessPresentation.canStartMutation(_uiState.value)) return
        if (!FitnessPresentation.isPlanned(workout)) return
        _uiState.value = _uiState.value.copy(
            skipWorkout = workout,
            errorMessage = null,
            successMessage = null
        )
    }

    fun closeSkipConfirmation() {
        _uiState.value = _uiState.value.copy(skipWorkout = null)
    }

    fun submitRunningCompletion(
        workout: FitnessScheduledWorkout,
        completedDistance: BigDecimal?,
        durationSeconds: Int?,
        notes: String
    ) {
        if (!FitnessPresentation.canStartMutation(_uiState.value)) return
        val validationError = FitnessPresentation.validateRunningCompletion(
            completedDistance,
            durationSeconds,
            notes
        )
        if (validationError != null) {
            _uiState.value = _uiState.value.copy(runningDialogErrorMessage = validationError)
            return
        }
        val key = FitnessMutationKeys.runningComplete(workout.id)
        mutate(key, dialogError = true, refreshOnFailure = true) {
            val completedWorkout = repository.completeScheduledWorkout(
                workout.id,
                FitnessWorkoutCompleteRequest(
                    running = FitnessRunningCompletionRequest(
                        completedDistanceMiles = requireNotNull(completedDistance),
                        durationSeconds = requireNotNull(durationSeconds),
                        notes = notes.takeIf { it.isNotBlank() }
                    )
                )
            )
            _uiState.value = _uiState.value.withReconciledWorkout(completedWorkout).copy(
                runningWorkout = null,
                runningDialogErrorMessage = null,
                successMessage = "Run saved."
            )
            refreshAuthoritativeBestEffort()
        }
    }

    fun skip(workout: FitnessScheduledWorkout) {
        if (!FitnessPresentation.canStartMutation(_uiState.value)) return
        val key = FitnessMutationKeys.skip(workout.id)
        mutate(key, dialogError = false, refreshOnFailure = true) {
            val skippedWorkout = repository.skipScheduledWorkout(workout.id)
            _uiState.value = _uiState.value.withReconciledWorkout(skippedWorkout).copy(
                skipWorkout = null,
                successMessage = "Workout skipped."
            )
            refreshAuthoritativeBestEffort()
        }
    }

    private fun loadDate(date: LocalDate, initial: Boolean) {
        loadJob?.cancel()
        val generation = ++loadGeneration
        loadJob = viewModelScope.launch {
            _uiState.value = _uiState.value.withDateLoading(date, initial)
            try {
                val workouts = repository.todayWorkouts(date.toString())
                _uiState.value = _uiState.value.withDateLoadSuccessIfCurrent(
                    date = date,
                    loadedWorkouts = workouts,
                    responseGeneration = generation,
                    currentGeneration = loadGeneration
                )
            } catch (throwable: Throwable) {
                _uiState.value = _uiState.value.withDateLoadErrorIfCurrent(
                    date = date,
                    message = repository.userMessage(throwable),
                    responseGeneration = generation,
                    currentGeneration = loadGeneration
                )
            }
        }
    }

    private suspend fun refreshAuthoritative() {
        val date = _uiState.value.selectedDate
        val workouts = repository.todayWorkouts(date.toString())
        _uiState.value = _uiState.value.withDateLoadSuccess(date, workouts)
    }

    private suspend fun refreshAuthoritativeBestEffort() {
        try {
            refreshAuthoritative()
        } catch (throwable: Throwable) {
            _uiState.value = _uiState.value.copy(
                isInitialLoading = false,
                isRefreshing = false,
                errorMessage = repository.userMessage(throwable)
            )
        }
    }

    private fun mutate(
        key: String,
        dialogError: Boolean,
        refreshOnFailure: Boolean = false,
        operation: suspend () -> Unit
    ) {
        if (!FitnessPresentation.canStartMutation(_uiState.value) || !mutationGate.tryStart(key)) {
            val message = "A Fitness update is still finishing. Try again in a moment."
            _uiState.value = _uiState.value.copy(
                runningDialogErrorMessage = message.takeIf { dialogError },
                errorMessage = message
            )
            return
        }
        loadJob?.cancel()
        loadGeneration += 1
        _uiState.value = _uiState.value.copy(
            mutationInProgress = key,
            isInitialLoading = false,
            isRefreshing = false,
            runningDialogErrorMessage = null,
            errorMessage = null,
            successMessage = null
        )
        viewModelScope.launch {
            try {
                operation()
            } catch (throwable: Throwable) {
                val message = repository.userMessage(throwable)
                _uiState.value = _uiState.value.copy(
                    runningDialogErrorMessage = message.takeIf { dialogError },
                    errorMessage = message
                )
                if (refreshOnFailure) {
                    runCatching { refreshAuthoritative() }
                        .onSuccess {
                            _uiState.value = _uiState.value.copy(
                                runningDialogErrorMessage = message.takeIf { dialogError },
                                errorMessage = message
                            )
                        }
                }
            } finally {
                mutationGate.finish(key)
                _uiState.value = _uiState.value.copy(mutationInProgress = null)
            }
        }
    }
}

fun FitnessUiState.isRunningCompletionInProgress(workout: FitnessScheduledWorkout): Boolean {
    return mutationInProgress == FitnessMutationKeys.runningComplete(workout.id)
}

fun FitnessUiState.isSkipInProgress(workout: FitnessScheduledWorkout): Boolean {
    return mutationInProgress == FitnessMutationKeys.skip(workout.id)
}

fun initialFitnessState(today: LocalDate): FitnessUiState {
    return FitnessUiState(selectedDate = today)
}

fun FitnessUiState.withDateLoading(date: LocalDate, initial: Boolean): FitnessUiState {
    val dateChanged = date != selectedDate
    return copy(
        selectedDate = date,
        workouts = if (dateChanged) emptyList() else workouts,
        isInitialLoading = initial,
        isRefreshing = !initial,
        runningWorkout = null,
        skipWorkout = null,
        runningDialogErrorMessage = null,
        errorMessage = null
    )
}

fun FitnessUiState.withDateLoadSuccess(
    date: LocalDate,
    loadedWorkouts: List<FitnessScheduledWorkout>
): FitnessUiState {
    if (date != selectedDate) return this
    return copy(
        workouts = loadedWorkouts,
        isInitialLoading = false,
        isRefreshing = false,
        errorMessage = null
    ).withValidatedDialogs()
}

fun FitnessUiState.withDateLoadSuccessIfCurrent(
    date: LocalDate,
    loadedWorkouts: List<FitnessScheduledWorkout>,
    responseGeneration: Int,
    currentGeneration: Int
): FitnessUiState {
    if (responseGeneration != currentGeneration) return this
    return withDateLoadSuccess(date, loadedWorkouts)
}

fun FitnessUiState.withDateLoadError(date: LocalDate, message: String): FitnessUiState {
    if (date != selectedDate) return this
    return copy(
        workouts = emptyList(),
        isInitialLoading = false,
        isRefreshing = false,
        errorMessage = message
    )
}

fun FitnessUiState.withDateLoadErrorIfCurrent(
    date: LocalDate,
    message: String,
    responseGeneration: Int,
    currentGeneration: Int
): FitnessUiState {
    if (responseGeneration != currentGeneration) return this
    return withDateLoadError(date, message)
}

fun FitnessUiState.withReconciledWorkout(workout: FitnessScheduledWorkout): FitnessUiState {
    return copy(
        workouts = workouts.map { current ->
            if (current.id == workout.id) workout else current
        }
    ).withValidatedDialogs()
}

fun FitnessUiState.withValidatedDialogs(): FitnessUiState {
    val runningStillPlanned = runningWorkout?.let { dialogWorkout ->
        workouts.any {
            it.id == dialogWorkout.id &&
                it.status == FitnessScheduledWorkoutStatuses.Planned &&
                it.type == FitnessWorkoutTypes.Running
        }
    } ?: true
    val skipStillPlanned = skipWorkout?.let { dialogWorkout ->
        workouts.any {
            it.id == dialogWorkout.id &&
                it.status == FitnessScheduledWorkoutStatuses.Planned
        }
    } ?: true
    return copy(
        runningWorkout = runningWorkout.takeIf { runningStillPlanned },
        runningDialogErrorMessage = runningDialogErrorMessage.takeIf { runningStillPlanned },
        skipWorkout = skipWorkout.takeIf { skipStillPlanned }
    )
}
