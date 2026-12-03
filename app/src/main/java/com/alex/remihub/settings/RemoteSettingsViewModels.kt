package com.alex.remihub.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PortalSettingsState(
    val saved: LandingPageSettings? = null,
    val draft: LandingPageSettings? = null,
    val loading: Boolean = true,
    val saving: Boolean = false,
    val error: String? = null,
    val message: String? = null
)

class PortalSettingsViewModel(
    private val repository: RemoteSettingsDataSource = RemoteSettingsRepository()
) : ViewModel() {
    private val _state = MutableStateFlow(PortalSettingsState())
    val state = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        if (_state.value.saving) return
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null, message = null)
            try {
                val settings = repository.loadPortal()
                _state.value = _state.value.copy(saved = settings, draft = settings, loading = false)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _state.value = _state.value.copy(loading = false, error = repository.userMessage(error))
            }
        }
    }

    fun setDraft(settings: LandingPageSettings) {
        _state.value = _state.value.copy(draft = settings, message = null)
    }

    fun save() {
        val draft = _state.value.draft ?: return
        if (_state.value.saving || _state.value.loading || draft == _state.value.saved) return
        viewModelScope.launch {
            _state.value = _state.value.copy(saving = true, error = null, message = null)
            try {
                val saved = repository.savePortal(draft)
                _state.value = _state.value.copy(saved = saved, draft = saved, saving = false,
                    message = "Landing page settings saved.")
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _state.value = _state.value.copy(saving = false, error = repository.userMessage(error))
            }
        }
    }
}

data class UserManagementState(
    val users: List<EnrolledUser> = emptyList(),
    val loading: Boolean = true,
    val enrolling: Boolean = false,
    val savingUserId: String? = null,
    val loadError: String? = null,
    val enrollError: String? = null,
    val enrollmentMessage: String? = null,
    val userErrors: Map<String, String> = emptyMap(),
    val savedUserId: String? = null
)

class UserManagementViewModel(
    private val repository: RemoteSettingsDataSource = RemoteSettingsRepository()
) : ViewModel() {
    private val _state = MutableStateFlow(UserManagementState())
    val state = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        if (_state.value.loading && _state.value.users.isNotEmpty()) return
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, loadError = null)
            try {
                val users = repository.listUsers()
                _state.value = _state.value.copy(users = users, loading = false)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _state.value = _state.value.copy(loading = false, loadError = repository.userMessage(error))
            }
        }
    }

    fun enroll(firebaseUid: String, email: String, onSuccess: () -> Unit) {
        if (_state.value.enrolling || firebaseUid.isBlank() || email.isBlank()) return
        viewModelScope.launch {
            _state.value = _state.value.copy(enrolling = true, enrollError = null, enrollmentMessage = null)
            try {
                val user = repository.enroll(firebaseUid, email)
                _state.value = _state.value.copy(
                    users = (_state.value.users + user).sortedBy { it.email.lowercase() },
                    enrolling = false,
                    enrollmentMessage = "${user.email} enrolled with no module grants."
                )
                onSuccess()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _state.value = _state.value.copy(enrolling = false, enrollError = repository.userMessage(error))
            }
        }
    }

    fun saveAccess(user: EnrolledUser, isActive: Boolean, modules: List<String>) {
        if (!canEditAccess(user) || _state.value.savingUserId != null) return
        viewModelScope.launch {
            _state.value = _state.value.copy(savingUserId = user.id, savedUserId = null,
                userErrors = _state.value.userErrors - user.id)
            try {
                val updated = repository.updateUser(user.id, isActive, modules)
                _state.value = _state.value.copy(
                    users = _state.value.users.map { if (it.id == updated.id) updated else it },
                    savingUserId = null,
                    savedUserId = user.id
                )
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _state.value = _state.value.copy(savingUserId = null,
                    userErrors = _state.value.userErrors + (user.id to repository.userMessage(error)))
            }
        }
    }
}
