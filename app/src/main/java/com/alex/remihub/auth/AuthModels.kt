package com.alex.remihub.auth

data class AuthenticatedUser(
    val id: String,
    val email: String,
    val display_name: String?,
    val role: String,
    val modules: List<String>? = null
)

data class AuthenticatedUserResponse(
    val success: Boolean,
    val data: AuthenticatedUser
)

sealed interface AuthUiState {
    data object CheckingSession : AuthUiState

    data class SignedOut(
        val message: String? = null
    ) : AuthUiState

    data class SigningIn(
        val email: String
    ) : AuthUiState

    data class Authenticated(
        val user: AuthenticatedUser
    ) : AuthUiState

    data class SessionError(
        val message: String
    ) : AuthUiState
}
