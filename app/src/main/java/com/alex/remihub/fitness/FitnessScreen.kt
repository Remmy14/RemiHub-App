package com.alex.remihub.fitness

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alex.remihub.weightlifting.WeightliftingScreen
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.math.max

@Composable
fun FitnessScreen(
    viewModel: FitnessViewModel = viewModel(),
    refreshToken: Int = 0,
    initialTab: FitnessActivityTab? = null,
    onScheduledLiftingCompleted: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    BackHandler(enabled = state.historicalEfforts != null) {
        viewModel.closeHistoricalEfforts()
    }

    LaunchedEffect(refreshToken) {
        if (refreshToken > 0) {
            viewModel.refresh()
        }
    }
    LaunchedEffect(initialTab) {
        viewModel.selectInitialActivityTab(initialTab)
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
                text = when (state.selectedActivityTab) {
                    FitnessActivityTab.Today -> "What am I supposed to do today?"
                    FitnessActivityTab.Weightlifting -> "Strength training"
                    FitnessActivityTab.Running -> "Running schedule and history"
                    FitnessActivityTab.Weight -> "Weight tracking"
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f)
            )

            Spacer(modifier = Modifier.height(12.dp))

            FitnessActivityTabs(
                selectedTab = state.selectedActivityTab,
                onTabSelected = viewModel::selectActivityTab
            )

            Spacer(modifier = Modifier.height(16.dp))

            val historicalEfforts = state.historicalEfforts
            if (historicalEfforts != null) {
                HistoricalEffortsContent(
                    historical = historicalEfforts,
                    onBack = viewModel::closeHistoricalEfforts,
                    onLimitSelected = viewModel::selectHistoricalEffortsLimit,
                    onMetricSelected = viewModel::selectHistoricalMetric,
                    onRetry = viewModel::retryHistoricalEfforts,
                    modifier = Modifier.weight(1f)
                )
            } else {
                when (state.selectedActivityTab) {
                    FitnessActivityTab.Today -> FitnessTodayContent(
                        state = state,
                        onPreviousDay = viewModel::previousDay,
                        onNextDay = viewModel::nextDay,
                        onToday = viewModel::today,
                        onRefresh = { viewModel.refresh() },
                        onStartScheduledLifting = viewModel::startScheduledLifting,
                        onStartRunning = viewModel::openRunningCompletion,
                        onOpenHistoricalEfforts = viewModel::openHistoricalEfforts,
                        onSkip = viewModel::confirmSkip
                    )
                    FitnessActivityTab.Weightlifting -> {
                        val scheduledContext = state.scheduledLiftingContext
                        val onCompleted: (() -> Unit)? = if (scheduledContext != null) {
                            {
                                viewModel.completeScheduledLiftingHandoff()
                                onScheduledLiftingCompleted()
                            }
                        } else {
                            null
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            WeightliftingScreen(
                                fitnessScheduledWorkoutId = scheduledContext?.scheduledWorkoutId,
                                scheduledDate = scheduledContext?.scheduledDate,
                                onScheduledWorkoutCompleted = onCompleted
                            )
                        }
                    }
                    FitnessActivityTab.Running -> RunningContent(
                        state = state,
                        onPreviousWeek = viewModel::previousRunningWeek,
                        onNextWeek = viewModel::nextRunningWeek,
                        onCurrentWeek = viewModel::currentRunningWeek,
                        onRefresh = { viewModel.refresh() },
                        onSelectWorkout = viewModel::selectRunningWorkout,
                        onStartRunning = viewModel::openRunningCompletion,
                        onOpenHistoricalEfforts = viewModel::openHistoricalEfforts,
                        onSkip = viewModel::confirmSkip
                    )
                    FitnessActivityTab.Weight -> WeightContent(
                        state = state,
                        today = LocalDate.now(),
                        onRefresh = { viewModel.refresh() },
                        onTodayWeightChanged = viewModel::updateTodayWeightInput,
                        onSaveTodayWeight = viewModel::saveTodayWeight,
                        onRangeSelected = viewModel::selectWeightRange,
                        onOpenEdit = viewModel::openWeightEdit,
                        onReminderEnabledChanged = viewModel::setWeightReminderEnabled,
                        onReminderTimeChanged = viewModel::setWeightReminderTime
                    )
                }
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

    state.garminCompletion?.let { garminState ->
        GarminCompletionDialog(
            garminState = garminState,
            mutationInProgress = state.isGarminCompletionInProgress(garminState.workout),
            onDismiss = viewModel::closeGarminCompletion,
            onRetry = { viewModel.attemptGarminCompletion(garminState.workout) },
            onCompleteWithoutGarmin = { viewModel.completeRunningWithoutGarmin(garminState.workout) },
            onSelectCandidate = viewModel::selectGarminCandidate,
            onCompleteSelection = { viewModel.submitGarminSelection(garminState.workout) }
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

    state.weightEditDialog?.let { dialog ->
        WeightEditDialog(
            dialog = dialog,
            saveInProgress = state.isWeightMutationInProgress(),
            onDismiss = viewModel::closeWeightEdit,
            onValueChange = viewModel::updateWeightEditInput,
            onSave = viewModel::saveWeightEdit
        )
    }
}

@Composable
private fun FitnessActivityTabs(
    selectedTab: FitnessActivityTab,
    onTabSelected: (FitnessActivityTab) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState())
    ) {
        FitnessPresentation.activityTabs().forEach { tab ->
            FilterChip(
                selected = selectedTab == tab,
                onClick = { onTabSelected(tab) },
                label = { Text(tab.label) }
            )
        }
    }
}

@Composable
private fun FitnessTodayContent(
    state: FitnessUiState,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onToday: () -> Unit,
    onRefresh: () -> Unit,
    onStartScheduledLifting: (FitnessScheduledWorkout) -> Unit,
    onStartRunning: (FitnessScheduledWorkout) -> Unit,
    onOpenHistoricalEfforts: (FitnessScheduledWorkout) -> Unit,
    onSkip: (FitnessScheduledWorkout) -> Unit
) {
    DateNavigation(
        state = state,
        onPreviousDay = onPreviousDay,
        onNextDay = onNextDay,
        onToday = onToday,
        onRefresh = onRefresh
    )

    Spacer(modifier = Modifier.height(16.dp))

    when {
        state.isInitialLoading -> LoadingState("Loading Fitness")
        state.isRefreshing && state.workouts.isEmpty() -> LoadingState("Loading Fitness")
        state.errorMessage != null && state.workouts.isEmpty() -> RetryState(
            message = "Unable to load Fitness.",
            onRetry = onRefresh
        )
        state.workouts.isEmpty() -> EmptyState("No scheduled workouts for this day.")
        else -> WorkoutList(
            state = state,
            onStartScheduledLifting = onStartScheduledLifting,
            onStartRunning = onStartRunning,
            onOpenHistoricalEfforts = onOpenHistoricalEfforts,
            onSkip = onSkip
        )
    }
}

@Composable
private fun WeightContent(
    state: FitnessUiState,
    today: LocalDate,
    onRefresh: () -> Unit,
    onTodayWeightChanged: (String) -> Unit,
    onSaveTodayWeight: () -> Unit,
    onRangeSelected: (FitnessWeightRange) -> Unit,
    onOpenEdit: (FitnessWeightMeasurement) -> Unit,
    onReminderEnabledChanged: (Boolean) -> Unit,
    onReminderTimeChanged: (String) -> Unit
) {
    when {
        state.isWeightInitialLoading -> LoadingState("Loading Weight")
        state.weightErrorMessage != null && !state.weightLoaded -> RetryState(
            message = "Unable to load Weight.",
            onRetry = onRefresh
        )
        else -> {
            val summary = FitnessPresentation.weightSummary(
                latest = state.latestWeightMeasurement,
                measurements = state.weightMeasurements,
                today = today
            )
            val chartData = FitnessPresentation.weightChartData(state.weightMeasurements)
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("WeightContentList")
            ) {
                item(key = "weight-summary") { WeightSummaryCard(summary, state.isWeightRefreshing) }
                item(key = "weight-entry") {
                    WeightEntryCard(
                        value = state.todayWeightInput,
                        errorMessage = state.weightEntryErrorMessage,
                        saveInProgress = state.isTodayWeightSaveInProgress(today),
                        onValueChange = onTodayWeightChanged,
                        onSave = onSaveTodayWeight
                    )
                }
                if (state.weightMeasurements.isEmpty()) {
                    item(key = "weight-empty-intro") {
                        EmptyState("Start tracking your weight. Record your first measurement to begin seeing your progress over time.")
                    }
                }
                item(key = "weight-range-controls") {
                    WeightRangeControls(
                        selectedRange = state.selectedWeightRange,
                        onRangeSelected = onRangeSelected
                    )
                }
                item(key = "weight-trend-chart") { WeightTrendChart(chartData) }
                item(key = "weight-reminder") {
                    WeightReminderCard(
                        settings = state.weightReminderSettings,
                        errorMessage = state.weightReminderErrorMessage,
                        mutationInProgress = state.isWeightReminderMutationInProgress(),
                        onEnabledChanged = onReminderEnabledChanged,
                        onTimeChanged = onReminderTimeChanged
                    )
                }
                item(key = "weight-history-title") {
                    Text(
                        text = "Recent Entries",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                val history = FitnessPresentation.weightHistoryDescending(state.weightMeasurements)
                if (history.isEmpty()) {
                    item(key = "weight-history-empty") {
                        Text("No weight entries yet.", style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    items(
                        items = history,
                        key = { measurement -> measurement.id.ifBlank { measurement.date } }
                    ) { measurement ->
                        WeightHistoryRow(measurement = measurement, onClick = { onOpenEdit(measurement) })
                    }
                }
            }
        }
    }
}

@Composable
private fun WeightSummaryCard(summary: FitnessWeightSummary?, isRefreshing: Boolean) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = summary?.latestWeightLabel ?: "No weight yet",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (isRefreshing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }
            summary?.previousChangeLabel?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
            summary?.sevenDayAverageLabel?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun WeightEntryCard(
    value: String,
    errorMessage: String?,
    saveInProgress: Boolean,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Today's Weight", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    label = { Text("Weight") },
                    suffix = { Text("lb") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = errorMessage != null,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = onSave, enabled = !saveInProgress) {
                    if (saveInProgress) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Save")
                    }
                }
            }
            errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun WeightRangeControls(
    selectedRange: FitnessWeightRange,
    onRangeSelected: (FitnessWeightRange) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        FitnessWeightRange.values().forEach { range ->
            FilterChip(
                selected = selectedRange == range,
                onClick = { onRangeSelected(range) },
                label = { Text(range.label) }
            )
        }
    }
}

@Composable
private fun WeightTrendChart(data: FitnessWeightChartData) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Trend", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(8.dp))
            if (data.points.isEmpty()) {
                EmptyState("No measurements to chart yet.")
            } else {
                val lineColor = MaterialTheme.colorScheme.primary
                val pointColor = MaterialTheme.colorScheme.secondary
                val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.32f)
                val labelColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                ) {
                    val left = 46.dp.toPx()
                    val right = size.width - 12.dp.toPx()
                    val top = 18.dp.toPx()
                    val bottom = size.height - 32.dp.toPx()
                    val chartWidth = right - left
                    val chartHeight = bottom - top
                    val range = max(data.maxWeight - data.minWeight, 1f)
                    val axisPaint = android.graphics.Paint().apply {
                        color = labelColor.toArgb()
                        textSize = 11.dp.toPx()
                    }

                    for (index in 0..3) {
                        val y = top + (index / 3f) * chartHeight
                        drawLine(gridColor, Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
                        val value = data.maxWeight - (index / 3f) * range
                        drawContext.canvas.nativeCanvas.drawText("%.1f".format(value), 0f, y + 4.dp.toPx(), axisPaint)
                    }

                    val plotted = data.points.map { point ->
                        val x = left + FitnessPresentation.chartXFraction(point, data.points) * chartWidth
                        val y = bottom - ((point.weight.toFloat() - data.minWeight) / range) * chartHeight
                        Offset(x, y)
                    }
                    plotted.zipWithNext().forEach { (start, end) ->
                        drawLine(lineColor, start, end, strokeWidth = 3.dp.toPx())
                    }
                    plotted.forEach { point ->
                        drawCircle(pointColor, radius = 4.dp.toPx(), center = point)
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        data.points.first().dateLabel,
                        left,
                        size.height - 8.dp.toPx(),
                        axisPaint
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        data.points.last().dateLabel,
                        right - 48.dp.toPx(),
                        size.height - 8.dp.toPx(),
                        axisPaint
                    )
                }
            }
        }
    }
}

