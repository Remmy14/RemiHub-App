package com.alex.remihub.drinktracker

import com.google.gson.JsonObject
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

interface DrinkTrackerService {
    @GET("drink-tracker/drinks") suspend fun drinks(@Query("query") query: String = "", @Query("limit") limit: Int = 100, @Query("offset") offset: Int = 0): TrackerEnvelope<TrackerPage<Drink>>
    @POST("drink-tracker/drinks") suspend fun createDrink(@Body body: JsonObject): TrackerEnvelope<Drink>
    @PATCH("drink-tracker/drinks/{id}") suspend fun updateDrink(@Path("id") id: String, @Body body: JsonObject): TrackerEnvelope<Drink>
    @DELETE("drink-tracker/drinks/{id}") suspend fun archiveDrink(@Path("id") id: String)
    @GET("drink-tracker/consumptions") suspend fun consumptions(@Query("start_date") start: String, @Query("end_date") end: String, @Query("timezone") timezone: String, @Query("limit") limit: Int = 100, @Query("offset") offset: Int = 0): TrackerEnvelope<TrackerPage<Consumption>>
    @GET("drink-tracker/consumptions/{id}") suspend fun consumption(@Path("id") id: String): TrackerEnvelope<Consumption>
    @POST("drink-tracker/consumptions") suspend fun createConsumption(@Body body: JsonObject): TrackerEnvelope<Consumption>
    @PATCH("drink-tracker/consumptions/{id}") suspend fun updateConsumption(@Path("id") id: String, @Body body: JsonObject): TrackerEnvelope<Consumption>
    @DELETE("drink-tracker/consumptions/{id}") suspend fun deleteConsumption(@Path("id") id: String)
    @PUT("drink-tracker/consumptions/{id}/no-reaction") suspend fun assess(@Path("id") id: String, @Body body: JsonObject): TrackerEnvelope<Consumption>
    @GET("drink-tracker/symptoms") suspend fun symptoms(): TrackerEnvelope<List<Symptom>>
    @POST("drink-tracker/symptoms") suspend fun createSymptom(@Body body: JsonObject): TrackerEnvelope<Symptom>
    @DELETE("drink-tracker/symptoms/{id}") suspend fun deleteSymptom(@Path("id") id: String)
    @GET("drink-tracker/reactions") suspend fun reactions(@Query("start_date") start: String, @Query("end_date") end: String, @Query("timezone") timezone: String, @Query("limit") limit: Int = 100, @Query("offset") offset: Int = 0): TrackerEnvelope<TrackerPage<Reaction>>
    @GET("drink-tracker/reactions/{id}") suspend fun reaction(@Path("id") id: String): TrackerEnvelope<Reaction>
    @POST("drink-tracker/reactions") suspend fun createReaction(@Body body: JsonObject): TrackerEnvelope<Reaction>
    @PATCH("drink-tracker/reactions/{id}") suspend fun updateReaction(@Path("id") id: String, @Body body: JsonObject): TrackerEnvelope<Reaction>
    @DELETE("drink-tracker/reactions/{id}") suspend fun deleteReaction(@Path("id") id: String)
    @GET("drink-tracker/summary") suspend fun summary(@Query("start_date") start: String, @Query("end_date") end: String, @Query("timezone") timezone: String): TrackerEnvelope<TrackerSummary>
    @GET("drink-tracker/reactions/{id}/photos") suspend fun photos(@Path("id") id: String): TrackerEnvelope<List<ReactionPhoto>>
    @Multipart @POST("drink-tracker/reactions/{id}/photos") suspend fun uploadPhoto(@Path("id") id: String, @Part file: MultipartBody.Part): TrackerEnvelope<ReactionPhoto>
    @DELETE("drink-tracker/reactions/{id}/photos/{photo}") suspend fun deletePhoto(@Path("id") id: String, @Path("photo") photo: String)
}
