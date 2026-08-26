package com.alex.remihub.weightlifting

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

data class WeightliftingResponse<T>(
    val success: Boolean = false,
    val data: T
)

data class WeightliftingErrorResponse(
    val detail: String = ""
)

data class WeightliftingDaySlot(
    val slot: Int = 0,
    val label: String = "",
    val weekday: String? = null,
    val date: String? = null
)

data class WeightliftingDaySlotUpdateRequest(
    val slot: Int,
    val label: String,
    val weekday: String? = null
)

data class WeightliftingSettings(
    @SerializedName("weight_unit")
    val weightUnit: String = "lb",
    @SerializedName("default_weight_increment")
    val defaultWeightIncrement: BigDecimal = BigDecimal.ZERO,
    @SerializedName("default_target_reps")
    val defaultTargetReps: Int = 12,
    @SerializedName("default_sets")
    val defaultSets: Int? = 3,
    val days: List<WeightliftingDaySlot> = emptyList(),
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null
)

data class WeightliftingSettingsUpdateRequest(
    @SerializedName("weight_unit")
    val weightUnit: String,
    @SerializedName("default_weight_increment")
    val defaultWeightIncrement: BigDecimal,
    @SerializedName("default_target_reps")
    val defaultTargetReps: Int,
    @SerializedName("default_sets")
    val defaultSets: Int?,
    val days: List<WeightliftingDaySlotUpdateRequest>
)

data class WeightliftingExercise(
    val id: String = "",
    val name: String = "",
    @SerializedName("display_order")
    val displayOrder: Int = 0,
    val active: Boolean = true,
    val notes: String? = null,
    @SerializedName("target_reps")
    val targetReps: Int = 12,
    @SerializedName("target_sets")
    val targetSets: Int? = null,
    @SerializedName("weight_increment")
    val weightIncrement: BigDecimal = BigDecimal.ZERO,
    @SerializedName("weight_unit")
    val weightUnit: String = "lb",
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null,
    @SerializedName("previous_performance")
    val previousPerformance: WeightliftingEntry? = null,
    @SerializedName("suggested_next")
    val suggestedNext: WeightliftingRecommendation? = null,
    val entries: Map<String, WeightliftingEntry?> = emptyMap()
)

data class WeightliftingEntry(
    val id: String = "",
    @SerializedName("exercise_id")
    val exerciseId: String = "",
    @SerializedName("week_start")
    val weekStart: String = "",
    @SerializedName("workout_day_slot")
    val workoutDaySlot: Int = 0,
    @SerializedName("workout_date")
    val workoutDate: String? = null,
    val weight: BigDecimal = BigDecimal.ZERO,
    val reps: Int = 0,
    val sets: Int? = null,
    val notes: String? = null,
    val completed: Boolean = true,
    @SerializedName("fitness_scheduled_workout_id")
    val fitnessScheduledWorkoutId: String? = null,
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null
)

data class WeightliftingRecommendation(
    val weight: BigDecimal? = null,
    val reps: Int = 0,
    val sets: Int? = null,
    @SerializedName("reason_code")
    val reasonCode: String = "",
    val reason: String = ""
)

data class WeightliftingWeeklyGrid(
    @SerializedName("week_start")
    val weekStart: String = "",
    @SerializedName("weight_unit")
    val weightUnit: String = "lb",
    val days: List<WeightliftingDaySlot> = emptyList(),
    val exercises: List<WeightliftingExercise> = emptyList()
)

data class WeightliftingExerciseCreateRequest(
    val name: String,
    @SerializedName("display_order")
    val displayOrder: Int? = null,
    val notes: String? = null,
    @SerializedName("target_reps")
    val targetReps: Int? = null,
    @SerializedName("target_sets")
    val targetSets: Int? = null,
    @SerializedName("weight_increment")
    val weightIncrement: BigDecimal? = null,
    @SerializedName("weight_unit")
    val weightUnit: String? = null
)