@Composable
private fun WeightHistoryRow(measurement: FitnessWeightMeasurement, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(FitnessPresentation.formatWeightDate(measurement.date), style = MaterialTheme.typography.bodyLarge)
            Text(
                FitnessPresentation.formatWeight(measurement.weight) ?: "",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeightReminderCard(
    settings: FitnessWeightReminderSettings?,
    errorMessage: String?,
    mutationInProgress: Boolean,
    onEnabledChanged: (Boolean) -> Unit,
    onTimeChanged: (String) -> Unit
) {
    var showTimePicker by remember { mutableStateOf(false) }
    val reminderTime = settings?.reminderTime ?: "09:00"
    val parsed = FitnessPresentation.parseReminderTime(reminderTime) ?: java.time.LocalTime.of(9, 0)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Daily Reminder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Enabled", modifier = Modifier.weight(1f))
                Switch(
                    checked = settings?.enabled ?: true,
                    onCheckedChange = onEnabledChanged,
                    enabled = !mutationInProgress
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Time", modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { showTimePicker = true }, enabled = !mutationInProgress) {
                    Text(FitnessPresentation.formatReminderTime(reminderTime))
                }
            }
            errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = parsed.hour,
            initialMinute = parsed.minute,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        showTimePicker = false
                        onTimeChanged("%02d:%02d".format(timePickerState.hour, timePickerState.minute))
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            },
            title = { Text("Reminder Time") },
            text = { TimePicker(state = timePickerState) }
        )
    }
}

