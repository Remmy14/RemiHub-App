package com.alex.remihub.settings

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface PortalSettingsService {
    @GET("auth/landing-page-settings")
    suspend fun load(): SettingsResponse<LandingPageSettings>

    @PUT("auth/landing-page-settings")
    suspend fun save(@Body settings: LandingPageSettings): SettingsResponse<LandingPageSettings>
}

interface UserManagementService {
    @GET("auth/users")
    suspend fun list(): SettingsResponse<List<EnrolledUser>>

    @POST("auth/users")
    suspend fun enroll(@Body request: EnrollMemberRequest): SettingsResponse<EnrolledUser>

    @PATCH("auth/users/{user_id}")
    suspend fun update(
        @Path("user_id") userId: String,
        @Body request: UpdateMemberAccessRequest
    ): SettingsResponse<EnrolledUser>
}
