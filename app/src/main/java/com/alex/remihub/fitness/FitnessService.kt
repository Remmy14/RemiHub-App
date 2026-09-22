package com.alex.remihub.fitness

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface FitnessService {
    @PUT("fitness/weight-measurements")
    suspend fun upsertWeightMeasurement(
        @Body request: FitnessWeightMeasurementUpsertRequest
    ): FitnessResponse<FitnessWeightMeasurement>

    @GET("fitness/weight-measurements")
    suspend fun listWeightMeasurements(
        @Query("start_date") startDate: String? = null,
        @Query("end_date") endDate: String? = null
    ): FitnessResponse<List<FitnessWeightMeasurement>>

    @GET("fitness/weight-measurements/latest")
    suspend fun getLatestWeightMeasurement(): FitnessResponse<FitnessWeightMeasurement?>

    @GET("fitness/weight-reminder")
    suspend fun getWeightReminderSettings(): FitnessResponse<FitnessWeightReminderSettings>

    @PUT("fitness/weight-reminder")
    suspend fun updateWeightReminderSettings(
        @Body request: FitnessWeightReminderUpdateRequest
    ): FitnessResponse<FitnessWeightReminderSettings>

    @GET("fitness/today")
    suspend fun todayWorkouts(
        @Query("date") date: String
    ): FitnessResponse<List<FitnessScheduledWorkout>>

    @GET("fitness/scheduled-workouts")
    suspend fun listScheduledWorkouts(
        @Query("start_date") startDate: String,
        @Query("end_date") endDate: String
    ): FitnessResponse<List<FitnessScheduledWorkout>>

    @GET("fitness/scheduled-workouts/{scheduled_workout_id}")
    suspend fun getScheduledWorkout(
        @Path("scheduled_workout_id") scheduledWorkoutId: String
    ): FitnessResponse<FitnessScheduledWorkout>

    @GET("fitness/scheduled-workouts/{scheduled_workout_id}/historical-efforts")
    suspend fun getHistoricalEfforts(
        @Path("scheduled_workout_id") scheduledWorkoutId: String,
        @Query("limit") limit: String
    ): FitnessResponse<HistoricalEffortsData>

    @POST("fitness/scheduled-workouts/{scheduled_workout_id}/complete")
    suspend fun completeScheduledWorkout(
        @Path("scheduled_workout_id") scheduledWorkoutId: String,
        @Body request: FitnessWorkoutCompleteRequest = FitnessWorkoutCompleteRequest()
    ): FitnessResponse<FitnessScheduledWorkout>

    @POST("fitness/scheduled-workouts/{scheduled_workout_id}/garmin/complete")
    suspend fun completeScheduledWorkoutWithGarmin(
        @Path("scheduled_workout_id") scheduledWorkoutId: String
    ): FitnessResponse<FitnessGarminCompletionResponse>

    @POST("fitness/scheduled-workouts/{scheduled_workout_id}/garmin/complete-selection")
    suspend fun completeScheduledWorkoutWithGarminSelection(
        @Path("scheduled_workout_id") scheduledWorkoutId: String,
        @Body request: FitnessGarminActivitySelectionRequest
    ): FitnessResponse<FitnessGarminCompletionResponse>

    @POST("fitness/scheduled-workouts/{scheduled_workout_id}/skip")
    suspend fun skipScheduledWorkout(
        @Path("scheduled_workout_id") scheduledWorkoutId: String
    ): FitnessResponse<FitnessScheduledWorkout>
}
