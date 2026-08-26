package com.alex.remihub.fitness

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun FitnessScreen(
    viewModel: FitnessViewModel = viewModel(),
    refreshToken: Int = 0,
    onStartScheduledLifting: (String, String) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(refreshToken) {
        if (refreshToken > 0) {
            viewModel.refresh()
        }
    }
    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { snackbarHostState.showSnackbar(it) }
    }
    LaunchedEffect(state.successMessage) {
        state.successMessage?.let { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp)
        ) {
            Text(
                text = "Fitness",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "What am I supposed to do today?",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f)
            )

            Spacer(modifier = Modifier.height(16.dp))

            DateNavigation(
                state = state,
                onPreviousDay = viewModel::previousDay,
                onNextDay = viewModel::nextDay,
                onToday = viewModel::today,
                onRefresh = { viewModel.refresh() }
            )

            Spacer(modifier = Modifier.height(16.dp))

            when {
                state.isInitialLoading -> LoadingState()
                state.isRefreshing && state.workouts.isEmpty() -> LoadingState()
                state.errorMessage != null && state.workouts.isEmpty() -> RetryState(onRetry = { viewModel.refresh() })
                state.workouts.isEmpty() -> EmptyState()
                else -> WorkoutList(
                    state = state,
                    onStartScheduledLifting = { workout ->
                        viewModel.startScheduledLifting(workout, onStartScheduledLifting)
                    },
                    onStartRunning = viewModel::openRunningCompletion,
                    onSkip = viewModel::confirmSkip
                )
            }
        }
    }

    state.runningWorkout?.let { workout ->
        RunningCompletionDialog(
            workout = workout,
            saveInProgress = state.isRunningCompletionInProgress(workout),
            errorMessage = state.runningDialogErrorMessage,
            onDismiss = viewModel::closeRunningCompletion,
            onSave = { completedDistance, durationSeconds, notes ->
                viewModel.submitRunningCompletion(workout, completedDistance, durationSeconds, notes)
            }
        )
    }

    state.skipWorkout?.let { workout ->
        SkipConfirmationDialog(
            workout = workout,
            skipInProgress = state.isSkipInProgress(workout),
            onDismiss = viewModel::closeSkipConfirmation,
            onSkip = { viewModel.skip(workout) }
        )
    }
}

@Composable
private fun DateNavigation(
    state: FitnessUiState,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onToday: () -> Unit,
    onRefresh: () -> Unit
) {
    val enabled = !state.isRefreshing && state.mutationInProgress == null
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        IconButton(onClick = onPreviousDay, enabled = enabled) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Previous day")
        }
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = FitnessPresentation.dateLabel(state.selectedDate),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (!FitnessPresentation.isTodaySelected(state.selectedDate, java.time.LocalDate.now())) {
                TextButton(onClick = onToday, enabled = enabled) {
                    Text("Today")
                }
            }
        }
        IconButton(onClick = onNextDay, enabled = enabled) {
            Icon(Icons.Default.ArrowForward, contentDescription = "Next day")
        }
        IconButton(onClick = onRefresh, enabled = enabled) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh Fitness")
        }
    }
}

@Composable
private fun WorkoutList(
    state: FitnessUiState,
    onStartScheduledLifting: (FitnessScheduledWorkout) -> Unit,
    onStartRunning: (FitnessScheduledWorkout) -> Unit,
    onSkip: (FitnessScheduledWorkout) -> Unit
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(state.workouts, key = { it.id }) { workout ->
            ScheduledWorkoutCard(
                workout = workout,
                mutationInProgress = state.mutationInProgress != null,
                onStartScheduledLifting = onStartScheduledLifting,
                onStartRunning = onStartRunning,
                onSkip = onSkip
            )
        }
    }
}

