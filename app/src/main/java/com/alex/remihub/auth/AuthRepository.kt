package com.alex.remihub.auth

import com.alex.remihub.common.RetrofitClient
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class AuthRepository(
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    fun hasFirebaseSession(): Boolean = firebaseAuth.currentUser != null

    fun currentSessionUid(): String? = firebaseAuth.currentUser?.uid

    suspend fun signIn(email: String, password: String): AuthenticatedUser {
        return withContext(Dispatchers.IO) {
            Tasks.await(
                firebaseAuth.signInWithEmailAndPassword(email, password),
                SIGN_IN_TIMEOUT_SECONDS,
                TimeUnit.SECONDS
            )

            verifyCurrentSessionInternal()
        }
    }

    suspend fun verifyCurrentSession(): AuthenticatedUser {
        return withContext(Dispatchers.IO) {
            if (firebaseAuth.currentUser == null) {
                throw IllegalStateException("No Firebase session is available")
            }

            verifyCurrentSessionInternal()
        }
    }

    fun signOut() {
        firebaseAuth.signOut()
    }

    private suspend fun verifyCurrentSessionInternal(): AuthenticatedUser {
        val response = RetrofitClient.authService.getCurrentUser()
        if (!response.success) {
            throw IllegalStateException("RemiHub rejected the authenticated session")
        }
        return response.data
    }

    private companion object {
        const val SIGN_IN_TIMEOUT_SECONDS = 30L
    }
}
