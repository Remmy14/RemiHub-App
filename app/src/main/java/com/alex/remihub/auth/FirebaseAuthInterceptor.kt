package com.alex.remihub.auth

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

internal class FirebaseAuthInterceptor(
    private val tokenProvider: AuthTokenProvider = FirebaseAuthTokenProvider()
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val isPublicRequest = AuthRequestPolicy.isPublicRequest(
            originalRequest.method,
            originalRequest.url.encodedPath
        )

        if (isPublicRequest) {
            return chain.proceed(originalRequest)
        }

        if (!tokenProvider.hasSignedInUser()) {
            throw IOException("RemiHub authentication is required")
        }

        val initialToken = tokenProvider.getIdToken(forceRefresh = false)
        if (initialToken.isNullOrBlank()) {
            throw IOException("Unable to obtain a Firebase authentication token")
        }

        val authenticatedRequest = withBearerToken(originalRequest, initialToken)
        val response = chain.proceed(authenticatedRequest)

        if (response.code != 401) {
            return response
        }

        val refreshedToken = tokenProvider.getIdToken(forceRefresh = true)
        if (refreshedToken.isNullOrBlank()) {
            return response
        }

        response.close()
        return chain.proceed(withBearerToken(originalRequest, refreshedToken))
    }

    private fun withBearerToken(request: Request, token: String): Request {
        return request.newBuilder()
            .header("Authorization", "Bearer $token")
            .build()
    }
}

internal interface AuthTokenProvider {
    fun hasSignedInUser(): Boolean
    fun getIdToken(forceRefresh: Boolean): String?
}

private class FirebaseAuthTokenProvider(
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance()
) : AuthTokenProvider {
    override fun hasSignedInUser(): Boolean = firebaseAuth.currentUser != null

    override fun getIdToken(forceRefresh: Boolean): String? {
        val user = firebaseAuth.currentUser ?: return null
        return try {
            Tasks.await(
                user.getIdToken(forceRefresh),
                TOKEN_TIMEOUT_SECONDS,
                TimeUnit.SECONDS
            ).token
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val TOKEN_TIMEOUT_SECONDS = 20L
    }
}
