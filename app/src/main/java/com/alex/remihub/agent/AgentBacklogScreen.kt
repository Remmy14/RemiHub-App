package com.alex.remihub.agent

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

private data class BacklogConfirmation(
    val title: String,
    val message: String,
    val confirm: String,
    val action: () -> Unit
)

@Composable
fun AgentBacklogScreen(
    viewModel: AgentBacklogViewModel = viewModel(key = "agent-backlog"),
    onOpenCard: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var confirmation by remember { mutableStateOf<BacklogConfirmation?>(null) }
    var sortExpanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    var newItemScrollRequest by remember { mutableStateOf(0) }

    LaunchedEffect(viewModel) { viewModel.refresh() }
    LaunchedEffect(newItemScrollRequest) {
        if (newItemScrollRequest > 0) listState.scrollToItem(0)
    }

    fun confirmDiscardThen(action: () -> Unit) {
        if (state.dirty) {
            confirmation = BacklogConfirmation("Discard changes?", "Discard unsaved backlog changes?", "Discard") {
                viewModel.closeEditor()
                action()
            }
        } else action()
    }

    fun confirmDelete(item: AgentBacklogItem) {
        confirmDiscardThen {
            confirmation = BacklogConfirmation(
                "Delete backlog item?", "Delete “${item.title}”?", "Delete"
            ) { viewModel.delete(item.id) }
        }
    }

    fun confirmPromotion(item: AgentBacklogItem) {
        confirmDiscardThen {
            confirmation = BacklogConfirmation(
                "Send to Planning?",
                "Send “${item.title}” to Planning? This creates an active Agent card and starts the normal workflow.",
                "Send to Planning"
            ) { viewModel.sendToPlanning(item.id, onOpenCard) }
        }
    }

    BackHandler(enabled = state.editor != null && !state.busy) {
        confirmDiscardThen(viewModel::closeEditor)
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Backlog", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Button(onClick = {
                confirmDiscardThen {
                    viewModel.newItem()
                    newItemScrollRequest++
                }
            }, enabled = !state.busy) {
                Text("New Item")
            }
        }
        Text("Saved requests stay inactive until you send one to Planning.", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                TextButton(onClick = { sortExpanded = true }, enabled = !state.busy) {
                    Text("Sort: ${when (state.order) {
                        BacklogOrder.PRIORITY -> "Priority"
                        BacklogOrder.NEWEST -> "Newest first"
                        else -> "Custom order"
                    }} ▾")
                }
                DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                    listOf(
                        BacklogOrder.CUSTOM to "Custom order",
                        BacklogOrder.PRIORITY to "Priority",
                        BacklogOrder.NEWEST to "Newest first"
                    ).forEach { (order, label) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = {
                            sortExpanded = false
                            viewModel.setOrder(order)
                        })
                    }
                }
            }
            OutlinedButton(onClick = viewModel::refresh, enabled = !state.busy && !state.loading) { Text("Refresh") }
        }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
            TextButton(onClick = viewModel::clearError) { Text("Dismiss error") }
        }
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
            if (state.editor?.id == null && state.editor != null) {
                item(key = "new") {
                    BacklogEditorForm(
                        editor = state.editor!!, busy = state.busy,
                        onChange = viewModel::updateEditor, onSave = viewModel::save,
                        onCancel = { confirmDiscardThen(viewModel::closeEditor) }
                    )
                }
            }
            if (state.items.isEmpty() && !state.loading) {
                item(key = "empty") { Text("No saved backlog items yet.", modifier = Modifier.padding(20.dp)) }
            }
            itemsIndexed(state.items, key = { _, item -> item.id }) { index, item ->
                if (state.editor?.id == item.id) {
                    BacklogEditorForm(
                        editor = state.editor!!, busy = state.busy,
                        onChange = viewModel::updateEditor, onSave = viewModel::save,
                        onCancel = { confirmDiscardThen(viewModel::closeEditor) }
                    )
                } else {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Text(item.priority, style = MaterialTheme.typography.labelMedium)
                            }
                            Text("Updated ${item.updatedAt.take(10)}", style = MaterialTheme.typography.labelSmall)
                            Text(item.prompt, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            AgentSavedImages(item.attachments.orEmpty())
                            if (state.order == BacklogOrder.CUSTOM && state.items.size > 1) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(onClick = { viewModel.move(item.id, -1) }, enabled = !state.busy && !state.loading && index > 0) {
                                        Text("Move up")
                                    }
                                    TextButton(onClick = { viewModel.move(item.id, 1) }, enabled = !state.busy && !state.loading && index < state.items.lastIndex) {
                                        Text("Move down")
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                TextButton(onClick = { confirmDiscardThen { viewModel.edit(item.id) } }, enabled = !state.busy) { Text("Edit") }
                                TextButton(onClick = { confirmDelete(item) }, enabled = !state.busy) { Text("Delete") }
                            }
                            Button(onClick = { confirmPromotion(item) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                                Text("Send to Planning")
                            }
                        }
                    }
                }
            }
            item(key = "bottom") { Spacer(Modifier.height(12.dp)) }
        }
    }

    confirmation?.let { pending ->
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = { Text(pending.title) },
            text = { Text(pending.message) },
            confirmButton = { TextButton(onClick = {
                confirmation = null
                pending.action()
            }) { Text(pending.confirm) } },
            dismissButton = { TextButton(onClick = { confirmation = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun BacklogEditorForm(
    editor: BacklogEditor,
    busy: Boolean,
    onChange: (BacklogEditor) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    var priorityExpanded by remember { mutableStateOf(false) }
    var checkingImages by remember(editor.id) { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (editor.id == null) "New Backlog Item" else "Edit Backlog Item", style = MaterialTheme.typography.titleMedium)
            if (editor.imageMode == "preserve") AgentSavedImages(editor.attachments)
            OutlinedTextField(
                value = editor.title, onValueChange = { onChange(editor.copy(title = it)) },
                label = { Text("Title") }, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                supportingText = { Text("${editor.title.length} / 160 characters") },
                isError = editor.title.length > 160
            )
            OutlinedTextField(
                value = editor.prompt, onValueChange = { onChange(editor.copy(prompt = it)) },
                label = { Text("Full prompt") }, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                minLines = 8, maxLines = 16,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                supportingText = { Text("${editor.prompt.length} / 20,000 characters") },
                isError = editor.prompt.length > 20_000
            )
            Column {
                TextButton(onClick = { priorityExpanded = true }, enabled = !busy) { Text("Priority: ${editor.priority} ▾") }
                DropdownMenu(expanded = priorityExpanded, onDismissRequest = { priorityExpanded = false }) {
                    listOf(BacklogPriority.HIGH, BacklogPriority.MEDIUM, BacklogPriority.LOW).forEach { priority ->
                        DropdownMenuItem(text = { Text(priority) }, onClick = {
                            priorityExpanded = false
                            onChange(editor.copy(priority = priority))
                        })
                    }
                }
            }
            if (editor.id != null && editor.attachments.isNotEmpty()) {
                Column {
                    TextButton(onClick = { onChange(editor.copy(imageMode = "preserve", images = emptyList())) }, enabled = !busy) {
                        Text("Keep saved images")
                    }
                    TextButton(onClick = { onChange(editor.copy(imageMode = "remove", images = emptyList())) }, enabled = !busy) {
                        Text("Remove all saved images")
                    }
                }
                Text("To change saved images, select a complete replacement set.")
            }
            if (editor.imageMode != "preserve" && editor.id != null) Text("Saved images will be replaced when you save.")
            AgentImagePicker(images = editor.images, enabled = !busy, onCheckingChange = { checkingImages = it }, onChange = { selected ->
                onChange(editor.copy(images = selected,
                    imageMode = if (editor.id == null) "preserve" else if (selected.isEmpty()) "remove" else "replace"))
            })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSave, enabled = !busy && !checkingImages && backlogWriteError(editor.title, editor.prompt) == null) {
                    Text("Save to Backlog")
                }
                OutlinedButton(onClick = onCancel, enabled = !busy) { Text("Cancel") }
            }
        }
    }
}
