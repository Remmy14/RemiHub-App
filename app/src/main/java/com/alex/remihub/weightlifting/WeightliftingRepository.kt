package com.alex.remihub.weightlifting

import com.alex.remihub.common.RetrofitClient
import com.google.gson.Gson
import retrofit2.HttpException
import java.io.IOException

class WeightliftingRepository(
    private val service: WeightliftingService = RetrofitClient.weightliftingService,
    private val gson: Gson = Gson()
) {
    suspend fun getSettings(): WeightliftingSettings = service.getSettings().data

    suspend fun updateSettings(request: WeightliftingSettingsUpdateRequest): WeightliftingSettings {
        return service.updateSettings(request).data
    }

    suspend fun listExercises(includeArchived: Boolean): List<WeightliftingExercise> {
        return service.listExercises(includeArchived).data
    }

    suspend fun createExercise(request: WeightliftingExerciseCreateRequest): WeightliftingExercise {
        return service.createExercise(request).data
    }

    suspend fun updateExercise(
        exerciseId: String,
        request: WeightliftingExerciseUpdateRequest
    ): WeightliftingExercise {
        return service.updateExercise(exerciseId, request).data
    }

    suspend fun reorderExercises(request: WeightliftingExerciseReorderRequest): List<WeightliftingExercise> {
        return service.reorderExercises(request).data
    }

    suspend fun archiveExercise(exerciseId: String): WeightliftingExercise {
        return service.archiveExercise(exerciseId).data
    }

    suspend fun restoreExercise(exerciseId: String): WeightliftingExercise {
        return service.restoreExercise(exerciseId).data
    }

    suspend fun getWeeklyGrid(weekStart: String): WeightliftingWeeklyGrid {
        return service.getWeeklyGrid(weekStart).data
    }

    suspend fun upsertEntry(request: WeightliftingEntryUpsertRequest): WeightliftingEntry {
        return service.upsertEntry(request).data
    }

    suspend fun clearEntry(request: WeightliftingEntryClearRequest): WeightliftingClearResult {
        return service.clearEntry(request).data
    }

    suspend fun getExerciseHistory(exerciseId: String): WeightliftingExerciseHistory {
        return service.getExerciseHistory(exerciseId).data
    }

    fun userMessage(throwable: Throwable): String {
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
