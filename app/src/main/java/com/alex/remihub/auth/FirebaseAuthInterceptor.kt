package com.alex.remihub.auth

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

class FirebaseAuthInterceptor(
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance()
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val isPublicRequest = AuthRequestPolicy.isPublicPath(
            originalRequest.url.encodedPath
        )
        val user = firebaseAuth.currentUser

        if (user == null) {
            if (isPublicRequest) {
                return chain.proceed(originalRequest)
            }

            throw IOException("RemiHub authentication is required")
        }

        val initialToken = getIdToken(user, forceRefresh = false)
        if (initialToken.isNullOrBlank()) {
            if (isPublicRequest) {
                return chain.proceed(originalRequest)
            }

            throw IOException("Unable to obtain a Firebase authentication token")
        }

        val authenticatedRequest = withBearerToken(originalRequest, initialToken)
        val response = chain.proceed(authenticatedRequest)

        if (response.code != 401) {
            return response
        }

        val refreshedToken = getIdToken(user, forceRefresh = true)
        if (refreshedToken.isNullOrBlank()) {
            return response
        }

        response.close()
        return chain.proceed(withBearerToken(originalRequest, refreshedToken))
    }

    private fun getIdToken(user: FirebaseUser, forceRefresh: Boolean): String? {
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

    private fun withBearerToken(request: Request, token: String): Request {
        return request.newBuilder()
            .header("Authorization", "Bearer $token")
            .build()
    }

    private companion object {
        const val TOKEN_TIMEOUT_SECONDS = 20L
    }
}