@Composable
private fun WeightEditDialog(
    dialog: FitnessWeightEditDialogState,
    saveInProgress: Boolean,
    onDismiss: () -> Unit,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Weight - ${FitnessPresentation.formatWeightDate(dialog.measurement.date)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = dialog.input,
                    onValueChange = onValueChange,
                    label = { Text("Weight") },
                    suffix = { Text("lb") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = dialog.errorMessage != null,
                    modifier = Modifier.fillMaxWidth()
                )
                dialog.errorMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = !saveInProgress) {
                Text(if (saveInProgress) "Saving" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saveInProgress) { Text("Cancel") }
        }
    )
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
private fun RunningWeekNavigation(
    state: FitnessUiState,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onCurrentWeek: () -> Unit,
    onRefresh: () -> Unit
) {
    val enabled = !state.isRunningRefreshing && !state.isRunningInitialLoading
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        IconButton(onClick = onPreviousWeek, enabled = enabled) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Previous week")
        }
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = FitnessPresentation.weekRangeLabel(state.runningWeekStart),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (state.runningWeekStart != FitnessPresentation.weekStart(java.time.LocalDate.now())) {
                TextButton(onClick = onCurrentWeek, enabled = enabled) {
                    Text("This Week")
                }
            }
        }
        IconButton(onClick = onNextWeek, enabled = enabled) {
            Icon(Icons.Default.ArrowForward, contentDescription = "Next week")
        }
        IconButton(onClick = onRefresh, enabled = enabled) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh Running")
        }
    }
}

