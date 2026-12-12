package com.alex.remihub.mead
import com.alex.remihub.ui.ModuleIntro

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun MeadScreen(viewModel: MeadViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { snackbarHostState.showSnackbar(it) }
    }
    LaunchedEffect(state.successMessage) {
        state.successMessage?.let { snackbarHostState.showSnackbar(it) }
    }

    BackHandler(enabled = state.selectedBatch != null) {
        viewModel.closeBatch()
    }

    Scaffold(
        floatingActionButton = {
            if (state.selectedBatch == null && state.editingBatch == null) {
                FloatingActionButton(onClick = viewModel::startCreateBatch) {
                    Icon(Icons.Default.Add, contentDescription = "Add Mead batch")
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
            if (state.selectedBatch == null) {
                MeadBatchList(
                    state = state,
                    onRefresh = { viewModel.refresh() },
                    onToggleArchived = viewModel::toggleArchived,
                    onAddBatch = viewModel::startCreateBatch,
                    onOpenBatch = viewModel::openBatch
                )
            } else {
                MeadBatchDetail(
                    state = state,
                    batch = state.selectedBatch!!,
                    onBack = viewModel::closeBatch,
                    onRefresh = { viewModel.openBatch(state.selectedBatch!!.id) },
                    onSelectSection = viewModel::selectSection,
                    onEditBatch = viewModel::startEditBatch,
                    onArchiveBatch = viewModel::archiveBatch,
                    onStageChange = viewModel::updateStage,
                    onAddGravity = viewModel::startAddGravity,
                    onAddEvent = viewModel::startAddEvent,
                    onAddTask = viewModel::startAddTask,
                    onEditRecipe = viewModel::editRecipeItem,
                    onDeleteRecipe = viewModel::deleteRecipeItem,
                    onCompleteTask = viewModel::completeTask,
                    onRescheduleTask = viewModel::startRescheduleTask,
                    onCancelTask = viewModel::cancelTask
                )
            }
        }
    }

    state.editingBatch?.let { form ->
        MeadBatchEditorDialog(
            form = form,
            isSaving = state.isSavingBatch(),
            errorMessage = state.formErrorMessage,
            existingBatchId = state.editingExistingBatchId,
            onChange = viewModel::updateBatchForm,
            onDismiss = viewModel::closeBatchEditor,
            onSave = viewModel::saveBatchForm
        )
    }

    state.editingRecipeItem?.let { item ->
        val batch = state.selectedBatch
        if (batch != null) {
            RecipeItemDialog(
                title = "Edit ingredient",
                initial = MeadRecipeItemDraft(
                    id = item.id,
                    name = item.name,
                    amount = MeadPresentation.formatDecimal(item.amount),
                    unit = item.unit.orEmpty(),
                    notes = item.notes.orEmpty(),
                    displayOrder = item.displayOrder
                ),
                isSaving = state.mutationInProgress == MeadMutationKeys.recipe(batch.id),
                errorMessage = state.formErrorMessage,
                onDismiss = { viewModel.editRecipeItem(null) },
                onSave = { draft -> viewModel.saveRecipeItem(batch.id, item.takeIf { it.id.isNotBlank() }, draft) }
            )
        }
    }

    state.addingGravityForBatchId?.let { batchId ->
        GravityDialog(
            isSaving = state.mutationInProgress == MeadMutationKeys.gravity(batchId),
            errorMessage = state.formErrorMessage,
            onDismiss = viewModel::closeGravityDialog,
            onSave = { gravity, eventAt, notes -> viewModel.addGravityReading(batchId, gravity, eventAt, notes) }
        )
    }

    state.addingEventForBatchId?.let { batchId ->
        EventDialog(
            isSaving = state.mutationInProgress == MeadMutationKeys.event(batchId),
            errorMessage = state.formErrorMessage,
            onDismiss = viewModel::closeEventDialog,
            onSave = { type, eventAt, notes -> viewModel.addEvent(batchId, type, eventAt, notes) }
        )
    }

    state.addingTaskForBatchId?.let { batchId ->
        TaskDialog(
            isSaving = state.mutationInProgress == MeadMutationKeys.createTask(batchId),
            errorMessage = state.formErrorMessage,
            onDismiss = viewModel::closeTaskDialog,
            onSave = { type, title, description, dueAt ->
                viewModel.createTask(batchId, type, title, description, dueAt)
            }
        )
    }

    state.reschedulingTask?.let { task ->
        RescheduleDialog(
            task = task,
            isSaving = state.mutationInProgress == MeadMutationKeys.task(task.id, "reschedule"),
            errorMessage = state.formErrorMessage,
            onDismiss = viewModel::closeRescheduleDialog,
            onSave = { dueAt -> viewModel.rescheduleTask(task, dueAt) }
        )
    }
}

@Composable
private fun MeadBatchList(
    state: MeadUiState,
    onRefresh: () -> Unit,
    onToggleArchived: () -> Unit,
    onAddBatch: () -> Unit,
    onOpenBatch: (String) -> Unit
) {
    ModuleIntro("Cellar", "Mead", "Batches, recipes and next steps")
    Spacer(modifier = Modifier.height(12.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Show archived", style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.width(8.dp))
            Switch(checked = state.includeArchived, onCheckedChange = { onToggleArchived() })
        }
        IconButton(onClick = onRefresh) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh Mead")
        }
    }
    Spacer(modifier = Modifier.height(12.dp))
    when {
        state.isInitialLoading -> LoadingState()
        state.batches.isEmpty() && state.errorMessage != null -> RetryState(onRetry = onRefresh)
        state.batches.isEmpty() -> EmptyState(onAddBatch = onAddBatch)
        else -> LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 88.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(state.batches) { batch ->
                MeadBatchCard(batch = batch, onClick = { onOpenBatch(batch.id) })
            }
        }
    }
}

