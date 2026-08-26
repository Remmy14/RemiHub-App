package com.alex.remihub.weightlifting

import com.alex.remihub.common.RetrofitClient
import com.alex.remihub.fitness.FitnessScheduledWorkout
import com.alex.remihub.fitness.FitnessWorkoutCompleteRequest
import com.google.gson.Gson
import retrofit2.HttpException
import java.io.IOException

interface WeightliftingDataSource {
    suspend fun getSettings(): WeightliftingSettings
    suspend fun updateSettings(request: WeightliftingSettingsUpdateRequest): WeightliftingSettings
    suspend fun listExercises(includeArchived: Boolean): List<WeightliftingExercise>
    suspend fun createExercise(request: WeightliftingExerciseCreateRequest): WeightliftingExercise
    suspend fun updateExercise(
        exerciseId: String,
        request: WeightliftingExerciseUpdateRequest
    ): WeightliftingExercise
    suspend fun reorderExercises(request: WeightliftingExerciseReorderRequest): List<WeightliftingExercise>
    suspend fun archiveExercise(exerciseId: String): WeightliftingExercise
    suspend fun restoreExercise(exerciseId: String): WeightliftingExercise
    suspend fun getWeeklyGrid(weekStart: String): WeightliftingWeeklyGrid
    suspend fun upsertEntry(request: WeightliftingEntryUpsertRequest): WeightliftingEntry
    suspend fun completeFitnessScheduledWorkout(scheduledWorkoutId: String): FitnessScheduledWorkout
    suspend fun clearEntry(request: WeightliftingEntryClearRequest): WeightliftingClearResult
    suspend fun getExerciseHistory(exerciseId: String): WeightliftingExerciseHistory
    fun userMessage(throwable: Throwable): String
}

class WeightliftingRepository(
    private val service: WeightliftingService = RetrofitClient.weightliftingService,
    private val gson: Gson = Gson()
) : WeightliftingDataSource {
    override suspend fun getSettings(): WeightliftingSettings = service.getSettings().data

    override suspend fun updateSettings(request: WeightliftingSettingsUpdateRequest): WeightliftingSettings {
        return service.updateSettings(request).data
    }

    override suspend fun listExercises(includeArchived: Boolean): List<WeightliftingExercise> {
        return service.listExercises(includeArchived).data
    }

    override suspend fun createExercise(request: WeightliftingExerciseCreateRequest): WeightliftingExercise {
        return service.createExercise(request).data
    }

    override suspend fun updateExercise(
        exerciseId: String,
        request: WeightliftingExerciseUpdateRequest
    ): WeightliftingExercise {
        return service.updateExercise(exerciseId, request).data
    }

    override suspend fun reorderExercises(request: WeightliftingExerciseReorderRequest): List<WeightliftingExercise> {
        return service.reorderExercises(request).data
    }

    override suspend fun archiveExercise(exerciseId: String): WeightliftingExercise {
        return service.archiveExercise(exerciseId).data
    }

    override suspend fun restoreExercise(exerciseId: String): WeightliftingExercise {
        return service.restoreExercise(exerciseId).data
    }

    override suspend fun getWeeklyGrid(weekStart: String): WeightliftingWeeklyGrid {
        return service.getWeeklyGrid(weekStart).data
    }

    override suspend fun upsertEntry(request: WeightliftingEntryUpsertRequest): WeightliftingEntry {
        return service.upsertEntry(request).data
    }

    override suspend fun completeFitnessScheduledWorkout(scheduledWorkoutId: String): FitnessScheduledWorkout {
        return RetrofitClient.fitnessService.completeScheduledWorkout(
            scheduledWorkoutId,
            FitnessWorkoutCompleteRequest()
        ).data
    }

    override suspend fun clearEntry(request: WeightliftingEntryClearRequest): WeightliftingClearResult {
        return service.clearEntry(request).data
    }

    override suspend fun getExerciseHistory(exerciseId: String): WeightliftingExerciseHistory {
        return service.getExerciseHistory(exerciseId).data
    }

    override fun userMessage(throwable: Throwable): String {
        return when (throwable) {
            is HttpException -> {
                val detail = runCatching {
                    throwable.response()
                        ?.errorBody()
                        ?.string()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { gson.fromJson(it, WeightliftingErrorResponse::class.java).detail }
                }.getOrNull()

                detail?.takeIf { it.isNotBlank() }
                    ?: when (throwable.code()) {
                        401 -> "Sign in again to use Weightlifting."
                        403 -> "You do not have access to Weightlifting."
                        else -> "Weightlifting request failed (${throwable.code()})"
                    }
            }

            is IOException -> throwable.message ?: "Unable to reach RemiHub"
            else -> throwable.message ?: "Unexpected Weightlifting error"
        }
    }
}
