package com.alex.remihub.weightlifting

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Paint
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import java.math.BigDecimal
import kotlin.math.max

@Composable
fun WeightliftingScreen(
    viewModel: WeightliftingViewModel = viewModel(),
    fitnessScheduledWorkoutId: String? = null,
    scheduledDate: String? = null,
    onScheduledWorkoutCompleted: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val displayPreferences = remember(context) { WeightliftingDisplayPreferences(context) }
    val keepScreenOn by displayPreferences.keepScreenOn.collectAsState(initial = false)
    val scope = rememberCoroutineScope()
    KeepScreenOnEffect(keepScreenOn)

    LaunchedEffect(fitnessScheduledWorkoutId, scheduledDate) {
        viewModel.configureFitnessScheduledWorkout(fitnessScheduledWorkoutId, scheduledDate)
    }

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { snackbarHostState.showSnackbar(it) }
    }
    LaunchedEffect(state.successMessage) {
        state.successMessage?.let { snackbarHostState.showSnackbar(it) }
    }
    LaunchedEffect(state.scheduledWorkoutCompleted) {
        if (state.scheduledWorkoutCompleted) {
            viewModel.consumeScheduledWorkoutCompleted()
            onScheduledWorkoutCompleted?.invoke()
        }
    }

    Scaffold(
        floatingActionButton = {
            if (state.selectedTab == WeightliftingTab.Grid || state.selectedTab == WeightliftingTab.Exercises) {
                FloatingActionButton(onClick = { viewModel.editExercise(WeightliftingExercise()) }) {
                    Icon(Icons.Default.Add, contentDescription = "Add exercise")
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp)
        ) {
            Text(
                text = "Weightlifting",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold
            )

            Box(modifier = Modifier.weight(1f)) {
                WeightliftingContent(
                    state = state,
                    keepScreenOn = keepScreenOn,
                    onKeepScreenOnChanged = { enabled ->
                        scope.launch {
                            displayPreferences.setKeepScreenOn(enabled)
                        }
                    },
                    onCompleteScheduledWorkout = viewModel::completeScheduledFitnessWorkout,
                    onTabSelected = viewModel::selectTab,
                    onPreviousWeek = viewModel::previousWeek,
                    onNextWeek = viewModel::nextWeek,
                    onCurrentWeek = viewModel::currentWeek,
                    onRefresh = { viewModel.refresh() },
                    onSelectCell = viewModel::selectCell,
                    onEditExercise = viewModel::editExercise,
                    onMoveExercise = viewModel::moveExercise,
                    onArchiveExercise = viewModel::archiveExercise,
                    onRestoreExercise = viewModel::restoreExercise,
                    onLoadHistory = viewModel::loadHistory,
                    onSaveSettings = viewModel::saveSettings
                )
            }
        }
    }

    state.selectedCell?.let { selection ->
        EntryEditorDialog(
            selection = selection,
            unit = state.grid?.weightUnit ?: selection.exercise.weightUnit,
            saveInProgress = state.isEntrySaveInProgress(selection),
            clearInProgress = state.isEntryClearInProgress(selection),
            errorMessage = state.entryDialogErrorMessage,
            onDismiss = viewModel::closeCellEditor,
            onSave = viewModel::saveEntry,
            onClear = viewModel::clearEntry
        )
    }

    state.editingExercise?.let { exercise ->
        ExerciseEditorDialog(
            exercise = exercise,
            settings = state.settings,
            mutationInProgress = state.mutationInProgress != null,
            onDismiss = { viewModel.editExercise(null) },
            onSave = viewModel::saveExercise
        )
    }
}

