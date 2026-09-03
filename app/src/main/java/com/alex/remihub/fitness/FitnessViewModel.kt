package com.alex.remihub.fitness

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate

data class FitnessUiState(
    val selectedActivityTab: FitnessActivityTab = FitnessActivityTab.Today,
    val selectedDate: LocalDate = LocalDate.now(),
    val workouts: List<FitnessScheduledWorkout> = emptyList(),
    val runningWeekStart: LocalDate = FitnessPresentation.weekStart(selectedDate),
    val runningWorkouts: List<FitnessScheduledWorkout> = emptyList(),
    val selectedRunningWorkoutId: String? = null,
    val runningRangeLoaded: Boolean = false,
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isRunningInitialLoading: Boolean = false,
    val isRunningRefreshing: Boolean = false,
    val mutationInProgress: String? = null,
    val scheduledLiftingContext: FitnessScheduledLiftingContext? = null,
    val runningWorkout: FitnessScheduledWorkout? = null,
    val garminCompletion: FitnessGarminCompletionUiState? = null,
    val skipWorkout: FitnessScheduledWorkout? = null,
    val historicalEfforts: HistoricalEffortsUiState? = null,
    val runningDialogErrorMessage: String? = null,
    val runningErrorMessage: String? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

data class FitnessGarminCompletionUiState(
    val scheduledWorkoutId: String,
    val workout: FitnessScheduledWorkout,
    val status: String,
    val candidates: List<FitnessGarminActivityCandidate> = emptyList(),
    val selectedActivityId: String? = null,
    val message: String? = null
)

object FitnessGarminUiStatuses {
    const val Lookup = "LOOKUP"
    const val NoMatch = "NO_MATCH"
    const val AmbiguousMatch = "AMBIGUOUS_MATCH"
    const val Error = "ERROR"
}

class FitnessViewModel(
    private val repository: FitnessDataSource = FitnessRepository(),
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val coroutineScope: CoroutineScope? = null
) : ViewModel() {
    private val _uiState = MutableStateFlow(initialFitnessState(todayProvider()))
    val uiState: StateFlow<FitnessUiState> = _uiState.asStateFlow()
    private val mutationGate = FitnessMutationGate()
    private var loadJob: Job? = null
    private var runningLoadJob: Job? = null
    private var historicalLoadJob: Job? = null
    private var loadGeneration: Int = 0
    private var runningLoadGeneration: Int = 0
    private var historicalLoadGeneration: Int = 0

    init {
        refresh(initial = true)
    }

    fun refresh(initial: Boolean = false) {
        if (_uiState.value.selectedActivityTab == FitnessActivityTab.Running) {
            loadRunningWeek(_uiState.value.runningWeekStart, initial)
        } else {
            loadDate(_uiState.value.selectedDate, initial)
        }
    }

    fun selectActivityTab(tab: FitnessActivityTab) {
        closeHistoricalEfforts()
        _uiState.value = _uiState.value.copy(
            selectedActivityTab = tab,
            runningErrorMessage = null,
            errorMessage = null,
            successMessage = null
        )
        if (tab == FitnessActivityTab.Running && !_uiState.value.runningRangeLoaded) {
            loadRunningWeek(_uiState.value.runningWeekStart, initial = true)
        }
    }

    fun returnToTodayFromActivityTab() {
        _uiState.value = _uiState.value.copy(
            selectedActivityTab = FitnessActivityTab.Today,
            errorMessage = null,
            runningErrorMessage = null,
            successMessage = null
        )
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

    fun previousRunningWeek() {
        loadRunningWeek(FitnessPresentation.previousWeek(_uiState.value.runningWeekStart), initial = false)
    }

    fun nextRunningWeek() {
        loadRunningWeek(FitnessPresentation.nextWeek(_uiState.value.runningWeekStart), initial = false)
    }

    fun currentRunningWeek() {
        loadRunningWeek(FitnessPresentation.weekStart(todayProvider()), initial = false)
    }

    fun selectRunningWorkout(workout: FitnessScheduledWorkout) {
        if (workout.type != FitnessWorkoutTypes.Running) return
        _uiState.value = _uiState.value.copy(
            selectedRunningWorkoutId = workout.id,
            runningErrorMessage = null,
            errorMessage = null,
            successMessage = null
        )
    }

    fun openHistoricalEfforts(workout: FitnessScheduledWorkout) {
        _uiState.value = _uiState.value.withHistoricalEffortsLoading(
            referenceScheduledWorkoutId = workout.id,
            limit = HistoricalEffortsLimit.Five,
            initial = true,
            referenceWorkoutName = workout.workoutName
        )
        loadHistoricalEfforts(workout.id, workout.workoutName, HistoricalEffortsLimit.Five, initial = true)
    }

    fun closeHistoricalEfforts() {
        historicalLoadJob?.cancel()
        historicalLoadGeneration += 1
        _uiState.value = _uiState.value.copy(historicalEfforts = null)
    }

    fun retryHistoricalEfforts() {
        val historical = _uiState.value.historicalEfforts ?: return
        loadHistoricalEfforts(
            scheduledWorkoutId = historical.referenceScheduledWorkoutId,
            workoutName = historical.referenceWorkoutName,
            limit = historical.limit,
            initial = historical.data == null
        )
    }

    fun selectHistoricalEffortsLimit(limit: HistoricalEffortsLimit) {
        val historical = _uiState.value.historicalEfforts ?: return
        if (historical.limit == limit && !historical.isRefreshing && !historical.isInitialLoading) return
        _uiState.value = _uiState.value.withHistoricalEffortsLoading(
            referenceScheduledWorkoutId = historical.referenceScheduledWorkoutId,
            limit = limit,
            initial = historical.data == null,
            referenceWorkoutName = historical.referenceWorkoutName
        )
        loadHistoricalEfforts(
            historical.referenceScheduledWorkoutId,
            historical.referenceWorkoutName,
            limit,
            initial = historical.data == null
        )
    }

    fun selectHistoricalMetric(metricKey: String) {
        val historical = _uiState.value.historicalEfforts ?: return
        val data = historical.data ?: return
        if (data.metrics.none { it.key == metricKey }) return
        _uiState.value = _uiState.value.copy(
            historicalEfforts = historical.copy(selectedMetricKey = metricKey)
        )
    }

    fun openRunningCompletion(workout: FitnessScheduledWorkout) {
        if (!FitnessPresentation.canStartMutation(_uiState.value)) return
        if (!FitnessPresentation.canCompleteWithGarmin(workout)) {
            return
        }
        attemptGarminCompletion(workout)
    }

    fun attemptGarminCompletion(workout: FitnessScheduledWorkout) {
        if (!FitnessPresentation.canStartMutation(_uiState.value)) return
        if (!FitnessPresentation.canCompleteWithGarmin(workout)) {
            return
        }
        _uiState.value = _uiState.value.withGarminLookup(workout)
        val key = FitnessMutationKeys.garminComplete(workout.id)
        mutate(
            key = key,
            dialogError = false,
            refreshOnFailure = false,
            onError = {
                _uiState.value = _uiState.value.withGarminError(
                    workout = workout,
                    message = FitnessPresentation.garminRecoverableErrorMessage(workout)
                )
            }
        ) {
            val response = repository.completeScheduledWorkoutWithGarmin(workout.id)
            handleGarminCompletionResponse(workout, response)
        }
    }

    fun completeRunningWithoutGarmin(workout: FitnessScheduledWorkout) {
        if (!FitnessPresentation.canStartMutation(_uiState.value)) return
        if (!FitnessPresentation.canExecute(workout) || workout.type != FitnessWorkoutTypes.Running) {
            return
        }
        _uiState.value = _uiState.value.copy(
            runningWorkout = workout,
            garminCompletion = null,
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

    fun closeGarminCompletion() {
        if (_uiState.value.mutationInProgress != null) return
        _uiState.value = _uiState.value.copy(garminCompletion = null)
    }

    fun selectGarminCandidate(activityId: String) {
        if (_uiState.value.mutationInProgress != null) return
        _uiState.value = _uiState.value.withSelectedGarminCandidate(activityId)
    }

    fun submitGarminSelection(workout: FitnessScheduledWorkout) {
        if (!FitnessPresentation.canStartMutation(_uiState.value)) return
        if (!FitnessPresentation.canCompleteWithGarmin(workout)) {
            return
        }
        val activityId = _uiState.value.garminCompletion
            ?.takeIf { it.scheduledWorkoutId == workout.id }
            ?.selectedActivityId
            ?: return
        val key = FitnessMutationKeys.garminSelection(workout.id)
        mutate(
            key = key,
            dialogError = false,
            refreshOnFailure = false,
            onError = {
                _uiState.value = _uiState.value.withGarminError(
                    workout = workout,
                    message = FitnessPresentation.garminRecoverableErrorMessage(workout)
                )
            }
        ) {
            val response = repository.completeScheduledWorkoutWithGarminSelection(
                workout.id,
                FitnessGarminActivitySelectionRequest(activityId = activityId)
            )
            handleGarminCompletionResponse(workout, response)
        }
    }

    fun startScheduledLifting(workout: FitnessScheduledWorkout) {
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
            _uiState.value = _uiState.value.withScheduledLiftingHandoff(authoritative)
        }
    }

    fun completeScheduledLiftingHandoff() {
        _uiState.value = _uiState.value.withScheduledLiftingHandoffCompleted()
        refreshAuthoritativeAsync()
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
                garminCompletion = null,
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

    private fun loadHistoricalEfforts(
        scheduledWorkoutId: String,
        workoutName: String,
        limit: HistoricalEffortsLimit,
        initial: Boolean
    ) {
        historicalLoadJob?.cancel()
        val generation = ++historicalLoadGeneration
        historicalLoadJob = launchInFitnessScope {
            _uiState.value = _uiState.value.withHistoricalEffortsLoading(
                referenceScheduledWorkoutId = scheduledWorkoutId,
                limit = limit,
                initial = initial,
                referenceWorkoutName = workoutName
            )
            try {
                val data = repository.getHistoricalEfforts(scheduledWorkoutId, limit.queryValue)
                _uiState.value = _uiState.value.withHistoricalEffortsLoadSuccessIfCurrent(
                    referenceScheduledWorkoutId = scheduledWorkoutId,
                    limit = limit,
                    data = data,
                    responseGeneration = generation,
                    currentGeneration = historicalLoadGeneration
                )
            } catch (throwable: Throwable) {
                _uiState.value = _uiState.value.withHistoricalEffortsLoadErrorIfCurrent(
                    referenceScheduledWorkoutId = scheduledWorkoutId,
                    limit = limit,
                    message = repository.userMessage(throwable),
                    responseGeneration = generation,
                    currentGeneration = historicalLoadGeneration
                )
            }
        }
    }

    private fun loadDate(date: LocalDate, initial: Boolean) {
        loadJob?.cancel()
        val generation = ++loadGeneration
        loadJob = launchInFitnessScope {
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

    private fun loadRunningWeek(weekStart: LocalDate, initial: Boolean) {
        runningLoadJob?.cancel()
        val generation = ++runningLoadGeneration
        runningLoadJob = launchInFitnessScope {
            _uiState.value = _uiState.value.withRunningRangeLoading(weekStart, initial)
            try {
                val workouts = repository.listScheduledWorkouts(
                    startDate = weekStart.toString(),
                    endDate = FitnessPresentation.weekEnd(weekStart).toString()
                )
                _uiState.value = _uiState.value.withRunningRangeLoadSuccessIfCurrent(
                    weekStart = weekStart,
                    loadedWorkouts = workouts,
                    responseGeneration = generation,
                    currentGeneration = runningLoadGeneration
                )
            } catch (throwable: Throwable) {
                _uiState.value = _uiState.value.withRunningRangeLoadErrorIfCurrent(
                    weekStart = weekStart,
                    message = repository.userMessage(throwable),
                    responseGeneration = generation,
                    currentGeneration = runningLoadGeneration
                )
            }
        }
    }

    private suspend fun refreshAuthoritative() {
        val date = _uiState.value.selectedDate
        val workouts = repository.todayWorkouts(date.toString())
        _uiState.value = _uiState.value.withDateLoadSuccess(date, workouts)
    }

    private fun refreshAuthoritativeAsync() {
        launchInFitnessScope {
            try {
                refreshAuthoritative()
            } catch (throwable: Throwable) {
                _uiState.value = _uiState.value.copy(errorMessage = repository.userMessage(throwable))
            }
        }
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

    private suspend fun handleGarminCompletionResponse(
        workout: FitnessScheduledWorkout,
        response: FitnessGarminCompletionResponse
    ) {
        when (response.status) {
            FitnessGarminCompletionStatuses.Completed -> {
                val completedWorkout = response.workout ?: throw IllegalStateException("Garmin completion response missing workout")
                _uiState.value = _uiState.value.withGarminCompleted(completedWorkout).copy(
                    successMessage = "Workout saved."
                )
                refreshAuthoritativeBestEffort()
            }
            FitnessGarminCompletionStatuses.NoMatch -> {
                _uiState.value = _uiState.value.withGarminNoMatch(workout)
            }
            FitnessGarminCompletionStatuses.AmbiguousMatch -> {
                _uiState.value = _uiState.value.withGarminAmbiguous(workout, response.candidates)
            }
            else -> {
                _uiState.value = _uiState.value.withGarminError(
                    workout = workout,
                    message = FitnessPresentation.garminRecoverableErrorMessage(workout)
                )
            }
        }
    }

    private fun mutate(
        key: String,
        dialogError: Boolean,
        refreshOnFailure: Boolean = false,
        onError: ((String) -> Unit)? = null,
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
        runningLoadJob?.cancel()
        runningLoadGeneration += 1
        _uiState.value = _uiState.value.copy(
            mutationInProgress = key,
            isInitialLoading = false,
            isRefreshing = false,
            runningDialogErrorMessage = null,
            errorMessage = null,
            successMessage = null
        )
        launchInFitnessScope {
            try {
                operation()
            } catch (throwable: Throwable) {
                val message = repository.userMessage(throwable)
                if (onError != null) {
                    onError(message)
                } else {
                    _uiState.value = _uiState.value.copy(
                        runningDialogErrorMessage = message.takeIf { dialogError },
                        errorMessage = message
                    )
                }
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

    private fun launchInFitnessScope(block: suspend CoroutineScope.() -> Unit): Job {
        return (coroutineScope ?: viewModelScope).launch(block = block)
    }
}

fun FitnessUiState.isRunningCompletionInProgress(workout: FitnessScheduledWorkout): Boolean {
    return mutationInProgress == FitnessMutationKeys.runningComplete(workout.id)
}

fun FitnessUiState.isGarminCompletionInProgress(workout: FitnessScheduledWorkout): Boolean {
    return mutationInProgress == FitnessMutationKeys.garminComplete(workout.id) ||
        mutationInProgress == FitnessMutationKeys.garminSelection(workout.id)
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
        garminCompletion = null,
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

fun FitnessUiState.withRunningRangeLoading(weekStart: LocalDate, initial: Boolean): FitnessUiState {
    val rangeChanged = weekStart != runningWeekStart
    return copy(
        runningWeekStart = weekStart,
        runningWorkouts = if (rangeChanged) emptyList() else runningWorkouts,
        selectedRunningWorkoutId = if (rangeChanged) null else selectedRunningWorkoutId,
        runningRangeLoaded = false,
        isRunningInitialLoading = initial,
        isRunningRefreshing = !initial,
        runningErrorMessage = null
    )
}

fun FitnessUiState.withRunningRangeLoadSuccess(
    weekStart: LocalDate,
    loadedWorkouts: List<FitnessScheduledWorkout>
): FitnessUiState {
    if (weekStart != runningWeekStart) return this
    val runningOnly = FitnessPresentation.runningWorkoutsOnly(loadedWorkouts)
    val selectedId = selectedRunningWorkoutId
        ?.takeIf { id -> runningOnly.any { it.id == id } }
    return copy(
        runningWorkouts = runningOnly,
        selectedRunningWorkoutId = selectedId,
        runningRangeLoaded = true,
        isRunningInitialLoading = false,
        isRunningRefreshing = false,
        runningErrorMessage = null
    ).withValidatedDialogs()
}

fun FitnessUiState.withRunningRangeLoadSuccessIfCurrent(
    weekStart: LocalDate,
    loadedWorkouts: List<FitnessScheduledWorkout>,
    responseGeneration: Int,
    currentGeneration: Int
): FitnessUiState {
    if (responseGeneration != currentGeneration) return this
    return withRunningRangeLoadSuccess(weekStart, loadedWorkouts)
}

fun FitnessUiState.withRunningRangeLoadError(weekStart: LocalDate, message: String): FitnessUiState {
    if (weekStart != runningWeekStart) return this
    return copy(
        runningWorkouts = emptyList(),
        selectedRunningWorkoutId = null,
        runningRangeLoaded = true,
        isRunningInitialLoading = false,
        isRunningRefreshing = false,
        runningErrorMessage = message
    )
}

fun FitnessUiState.withRunningRangeLoadErrorIfCurrent(
    weekStart: LocalDate,
    message: String,
    responseGeneration: Int,
    currentGeneration: Int
): FitnessUiState {
    if (responseGeneration != currentGeneration) return this
    return withRunningRangeLoadError(weekStart, message)
}

fun FitnessUiState.withHistoricalEffortsLoading(
    referenceScheduledWorkoutId: String,
    limit: HistoricalEffortsLimit,
    initial: Boolean,
    referenceWorkoutName: String = ""
): FitnessUiState {
    val current = historicalEfforts
    val sameReference = current?.referenceScheduledWorkoutId == referenceScheduledWorkoutId
    return copy(
        historicalEfforts = HistoricalEffortsUiState(
            referenceScheduledWorkoutId = referenceScheduledWorkoutId,
            referenceWorkoutName = referenceWorkoutName,
            limit = limit,
            data = current?.data.takeIf { sameReference },
            selectedMetricKey = current?.selectedMetricKey.takeIf { sameReference },
            isInitialLoading = initial,
            isRefreshing = !initial,
            errorMessage = null
        ),
        selectedRunningWorkoutId = referenceScheduledWorkoutId,
        runningErrorMessage = null,
        errorMessage = null,
        successMessage = null
    )
}

fun FitnessUiState.withHistoricalEffortsLoadSuccess(
    referenceScheduledWorkoutId: String,
    limit: HistoricalEffortsLimit,
    data: HistoricalEffortsData
): FitnessUiState {
    val current = historicalEfforts ?: return this
    if (current.referenceScheduledWorkoutId != referenceScheduledWorkoutId || current.limit != limit) return this
    val selectedMetric = HistoricalEffortsPresentation.selectedMetricFor(
        data = data,
        currentSelectedKey = current.selectedMetricKey
    )
    return copy(
        historicalEfforts = current.copy(
            data = data,
            selectedMetricKey = selectedMetric?.key,
            isInitialLoading = false,
            isRefreshing = false,
            errorMessage = null
        )
    )
}

fun FitnessUiState.withHistoricalEffortsLoadSuccessIfCurrent(
    referenceScheduledWorkoutId: String,
    limit: HistoricalEffortsLimit,
    data: HistoricalEffortsData,
    responseGeneration: Int,
    currentGeneration: Int
): FitnessUiState {
    if (responseGeneration != currentGeneration) return this
    return withHistoricalEffortsLoadSuccess(referenceScheduledWorkoutId, limit, data)
}

fun FitnessUiState.withHistoricalEffortsLoadError(
    referenceScheduledWorkoutId: String,
    limit: HistoricalEffortsLimit,
    message: String
): FitnessUiState {
    val current = historicalEfforts ?: return this
    if (current.referenceScheduledWorkoutId != referenceScheduledWorkoutId || current.limit != limit) return this
    return copy(
        historicalEfforts = current.copy(
            isInitialLoading = false,
            isRefreshing = false,
            errorMessage = message
        )
    )
}

fun FitnessUiState.withHistoricalEffortsLoadErrorIfCurrent(
    referenceScheduledWorkoutId: String,
    limit: HistoricalEffortsLimit,
    message: String,
    responseGeneration: Int,
    currentGeneration: Int
): FitnessUiState {
    if (responseGeneration != currentGeneration) return this
    return withHistoricalEffortsLoadError(referenceScheduledWorkoutId, limit, message)
}

fun FitnessUiState.withScheduledLiftingHandoff(workout: FitnessScheduledWorkout): FitnessUiState {
    return copy(
        selectedActivityTab = FitnessActivityTab.Weightlifting,
        scheduledLiftingContext = FitnessScheduledLiftingContext(
            scheduledWorkoutId = workout.id,
            scheduledDate = workout.scheduledDate
        )
    )
}

fun FitnessUiState.withScheduledLiftingHandoffCompleted(): FitnessUiState {
    return copy(
        selectedActivityTab = FitnessActivityTab.Today,
        scheduledLiftingContext = null,
        successMessage = null,
        errorMessage = null
    )
}

fun FitnessUiState.withReconciledWorkout(workout: FitnessScheduledWorkout): FitnessUiState {
    return copy(
        workouts = workouts.map { current ->
            if (current.id == workout.id) workout else current
        },
        runningWorkouts = runningWorkouts.map { current ->
            if (current.id == workout.id) workout else current
        },
        selectedRunningWorkoutId = selectedRunningWorkoutId
            ?.takeIf { selectedId ->
                runningWorkouts.any { it.id == selectedId } || workout.id == selectedId
            }
    ).withValidatedDialogs()
}

fun FitnessUiState.withGarminLookup(workout: FitnessScheduledWorkout): FitnessUiState {
    return copy(
        garminCompletion = FitnessGarminCompletionUiState(
            scheduledWorkoutId = workout.id,
            workout = workout,
            status = FitnessGarminUiStatuses.Lookup
        ),
        runningWorkout = null,
        runningDialogErrorMessage = null,
        errorMessage = null,
        successMessage = null
    ).withValidatedDialogs()
}

fun FitnessUiState.withGarminNoMatch(workout: FitnessScheduledWorkout): FitnessUiState {
    return copy(
        garminCompletion = FitnessGarminCompletionUiState(
            scheduledWorkoutId = workout.id,
            workout = workout,
            status = FitnessGarminUiStatuses.NoMatch,
            message = FitnessPresentation.garminNoMatchMessage(workout)
        ),
        errorMessage = null
    ).withValidatedDialogs()
}

fun FitnessUiState.withGarminError(
    workout: FitnessScheduledWorkout,
    message: String
): FitnessUiState {
    return copy(
        garminCompletion = FitnessGarminCompletionUiState(
            scheduledWorkoutId = workout.id,
            workout = workout,
            status = FitnessGarminUiStatuses.Error,
            message = message
        ),
        errorMessage = null
    ).withValidatedDialogs()
}

fun FitnessUiState.withGarminAmbiguous(
    workout: FitnessScheduledWorkout,
    candidates: List<FitnessGarminActivityCandidate>
): FitnessUiState {
    return copy(
        garminCompletion = FitnessGarminCompletionUiState(
            scheduledWorkoutId = workout.id,
            workout = workout,
            status = FitnessGarminUiStatuses.AmbiguousMatch,
            candidates = candidates,
            selectedActivityId = null
        ),
        errorMessage = null
    ).withValidatedDialogs()
}

fun FitnessUiState.withSelectedGarminCandidate(activityId: String): FitnessUiState {
    val garminState = garminCompletion ?: return this
    if (garminState.candidates.none { it.activityId == activityId }) return this
    return copy(
        garminCompletion = garminState.copy(selectedActivityId = activityId)
    )
}

fun FitnessUiState.withGarminCompleted(workout: FitnessScheduledWorkout): FitnessUiState {
    return withReconciledWorkout(workout).copy(
        runningWorkout = null,
        garminCompletion = null,
        runningDialogErrorMessage = null
    )
}

fun FitnessUiState.withValidatedDialogs(): FitnessUiState {
    val knownWorkouts = (workouts + runningWorkouts).distinctBy { it.id }
    val runningStillPlanned = runningWorkout?.let { dialogWorkout ->
        knownWorkouts.any {
            it.id == dialogWorkout.id &&
                it.status == FitnessScheduledWorkoutStatuses.Planned &&
                it.type == FitnessWorkoutTypes.Running
        }
    } ?: true
    val garminStillPlanned = garminCompletion?.let { dialog ->
        knownWorkouts.any {
            it.id == dialog.scheduledWorkoutId &&
                it.status == FitnessScheduledWorkoutStatuses.Planned &&
                FitnessPresentation.canCompleteWithGarmin(it)
        }
    } ?: true
    val skipStillPlanned = skipWorkout?.let { dialogWorkout ->
        knownWorkouts.any {
            it.id == dialogWorkout.id &&
                it.status == FitnessScheduledWorkoutStatuses.Planned
        }
    } ?: true
    return copy(
        runningWorkout = runningWorkout.takeIf { runningStillPlanned },
        runningDialogErrorMessage = runningDialogErrorMessage.takeIf { runningStillPlanned },
        garminCompletion = garminCompletion.takeIf { garminStillPlanned },
        skipWorkout = skipWorkout.takeIf { skipStillPlanned }
    )
}
