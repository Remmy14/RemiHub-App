package com.alex.remihub.fitness

import com.alex.remihub.common.RetrofitClient
import com.google.gson.Gson
import retrofit2.HttpException
import java.io.IOException

interface FitnessDataSource {
    suspend fun upsertWeightMeasurement(request: FitnessWeightMeasurementUpsertRequest): FitnessWeightMeasurement {
        throw UnsupportedOperationException("Weight measurement upsert is not implemented")
    }
    suspend fun listWeightMeasurements(startDate: String?, endDate: String?): List<FitnessWeightMeasurement> {
        throw UnsupportedOperationException("Weight measurement history is not implemented")
    }
    suspend fun getLatestWeightMeasurement(): FitnessWeightMeasurement? {
        throw UnsupportedOperationException("Latest weight measurement is not implemented")
    }
    suspend fun getWeightReminderSettings(): FitnessWeightReminderSettings {
        throw UnsupportedOperationException("Weight reminder settings are not implemented")
    }
    suspend fun updateWeightReminderSettings(request: FitnessWeightReminderUpdateRequest): FitnessWeightReminderSettings {
        throw UnsupportedOperationException("Weight reminder update is not implemented")
    }
    suspend fun todayWorkouts(date: String): List<FitnessScheduledWorkout>
    suspend fun listScheduledWorkouts(startDate: String, endDate: String): List<FitnessScheduledWorkout>
    suspend fun getScheduledWorkout(scheduledWorkoutId: String): FitnessScheduledWorkout
    suspend fun getHistoricalEfforts(scheduledWorkoutId: String, limit: String): HistoricalEffortsData
    suspend fun completeScheduledWorkout(
        scheduledWorkoutId: String,
        request: FitnessWorkoutCompleteRequest = FitnessWorkoutCompleteRequest()
    ): FitnessScheduledWorkout
    suspend fun completeScheduledWorkoutWithGarmin(
        scheduledWorkoutId: String
    ): FitnessGarminCompletionResponse
    suspend fun completeScheduledWorkoutWithGarminSelection(
        scheduledWorkoutId: String,
        request: FitnessGarminActivitySelectionRequest
    ): FitnessGarminCompletionResponse
    suspend fun skipScheduledWorkout(scheduledWorkoutId: String): FitnessScheduledWorkout
    fun userMessage(throwable: Throwable): String
}

class FitnessRepository(
    private val service: FitnessService = RetrofitClient.fitnessService,
    private val gson: Gson = Gson()
) : FitnessDataSource {
    override suspend fun upsertWeightMeasurement(request: FitnessWeightMeasurementUpsertRequest): FitnessWeightMeasurement {
        return service.upsertWeightMeasurement(request).data
    }

    override suspend fun listWeightMeasurements(startDate: String?, endDate: String?): List<FitnessWeightMeasurement> {
        return service.listWeightMeasurements(startDate, endDate).data
    }

    override suspend fun getLatestWeightMeasurement(): FitnessWeightMeasurement? {
        return service.getLatestWeightMeasurement().data
    }

    override suspend fun getWeightReminderSettings(): FitnessWeightReminderSettings {
        return service.getWeightReminderSettings().data
    }

    override suspend fun updateWeightReminderSettings(request: FitnessWeightReminderUpdateRequest): FitnessWeightReminderSettings {
        return service.updateWeightReminderSettings(request).data
    }

    override suspend fun todayWorkouts(date: String): List<FitnessScheduledWorkout> {
        return service.todayWorkouts(date).data
    }

    override suspend fun listScheduledWorkouts(startDate: String, endDate: String): List<FitnessScheduledWorkout> {
        return service.listScheduledWorkouts(startDate, endDate).data
    }

    override suspend fun getScheduledWorkout(scheduledWorkoutId: String): FitnessScheduledWorkout {
        return service.getScheduledWorkout(scheduledWorkoutId).data
    }

    override suspend fun getHistoricalEfforts(
        scheduledWorkoutId: String,
        limit: String
    ): HistoricalEffortsData {
        return service.getHistoricalEfforts(scheduledWorkoutId, limit).data
    }

    override suspend fun completeScheduledWorkout(
        scheduledWorkoutId: String,
        request: FitnessWorkoutCompleteRequest
    ): FitnessScheduledWorkout {
        return service.completeScheduledWorkout(scheduledWorkoutId, request).data
    }

    override suspend fun completeScheduledWorkoutWithGarmin(
        scheduledWorkoutId: String
    ): FitnessGarminCompletionResponse {
        return service.completeScheduledWorkoutWithGarmin(scheduledWorkoutId).data
    }

    override suspend fun completeScheduledWorkoutWithGarminSelection(
        scheduledWorkoutId: String,
        request: FitnessGarminActivitySelectionRequest
    ): FitnessGarminCompletionResponse {
        return service.completeScheduledWorkoutWithGarminSelection(scheduledWorkoutId, request).data
    }

    override suspend fun skipScheduledWorkout(scheduledWorkoutId: String): FitnessScheduledWorkout {
        return service.skipScheduledWorkout(scheduledWorkoutId).data
    }

    override fun userMessage(throwable: Throwable): String {
        return when (throwable) {
            is HttpException -> {
                val detail = runCatching {
                    throwable.response()
                        ?.errorBody()
                        ?.string()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { gson.fromJson(it, FitnessErrorResponse::class.java).detail }
                }.getOrNull()

                detail?.takeIf { it.isNotBlank() }
                    ?: when (throwable.code()) {
                        401 -> "Sign in again to use Fitness."
                        403 -> "You do not have access to Fitness."
                        409 -> "This workout changed on the server. Refresh and try again."
                        else -> "Fitness request failed (${throwable.code()})"
                    }
            }

            is IOException -> throwable.message ?: "Unable to reach RemiHub"
            else -> throwable.message ?: "Unexpected Fitness error"
        }
    }
}
