package com.alex.remihub.mead

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MeadUiState(
    val batches: List<MeadBatch> = emptyList(),
    val selectedBatch: MeadBatch? = null,
    val selectedSection: MeadSection = MeadSection.Overview,
    val includeArchived: Boolean = false,
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val mutationInProgress: String? = null,
    val editingBatch: MeadBatchForm? = null,
    val editingExistingBatchId: String? = null,
    val editingRecipeItem: MeadRecipeItem? = null,
    val addingGravityForBatchId: String? = null,
    val addingEventForBatchId: String? = null,
    val addingTaskForBatchId: String? = null,
    val reschedulingTask: MeadTask? = null,
    val formErrorMessage: String? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

class MeadViewModel(
    private val repository: MeadDataSource = MeadRepository()
) : ViewModel() {
    private val _uiState = MutableStateFlow(MeadUiState())
    val uiState: StateFlow<MeadUiState> = _uiState.asStateFlow()
    private val mutationGate = MeadMutationGate()

    init {
        refresh(initial = true)
    }

    fun refresh(initial: Boolean = false) {
        viewModelScope.launch {
            val selectedId = _uiState.value.selectedBatch?.id
            _uiState.value = _uiState.value.copy(
                isInitialLoading = initial,
                isRefreshing = !initial,
                errorMessage = null
            )
            try {
                val batches = repository.listBatches(_uiState.value.includeArchived)
                val selected = selectedId?.let { id ->
                    runCatching { repository.getBatch(id) }.getOrNull()
                }
                _uiState.value = _uiState.value.copy(
                    batches = batches,
                    selectedBatch = selected,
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

    fun toggleArchived() {
        _uiState.value = _uiState.value.copy(includeArchived = !_uiState.value.includeArchived)
        refresh(initial = false)
    }

    fun openBatch(batchId: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isRefreshing = true,
                errorMessage = null,
                successMessage = null
            )
            try {
                _uiState.value = _uiState.value.copy(
                    selectedBatch = repository.getBatch(batchId),
                    selectedSection = MeadSection.Overview,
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

    fun closeBatch() {
        _uiState.value = _uiState.value.copy(
            selectedBatch = null,
            selectedSection = MeadSection.Overview,
            errorMessage = null,
            successMessage = null
        )
    }

    fun selectSection(section: MeadSection) {
        _uiState.value = _uiState.value.copy(selectedSection = section)
    }

    fun startCreateBatch() {
        _uiState.value = _uiState.value.copy(
            editingBatch = MeadBatchForm(),
            editingExistingBatchId = null,
            formErrorMessage = null,
            errorMessage = null,
            successMessage = null
        )
    }

    fun startEditBatch(batch: MeadBatch) {
        _uiState.value = _uiState.value.copy(
            editingBatch = MeadPresentation.batchForm(batch),
            editingExistingBatchId = batch.id,
            formErrorMessage = null,
            errorMessage = null,
            successMessage = null
        )
    }

    fun updateBatchForm(form: MeadBatchForm) {
        _uiState.value = _uiState.value.copy(editingBatch = form, formErrorMessage = null)
    }

    fun closeBatchEditor() {
        _uiState.value = _uiState.value.copy(
            editingBatch = null,
            editingExistingBatchId = null,
            formErrorMessage = null
        )
    }

    fun saveBatchForm() {
        val state = _uiState.value
        val form = state.editingBatch ?: return
        val validated = MeadPresentation.validateBatchForm(form).getOrElse { throwable ->
            _uiState.value = state.copy(formErrorMessage = throwable.message ?: "Fix the batch fields.")
            return
        }
        val existingId = state.editingExistingBatchId
        val key = existingId?.let { MeadMutationKeys.updateBatch(it) } ?: MeadMutationKeys.CreateBatch
        mutate(key, formScoped = true) {
            val batch = if (existingId == null) {
                repository.createBatch(validated.batchRequest)
            } else {
                repository.updateBatch(existingId, validated.updateRequest)
            }
            if (existingId != null || validated.recipeItems.isNotEmpty()) {
                repository.replaceRecipeItems(
                    batch.id,
                    MeadRecipeItemsReplaceRequest(validated.recipeItems)
                )
            }
            val detailAfterRecipe = repository.getBatch(batch.id)
            val initialDoseError = if (existingId == null && validated.initialDoseAlreadyAdded) {
                runCatching {
                    repository.addEvent(batch.id, MeadPresentation.initialDoseEventRequest(detailAfterRecipe))
                }.exceptionOrNull()
            } else {
                null
            }
            val finalDetail = repository.getBatch(batch.id)
            val refreshedBatches = repository.listBatches(_uiState.value.includeArchived)
            _uiState.value = _uiState.value.copy(
                batches = refreshedBatches,
                selectedBatch = finalDetail,
                selectedSection = MeadSection.Overview,
                editingBatch = null,
                editingExistingBatchId = null,
                formErrorMessage = null,
                successMessage = if (initialDoseError == null) {
                    if (existingId == null) "Mead batch created." else "Mead batch updated."
                } else {
                    "Batch created, but the initial nutrient dose was not recorded: " +
                        repository.userMessage(initialDoseError)
                }
            )
        }
    }

    fun editRecipeItem(item: MeadRecipeItem?) {
        _uiState.value = _uiState.value.copy(editingRecipeItem = item, formErrorMessage = null)
    }

    fun saveRecipeItem(batchId: String, item: MeadRecipeItem?, draft: MeadRecipeItemDraft) {
        val name = draft.name.trim()
        if (name.isBlank()) {
            _uiState.value = _uiState.value.copy(formErrorMessage = "Ingredient name is required.")
            return
        }
        mutate(MeadMutationKeys.recipe(batchId), formScoped = true) {
            if (item == null) {
                repository.createRecipeItem(
                    batchId,
                    MeadRecipeItemCreateRequest(
                        name = name,
                        amount = MeadPresentation.parseDecimal(draft.amount),
                        unit = draft.unit.trim().takeIf { it.isNotBlank() },
                        notes = draft.notes.trim().takeIf { it.isNotBlank() },
                        displayOrder = draft.displayOrder
                    )
                )
            } else {
                repository.updateRecipeItem(
                    item.id,
                    MeadRecipeItemUpdateRequest(
                        name = name,
                        amount = MeadPresentation.parseDecimal(draft.amount),
                        unit = draft.unit.trim().takeIf { it.isNotBlank() },
                        notes = draft.notes.trim().takeIf { it.isNotBlank() },
                        displayOrder = draft.displayOrder
                    )
                )
            }
            refreshSelectedAndList(batchId)
            _uiState.value = _uiState.value.copy(
                editingRecipeItem = null,
                formErrorMessage = null,
                successMessage = if (item == null) "Ingredient added." else "Ingredient updated."
            )
        }
    }

    fun deleteRecipeItem(batchId: String, itemId: String) {
        mutate(MeadMutationKeys.recipe(batchId)) {
            repository.deleteRecipeItem(itemId)
            refreshSelectedAndList(batchId)
            _uiState.value = _uiState.value.copy(successMessage = "Ingredient removed.")
        }
    }

    fun startAddGravity(batchId: String) {
        _uiState.value = _uiState.value.copy(addingGravityForBatchId = batchId, formErrorMessage = null)
    }

    fun closeGravityDialog() {
        _uiState.value = _uiState.value.copy(addingGravityForBatchId = null, formErrorMessage = null)
    }

    fun addGravityReading(batchId: String, gravityText: String, eventAtText: String, notes: String) {
        val gravity = MeadPresentation.parseDecimal(gravityText) ?: run {
            _uiState.value = _uiState.value.copy(formErrorMessage = "Specific Gravity (SG) is required.")
            return
        }
        val eventAt = MeadPresentation.parseInputDateTime(eventAtText) ?: run {
            _uiState.value = _uiState.value.copy(formErrorMessage = "Reading time must use yyyy-MM-dd HH:mm.")
            return
        }
        mutate(MeadMutationKeys.gravity(batchId), formScoped = true) {
            repository.addGravityReading(
                batchId,
                MeadGravityReadingCreateRequest(
                    eventAt = eventAt.toOffsetDateTime().toString(),
                    gravity = gravity,
                    notes = notes.trim().takeIf { it.isNotBlank() }
                )
            )
            refreshSelectedAndList(batchId)
            _uiState.value = _uiState.value.copy(
                addingGravityForBatchId = null,
                formErrorMessage = null,
                successMessage = "Gravity reading added."
            )
        }
    }

    fun startAddEvent(batchId: String) {
        _uiState.value = _uiState.value.copy(addingEventForBatchId = batchId, formErrorMessage = null)
    }

    fun closeEventDialog() {
        _uiState.value = _uiState.value.copy(addingEventForBatchId = null, formErrorMessage = null)
    }

    fun addEvent(batchId: String, eventType: String, eventAtText: String, notes: String) {
        val eventAt = MeadPresentation.parseInputDateTime(eventAtText)
        if (eventAt == null) {
            _uiState.value = _uiState.value.copy(formErrorMessage = "Event time must use yyyy-MM-dd HH:mm.")
            return
        }
        if (notes.trim().isBlank()) {
            _uiState.value = _uiState.value.copy(formErrorMessage = "Event notes are required.")
            return
        }
        mutate(MeadMutationKeys.event(batchId), formScoped = true) {
            repository.addEvent(
                batchId,
                MeadEventCreateRequest(
                    eventAt = eventAt.toOffsetDateTime().toString(),
                    eventType = eventType,
                    notes = notes.trim()
                )
            )
            refreshSelectedAndList(batchId)
            _uiState.value = _uiState.value.copy(
                addingEventForBatchId = null,
                formErrorMessage = null,
                successMessage = "Timeline event added."
            )
        }
    }

    fun startAddTask(batchId: String) {
        _uiState.value = _uiState.value.copy(addingTaskForBatchId = batchId, formErrorMessage = null)
    }

    fun closeTaskDialog() {
        _uiState.value = _uiState.value.copy(addingTaskForBatchId = null, formErrorMessage = null)
    }

    fun createTask(batchId: String, taskType: String, title: String, description: String, dueAtText: String) {
        val dueAt = MeadPresentation.parseInputDateTime(dueAtText)
        if (title.trim().isBlank()) {
            _uiState.value = _uiState.value.copy(formErrorMessage = "Reminder title is required.")
            return
        }
        if (dueAt == null) {
            _uiState.value = _uiState.value.copy(formErrorMessage = "Due time must use yyyy-MM-dd HH:mm.")
            return
        }
        mutate(MeadMutationKeys.createTask(batchId), formScoped = true) {
            repository.createTask(
                batchId,
                MeadTaskCreateRequest(
                    taskType = taskType,
                    title = title.trim(),
                    description = description.trim().takeIf { it.isNotBlank() },
                    dueAt = dueAt.toOffsetDateTime().toString()
                )
            )
            refreshSelectedAndList(batchId)
            _uiState.value = _uiState.value.copy(
                addingTaskForBatchId = null,
                formErrorMessage = null,
                successMessage = "Reminder added."
            )
        }
    }

    fun completeTask(task: MeadTask, notes: String? = null) {
        mutate(MeadMutationKeys.task(task.id, "complete")) {
            repository.completeTask(
                task.id,
                MeadTaskCompleteRequest(notes = notes?.trim()?.takeIf { it.isNotBlank() })
            )
            refreshSelectedAndList(task.batchId)
            _uiState.value = _uiState.value.copy(successMessage = "Task completed.")
        }
    }

    fun startRescheduleTask(task: MeadTask) {
        _uiState.value = _uiState.value.copy(reschedulingTask = task, formErrorMessage = null)
    }

    fun closeRescheduleDialog() {
        _uiState.value = _uiState.value.copy(reschedulingTask = null, formErrorMessage = null)
    }

    fun rescheduleTask(task: MeadTask, dueAtText: String) {
        val dueAt = MeadPresentation.parseInputDateTime(dueAtText)
        if (dueAt == null) {
            _uiState.value = _uiState.value.copy(formErrorMessage = "Due time must use yyyy-MM-dd HH:mm.")
            return
        }
        mutate(MeadMutationKeys.task(task.id, "reschedule"), formScoped = true) {
            repository.rescheduleTask(task.id, MeadTaskRescheduleRequest(dueAt.toOffsetDateTime().toString()))
            refreshSelectedAndList(task.batchId)
            _uiState.value = _uiState.value.copy(
                reschedulingTask = null,
                formErrorMessage = null,
                successMessage = "Task rescheduled."
            )
        }
    }

    fun cancelTask(task: MeadTask) {
        mutate(MeadMutationKeys.task(task.id, "cancel")) {
            repository.cancelTask(task.id)
            refreshSelectedAndList(task.batchId)
            _uiState.value = _uiState.value.copy(successMessage = "Task cancelled.")
        }
    }

    fun updateStage(batch: MeadBatch, stage: String) {
        if (stage == batch.stage) return
        mutate(MeadMutationKeys.updateBatch(batch.id)) {
            repository.updateBatch(batch.id, MeadBatchUpdateRequest(stage = stage))
            refreshSelectedAndList(batch.id)
            _uiState.value = _uiState.value.copy(successMessage = "Stage updated.")
        }
    }

    fun archiveBatch(batch: MeadBatch) {
        mutate(MeadMutationKeys.updateBatch(batch.id)) {
            repository.archiveBatch(batch.id)
            refreshSelectedAndList(batch.id)
            _uiState.value = _uiState.value.copy(successMessage = "Batch archived.")
        }
    }

    private suspend fun refreshSelectedAndList(batchId: String) {
        val detail = repository.getBatch(batchId)
        val batches = repository.listBatches(_uiState.value.includeArchived)
        _uiState.update { state ->
            state.copy(
                selectedBatch = detail,
                batches = batches,
                isRefreshing = false
            )
        }
    }

    private fun mutate(
        key: String,
        formScoped: Boolean = false,
        operation: suspend () -> Unit
    ) {
        if (_uiState.value.mutationInProgress != null || !mutationGate.tryStart(key)) {
            val message = "A Mead update is still finishing. Try again in a moment."
            _uiState.value = _uiState.value.copy(
                formErrorMessage = message.takeIf { formScoped },
                errorMessage = message
            )
            return
        }
        _uiState.value = _uiState.value.copy(
            mutationInProgress = key,
            formErrorMessage = null,
            errorMessage = null,
            successMessage = null
        )
        viewModelScope.launch {
            try {
                operation()
            } catch (throwable: Throwable) {
                val message = repository.userMessage(throwable)
                _uiState.value = _uiState.value.copy(
                    formErrorMessage = message.takeIf { formScoped },
                    errorMessage = message
                )
            } finally {
                mutationGate.finish(key)
                _uiState.value = _uiState.value.copy(mutationInProgress = null)
            }
        }
    }
}

fun MeadUiState.isSavingBatch(): Boolean {
    return mutationInProgress == MeadMutationKeys.CreateBatch ||
        editingExistingBatchId?.let { mutationInProgress == MeadMutationKeys.updateBatch(it) } == true
}

fun MeadUiState.isTaskMutationInProgress(task: MeadTask): Boolean {
    return mutationInProgress == MeadMutationKeys.task(task.id, "complete") ||
        mutationInProgress == MeadMutationKeys.task(task.id, "reschedule") ||
        mutationInProgress == MeadMutationKeys.task(task.id, "cancel")
}