@Composable
private fun RunningContent(
    state: FitnessUiState,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onCurrentWeek: () -> Unit,
    onRefresh: () -> Unit,
    onSelectWorkout: (FitnessScheduledWorkout) -> Unit,
    onStartRunning: (FitnessScheduledWorkout) -> Unit,
    onOpenHistoricalEfforts: (FitnessScheduledWorkout) -> Unit,
    onSkip: (FitnessScheduledWorkout) -> Unit
) {
    RunningWeekNavigation(
        state = state,
        onPreviousWeek = onPreviousWeek,
        onNextWeek = onNextWeek,
        onCurrentWeek = onCurrentWeek,
        onRefresh = onRefresh
    )

    Spacer(modifier = Modifier.height(16.dp))

    when {
        state.isRunningInitialLoading -> LoadingState("Loading Running")
        state.isRunningRefreshing && state.runningWorkouts.isEmpty() -> LoadingState("Loading Running")
        state.runningErrorMessage != null && state.runningWorkouts.isEmpty() -> RetryState(
            message = "Unable to load Running.",
            onRetry = onRefresh
        )
        state.runningWorkouts.isEmpty() -> EmptyState("No running workouts for this week.")
        else -> RunningWorkoutList(
            state = state,
            onSelectWorkout = onSelectWorkout,
            onStartRunning = onStartRunning,
            onOpenHistoricalEfforts = onOpenHistoricalEfforts,
            onSkip = onSkip
        )
    }
}