@Composable
private fun MeadBatchCard(batch: MeadBatch, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    batch.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                PriorityChip(task = batch.nextPendingTask)
            }
            Text(
                "${MeadPresentation.stageLabel(batch.stage)} - ${MeadPresentation.batchAgeLabel(batch.startAt)}",
                style = MaterialTheme.typography.bodyMedium
            )
            val gravity = listOfNotNull(
                batch.originalGravity?.let { "OG ${MeadPresentation.formatGravity(it)}" },
                batch.latestGravity?.let { "SG ${MeadPresentation.formatGravity(it)}" }
            ).joinToString(" -> ")
            if (gravity.isNotBlank()) Text(gravity, style = MaterialTheme.typography.bodyLarge)
            val abv = listOfNotNull(
                batch.estimatedCurrentAbv?.let { "Est. ABV ${MeadPresentation.formatAbv(it)}" },
                batch.projectedFinalAbv?.let { "Projected ${MeadPresentation.formatAbv(it)}" }
            ).joinToString(" - ")
            if (abv.isNotBlank()) Text(abv, style = MaterialTheme.typography.bodyMedium)
            batch.nextPendingTask?.let { task ->
                Text(
                    "Next: ${task.title} - ${MeadPresentation.taskDueLabel(task)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            } ?: Text("No pending tasks", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun PriorityChip(task: MeadTask?) {
    val priority = MeadPresentation.taskPriority(task) ?: return
    val label = when (priority) {
        MeadTaskPriority.Overdue -> "Overdue"
        MeadTaskPriority.DueToday -> "Due today"
        MeadTaskPriority.Future -> "Upcoming"
        MeadTaskPriority.Completed -> "Done"
        MeadTaskPriority.Cancelled -> "Cancelled"
    }
    val color = when (priority) {
        MeadTaskPriority.Overdue -> MaterialTheme.colorScheme.errorContainer
        MeadTaskPriority.DueToday -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    AssistChip(
        onClick = {},
        label = { Text(label) },
        colors = androidx.compose.material3.AssistChipDefaults.assistChipColors(containerColor = color)
    )
}

@Composable
private fun MeadBatchDetail(
    state: MeadUiState,
    batch: MeadBatch,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectSection: (MeadSection) -> Unit,
    onEditBatch: (MeadBatch) -> Unit,
    onArchiveBatch: (MeadBatch) -> Unit,
    onStageChange: (MeadBatch, String) -> Unit,
    onAddGravity: (String) -> Unit,
    onAddEvent: (String) -> Unit,
    onAddTask: (String) -> Unit,
    onEditRecipe: (MeadRecipeItem?) -> Unit,
    onDeleteRecipe: (String, String) -> Unit,
    onCompleteTask: (MeadTask) -> Unit,
    onRescheduleTask: (MeadTask) -> Unit,
    onCancelTask: (MeadTask) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Back to Mead batches")
        }
        Text(
            batch.name,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onRefresh) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh batch")
        }
        IconButton(onClick = { onEditBatch(batch) }) {
            Icon(Icons.Default.Edit, contentDescription = "Edit batch")
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    SectionTabs(selected = state.selectedSection, onSelect = onSelectSection)
    Spacer(modifier = Modifier.height(12.dp))
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        when (state.selectedSection) {
            MeadSection.Overview -> item {
                OverviewSection(
                    batch = batch,
                    onStageChange = onStageChange,
                    onArchiveBatch = onArchiveBatch,
                    onAddGravity = onAddGravity
                )
            }
            MeadSection.Recipe -> item {
                RecipeSection(
                    batch = batch,
                    onAdd = { onEditRecipe(MeadRecipeItem()) },
                    onEdit = onEditRecipe,
                    onDelete = { item -> onDeleteRecipe(batch.id, item.id) }
                )
            }
            MeadSection.Timeline -> item {
                TimelineSection(batch = batch, onAddEvent = { onAddEvent(batch.id) })
            }
            MeadSection.Tasks -> item {
                TasksSection(
                    state = state,
                    batch = batch,
                    onAddTask = { onAddTask(batch.id) },
                    onComplete = onCompleteTask,
                    onReschedule = onRescheduleTask,
                    onCancel = onCancelTask
                )
            }
        }
    }
}

