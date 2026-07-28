package com.alex.remihub.auth

import retrofit2.http.GET

interface AuthService {
    @GET("auth/me")
    suspend fun getCurrentUser(): AuthenticatedUserResponse
}
