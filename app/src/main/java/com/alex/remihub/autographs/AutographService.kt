package com.alex.remihub.autographs

import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

// UUIDs are strings on the wire; autograph IDs remain integers.
data class HelmetCreate(val year: Int, val display_name: String, val description: String? = null)
data class Helmet(
    val id: String, val year: Int, val display_name: String,
    val description: String? = null, val uses_legacy_images: Boolean = false,
    val created_at: String? = null
)
data class HelmetImage(
    val helmet_id: String, val helmet_view: String, val image_path: String,
    val image_url: String, val content_type: String, val byte_size: Int,
    val created_at: String? = null, val updated_at: String? = null
)
data class Driver(
    val id: String, val display_name: String, val normalized_name: String,
    val created_at: String? = null
)
data class DriverName(val display_name: String)
data class DriverMerge(val source_driver_id: String)
data class HelmetStats(val total_signatures: Int, val unique_signers: Int)
data class CollectionStats(
    val total_helmets: Int, val total_signatures: Int, val unique_signers: Int
)
data class ScopedAutographCreate(
    val driver_id: String? = null, val driver_name: String? = null,
    val helmet_view: String, val x_percent: Double, val y_percent: Double,
    val image_path: String? = null, val date_signed: String? = null,
    val region: String? = null, val notes: String? = null
)
data class ScopedAutograph(
    val id: Int, val helmet_id: String, val driver_id: String,
    val driver_name: String, val image_path: String? = null,
    val helmet_view: String, val x_percent: Double, val y_percent: Double,
    val date_signed: String? = null, val region: String? = null,
    val notes: String? = null, val created_at: String? = null
)
data class DriverHistoryItem(
    val id: Int, val helmet_id: String, val driver_id: String,
    val driver_name: String, val image_path: String? = null,
    val image_url: String? = null, val helmet_view: String,
    val x_percent: Double, val y_percent: Double,
    val helmet_year: Int, val helmet_name: String,
    val date_signed: String? = null, val region: String? = null,
    val notes: String? = null, val created_at: String? = null
)
data class UploadAutographImageResponse(
    val success: Boolean, val image_path: String, val filename: String
)
data class DeleteAutographResponse(val success: Boolean, val deleted_id: Int)

interface AutographService {
    @GET("autographs/helmets") suspend fun helmets(): List<Helmet>
    @POST("autographs/helmets") suspend fun createHelmet(@Body body: HelmetCreate): Helmet
    @GET("autographs/helmets/{id}/autographs")
    suspend fun autographs(@Path("id") helmetId: String): List<ScopedAutograph>
    @POST("autographs/helmets/{id}/autographs")
    suspend fun createAutograph(@Path("id") helmetId: String, @Body body: ScopedAutographCreate): ScopedAutograph
    @GET("autographs/helmets/{id}/stats") suspend fun helmetStats(@Path("id") helmetId: String): HelmetStats
    @GET("autographs/stats") suspend fun collectionStats(): CollectionStats
    @GET("autographs/helmets/{id}/images") suspend fun images(@Path("id") helmetId: String): List<HelmetImage>
    @Multipart @PUT("autographs/helmets/{id}/images/{view}")
    suspend fun uploadHelmetImage(@Path("id") helmetId: String, @Path("view") view: String, @Part file: MultipartBody.Part): HelmetImage
    @Multipart @POST("autographs/uploadImage")
    suspend fun uploadAutographImage(@Part file: MultipartBody.Part): UploadAutographImageResponse
    @GET("autographs/drivers") suspend fun drivers(@Query("search") search: String? = null): List<Driver>
    @GET("autographs/drivers/{id}/history") suspend fun history(@Path("id") driverId: String): List<DriverHistoryItem>
    @PATCH("autographs/drivers/{id}") suspend fun renameDriver(@Path("id") driverId: String, @Body body: DriverName): Driver
    @POST("autographs/drivers/{id}/merge") suspend fun mergeDriver(@Path("id") targetId: String, @Body body: DriverMerge): Driver
    @DELETE("autographs/{id}") suspend fun deleteAutograph(@Path("id") id: Int): DeleteAutographResponse
}
