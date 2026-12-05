package com.alex.remihub.challenges

import com.google.gson.JsonObject
import okhttp3.MultipartBody
import retrofit2.http.*

interface ChallengeService {
    @GET("fitness-challenges") suspend fun list(): ChallengeEnvelope<List<Challenge>>
    @GET("fitness-challenges/{id}") suspend fun detail(@Path("id") id: String): ChallengeEnvelope<Challenge>
    @POST("fitness-challenges") suspend fun create(@Body body: JsonObject): ChallengeEnvelope<Challenge>
    @PATCH("fitness-challenges/{id}") suspend fun update(@Path("id") id: String, @Body body: JsonObject): ChallengeEnvelope<Challenge>
    @PUT("fitness-challenges/{id}/participants") suspend fun participants(@Path("id") id: String, @Body body: JsonObject): ChallengeEnvelope<Challenge>
    @GET("fitness-challenges/{id}/entries") suspend fun entries(@Path("id") id: String, @Query("limit") limit: Int = 50, @Query("offset") offset: Int = 0): ChallengeEnvelope<List<ChallengeEntry>>
    @POST("fitness-challenges/{id}/entries") suspend fun createEntry(@Path("id") id: String, @Body body: JsonObject): ChallengeEnvelope<ChallengeEntry>
    @PATCH("fitness-challenges/{id}/entries/{entry}") suspend fun updateEntry(@Path("id") id: String, @Path("entry") entry: String, @Body body: JsonObject): ChallengeEnvelope<ChallengeEntry>
    @DELETE("fitness-challenges/{id}/entries/{entry}") suspend fun deleteEntry(@Path("id") id: String, @Path("entry") entry: String)
    @Multipart @POST("fitness-challenges/{id}/entries/{entry}/photos") suspend fun uploadEntryPhoto(@Path("id") id: String, @Path("entry") entry: String, @Part file: MultipartBody.Part): ChallengeEnvelope<ChallengePhoto>
    @DELETE("fitness-challenges/{id}/entries/{entry}/photos/{photo}") suspend fun deleteEntryPhoto(@Path("id") id: String, @Path("entry") entry: String, @Path("photo") photo: String)
    @GET("fitness-challenges/{id}/weighins") suspend fun weighins(@Path("id") id: String): ChallengeEnvelope<WeightHistory>
    @POST("fitness-challenges/{id}/weighins") suspend fun createWeighin(@Path("id") id: String, @Body body: JsonObject): ChallengeEnvelope<Weighin>
    @PATCH("fitness-challenges/{id}/weighins/{weighin}") suspend fun updateWeighin(@Path("id") id: String, @Path("weighin") weighin: String, @Body body: JsonObject): ChallengeEnvelope<Weighin>
    @DELETE("fitness-challenges/{id}/weighins/{weighin}") suspend fun deleteWeighin(@Path("id") id: String, @Path("weighin") weighin: String)
    @PUT("fitness-challenges/{id}/weight-consent") suspend fun consent(@Path("id") id: String, @Body body: WeightConsent): ChallengeEnvelope<WeightConsent>
    @Multipart @POST("fitness-challenges/{id}/weighins/{weighin}/photos") suspend fun uploadWeighinPhoto(@Path("id") id: String, @Path("weighin") weighin: String, @Part file: MultipartBody.Part): ChallengeEnvelope<ChallengePhoto>
    @PATCH("fitness-challenges/{id}/weighins/{weighin}/photos/{photo}") suspend fun shareWeighinPhoto(@Path("id") id: String, @Path("weighin") weighin: String, @Path("photo") photo: String, @Body body: JsonObject): ChallengeEnvelope<JsonObject>
    @DELETE("fitness-challenges/{id}/weighins/{weighin}/photos/{photo}") suspend fun deleteWeighinPhoto(@Path("id") id: String, @Path("weighin") weighin: String, @Path("photo") photo: String)
}
