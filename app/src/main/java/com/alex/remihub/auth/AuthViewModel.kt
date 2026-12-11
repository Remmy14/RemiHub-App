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
    private val _accessReady = MutableStateFlow(true)
    val accessReady: StateFlow<Boolean> = _accessReady.asStateFlow()
    private val _accessUnavailable = MutableStateFlow(false)
    val accessUnavailable: StateFlow<Boolean> = _accessUnavailable.asStateFlow()
    private var refreshingAccess = false
    private val pendingAccessResults = mutableListOf<(AuthenticatedUser?) -> Unit>()
    private var sessionGeneration = 0

    init {
        restoreSession()
    }

    fun restoreSession() {
        if (!repository.hasFirebaseSession()) {
            _uiState.value = AuthUiState.SignedOut()
            return
        }

        _uiState.value = AuthUiState.CheckingSession
        viewModelScope.launch {
            runCatching {
                repository.verifyCurrentSession()
            }.onSuccess { user ->
                _accessReady.value = true
                _accessUnavailable.value = false
                _uiState.value = AuthUiState.Authenticated(user)
            }.onFailure { error ->
                handleSessionFailure(error)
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

        _uiState.value = AuthUiState.SigningIn(normalizedEmail)
        viewModelScope.launch {
            runCatching {
                repository.signIn(normalizedEmail, password)
            }.onSuccess { user ->
                _accessReady.value = true
                _accessUnavailable.value = false
                _uiState.value = AuthUiState.Authenticated(user)
            }.onFailure { error ->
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
        repository.signOut()
        _accessUnavailable.value = false
        _uiState.value = AuthUiState.SignedOut()
    }

    fun refreshAccess(onResult: (AuthenticatedUser?) -> Unit = {}) {
        if (_uiState.value !is AuthUiState.Authenticated) {
            return
        }
        pendingAccessResults += onResult
        if (refreshingAccess) return
        refreshingAccess = true
        val generation = sessionGeneration
        _accessReady.value = false
        _accessUnavailable.value = false
        viewModelScope.launch {
            var verifiedUser: AuthenticatedUser? = null
            try {
                val user = repository.verifyCurrentSession()
                if (generation != sessionGeneration) return@launch
                _uiState.value = AuthUiState.Authenticated(user)
                _accessReady.value = true
                _accessUnavailable.value = false
                verifiedUser = user
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                if (generation != sessionGeneration) return@launch
                if (error is HttpException && error.code() in setOf(401, 403)) {
                    handleSessionFailure(error)
                } else {
                    // Keep the public/local shell, but do not trust cached private grants.
                    _accessUnavailable.value = true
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
