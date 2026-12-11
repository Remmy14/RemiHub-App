package com.alex.remihub.christmas

import com.google.gson.JsonObject
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

interface ChristmasService {
    @GET("christmas/years") suspend fun years(): ChristmasEnvelope<List<ChristmasYear>>
    @POST("christmas/years") suspend fun createYear(@Body body: RequestBody): ChristmasEnvelope<ChristmasYear>
    @GET("christmas/years/{year}/dashboard") suspend fun dashboard(@Path("year") year: Int): ChristmasEnvelope<ChristmasDashboard>
    @GET("christmas/years/{year}/children-comparison") suspend fun comparison(@Path("year") year: Int): ChristmasEnvelope<ChristmasComparison>
    @GET("christmas/years/{year}/gifts") suspend fun gifts(@Path("year") year: Int): ChristmasEnvelope<List<ChristmasGift>>
    @GET("christmas/years/{year}/shopping-list") suspend fun shopping(@Path("year") year: Int): ChristmasEnvelope<List<ChristmasGift>>
    @POST("christmas/years/{year}/recipients") suspend fun createRecipient(@Path("year") year: Int, @Body body: RequestBody): ChristmasEnvelope<JsonObject>
    @PATCH("christmas/years/{year}/recipients/{id}") suspend fun updateRecipient(@Path("year") year: Int, @Path("id") id: String, @Body body: RequestBody): ChristmasEnvelope<JsonObject>
    @DELETE("christmas/years/{year}/recipients/{id}") suspend fun deleteRecipient(@Path("year") year: Int, @Path("id") id: String): Response<Unit>
    @POST("christmas/years/{year}/recipients/{id}/sections") suspend fun createSection(@Path("year") year: Int, @Path("id") id: String, @Body body: RequestBody): ChristmasEnvelope<JsonObject>
    @PATCH("christmas/years/{year}/recipients/{id}/sections/{section}") suspend fun updateSection(@Path("year") year: Int, @Path("id") id: String, @Path("section") section: String, @Body body: RequestBody): ChristmasEnvelope<JsonObject>
    @DELETE("christmas/years/{year}/recipients/{id}/sections/{section}") suspend fun deleteSection(@Path("year") year: Int, @Path("id") id: String, @Path("section") section: String): Response<Unit>
    @POST("christmas/years/{year}/recipients/{id}/gifts") suspend fun createGift(@Path("year") year: Int, @Path("id") id: String, @Body body: RequestBody): ChristmasEnvelope<JsonObject>
    @PATCH("christmas/years/{year}/gifts/{id}") suspend fun updateGift(@Path("year") year: Int, @Path("id") id: String, @Body body: RequestBody): ChristmasEnvelope<JsonObject>
    @DELETE("christmas/years/{year}/gifts/{id}") suspend fun deleteGift(@Path("year") year: Int, @Path("id") id: String): Response<Unit>
}
