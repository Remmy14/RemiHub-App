package com.alex.remihub.autologin

import retrofit2.http.Body
import retrofit2.http.POST

data class AutoLoginRequest(
    val network: String,
    val code: String
)

data class AutoLoginResponse(
    val success: Boolean,
    val message: String,
    val logs: List<String>,
    val elapsed_sec: Double
)

interface AutoLoginService {
    @POST("autologin")
    suspend fun submitAutoLogin(@Body request: AutoLoginRequest): AutoLoginResponse
}