@Composable
private fun RunningWorkoutList(
    state: FitnessUiState,
    onSelectWorkout: (FitnessScheduledWorkout) -> Unit,
    onStartRunning: (FitnessScheduledWorkout) -> Unit,
    onOpenHistoricalEfforts: (FitnessScheduledWorkout) -> Unit,
    onSkip: (FitnessScheduledWorkout) -> Unit
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(state.runningWorkouts, key = { it.id }) { workout ->
            val selected = state.selectedRunningWorkoutId == workout.id
            ScheduledWorkoutCard(
                workout = workout,
                mutationInProgress = state.mutationInProgress != null,
                showCompletedRunningDetails = selected,
                showHistoricalEffortsAction = true,
                modifier = Modifier.clickable { onSelectWorkout(workout) },
                onStartScheduledLifting = {},
                onStartRunning = onStartRunning,
                onOpenHistoricalEfforts = onOpenHistoricalEfforts,
                onSkip = onSkip
            )
        }
    }
}

@Composable
private fun WorkoutList(
    state: FitnessUiState,
    onStartScheduledLifting: (FitnessScheduledWorkout) -> Unit,
    onStartRunning: (FitnessScheduledWorkout) -> Unit,
    onOpenHistoricalEfforts: (FitnessScheduledWorkout) -> Unit,
    onSkip: (FitnessScheduledWorkout) -> Unit
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(state.workouts, key = { it.id }) { workout ->
            ScheduledWorkoutCard(
                workout = workout,
                mutationInProgress = state.mutationInProgress != null,
                onStartScheduledLifting = onStartScheduledLifting,
                onStartRunning = onStartRunning,
                showHistoricalEffortsAction = true,
                onOpenHistoricalEfforts = onOpenHistoricalEfforts,
                onSkip = onSkip
            )
        }
    }
}

@Composable
private fun ScheduledWorkoutCard(
    workout: FitnessScheduledWorkout,
    mutationInProgress: Boolean,
    modifier: Modifier = Modifier,
    showCompletedRunningDetails: Boolean = true,
    showHistoricalEffortsAction: Boolean = false,
    onStartScheduledLifting: (FitnessScheduledWorkout) -> Unit,
    onStartRunning: (FitnessScheduledWorkout) -> Unit,
    onOpenHistoricalEfforts: (FitnessScheduledWorkout) -> Unit,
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
        modifier = modifier.fillMaxWidth(),
        colors = colors
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = when (workout.type) {
                        FitnessWorkoutTypes.Lifting -> Icons.Default.FitnessCenter
                        FitnessWorkoutTypes.Cycling -> Icons.Default.DirectionsBike
                        else -> Icons.Default.DirectionsRun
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

            FitnessPresentation.plannedTargetLabel(workout)?.let {
                Text(it)
            }
            if (workout.status == FitnessScheduledWorkoutStatuses.Completed &&
                workout.type == FitnessWorkoutTypes.Running &&
                workout.runningResult != null &&
                showCompletedRunningDetails
            ) {
                CompletedRunningDetails(workout)
            } else {
                workout.runningResult?.completedDistanceMiles?.let {
                    Text("Completed distance: ${FitnessPresentation.formatDistance(it)}")
                }
            }
            if (workout.status == FitnessScheduledWorkoutStatuses.Completed &&
                workout.type == FitnessWorkoutTypes.Lifting
            ) {
                CompletedLiftingDetails(workout)
            }
            if (workout.status == FitnessScheduledWorkoutStatuses.Completed &&
                workout.type == FitnessWorkoutTypes.Cycling
            ) {
                CompletedCyclingDetails(workout)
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
                        Text(if (workout.type == FitnessWorkoutTypes.Lifting) "Lift" else "Finish")
                    }
                    OutlinedButton(
                        onClick = { onSkip(workout) },
                        enabled = !mutationInProgress
                    ) {
                        Text("Skip")
                    }
                }
            } else if (
                showHistoricalEffortsAction &&
                HistoricalEffortsPresentation.canOpenHistoricalEffortsFromRunning(workout)
            ) {
                OutlinedButton(
                    onClick = { onOpenHistoricalEfforts(workout) },
                    enabled = !mutationInProgress
                ) {
                    Text("Historical Efforts")
                }
            }
        }
    }
}

