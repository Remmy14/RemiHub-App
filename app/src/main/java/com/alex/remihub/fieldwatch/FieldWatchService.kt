package com.alex.remihub.fieldwatch


import retrofit2.http.*

interface FieldWatchService {

    @GET("fieldwatch/upcoming")
    suspend fun getUpcomingWatches(): List<FieldWatchEntry>

    @POST("fieldwatch/add")
    suspend fun addFieldWatch(@Body request: AddFieldWatchRequest)

    @DELETE("fieldwatch/delete/{id}")
    suspend fun deleteFieldWatch(@Path("id") id: Int)
}

data class AddFieldWatchRequest(
    val field_name: String,
    val target_date: String  // ISO format e.g. "2025-06-12"
)