@Composable
private fun SectionTabs(selected: MeadSection, onSelect: (MeadSection) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        MeadSection.values().forEach { section ->
            FilterChip(
                selected = selected == section,
                onClick = { onSelect(section) },
                label = { Text(section.name) }
            )
        }
    }
}

@Composable
private fun OverviewSection(
    batch: MeadBatch,
    onStageChange: (MeadBatch, String) -> Unit,
    onArchiveBatch: (MeadBatch) -> Unit,
    onAddGravity: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(shape = RoundedCornerShape(8.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailRow("Stage", MeadPresentation.stageLabel(batch.stage))
                DetailRow("Started", MeadPresentation.formatShortDateTime(batch.startAt))
                DetailRow("Age", MeadPresentation.batchAgeLabel(batch.startAt))
                DetailRow("Volume", "${MeadPresentation.formatDecimal(batch.volume)} ${batch.volumeUnit}".trim())
                DetailRow("OG", MeadPresentation.formatGravity(batch.originalGravity))
                DetailRow("Latest SG", MeadPresentation.formatGravity(batch.latestGravity).ifBlank { "Not recorded" })
                DetailRow("Target FG", MeadPresentation.formatGravity(batch.targetFinalGravity).ifBlank { "Not set" })
                DetailRow("Estimated ABV", MeadPresentation.formatAbv(batch.estimatedCurrentAbv).ifBlank { "Not available" })
                DetailRow("Projected ABV", MeadPresentation.formatAbv(batch.projectedFinalAbv).ifBlank { "Not available" })
                DetailRow("Next task", batch.nextPendingTask?.let { "${it.title} - ${MeadPresentation.taskDueLabel(it)}" } ?: "None")
                batch.notes?.takeIf { it.isNotBlank() }?.let { DetailRow("Notes", it) }
            }
        }
        StageSelector(current = batch.stage, onSelect = { onStageChange(batch, it) })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onAddGravity(batch.id) }) { Text("Add SG") }
            if (batch.stage != MeadStages.Archived) {
                OutlinedButton(onClick = { onArchiveBatch(batch) }) { Text("Archive") }
            }
        }
        batch.tosnaSummary?.let { TosnaSummaryCard(it) }
    }
}

@Composable
private fun StageSelector(current: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { expanded = true }) {
            Text("Stage: ${MeadPresentation.stageLabel(current)}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            MeadStages.All.forEach { stage ->
                DropdownMenuItem(
                    text = { Text(MeadPresentation.stageLabel(stage)) },
                    onClick = {
                        expanded = false
                        onSelect(stage)
                    }
                )
            }
        }
    }
}

