package com.alex.remihub.weightlifting

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface WeightliftingService {
    @GET("weightlifting/settings")
    suspend fun getSettings(): WeightliftingResponse<WeightliftingSettings>

    @PUT("weightlifting/settings")
    suspend fun updateSettings(
        @Body request: WeightliftingSettingsUpdateRequest
    ): WeightliftingResponse<WeightliftingSettings>

    @GET("weightlifting/exercises")
    suspend fun listExercises(
        @Query("include_archived") includeArchived: Boolean = false
    ): WeightliftingResponse<List<WeightliftingExercise>>

    @POST("weightlifting/exercises")
    suspend fun createExercise(
        @Body request: WeightliftingExerciseCreateRequest
    ): WeightliftingResponse<WeightliftingExercise>

    @PATCH("weightlifting/exercises/{exercise_id}")
    suspend fun updateExercise(
        @Path("exercise_id") exerciseId: String,
        @Body request: WeightliftingExerciseUpdateRequest
    ): WeightliftingResponse<WeightliftingExercise>

    @PUT("weightlifting/exercises/order")
    suspend fun reorderExercises(
        @Body request: WeightliftingExerciseReorderRequest
    ): WeightliftingResponse<List<WeightliftingExercise>>

    @POST("weightlifting/exercises/{exercise_id}/archive")
    suspend fun archiveExercise(
        @Path("exercise_id") exerciseId: String
    ): WeightliftingResponse<WeightliftingExercise>

    @POST("weightlifting/exercises/{exercise_id}/restore")
    suspend fun restoreExercise(
        @Path("exercise_id") exerciseId: String
    ): WeightliftingResponse<WeightliftingExercise>

    @GET("weightlifting/grid")
    suspend fun getWeeklyGrid(
        @Query("week_start") weekStart: String
    ): WeightliftingResponse<WeightliftingWeeklyGrid>

    @PUT("weightlifting/entries")
    suspend fun upsertEntry(
        @Body request: WeightliftingEntryUpsertRequest
    ): WeightliftingResponse<WeightliftingEntry>

    @PATCH("weightlifting/entries/{entry_id}")
    suspend fun updateEntry(
        @Path("entry_id") entryId: String,
        @Body request: WeightliftingEntryUpdateRequest
    ): WeightliftingResponse<WeightliftingEntry>

    @HTTP(method = "DELETE", path = "weightlifting/entries", hasBody = true)
    suspend fun clearEntry(
        @Body request: WeightliftingEntryClearRequest
    ): WeightliftingResponse<WeightliftingClearResult>

    @GET("weightlifting/exercises/{exercise_id}/history")
    suspend fun getExerciseHistory(
        @Path("exercise_id") exerciseId: String,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0
    ): WeightliftingResponse<WeightliftingExerciseHistory>
}
