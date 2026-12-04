package com.alex.remihub.agent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BacklogEditor(
    val id: String? = null,
    val title: String = "",
    val prompt: String = "",
    val priority: String = BacklogPriority.MEDIUM,
    val attachments: List<AgentAttachment> = emptyList(),
    val images: List<AgentSelectedImage> = emptyList(),
    val imageMode: String = "preserve"
) {
    companion object {
        fun from(item: AgentBacklogItem) = BacklogEditor(item.id, item.title, item.prompt, item.priority,
            item.attachments.orEmpty())
    }
}

data class AgentBacklogUiState(
    val items: List<AgentBacklogItem> = emptyList(),
    val revision: Int = 0,
    val order: String = BacklogOrder.CUSTOM,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val editor: BacklogEditor? = null,
    val savedEditor: BacklogEditor? = null,
    val error: String? = null
) {
    val dirty: Boolean get() = editor != null && editor != savedEditor
}

class AgentBacklogViewModel(private val repository: AgentRepository = AgentRepository()) : ViewModel() {
    private val _uiState = MutableStateFlow(AgentBacklogUiState())
    val uiState: StateFlow<AgentBacklogUiState> = _uiState.asStateFlow()
    private var refreshToken = 0

    fun refresh() {
        if (_uiState.value.busy) return
        viewModelScope.launch { refreshInternal() }
    }

    fun setOrder(order: String) {
        if (order !in BacklogOrder.values || _uiState.value.busy || order == _uiState.value.order) return
        _uiState.value = _uiState.value.copy(order = order)
        refresh()
    }

    fun newItem() {
        if (_uiState.value.busy) return
        val editor = BacklogEditor()
        _uiState.value = _uiState.value.copy(editor = editor, savedEditor = editor, error = null)
    }

    fun edit(id: String) {
        if (_uiState.value.busy) return
        _uiState.value = _uiState.value.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                val editor = BacklogEditor.from(repository.getBacklogItem(id))
                _uiState.value = _uiState.value.copy(editor = editor, savedEditor = editor)
            } catch (error: Throwable) {
                _uiState.value = _uiState.value.copy(error = repository.userMessage(error))
            } finally {
                _uiState.value = _uiState.value.copy(busy = false)
            }
        }
    }

    fun updateEditor(editor: BacklogEditor) {
        if (!_uiState.value.busy && _uiState.value.editor != null) {
            _uiState.value = _uiState.value.copy(editor = editor)
        }
    }

    fun closeEditor() {
        if (!_uiState.value.busy) {
            _uiState.value = _uiState.value.copy(editor = null, savedEditor = null, error = null)
        }
    }

    fun save() {
        val editor = _uiState.value.editor ?: return
        if (_uiState.value.busy) return
        val validationError = backlogWriteError(editor.title, editor.prompt)
        if (validationError != null) {
            _uiState.value = _uiState.value.copy(error = validationError)
            return
        }
        _uiState.value = _uiState.value.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                repository.saveBacklogItem(editor.id, AgentBacklogWrite(editor.title, editor.prompt, editor.priority),
                    editor.images, editor.id != null && editor.imageMode != "preserve")
                _uiState.value = _uiState.value.copy(editor = null, savedEditor = null)
                refreshInternal()
            } catch (error: Throwable) {
                _uiState.value = _uiState.value.copy(error = repository.userMessage(error))
            } finally {
                _uiState.value = _uiState.value.copy(busy = false)
            }
        }
    }

    fun delete(id: String) {
        if (_uiState.value.busy) return
        _uiState.value = _uiState.value.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                repository.deleteBacklogItem(id)
                if (_uiState.value.editor?.id == id) {
                    _uiState.value = _uiState.value.copy(editor = null, savedEditor = null)
                }
                refreshInternal()
            } catch (error: Throwable) {
                _uiState.value = _uiState.value.copy(error = repository.userMessage(error))
            } finally {
                _uiState.value = _uiState.value.copy(busy = false)
            }
        }
    }

    fun sendToPlanning(id: String, onCardCreated: (String) -> Unit) {
        if (_uiState.value.busy) return
        _uiState.value = _uiState.value.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                val cardId = repository.sendBacklogToPlanning(id)
                // Promotion is idempotent: the same ID also recovers a lost HTTP response.
                _uiState.value = _uiState.value.copy(
                    items = _uiState.value.items.filterNot { it.id == id },
                    editor = null, savedEditor = null
                )
                onCardCreated(cardId)
                refreshInternal()
            } catch (error: Throwable) {
                _uiState.value = _uiState.value.copy(error = repository.userMessage(error))
            } finally {
                _uiState.value = _uiState.value.copy(busy = false)
            }
        }
    }

    fun move(id: String, direction: Int) {
        val state = _uiState.value
        if (state.busy || state.loading || state.order != BacklogOrder.CUSTOM) return
        val from = state.items.indexOfFirst { it.id == id }
        val to = from + direction
        if (from < 0 || to !in state.items.indices) return
        val moved = state.items.toMutableList().apply { add(to, removeAt(from)) }
        _uiState.value = state.copy(items = moved, busy = true, error = null)
        viewModelScope.launch {
            try {
                val revision = repository.reorderBacklog(moved.map { it.id }, state.revision)
                _uiState.value = _uiState.value.copy(revision = revision)
            } catch (error: Throwable) {
                _uiState.value = _uiState.value.copy(items = state.items)
                refreshInternal()
                _uiState.value = _uiState.value.copy(error = "Unable to save backlog order: ${repository.userMessage(error)}. Refresh to check the current order.")
            } finally {
                _uiState.value = _uiState.value.copy(busy = false)
            }
        }
    }

    fun clearError() { _uiState.value = _uiState.value.copy(error = null) }

    private suspend fun refreshInternal() {
        val token = ++refreshToken
        val order = _uiState.value.order
        _uiState.value = _uiState.value.copy(loading = true, error = null)
        try {
            val response = repository.listBacklog(order)
            if (token == refreshToken && order == _uiState.value.order) {
                _uiState.value = _uiState.value.copy(items = response.data, revision = response.revision)
            }
        } catch (error: Throwable) {
            if (token == refreshToken) {
                _uiState.value = _uiState.value.copy(error = repository.userMessage(error))
            }
        } finally {
            if (token == refreshToken) _uiState.value = _uiState.value.copy(loading = false)
        }
    }
}
