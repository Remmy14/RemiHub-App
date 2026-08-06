package com.alex.remihub.race

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class RaceAdminErrorMessageTest {
    @Test
    fun unauthorizedResponseAsksUserToSignInAgain() {
        assertEquals(
            "Sign in again to start the race.",
            raceAdminErrorMessage("start the race", httpException(401))
        )
    }

    @Test
    fun forbiddenResponseShowsRaceAdministrationDenial() {
        assertEquals(
            "This Firebase account is not authorized for Race administration.",
            raceAdminErrorMessage("start the race", httpException(403))
        )
    }

    @Test
    fun signedOutStateAsksUserToSignIn() {
        assertEquals(
            "Sign in to create a pool.",
            raceAdminErrorMessage("create a pool", IOException("RemiHub authentication is required"))
        )
    }

    @Test
    fun tokenFailureShowsVerificationFailure() {
        assertEquals(
            "Unable to verify your sign-in for Race administration.",
            raceAdminErrorMessage(
                "create a pool",
                IOException("Unable to obtain a Firebase authentication token")
            )
        )
    }

    private fun httpException(code: Int): HttpException {
        val body = "{}".toResponseBody("application/json".toMediaType())
        return HttpException(Response.error<Any>(code, body))
    }
}