@Composable
private fun KeepScreenOnEffect(enabled: Boolean) {
    val activity = LocalContext.current.findActivity()

    DisposableEffect(activity, enabled) {
        if (activity == null) {
            return@DisposableEffect onDispose {}
        }

        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        val wasFlagSet = activity.window.attributes.flags and flag == flag

        if (enabled) {
            activity.window.addFlags(flag)
        }

        onDispose {
            if (!wasFlagSet) {
                activity.window.clearFlags(flag)
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun KeepScreenOnToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Keep screen on",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun WeightliftingTabs(
    selectedTab: WeightliftingTab,
    onTabSelected: (WeightliftingTab) -> Unit
) {
    val tabs = listOf(
        WeightliftingTab.Grid to "Week",
        WeightliftingTab.Exercises to "Exercises",
        WeightliftingTab.History to "History",
        WeightliftingTab.Settings to "Settings"
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tabs.forEach { (tab, label) ->
            FilterChip(
                selected = selectedTab == tab,
                onClick = { onTabSelected(tab) },
                label = { Text(label) }
            )
        }
    }
}

@Composable
private fun WeightliftingContent(
    state: WeightliftingUiState,
    keepScreenOn: Boolean,
    onKeepScreenOnChanged: (Boolean) -> Unit,
    onCompleteScheduledWorkout: () -> Unit,
    onTabSelected: (WeightliftingTab) -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onCurrentWeek: () -> Unit,
    onRefresh: () -> Unit,
    onSelectCell: (WeightliftingExercise, WeightliftingDaySlot) -> Unit,
    onEditExercise: (WeightliftingExercise?) -> Unit,
    onMoveExercise: (String, Int) -> Unit,
    onArchiveExercise: (String) -> Unit,
    onRestoreExercise: (String) -> Unit,
    onLoadHistory: (String) -> Unit,
    onSaveSettings: (WeightliftingSettingsUpdateRequest) -> Unit
) {
    val headerContent: @Composable () -> Unit = {
        WeightliftingScrollableHeader(
            state = state,
            keepScreenOn = keepScreenOn,
            onKeepScreenOnChanged = onKeepScreenOnChanged,
            onCompleteScheduledWorkout = onCompleteScheduledWorkout,
            onTabSelected = onTabSelected
        )
    }

    if (state.isInitialLoading) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            item { headerContent() }
            item { LoadingState() }
        }
        return
    }

    if (state.grid == null && state.errorMessage != null) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            item { headerContent() }
            item { RetryState(onRetry = onRefresh) }
        }
        return
    }

    when (state.selectedTab) {
        WeightliftingTab.Grid -> WeeklyGridTab(
            state = state,
            headerContent = headerContent,
            onPreviousWeek = onPreviousWeek,
            onNextWeek = onNextWeek,
            onCurrentWeek = onCurrentWeek,
            onRefresh = onRefresh,
            onSelectCell = onSelectCell,
            onLoadHistory = onLoadHistory
        )

        WeightliftingTab.Exercises -> ExerciseManagementTab(
            state = state,
            headerContent = headerContent,
            onEditExercise = onEditExercise,
            onMoveExercise = onMoveExercise,
            onArchiveExercise = onArchiveExercise,
            onRestoreExercise = onRestoreExercise,
            onLoadHistory = onLoadHistory
        )

        WeightliftingTab.History -> HistoryTab(
            state = state,
            headerContent = headerContent,
            onLoadHistory = onLoadHistory
        )

        WeightliftingTab.Settings -> SettingsTab(
            headerContent = headerContent,
            settings = state.settings,
            mutationInProgress = state.mutationInProgress != null,
            onSave = onSaveSettings
        )
    }
}