@Composable
private fun HistoricalEffortsContent(
    historical: HistoricalEffortsUiState,
    onBack: () -> Unit,
    onLimitSelected: (HistoricalEffortsLimit) -> Unit,
    onMetricSelected: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val data = historical.data
    val selectedMetric = data?.let {
        HistoricalEffortsPresentation.selectedMetricFor(it, historical.selectedMetricKey)
    }
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back to workouts")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Historical Efforts",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = data?.workout?.workoutName
                            ?.takeIf { it.isNotBlank() }
                            ?: historical.referenceWorkoutName.takeIf { it.isNotBlank() }
                            ?: "Workout",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
        if (historical.isInitialLoading && data == null) {
            item { LoadingState("Loading Historical Efforts") }
        } else if (historical.errorMessage != null && data == null) {
            item {
                RetryState(
                    message = "Unable to load Historical Efforts.",
                    onRetry = onRetry
                )
            }
        } else {
            data?.let { loaded ->
                item {
                    Text(
                        text = HistoricalEffortsPresentation.effortCountLabel(loaded.totalEfforts),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f)
                    )
                }
                item {
                    HistoricalRangeSelector(
                        selectedLimit = historical.limit,
                        refreshing = historical.isRefreshing,
                        onLimitSelected = onLimitSelected
                    )
                }
                if (selectedMetric != null) {
                    item {
                        HistoricalMetricSelector(
                            metrics = loaded.metrics,
                            selectedMetricKey = selectedMetric.key,
                            onMetricSelected = onMetricSelected
                        )
                    }
                    item {
                        HistoricalSummary(
                            summaries = HistoricalEffortsPresentation.summaries(loaded, selectedMetric)
                        )
                    }
                    item {
                        HistoricalTrendChart(
                            data = HistoricalEffortsPresentation.chartData(
                                loaded.efforts,
                                selectedMetric.key
                            ),
                            metricFormat = selectedMetric.format
                        )
                    }
                    items(
                        HistoricalEffortsPresentation.effortListItems(
                            effortsNewestFirst = loaded.efforts,
                            metrics = loaded.metrics,
                            selectedMetric = selectedMetric
                        ),
                        key = { it.scheduledWorkoutId }
                    ) { item ->
                        HistoricalEffortRow(item)
                    }
                } else {
                    item { EmptyState("No historical metrics available.") }
                }
                historical.errorMessage?.let {
                    item {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoricalRangeSelector(
    selectedLimit: HistoricalEffortsLimit,
    refreshing: Boolean,
    onLimitSelected: (HistoricalEffortsLimit) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HistoricalEffortsPresentation.limits().forEach { limit ->
            FilterChip(
                selected = selectedLimit == limit,
                onClick = { onLimitSelected(limit) },
                enabled = !refreshing,
                label = { Text(limit.label) }
            )
        }
        if (refreshing) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun HistoricalMetricSelector(
    metrics: List<HistoricalMetricDefinition>,
    selectedMetricKey: String,
    onMetricSelected: (String) -> Unit
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        metrics.forEach { metric ->
            FilterChip(
                selected = metric.key == selectedMetricKey,
                onClick = { onMetricSelected(metric.key) },
                label = { Text(metric.label.ifBlank { metric.key }) }
            )
        }
    }
}

@Composable
private fun HistoricalSummary(summaries: List<HistoricalSummaryItem>) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        summaries.forEach { item ->
            Card(modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(item.label, style = MaterialTheme.typography.labelMedium)
                    Text(
                        item.value,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoricalTrendChart(data: HistoricalChartData, metricFormat: String) {
    val validPoints = data.points.filter { it.value != null }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Trend", style = MaterialTheme.typography.titleMedium)
            if (validPoints.isEmpty()) {
                Text("No values for this metric.")
            } else {
                val lineColor = MaterialTheme.colorScheme.primary
                val pointColor = MaterialTheme.colorScheme.primary
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                ) {
                    val decimalValues = validPoints.map { requireNotNull(it.value) }
                    val minDecimal = decimalValues.minOrNull() ?: BigDecimal.ZERO
                    val maxDecimal = decimalValues.maxOrNull() ?: BigDecimal.ZERO
                    val minValue = minDecimal.toFloat()
                    val maxValue = maxDecimal.toFloat()
                    val range = max(1f, maxValue - minValue)
                    val left = 44.dp.toPx()
                    val right = size.width - 12.dp.toPx()
                    val top = 12.dp.toPx()
                    val bottom = size.height - 34.dp.toPx()
                    val chartWidth = right - left
                    val chartHeight = bottom - top
                    val gridColor = Color.LightGray
                    repeat(4) { index ->
                        val y = top + (index / 3f) * chartHeight
                        drawLine(gridColor, Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
                    }
                    fun offsetFor(point: HistoricalChartPoint): Offset {
                        val value = requireNotNull(point.value).toFloat()
                        val x = if (data.points.size <= 1) {
                            left + chartWidth / 2f
                        } else {
                            left + (point.effortIndex.toFloat() / data.points.lastIndex.toFloat()) * chartWidth
                        }
                        val y = bottom - ((value - minValue) / range) * chartHeight
                        return Offset(x, y)
                    }
                    data.segments.forEach { segment ->
                        val offsets = segment.points.map(::offsetFor)
                        offsets.zipWithNext().forEach { (start, end) ->
                            drawLine(lineColor, start, end, strokeWidth = 3.dp.toPx())
                        }
                        offsets.forEach { point ->
                            drawCircle(pointColor, radius = 4.dp.toPx(), center = point)
                        }
                    }
                    val paint = android.graphics.Paint().apply {
                        color = android.graphics.Color.DKGRAY
                        textSize = 11.dp.toPx()
                        isAntiAlias = true
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        HistoricalEffortsPresentation.formatMetricValue(maxDecimal, metricFormat),
                        0f,
                        top + 8.dp.toPx(),
                        paint
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        HistoricalEffortsPresentation.formatMetricValue(minDecimal, metricFormat),
                        0f,
                        bottom,
                        paint
                    )
                    data.points.firstOrNull()?.let {
                        drawContext.canvas.nativeCanvas.drawText(it.dateLabel, left, size.height - 4.dp.toPx(), paint)
                    }
                    data.points.lastOrNull()?.let {
                        drawContext.canvas.nativeCanvas.drawText(
                            it.dateLabel,
                            right - 44.dp.toPx(),
                            size.height - 4.dp.toPx(),
                            paint
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoricalEffortRow(item: HistoricalEffortListItem) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = item.dateLabel,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(64.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.primaryValue,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (item.secondaryMetrics.isNotEmpty()) {
                    Text(
                        text = item.secondaryMetrics.joinToString(" - "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompletedLiftingDetails(workout: FitnessScheduledWorkout) {
    val items = FitnessPresentation.liftingResultItems(workout)
    if (items.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Workout results",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        items.forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.exerciseName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = item.summary,
                    style = MaterialTheme.typography.bodyMedium
                )
                item.notes?.let { notes ->
                    Text(
                        text = notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompletedRunningDetails(workout: FitnessScheduledWorkout) {
    val result = workout.runningResult ?: return
    if (result.externalProvider == "GARMIN") {
        AssistChip(onClick = {}, label = { Text("Garmin") })
    }
    result.externalActivityName?.takeIf { it.isNotBlank() }?.let {
        Text(
            text = it,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
        )
    }
    if (workout.plannedDistanceMiles == null) {
        result.plannedDistanceMiles?.let {
            Text("Planned distance: ${FitnessPresentation.formatDistance(it)}")
        }
    }
    result.notes?.takeIf { it.isNotBlank() }?.let {
        Text("Notes: $it")
    }
    FitnessPresentation.runningDetailSections(workout).forEach { section ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = section.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            section.metrics.forEach { metric ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(metric.label, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        metric.value,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun CompletedCyclingDetails(workout: FitnessScheduledWorkout) {
    val result = workout.cyclingResult ?: return
    val sourceLabels = listOfNotNull(
        result.externalProvider?.takeIf { it == "GARMIN" }?.let { "Garmin" },
        FitnessPresentation.externalManufacturerLabel(result.externalManufacturer)
    ).distinct()
    sourceLabels.forEach { label ->
        AssistChip(onClick = {}, label = { Text(label) })
    }
    result.externalActivityName?.takeIf { it.isNotBlank() }?.let {
        Text(
            text = it,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
        )
    }
    FitnessPresentation.cyclingDetailSections(workout).forEach { section ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = section.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            section.metrics.forEach { metric ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(metric.label, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        metric.value,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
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
private fun GarminCompletionDialog(
    garminState: FitnessGarminCompletionUiState,
    mutationInProgress: Boolean,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onCompleteWithoutGarmin: () -> Unit,
    onSelectCandidate: (String) -> Unit,
    onCompleteSelection: () -> Unit
) {
    val showManualFallback = garminState.workout.type == FitnessWorkoutTypes.Running
    AlertDialog(
        onDismissRequest = { if (!mutationInProgress) onDismiss() },
        title = { Text(garminState.workout.workoutName.ifBlank { "Finish workout" }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Scheduled: ${garminState.workout.scheduledDate}")
                when (garminState.status) {
                    FitnessGarminUiStatuses.Lookup -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator()
                            Text("Checking Garmin")
                        }
                    }
                    FitnessGarminUiStatuses.AmbiguousMatch -> {
                        Text("Choose the Garmin activity for this workout.")
                        garminState.candidates.forEach { candidate ->
                            GarminCandidateButton(
                                candidate = candidate,
                                selected = candidate.activityId == garminState.selectedActivityId,
                                enabled = !mutationInProgress,
                                onSelect = { onSelectCandidate(candidate.activityId) }
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = garminState.message ?: FitnessPresentation.garminRecoverableErrorMessage(
                                garminState.workout
                            ),
                            color = if (garminState.status == FitnessGarminUiStatuses.Error) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (garminState.status) {
                FitnessGarminUiStatuses.Lookup -> {
                    TextButton(onClick = {}, enabled = false) {
                        Text("Checking")
                    }
                }
                FitnessGarminUiStatuses.AmbiguousMatch -> {
                    Button(
                        onClick = onCompleteSelection,
                        enabled = !mutationInProgress && garminState.selectedActivityId != null
                    ) {
                        Text(if (mutationInProgress) "Saving" else "Complete")
                    }
                }
                else -> {
                    Button(onClick = onRetry, enabled = !mutationInProgress) {
                        Text(if (mutationInProgress) "Retrying" else "Retry Garmin")
                    }
                }
            }
        },
        dismissButton = {
            when (garminState.status) {
                FitnessGarminUiStatuses.Lookup -> {
                    TextButton(onClick = onDismiss, enabled = false) {
                        Text("Cancel")
                    }
                }
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (showManualFallback) {
                            TextButton(onClick = onCompleteWithoutGarmin, enabled = !mutationInProgress) {
                                Text("Complete Without Garmin")
                            }
                        }
                        TextButton(onClick = onDismiss, enabled = !mutationInProgress) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }
    )
}

@Composable
private fun GarminCandidateButton(
    candidate: FitnessGarminActivityCandidate,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit
) {
    OutlinedButton(
        onClick = onSelect,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = candidate.activityName?.takeIf { it.isNotBlank() } ?: "Garmin activity",
                fontWeight = FontWeight.SemiBold
            )
            candidate.startTimeLocal?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
            val parts = listOfNotNull(
                FitnessPresentation.formatGarminCandidateDistanceMeters(candidate.distance),
                FitnessPresentation.formatDuration(candidate.duration)
            )
            if (parts.isNotEmpty()) {
                Text(parts.joinToString(" - "), style = MaterialTheme.typography.bodySmall)
            }
            if (selected) {
                Text("Selected", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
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
private fun LoadingState(message: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator()
        Spacer(modifier = Modifier.height(12.dp))
        Text(message)
    }
}

@Composable
private fun EmptyState(message: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = message,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun RetryState(
    message: String,
    onRetry: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3F3))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(message, color = MaterialTheme.colorScheme.error)
            Button(onClick = onRetry) {
                Text("Retry")
            }
        }
    }
}
