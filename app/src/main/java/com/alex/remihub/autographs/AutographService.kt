package com.alex.remihub.autographs

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import okhttp3.MultipartBody
import retrofit2.http.Multipart
import retrofit2.http.Part
import retrofit2.http.DELETE
import retrofit2.http.Path

data class AutographCreate(
    val driver_name: String,
    val image_path: String,
    val helmet_view: String,
    val x_percent: Double,
    val y_percent: Double,
    val region: String? = null,
    val notes: String? = null
)

data class AutographEntry(
    val id: Int,
    val driver_name: String,
    val image_path: String,
    val helmet_view: String,
    val x_percent: Double,
    val y_percent: Double,
    val region: String?,
    val notes: String?,
    val created_at: String
)

data class UploadAutographImageResponse(
    val success: Boolean,
    val image_path: String,
    val filename: String
)

data class DeleteAutographResponse(
    val success: Boolean,
    val deleted_id: Int
)

interface AutographService {

    @POST("autographs/add")
    suspend fun addAutograph(
        @Body request: AutographCreate
    ): AutographEntry

    @GET("autographs/all")
    suspend fun getAutographs(): List<AutographEntry>

    @Multipart
    @POST("autographs/uploadImage")
    suspend fun uploadAutographImage(
        @Part file: MultipartBody.Part
    ): UploadAutographImageResponse

    @DELETE("autographs/{id}")
    suspend fun deleteAutograph(
        @Path("id") id: Int
    ): DeleteAutographResponse
}