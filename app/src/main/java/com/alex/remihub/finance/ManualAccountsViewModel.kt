package com.alex.remihub.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ManualAccountsState(
    val accounts: List<ManualAccount> = emptyList(),
    val selected: ManualAccount? = null,
    val draft: ManualAccountDraft = ManualAccountDraft(),
    val fieldErrors: Map<String, String> = emptyMap(),
    val loading: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
    val success: String? = null
)

class ManualAccountsViewModel(
    private val repository: ManualAccountsDataSource = ManualAccountsRepository(),
    private val testScope: CoroutineScope? = null
) : ViewModel() {
    private val _state = MutableStateFlow(ManualAccountsState())
    val state: StateFlow<ManualAccountsState> = _state.asStateFlow()

    private fun launch(block: suspend () -> Unit) = (testScope ?: viewModelScope).launch { block() }

    fun loadAccounts() {
        launch {
            _state.value = _state.value.copy(loading = true, error = null)
            try {
                val accounts = repository.list()
                _state.value = _state.value.copy(accounts = accounts, loading = false)
            } catch (error: Exception) {
                _state.value = _state.value.copy(loading = false, error = repository.message(error))
            }
        }
    }

    fun loadDetail(id: String) {
        launch {
            _state.value = _state.value.copy(selected = null, loading = true, error = null)
            try {
                _state.value = _state.value.copy(selected = repository.get(id), loading = false)
            } catch (error: Exception) {
                _state.value = _state.value.copy(loading = false, error = repository.message(error))
            }
        }
    }

    fun startCreate() {
        _state.value = _state.value.copy(
            selected = null, draft = ManualAccountDraft(), fieldErrors = emptyMap(),
            error = null, success = null
        )
    }

    fun startEdit(id: String) {
        launch {
            _state.value = _state.value.copy(loading = true, error = null, fieldErrors = emptyMap())
            try {
                val account = repository.get(id)
                _state.value = _state.value.copy(
                    selected = account, draft = ManualAccountDraft.from(account), loading = false
                )
            } catch (error: Exception) {
                _state.value = _state.value.copy(loading = false, error = repository.message(error))
            }
        }
    }

    fun editDraft(change: (ManualAccountDraft) -> ManualAccountDraft) {
        _state.value = _state.value.copy(
            draft = change(_state.value.draft), fieldErrors = emptyMap(), error = null
        )
    }

    fun save(existingId: String?, onSaved: (ManualAccount) -> Unit) {
        if (_state.value.saving) return
        val draft = _state.value.draft
        val errors = draft.errors()
        if (errors.isNotEmpty()) {
            _state.value = _state.value.copy(fieldErrors = errors, error = "Check the highlighted fields.")
            return
        }
        val original = _state.value.selected
        if (existingId != null && original?.id != existingId) {
            _state.value = _state.value.copy(error = "Reload this account before editing.")
            return
        }
        val patch = if (original != null) draft.patch(original) else null
        if (existingId != null && patch?.size() == 0) {
            _state.value = _state.value.copy(error = "No changes to save.")
            return
        }
        _state.value = _state.value.copy(saving = true, error = null, fieldErrors = emptyMap())
        launch {
            try {
                val saved = if (existingId == null) repository.create(draft.createRequest())
                else repository.update(existingId, requireNotNull(patch))
                _state.value = _state.value.copy(
                    selected = saved,
                    accounts = (_state.value.accounts.filterNot { it.id == saved.id } + saved)
                        .sortedBy { it.name.lowercase() },
                    saving = false,
                    success = if (existingId == null) "Account created." else "Account updated."
                )
                onSaved(saved)
                loadAccounts()
            } catch (error: Exception) {
                // Keep the draft intact so the user can retry without re-entering information.
                _state.value = _state.value.copy(saving = false, error = repository.message(error))
            }
        }
    }
}