@Composable
private fun ScheduledWorkoutCard(
    workout: FitnessScheduledWorkout,
    mutationInProgress: Boolean,
    onStartScheduledLifting: (FitnessScheduledWorkout) -> Unit,
    onStartRunning: (FitnessScheduledWorkout) -> Unit,
    onSkip: (FitnessScheduledWorkout) -> Unit
) {
    val planned = FitnessPresentation.isPlanned(workout)
    val colors = if (planned) {
        CardDefaults.cardColors()
    } else {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = colors
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (workout.type == FitnessWorkoutTypes.Lifting) {
                        Icons.Default.FitnessCenter
                    } else {
                        Icons.Default.DirectionsRun
                    },
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = workout.workoutName.ifBlank { "Scheduled workout" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${FitnessPresentation.typeLabel(workout.type)} - ${workout.scheduledDate}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                AssistChip(
                    onClick = {},
                    label = { Text(FitnessPresentation.statusLabel(workout.status)) }
                )
            }

            FitnessPresentation.formatDistance(workout.plannedDistanceMiles)?.let {
                Text("Planned distance: $it")
            }
            workout.runningResult?.completedDistanceMiles?.let {
                Text("Completed distance: ${FitnessPresentation.formatDistance(it)}")
            }

            if (planned) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (workout.type == FitnessWorkoutTypes.Lifting) {
                                onStartScheduledLifting(workout)
                            } else {
                                onStartRunning(workout)
                            }
                        },
                        enabled = !mutationInProgress && FitnessPresentation.canExecute(workout)
                    ) {
                        Text(if (workout.type == FitnessWorkoutTypes.Lifting) "Lift" else "Record run")
                    }
                    OutlinedButton(
                        onClick = { onSkip(workout) },
                        enabled = !mutationInProgress
                    ) {
                        Text("Skip")
                    }
                }
            }
        }
    }
}

@Composable
private fun RunningCompletionDialog(
    workout: FitnessScheduledWorkout,
    saveInProgress: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (java.math.BigDecimal?, Int?, String) -> Unit
) {
    var distance by remember(workout.id) {
        mutableStateOf(FitnessPresentation.formatDistance(workout.plannedDistanceMiles)?.removeSuffix(" mi").orEmpty())
    }
    var minutes by remember(workout.id) { mutableStateOf("") }
    var seconds by remember(workout.id) { mutableStateOf("") }
    var notes by remember(workout.id) { mutableStateOf("") }
    val parsedDistance = FitnessPresentation.parseDistance(distance)
    val durationSeconds = FitnessPresentation.parseDurationSeconds(minutes, seconds)

    AlertDialog(
        onDismissRequest = { if (!saveInProgress) onDismiss() },
        title = { Text(workout.workoutName.ifBlank { "Record run" }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Scheduled: ${workout.scheduledDate}")
                FitnessPresentation.formatDistance(workout.plannedDistanceMiles)?.let {
                    Text("Planned: $it")
                }
                OutlinedTextField(
                    value = distance,
                    onValueChange = { distance = it },
                    label = { Text("Completed distance (miles)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minutes,
                        onValueChange = { minutes = it },
                        label = { Text("Minutes") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = seconds,
                        onValueChange = { seconds = it },
                        label = { Text("Seconds") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                errorMessage?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(parsedDistance, durationSeconds, notes) },
                enabled = !saveInProgress
            ) {
                Text(if (saveInProgress) "Saving" else "Save run")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saveInProgress) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun SkipConfirmationDialog(
    workout: FitnessScheduledWorkout,
    skipInProgress: Boolean,
    onDismiss: () -> Unit,
    onSkip: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!skipInProgress) onDismiss() },
        title = { Text("Skip workout?") },
        text = { Text("Skip ${workout.workoutName.ifBlank { "this workout" }} scheduled for ${workout.scheduledDate}.") },
        confirmButton = {
            Button(onClick = onSkip, enabled = !skipInProgress) {
                Text(if (skipInProgress) "Skipping" else "Skip")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !skipInProgress) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun LoadingState() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator()
        Spacer(modifier = Modifier.height(12.dp))
        Text("Loading Fitness")
    }
}

@Composable
private fun EmptyState() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "No scheduled workouts for this day.",
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun RetryState(onRetry: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3F3))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Unable to load Fitness.", color = MaterialTheme.colorScheme.error)
            Button(onClick = onRetry) {
                Text("Retry")
            }
        }
    }
}