@Composable
private fun WeightliftingScrollableHeader(
    state: WeightliftingUiState,
    keepScreenOn: Boolean,
    onKeepScreenOnChanged: (Boolean) -> Unit,
    onCompleteScheduledWorkout: () -> Unit,
    onTabSelected: (WeightliftingTab) -> Unit
) {
    Column {
        if (WeightliftingPresentation.isScheduledFitnessContext(state.fitnessScheduledWorkoutId)) {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onCompleteScheduledWorkout,
                enabled = state.mutationInProgress == null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (state.mutationInProgress == WeightliftingMutationKeys.FitnessComplete) {
                        "Finishing"
                    } else {
                        "Finish Workout"
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        KeepScreenOnToggle(
            checked = keepScreenOn,
            onCheckedChange = onKeepScreenOnChanged
        )

        Spacer(modifier = Modifier.height(12.dp))

        WeightliftingTabs(
            selectedTab = state.selectedTab,
            onTabSelected = onTabSelected
        )
    }
}

@Composable
private fun WeeklyGridTab(
    state: WeightliftingUiState,
    headerContent: @Composable () -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onCurrentWeek: () -> Unit,
    onRefresh: () -> Unit,
    onSelectCell: (WeightliftingExercise, WeightliftingDaySlot) -> Unit,
    onLoadHistory: (String) -> Unit
) {
    val grid = state.grid
    val scrollState = rememberScrollState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 80.dp)
    ) {
        item { headerContent() }
        item {
            WeekNavigation(
                state = state,
                onPreviousWeek = onPreviousWeek,
                onNextWeek = onNextWeek,
                onCurrentWeek = onCurrentWeek,
                onRefresh = onRefresh
            )
        }
        if (grid == null) {
            item { LoadingState() }
            return@LazyColumn
        }

        if (!WeightliftingPresentation.hasExactlyThreeDays(grid)) {
            item { ErrorPanel("Weightlifting settings must contain exactly three workout days.") }
            return@LazyColumn
        }

        if (grid.exercises.isEmpty()) {
            item { EmptyPanel("No exercises yet. Add an exercise to start tracking workouts.") }
            return@LazyColumn
        }

        item {
            Row(modifier = Modifier.fillMaxWidth()) {
                GridHeaderCell("Exercise", width = WeightliftingGridLayout.ExerciseColumnWidth)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(scrollState)
                ) {
                    grid.days.forEach { day ->
                        GridHeaderCell(
                            WeightliftingPresentation.dayHeader(day),
                            width = WeightliftingGridLayout.DayColumnWidth
                        )
                    }
                }
            }
        }
        items(grid.exercises, key = { it.id }) { exercise ->
            Row(modifier = Modifier.fillMaxWidth()) {
                ExerciseNameCell(
                    exercise = exercise,
                    onClick = { onLoadHistory(exercise.id) }
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(scrollState)
                ) {
                    grid.days.forEach { day ->
                        WorkoutCell(
                            entry = WeightliftingPresentation.cellFor(exercise, day),
                            unit = grid.weightUnit,
                            hasRecommendation = exercise.suggestedNext != null,
                            onClick = { onSelectCell(exercise, day) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseNameCell(
    exercise: WeightliftingExercise,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .width(WeightliftingGridLayout.ExerciseColumnWidth.dp)
            .height(80.dp)
            .padding(end = WeightliftingGridLayout.ColumnGap.dp)
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = exercise.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "History",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun WeekNavigation(
    state: WeightliftingUiState,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onCurrentWeek: () -> Unit,
    onRefresh: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onPreviousWeek) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Previous week")
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = WeightliftingPresentation.weekLabel(state.selectedWeekStart),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Selected week",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
            )
        }
        IconButton(onClick = onNextWeek) {
            Icon(Icons.Default.ArrowForward, contentDescription = "Next week")
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onCurrentWeek) {
            Text("Current")
        }
        OutlinedButton(onClick = onRefresh, enabled = !state.isRefreshing) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (state.isRefreshing) "Refreshing" else "Refresh")
        }
    }
}

@Composable
private fun GridHeaderCell(text: String, width: Int) {
    Surface(
        modifier = Modifier
            .width(width.dp)
            .height(56.dp)
            .padding(end = WeightliftingGridLayout.ColumnGap.dp),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(8.dp)) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun WorkoutCell(
    entry: WeightliftingEntry?,
    unit: String,
    hasRecommendation: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .width(WeightliftingGridLayout.DayColumnWidth.dp)
            .height(80.dp)
            .padding(end = WeightliftingGridLayout.ColumnGap.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (entry == null) {
            MaterialTheme.colorScheme.surfaceVariant
        } else {
            MaterialTheme.colorScheme.surface
        },
        tonalElevation = if (entry == null) 0.dp else 2.dp
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = WeightliftingPresentation.formatCell(entry, unit),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (entry == null) FontWeight.Normal else FontWeight.SemiBold
            )
            if (entry?.completed == false) {
                Text("Not complete", style = MaterialTheme.typography.labelSmall)
            } else if (hasRecommendation) {
                Text("Suggestion ready", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun ExerciseManagementTab(
    state: WeightliftingUiState,
    headerContent: @Composable () -> Unit,
    onEditExercise: (WeightliftingExercise?) -> Unit,
    onMoveExercise: (String, Int) -> Unit,
    onArchiveExercise: (String) -> Unit,
    onRestoreExercise: (String) -> Unit,
    onLoadHistory: (String) -> Unit
) {
    val exercises = state.grid?.exercises.orEmpty()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 80.dp)
    ) {
        item { headerContent() }
        item {
            Text("Active Exercises", style = MaterialTheme.typography.titleLarge)
        }
        if (exercises.isEmpty()) {
            item { EmptyPanel("No active exercises.") }
        }
        items(exercises, key = { it.id }) { exercise ->
            ExerciseCard(
                exercise = exercise,
                canMoveUp = exercises.firstOrNull()?.id != exercise.id,
                canMoveDown = exercises.lastOrNull()?.id != exercise.id,
                mutationInProgress = state.mutationInProgress != null,
                onEdit = { onEditExercise(exercise) },
                onMoveUp = { onMoveExercise(exercise.id, -1) },
                onMoveDown = { onMoveExercise(exercise.id, 1) },
                onArchive = { onArchiveExercise(exercise.id) },
                onHistory = { onLoadHistory(exercise.id) }
            )
        }
        item {
            Spacer(modifier = Modifier.height(10.dp))
            Text("Archived Exercises", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Archived exercises are hidden from the weekly grid. Historical workouts remain available.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )
        }
        if (state.archivedExercises.isEmpty()) {
            item { EmptyPanel("No archived exercises.") }
        }
        items(state.archivedExercises, key = { it.id }) { exercise ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(exercise.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            WeightliftingPresentation.archiveLabel(exercise.active),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onLoadHistory(exercise.id) }) {
                            Text("History")
                        }
                        Button(
                            onClick = { onRestoreExercise(exercise.id) },
                            enabled = state.mutationInProgress == null
                        ) {
                            Text("Restore")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseCard(
    exercise: WeightliftingExercise,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    mutationInProgress: Boolean,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onArchive: () -> Unit,
    onHistory: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(exercise.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Target: ${exercise.targetSets ?: "-"} sets x ${exercise.targetReps} reps, increment ${WeightliftingPresentation.formatWeight(exercise.weightIncrement, exercise.weightUnit)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    exercise.notes?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall)
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit exercise")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onMoveUp, enabled = canMoveUp && !mutationInProgress) {
                    Text("Up")
                }
                OutlinedButton(onClick = onMoveDown, enabled = canMoveDown && !mutationInProgress) {
                    Text("Down")
                }
                OutlinedButton(onClick = onHistory) {
                    Text("History")
                }
                OutlinedButton(
                    onClick = onArchive,
                    enabled = !mutationInProgress,
                    modifier = Modifier.size(WeightliftingExerciseActionsLayout.ArchiveButtonSize.dp),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = WeightliftingPresentation.archiveLabel(exercise.active),
                        modifier = Modifier.size(WeightliftingExerciseActionsLayout.ArchiveIconSize.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryTab(
    state: WeightliftingUiState,
    headerContent: @Composable () -> Unit,
    onLoadHistory: (String) -> Unit
) {
    val exercises = state.grid?.exercises.orEmpty()
    val history = state.selectedHistory
    val daySlots = (state.grid?.days ?: state.settings?.days).orEmpty()
    val completedEntries = history?.entries
        ?.filter { it.completed }
        ?.asReversed()
        .orEmpty()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 80.dp)
    ) {
        item { headerContent() }
        item {
            Text("Exercise History", style = MaterialTheme.typography.titleLarge)
            if (exercises.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    exercises.forEach { exercise ->
                        AssistChip(
                            onClick = { onLoadHistory(exercise.id) },
                            label = { Text(exercise.name) }
                        )
                    }
                }
            }
        }
        if (history == null) {
            item { EmptyPanel("Select an exercise to view completed entries and progress.") }
            return@LazyColumn
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(history.exercise.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Next: ${WeightliftingPresentation.formatRecommendation(history.suggestedNext, history.exercise.weightUnit)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        WeightliftingPresentation.recommendationLabel(history.suggestedNext?.reasonCode.orEmpty()),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        item {
            WeightProgressChart(history.series, history.exercise.weightUnit)
        }
        if (completedEntries.isEmpty()) {
            item { EmptyPanel("No completed workout entries have been recorded for this exercise.") }
        }
        items(completedEntries, key = { it.id }) { entry ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "${entry.workoutDate ?: entry.weekStart} - ${
                            WeightliftingPresentation.daySlotLabel(entry.workoutDaySlot, daySlots)
                        }",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = WeightliftingPresentation.formatCell(
                            WeightliftingEntry(
                                id = entry.id,
                                exerciseId = entry.exerciseId,
                                weekStart = entry.weekStart,
                                workoutDaySlot = entry.workoutDaySlot,
                                workoutDate = entry.workoutDate,
                                weight = entry.weight,
                                reps = entry.reps,
                                sets = entry.sets,
                                notes = entry.notes,
                                completed = entry.completed
                            ),
                            history.exercise.weightUnit
                        ),
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        WeightliftingPresentation.targetResultLabel(
                            reps = entry.reps,
                            sets = entry.sets,
                            targetReps = history.exercise.targetReps,
                            targetSets = history.exercise.targetSets
                        )
                    )
                    entry.notes?.takeIf { it.isNotBlank() }?.let { Text(it) }
                    entry.recommendationAfter?.let {
                        Text(
                            WeightliftingPresentation.recommendationLabel(it.reasonCode),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeightProgressChart(series: List<WeightliftingHistoryPoint>, unit: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text("Weight Progress", style = MaterialTheme.typography.titleMedium)
            if (series.count { it.completed } < 2) {
                Text("Not enough completed workouts to draw a chart.")
                return@Column
            }
            val points = series.filter { it.completed }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .padding(top = 12.dp)
            ) {
                val weights = points.map { it.weight.toFloat() }
                val minWeight = weights.minOrNull() ?: 0f
                val maxWeight = weights.maxOrNull() ?: 0f
                val range = max(1f, maxWeight - minWeight)
                val left = 44.dp.toPx()
                val right = size.width - 12.dp.toPx()
                val top = 10.dp.toPx()
                val bottom = size.height - 30.dp.toPx()
                val chartWidth = right - left
                val chartHeight = bottom - top
                val lineColor = Color(0xFF2E7D32)
                val gridColor = Color.LightGray

                repeat(4) { index ->
                    val y = top + (index / 3f) * chartHeight
                    drawLine(gridColor, Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
                }

                val offsets = points.mapIndexed { index, point ->
                    val x = left + (index.toFloat() / (points.lastIndex.toFloat())) * chartWidth
                    val y = bottom - ((point.weight.toFloat() - minWeight) / range) * chartHeight
                    Offset(x, y)
                }
                offsets.zipWithNext().forEach { (start, end) ->
                    drawLine(lineColor, start, end, strokeWidth = 3.dp.toPx())
                }
                offsets.forEach { point ->
                    drawCircle(lineColor, radius = 4.dp.toPx(), center = point)
                }
                val paint = Paint().apply {
                    color = android.graphics.Color.DKGRAY
                    textSize = 11.dp.toPx()
                    isAntiAlias = true
                }
                drawContext.canvas.nativeCanvas.drawText("$maxWeight $unit", 0f, top + 8.dp.toPx(), paint)
                drawContext.canvas.nativeCanvas.drawText("$minWeight $unit", 0f, bottom, paint)
            }
        }
    }
}

@Composable
private fun SettingsTab(
    headerContent: @Composable () -> Unit,
    settings: WeightliftingSettings?,
    mutationInProgress: Boolean,
    onSave: (WeightliftingSettingsUpdateRequest) -> Unit
) {
    if (settings == null) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            item { headerContent() }
            item { LoadingState() }
        }
        return
    }
    var unit by remember(settings) { mutableStateOf(settings.weightUnit) }
    var increment by remember(settings) { mutableStateOf(WeightliftingPresentation.formatDecimal(settings.defaultWeightIncrement)) }
    var reps by remember(settings) { mutableStateOf(settings.defaultTargetReps.toString()) }
    var sets by remember(settings) { mutableStateOf(settings.defaultSets?.toString().orEmpty()) }
    var days by remember(settings) {
        mutableStateOf(
            (1..3).map { slot ->
                settings.days.firstOrNull { it.slot == slot } ?: WeightliftingDaySlot(slot = slot, label = "Day $slot")
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 80.dp)
    ) {
        item { headerContent() }
        item { Text("Settings", style = MaterialTheme.typography.titleLarge) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = unit == "lb", onClick = { unit = "lb" }, label = { Text("lb") })
                FilterChip(selected = unit == "kg", onClick = { unit = "kg" }, label = { Text("kg") })
            }
        }
        item {
            NumberField("Default increment", increment) { increment = it }
        }
        item {
            NumberField("Default reps", reps, KeyboardType.Number) { reps = it }
        }
        item {
            NumberField("Default sets", sets, KeyboardType.Number) { sets = it }
        }
        items(days, key = { it.slot }) { day ->
            DaySlotEditor(
                day = day,
                onChange = { updated ->
                    days = days.map { if (it.slot == updated.slot) updated else it }
                }
            )
        }
        item {
            Button(
                onClick = {
                    onSave(
                        WeightliftingSettingsUpdateRequest(
                            weightUnit = unit,
                            defaultWeightIncrement = WeightliftingPresentation.parseDecimal(increment) ?: BigDecimal.ZERO,
                            defaultTargetReps = reps.toIntOrNull() ?: settings.defaultTargetReps,
                            defaultSets = sets.toIntOrNull(),
                            days = days.sortedBy { it.slot }.map {
                                WeightliftingDaySlotUpdateRequest(
                                    slot = it.slot,
                                    label = it.label,
                                    weekday = it.weekday
                                )
                            }
                        )
                    )
                },
                enabled = !mutationInProgress,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (mutationInProgress) "Saving" else "Save Settings")
            }
        }
    }
}

@Composable
private fun DaySlotEditor(day: WeightliftingDaySlot, onChange: (WeightliftingDaySlot) -> Unit) {
    var menuExpanded by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Day slot ${day.slot}", fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = day.label,
                onValueChange = { onChange(day.copy(label = it)) },
                label = { Text("Label") },
                modifier = Modifier.fillMaxWidth()
            )
            Box {
                OutlinedButton(onClick = { menuExpanded = true }) {
                    Text(WeightliftingPresentation.weekdayLabel(day.weekday))
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    WeightliftingPresentation.weekdayOptions().forEach { weekday ->
                        DropdownMenuItem(
                            text = { Text(WeightliftingPresentation.weekdayLabel(weekday)) },
                            onClick = {
                                onChange(day.copy(weekday = weekday))
                                menuExpanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryEditorDialog(
    selection: WeightliftingCellSelection,
    unit: String,
    saveInProgress: Boolean,
    clearInProgress: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (WeightliftingCellSelection, BigDecimal, Int, Int?, String?, Boolean) -> Unit,
    onClear: (WeightliftingCellSelection) -> Unit
) {
    val entry = selection.entry
    var weight by remember(selection) { mutableStateOf(entry?.weight?.let { WeightliftingPresentation.formatDecimal(it) }.orEmpty()) }
    var reps by remember(selection) { mutableStateOf(entry?.reps?.toString() ?: selection.exercise.targetReps.toString()) }
    var sets by remember(selection) { mutableStateOf(entry?.sets?.toString() ?: selection.exercise.targetSets?.toString().orEmpty()) }
    var notes by remember(selection) { mutableStateOf(entry?.notes.orEmpty()) }
    var completed by remember(selection) { mutableStateOf(entry?.completed ?: true) }
    val parsedWeight = WeightliftingPresentation.parseDecimal(weight)
    val parsedReps = reps.toIntOrNull()
    val parsedSets = sets.toIntOrNull()
    val actionInProgress = saveInProgress || clearInProgress

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(selection.exercise.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${selection.day.label} ${selection.day.date.orEmpty()}")
                Text("Target: ${selection.exercise.targetSets ?: "-"} sets x ${selection.exercise.targetReps} reps")
                Text("Previous: ${WeightliftingPresentation.formatPrevious(selection.exercise.previousPerformance, unit)}")
                Divider()
                Text(
                    "Recommendation: ${WeightliftingPresentation.formatRecommendation(selection.exercise.suggestedNext, unit)}",
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    WeightliftingPresentation.recommendationLabel(selection.exercise.suggestedNext?.reasonCode.orEmpty()),
                    style = MaterialTheme.typography.bodySmall
                )
                NumberField("Weight", weight) { weight = it }
                NumberField("Repetitions", reps, KeyboardType.Number) { reps = it }
                NumberField("Set count", sets, KeyboardType.Number) { sets = it }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = completed, onCheckedChange = { completed = it })
                    Text("Completed")
                }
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
                onClick = {
                    onSave(selection, parsedWeight!!, parsedReps!!, parsedSets, notes, completed)
                },
                enabled = !actionInProgress && parsedWeight != null && parsedReps != null
            ) {
                Text(if (saveInProgress) "Saving" else "Save")
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = { onClear(selection) },
                    enabled = !actionInProgress && entry != null
                ) {
                    Text("Clear")
                }
                TextButton(onClick = onDismiss, enabled = !actionInProgress) {
                    Text("Cancel")
                }
            }
        }
    )
}

@Composable
private fun ExerciseEditorDialog(
    exercise: WeightliftingExercise,
    settings: WeightliftingSettings?,
    mutationInProgress: Boolean,
    onDismiss: () -> Unit,
    onSave: (WeightliftingExercise?, String, Int?, Int?, BigDecimal?, String?) -> Unit
) {
    val isNew = exercise.id.isBlank()
    var name by remember(exercise) { mutableStateOf(exercise.name) }
    var targetReps by remember(exercise, settings) {
        mutableStateOf(if (isNew) settings?.defaultTargetReps?.toString().orEmpty() else exercise.targetReps.toString())
    }
    var targetSets by remember(exercise, settings) {
        mutableStateOf(if (isNew) settings?.defaultSets?.toString().orEmpty() else exercise.targetSets?.toString().orEmpty())
    }
    var increment by remember(exercise, settings) {
        mutableStateOf(
            if (isNew) {
                settings?.defaultWeightIncrement?.let { WeightliftingPresentation.formatDecimal(it) }.orEmpty()
            } else {
                WeightliftingPresentation.formatDecimal(exercise.weightIncrement)
            }
        )
    }
    var notes by remember(exercise) { mutableStateOf(exercise.notes.orEmpty()) }

    AlertDialog(
        onDismissRequest = { if (!mutationInProgress) onDismiss() },
        title = { Text(if (isNew) "Add Exercise" else "Edit Exercise") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    modifier = Modifier.fillMaxWidth()
                )
                NumberField("Target reps", targetReps, KeyboardType.Number) { targetReps = it }
                NumberField("Target set count", targetSets, KeyboardType.Number) { targetSets = it }
                NumberField("Weight increment", increment) { increment = it }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        exercise.takeUnless { isNew },
                        name,
                        targetReps.toIntOrNull(),
                        targetSets.toIntOrNull(),
                        WeightliftingPresentation.parseDecimal(increment),
                        notes
                    )
                },
                enabled = !mutationInProgress && name.isNotBlank()
            ) {
                Text(if (mutationInProgress) "Saving" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !mutationInProgress) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    keyboardType: KeyboardType = KeyboardType.Decimal,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun LoadingState() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun RetryState(onRetry: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        ErrorPanel("Unable to load Weightlifting.")
        Spacer(modifier = Modifier.height(8.dp))
        Button(onClick = onRetry) {
            Text("Retry")
        }
    }
}

@Composable
private fun EmptyPanel(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun ErrorPanel(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.onErrorContainer
        )
    }
}
