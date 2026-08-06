package com.alex.remihub.race

import retrofit2.HttpException
import java.io.IOException

internal fun raceAdminErrorMessage(action: String, error: Throwable): String {
    val resolvedError = generateSequence(error) { it.cause }.last()
    return when {
        resolvedError is HttpException && resolvedError.code() == 401 ->
            "Sign in again to $action."
        resolvedError is HttpException && resolvedError.code() == 403 ->
            "This Firebase account is not authorized for Race administration."
        resolvedError is IOException && resolvedError.message == "RemiHub authentication is required" ->
            "Sign in to $action."
        resolvedError is IOException && resolvedError.message == "Unable to obtain a Firebase authentication token" ->
            "Unable to verify your sign-in for Race administration."
        else -> "Failed to $action: ${resolvedError.localizedMessage ?: "Unknown error"}"
    }
}
