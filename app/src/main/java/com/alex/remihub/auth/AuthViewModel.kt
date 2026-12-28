package com.alex.remihub.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuthException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException

class AuthViewModel : ViewModel() {

    private val repository = AuthRepository()

    private val _uiState = MutableStateFlow<AuthUiState>(
        AuthUiState.CheckingSession
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()
    private val _access = MutableStateFlow(AuthAccessSnapshot())
    internal val access: StateFlow<AuthAccessSnapshot> = _access.asStateFlow()
    private var refreshingAccess = false
    private val pendingAccessResults = mutableListOf<(AuthenticatedUser?) -> Unit>()
    private var sessionGeneration = 0

    init {
        restoreSession()
    }

    fun restoreSession() {
        sessionGeneration++
        refreshingAccess = false
        pendingAccessResults.clear()
        _access.value = AuthAccessSnapshot()
        if (!repository.hasFirebaseSession()) {
            _uiState.value = AuthUiState.SignedOut()
            return
        }

        val generation = sessionGeneration
        val uid = repository.currentSessionUid()
        if (uid == null) {
            _uiState.value = AuthUiState.SignedOut()
            return
        }
        _uiState.value = AuthUiState.CheckingSession
        viewModelScope.launch {
            runCatching {
                repository.verifyCurrentSession()
            }.onSuccess { user ->
                if (generation != sessionGeneration) return@onSuccess
                if (uid != repository.currentSessionUid()) {
                    restoreSession()
                    return@onSuccess
                }
                _access.value = _access.value.verified(uid)
                _uiState.value = AuthUiState.Authenticated(user)
            }.onFailure { error ->
                if (error is kotlinx.coroutines.CancellationException) throw error
                if (generation == sessionGeneration) handleSessionFailure(error)
            }
        }
    }

    fun signIn(email: String, password: String) {
        val normalizedEmail = email.trim().lowercase()

        if (normalizedEmail.isBlank() || password.isBlank()) {
            _uiState.value = AuthUiState.SignedOut(
                "Enter your administrator email and password."
            )
            return
        }

        sessionGeneration++
        val generation = sessionGeneration
        _access.value = AuthAccessSnapshot()
        _uiState.value = AuthUiState.SigningIn(normalizedEmail)
        viewModelScope.launch {
            runCatching {
                repository.signIn(normalizedEmail, password)
            }.onSuccess { user ->
                if (generation != sessionGeneration) return@onSuccess
                val uid = repository.currentSessionUid()
                if (uid == null) {
                    restoreSession()
                    return@onSuccess
                }
                _access.value = _access.value.verified(uid)
                _uiState.value = AuthUiState.Authenticated(user)
            }.onFailure { error ->
                if (error is kotlinx.coroutines.CancellationException) throw error
                if (generation != sessionGeneration) return@onFailure
                repository.signOut()
                _uiState.value = AuthUiState.SignedOut(
                    authenticationMessage(error)
                )
            }
        }
    }

    fun signOut() {
        sessionGeneration++
        refreshingAccess = false
        pendingAccessResults.clear()
        _access.value = AuthAccessSnapshot()
        repository.signOut()
        _uiState.value = AuthUiState.SignedOut()
    }

    fun refreshAccess(onResult: (AuthenticatedUser?) -> Unit = {}) {
        if (_uiState.value !is AuthUiState.Authenticated) {
            return
        }
        if (!_access.value.matches(repository.currentSessionUid())) {
            restoreSession()
            return
        }
        pendingAccessResults += onResult
        if (refreshingAccess) return
        refreshingAccess = true
        val generation = sessionGeneration
        _access.value = _access.value.pendingRefresh()
        viewModelScope.launch {
            var verifiedUser: AuthenticatedUser? = null
            try {
                val user = repository.verifyCurrentSession()
                if (generation != sessionGeneration) return@launch
                val currentUid = repository.currentSessionUid()
                if (!_access.value.matches(currentUid)) {
                    restoreSession()
                    return@launch
                }
                val previous = (_uiState.value as? AuthUiState.Authenticated)?.user
                if (previous?.id != null && previous.id != user.id) {
                    // A different account must not inherit the old navigation graph.
                    pendingAccessResults.clear()
                    refreshingAccess = false
                    sessionGeneration++
                    _uiState.value = AuthUiState.Authenticated(user)
                    _access.value = _access.value.verified(currentUid!!)
                    return@launch
                }
                _uiState.value = AuthUiState.Authenticated(user)
                _access.value = _access.value.verified(currentUid!!)
                verifiedUser = user
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                if (generation != sessionGeneration) return@launch
                if (!_access.value.matches(repository.currentSessionUid())) {
                    restoreSession()
                    return@launch
                }
                if (error is HttpException && error.code() in setOf(401, 403)) {
                    handleSessionFailure(error)
                } else {
                    // Keep the public/local shell, but do not trust cached private grants.
                    _access.value = _access.value.failed()
                }
            } finally {
                if (generation == sessionGeneration) {
                    refreshingAccess = false
                    val callbacks = pendingAccessResults.toList()
                    pendingAccessResults.clear()
                    if (_uiState.value is AuthUiState.Authenticated) {
                        callbacks.forEach { it(verifiedUser) }
                    }
                }
            }
        }
    }

    private fun handleSessionFailure(error: Throwable) {
        _access.value = AuthAccessSnapshot()
        if (error is HttpException && error.code() in setOf(401, 403)) {
            repository.signOut()
            _uiState.value = AuthUiState.SignedOut(
                "Your RemiHub session is no longer authorized. Sign in again."
            )
            return
        }

        _uiState.value = AuthUiState.SessionError(
            "Unable to verify your RemiHub session. Check your connection and retry."
        )
    }

    private fun authenticationMessage(error: Throwable): String {
        val resolvedError = generateSequence(error) { it.cause }
            .last()

        if (resolvedError is FirebaseAuthException) {
            return when (resolvedError.errorCode) {
                "ERROR_INVALID_EMAIL" -> "The email address is not valid."
                "ERROR_INVALID_CREDENTIAL",
                "ERROR_WRONG_PASSWORD",
                "ERROR_USER_NOT_FOUND" -> "The email or password is incorrect."
                "ERROR_USER_DISABLED" -> "This Firebase account is disabled."
                "ERROR_TOO_MANY_REQUESTS" -> "Too many sign-in attempts. Try again later."
                else -> "Firebase sign-in failed. Check your email and password."
            }
        }

        if (resolvedError is HttpException) {
            return when (resolvedError.code()) {
                401 -> "Firebase sign-in could not be verified by RemiHub."
                403 -> "This Firebase account is not authorized for RemiHub."
                else -> "RemiHub could not verify the signed-in account."
            }
        }

        return "Unable to sign in. Check your connection and try again."
    }
}