@Composable
private fun TosnaSummaryCard(summary: MeadTosnaSummary) {
    Card(shape = RoundedCornerShape(8.dp)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("TOSNA enabled", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(MeadPresentation.tosnaSummaryLine(summary))
            summary.doses.forEach { dose ->
                Text(MeadPresentation.tosnaDoseLabel(dose), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun RecipeSection(
    batch: MeadBatch,
    onAdd: () -> Unit,
    onEdit: (MeadRecipeItem) -> Unit,
    onDelete: (MeadRecipeItem) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Recipe", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Button(onClick = onAdd) { Text("Add ingredient") }
        }
        batch.recipeNotes?.takeIf { it.isNotBlank() }?.let { Text(it) }
        if (batch.recipeItems.isEmpty()) {
            Text("No ingredients recorded yet.")
        } else {
            batch.recipeItems.forEach { item ->
                Card(shape = RoundedCornerShape(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, fontWeight = FontWeight.Bold)
                            val amount = listOfNotNull(
                                MeadPresentation.formatDecimal(item.amount).takeIf { it.isNotBlank() },
                                item.unit
                            ).joinToString(" ")
                            if (amount.isNotBlank()) Text(amount)
                            item.notes?.takeIf { it.isNotBlank() }?.let { Text(it) }
                        }
                        IconButton(onClick = { onEdit(item) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit ingredient")
                        }
                        IconButton(onClick = { onDelete(item) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove ingredient")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineSection(batch: MeadBatch, onAddEvent: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Timeline", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Button(onClick = onAddEvent) { Text("Add event") }
        }
        if (batch.timeline.isEmpty()) {
            Text("No timeline events yet.")
        } else {
            batch.timeline.sortedByDescending { MeadPresentation.parseInstant(it.eventAt) }.forEach { event ->
                Card(shape = RoundedCornerShape(8.dp)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "${MeadPresentation.formatShortDateTime(event.eventAt)} - ${MeadPresentation.eventTypeLabel(event.eventType)}",
                            fontWeight = FontWeight.Bold
                        )
                        event.gravity?.let { Text("SG ${MeadPresentation.formatGravity(it)}") }
                        event.notes?.takeIf { it.isNotBlank() }?.let { Text(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TasksSection(
    state: MeadUiState,
    batch: MeadBatch,
    onAddTask: () -> Unit,
    onComplete: (MeadTask) -> Unit,
    onReschedule: (MeadTask) -> Unit,
    onCancel: (MeadTask) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Tasks", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Button(onClick = onAddTask) { Text("Add reminder") }
        }
        if (batch.tasks.isEmpty()) {
            Text("No tasks recorded yet.")
        } else {
            batch.tasks.sortedWith(compareBy<MeadTask> { it.status != MeadTaskStatuses.Pending }.thenBy { it.dueAt })
                .forEach { task ->
                    TaskCard(
                        task = task,
                        inProgress = state.isTaskMutationInProgress(task),
                        onComplete = { onComplete(task) },
                        onReschedule = { onReschedule(task) },
                        onCancel = { onCancel(task) }
                    )
                }
        }
    }
}

@Composable
private fun TaskCard(
    task: MeadTask,
    inProgress: Boolean,
    onComplete: () -> Unit,
    onReschedule: () -> Unit,
    onCancel: () -> Unit
) {
    val priority = MeadPresentation.taskPriority(task)
    val container = when (priority) {
        MeadTaskPriority.Overdue -> MaterialTheme.colorScheme.errorContainer
        MeadTaskPriority.DueToday -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    Card(shape = RoundedCornerShape(8.dp), colors = CardDefaults.cardColors(containerColor = container)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(task.title, fontWeight = FontWeight.Bold)
            task.description?.takeIf { it.isNotBlank() }?.let { Text(it) }
            Text(MeadPresentation.taskDueLabel(task))
            Text("${MeadPresentation.taskTypeLabel(task.taskType)}${task.source?.let { " - $it" } ?: ""}")
            if (task.status == MeadTaskStatuses.Pending) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onComplete, enabled = !inProgress) { Text(if (inProgress) "Saving..." else "Complete") }
                    OutlinedButton(onClick = onReschedule, enabled = !inProgress) { Text("Reschedule") }
                    OutlinedButton(onClick = onCancel, enabled = !inProgress) { Text("Cancel") }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(120.dp))
        Text(value, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun MeadBatchEditorDialog(
    form: MeadBatchForm,
    isSaving: Boolean,
    errorMessage: String?,
    existingBatchId: String?,
    onChange: (MeadBatchForm) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(if (existingBatchId == null) "Create Mead batch" else "Edit Mead batch") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                OutlinedTextField(form.name, { onChange(form.copy(name = it)) }, label = { Text("Batch name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(form.startAt, { onChange(form.copy(startAt = it)) }, label = { Text("Start date/time") }, modifier = Modifier.fillMaxWidth())
                StageFormSelector(form.stage, onSelect = { onChange(form.copy(stage = it)) })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        form.volume,
                        { onChange(form.copy(volume = it)) },
                        label = { Text("Volume") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(form.volumeUnit, { onChange(form.copy(volumeUnit = it)) }, label = { Text("Unit") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    form.originalGravity,
                    { onChange(form.copy(originalGravity = it)) },
                    label = { Text("Original Gravity") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    form.targetFinalGravity,
                    { onChange(form.copy(targetFinalGravity = it)) },
                    label = { Text("Target Final Gravity") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(form.notes, { onChange(form.copy(notes = it)) }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                OutlinedTextField(form.recipeNotes, { onChange(form.copy(recipeNotes = it)) }, label = { Text("Recipe notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                Divider()
                Text("Ingredients", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                form.recipeItems.forEachIndexed { index, item ->
                    RecipeDraftRow(
                        item = item,
                        onChange = { updated ->
                            onChange(form.copy(recipeItems = form.recipeItems.toMutableList().also { it[index] = updated }))
                        },
                        onRemove = {
                            val updated = form.recipeItems.toMutableList().also { it.removeAt(index) }
                            onChange(form.copy(recipeItems = updated.ifEmpty { listOf(MeadRecipeItemDraft()) }))
                        }
                    )
                }
                OutlinedButton(onClick = { onChange(form.copy(recipeItems = form.recipeItems + MeadRecipeItemDraft())) }) {
                    Text("Add ingredient")
                }
                Divider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("TOSNA enabled", modifier = Modifier.weight(1f))
                    Switch(form.tosnaEnabled, { onChange(form.copy(tosnaEnabled = it)) })
                }
                if (form.tosnaEnabled) {
                    OutlinedTextField(form.tosnaNutrientName, { onChange(form.copy(tosnaNutrientName = it)) }, label = { Text("Nutrient name") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            form.tosnaTotalAmount,
                            { onChange(form.copy(tosnaTotalAmount = it)) },
                            label = { Text("Total amount") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(form.tosnaUnit, { onChange(form.copy(tosnaUnit = it)) }, label = { Text("Unit") }, modifier = Modifier.weight(1f))
                    }
                    val perDose = MeadPresentation.parseDecimal(form.tosnaTotalAmount)
                        ?.divide(java.math.BigDecimal("4"))
                        ?.let { MeadPresentation.formatDecimal(it) }
                    if (perDose != null) {
                        Text("Each addition: $perDose ${form.tosnaUnit}")
                    }
                    Text("Dose 1 - at pitch/start")
                    Text("Dose 2 - +24 hours")
                    Text("Dose 3 - +48 hours")
                    Text("Dose 4 - +72 hours")
                    if (existingBatchId == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = form.initialDoseAlreadyAdded,
                                onCheckedChange = { onChange(form.copy(initialDoseAlreadyAdded = it)) }
                            )
                            Text("Initial nutrient dose already added")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onSave, enabled = !isSaving) {
                Text(if (isSaving) "Saving..." else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") }
        }
    )
}

@Composable
private fun RecipeDraftRow(
    item: MeadRecipeItemDraft,
    onChange: (MeadRecipeItemDraft) -> Unit,
    onRemove: () -> Unit
) {
    Card(shape = RoundedCornerShape(8.dp)) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(item.name, { onChange(item.copy(name = it)) }, label = { Text("Ingredient") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(item.amount, { onChange(item.copy(amount = it)) }, label = { Text("Amount") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(item.unit, { onChange(item.copy(unit = it)) }, label = { Text("Unit") }, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(item.notes, { onChange(item.copy(notes = it)) }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = onRemove) { Text("Remove") }
        }
    }
}

@Composable
private fun StageFormSelector(current: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { expanded = true }) { Text("Stage: ${MeadPresentation.stageLabel(current)}") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            MeadStages.All.forEach { stage ->
                DropdownMenuItem(text = { Text(MeadPresentation.stageLabel(stage)) }, onClick = {
                    expanded = false
                    onSelect(stage)
                })
            }
        }
    }
}

@Composable
private fun RecipeItemDialog(
    title: String,
    initial: MeadRecipeItemDraft,
    isSaving: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (MeadRecipeItemDraft) -> Unit
) {
    var draft by remember(initial.id) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                RecipeDraftRow(item = draft, onChange = { draft = it }, onRemove = onDismiss)
            }
        },
        confirmButton = { Button(onClick = { onSave(draft) }, enabled = !isSaving) { Text(if (isSaving) "Saving..." else "Save") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") } }
    )
}

@Composable
private fun GravityDialog(
    isSaving: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var gravity by remember { mutableStateOf("") }
    var eventAt by remember { mutableStateOf(MeadPresentation.nowInputText()) }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Add gravity reading") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                OutlinedTextField(gravity, { gravity = it }, label = { Text("Specific Gravity (SG)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(eventAt, { eventAt = it }, label = { Text("Reading time") })
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") })
            }
        },
        confirmButton = { Button(onClick = { onSave(gravity, eventAt, notes) }, enabled = !isSaving) { Text(if (isSaving) "Saving..." else "Save") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") } }
    )
}

@Composable
private fun EventDialog(
    isSaving: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var eventType by remember { mutableStateOf(MeadEventTypes.Note) }
    var eventAt by remember { mutableStateOf(MeadPresentation.nowInputText()) }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Add timeline event") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                EventTypeSelector(eventType, onSelect = { eventType = it })
                OutlinedTextField(eventAt, { eventAt = it }, label = { Text("Event time") })
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, minLines = 2)
            }
        },
        confirmButton = { Button(onClick = { onSave(eventType, eventAt, notes) }, enabled = !isSaving) { Text(if (isSaving) "Saving..." else "Save") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") } }
    )
}

@Composable
private fun EventTypeSelector(current: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val options = listOf(MeadEventTypes.Note, MeadEventTypes.Racking, MeadEventTypes.NutrientAddition, MeadEventTypes.Other)
    Column {
        OutlinedButton(onClick = { expanded = true }) { Text(MeadPresentation.eventTypeLabel(current)) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { type ->
                DropdownMenuItem(text = { Text(MeadPresentation.eventTypeLabel(type)) }, onClick = {
                    expanded = false
                    onSelect(type)
                })
            }
        }
    }
}

@Composable
private fun TaskDialog(
    isSaving: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var taskType by remember { mutableStateOf(MeadTaskTypes.Custom) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var dueAt by remember { mutableStateOf(MeadPresentation.nowInputText()) }
    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Add reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                TaskTypeSelector(taskType, onSelect = {
                    taskType = it
                    title = when (it) {
                        MeadTaskTypes.CheckGravity -> "Check gravity"
                        MeadTaskTypes.ConsiderRacking -> "Evaluate for racking"
                        MeadTaskTypes.CheckClarityTaste -> "Check clarity or taste"
                        MeadTaskTypes.ConsiderBottling -> "Consider bottling"
                        else -> title
                    }
                })
                OutlinedTextField(title, { title = it }, label = { Text("Title") })
                OutlinedTextField(description, { description = it }, label = { Text("Description") })
                OutlinedTextField(dueAt, { dueAt = it }, label = { Text("Due time") })
            }
        },
        confirmButton = { Button(onClick = { onSave(taskType, title, description, dueAt) }, enabled = !isSaving) { Text(if (isSaving) "Saving..." else "Save") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") } }
    )
}

@Composable
private fun TaskTypeSelector(current: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { expanded = true }) { Text(MeadPresentation.taskTypeLabel(current)) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            MeadTaskTypes.All.forEach { type ->
                DropdownMenuItem(text = { Text(MeadPresentation.taskTypeLabel(type)) }, onClick = {
                    expanded = false
                    onSelect(type)
                })
            }
        }
    }
}

@Composable
private fun RescheduleDialog(
    task: MeadTask,
    isSaving: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var dueAt by remember(task.id) { mutableStateOf(MeadPresentation.formatInputDateTime(task.dueAt)) }
    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Reschedule task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text(task.title)
                OutlinedTextField(dueAt, { dueAt = it }, label = { Text("New due time") })
            }
        },
        confirmButton = { Button(onClick = { onSave(dueAt) }, enabled = !isSaving) { Text(if (isSaving) "Saving..." else "Save") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") } }
    )
}

@Composable
private fun LoadingState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator()
        Spacer(modifier = Modifier.height(12.dp))
        Text("Loading Mead batches")
    }
}

@Composable
private fun RetryState(onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Mead could not load.")
        Spacer(modifier = Modifier.height(8.dp))
        Button(onClick = onRetry) { Text("Retry") }
    }
}

@Composable
private fun EmptyState(onAddBatch: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("No mead batches yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("Add your first batch to start tracking it.")
        Spacer(modifier = Modifier.height(12.dp))
        Button(onClick = onAddBatch) { Text("Add batch") }
    }
}