data class WeightliftingExerciseUpdateRequest(
    val name: String? = null,
    @SerializedName("display_order")
    val displayOrder: Int? = null,
    val notes: String? = null,
    @SerializedName("target_reps")
    val targetReps: Int? = null,
    @SerializedName("target_sets")
    val targetSets: Int? = null,
    @SerializedName("weight_increment")
    val weightIncrement: BigDecimal? = null,
    @SerializedName("weight_unit")
    val weightUnit: String? = null
)

data class WeightliftingExerciseOrderItem(
    val id: String,
    @SerializedName("display_order")
    val displayOrder: Int
)

data class WeightliftingExerciseReorderRequest(
    val exercises: List<WeightliftingExerciseOrderItem>
)

data class WeightliftingEntryUpsertRequest(
    @SerializedName("exercise_id")
    val exerciseId: String,
    @SerializedName("week_start")
    val weekStart: String,
    @SerializedName("workout_day_slot")
    val workoutDaySlot: Int,
    @SerializedName("workout_date")
    val workoutDate: String? = null,
    val weight: BigDecimal,
    val reps: Int,
    val sets: Int? = null,
    val notes: String? = null,
    val completed: Boolean = true,
    @SerializedName("fitness_scheduled_workout_id")
    val fitnessScheduledWorkoutId: String? = null
)

data class WeightliftingEntryUpdateRequest(
    @SerializedName("workout_date")
    val workoutDate: String? = null,
    val weight: BigDecimal? = null,
    val reps: Int? = null,
    val sets: Int? = null,
    val notes: String? = null,
    val completed: Boolean? = null,
    @SerializedName("fitness_scheduled_workout_id")
    val fitnessScheduledWorkoutId: String? = null
)

data class WeightliftingEntryClearRequest(
    @SerializedName("exercise_id")
    val exerciseId: String,
    @SerializedName("week_start")
    val weekStart: String,
    @SerializedName("workout_day_slot")
    val workoutDaySlot: Int
)

data class WeightliftingClearResult(
    val deleted: Boolean = false,
    @SerializedName("exercise_id")
    val exerciseId: String = "",
    @SerializedName("week_start")
    val weekStart: String = "",
    @SerializedName("workout_day_slot")
    val workoutDaySlot: Int = 0
)

data class WeightliftingHistoryPoint(
    @SerializedName("entry_id")
    val entryId: String = "",
    @SerializedName("week_start")
    val weekStart: String = "",
    @SerializedName("workout_date")
    val workoutDate: String? = null,
    @SerializedName("workout_day_slot")
    val workoutDaySlot: Int = 0,
    val weight: BigDecimal = BigDecimal.ZERO,
    val reps: Int = 0,
    val sets: Int? = null,
    val completed: Boolean = true,
    @SerializedName("fitness_scheduled_workout_id")
    val fitnessScheduledWorkoutId: String? = null
)

data class WeightliftingHistoryEntry(
    val id: String = "",
    @SerializedName("exercise_id")
    val exerciseId: String = "",
    @SerializedName("week_start")
    val weekStart: String = "",
    @SerializedName("workout_day_slot")
    val workoutDaySlot: Int = 0,
    @SerializedName("workout_date")
    val workoutDate: String? = null,
    val weight: BigDecimal = BigDecimal.ZERO,
    val reps: Int = 0,
    val sets: Int? = null,
    val notes: String? = null,
    val completed: Boolean = true,
    @SerializedName("fitness_scheduled_workout_id")
    val fitnessScheduledWorkoutId: String? = null,
    @SerializedName("recommendation_after")
    val recommendationAfter: WeightliftingRecommendation? = null
)

data class WeightliftingExerciseHistory(
    val exercise: WeightliftingExercise = WeightliftingExercise(),
    val entries: List<WeightliftingHistoryEntry> = emptyList(),
    val series: List<WeightliftingHistoryPoint> = emptyList(),
    @SerializedName("suggested_next")
    val suggestedNext: WeightliftingRecommendation? = null,
    val limit: Int = 100,
    val offset: Int = 0
)
