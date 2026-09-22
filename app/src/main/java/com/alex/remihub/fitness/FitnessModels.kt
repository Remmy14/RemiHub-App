package com.alex.remihub.fitness

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

data class FitnessResponse<T>(
    val success: Boolean = false,
    val data: T
)

data class FitnessErrorResponse(
    val detail: String = ""
)

data class FitnessWeightMeasurement(
    val id: String = "",
    @SerializedName("user_id")
    val userId: String? = null,
    val date: String = "",
    val weight: BigDecimal = BigDecimal.ZERO,
    val unit: String = "lb",
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null
)

data class FitnessWeightMeasurementUpsertRequest(
    val date: String,
    val weight: BigDecimal
)

data class FitnessWeightReminderSettings(
    @SerializedName("user_id")
    val userId: String? = null,
    val enabled: Boolean = true,
    @SerializedName("reminder_time")
    val reminderTime: String = "09:00",
    val timezone: String? = null,
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null
)

data class FitnessWeightReminderUpdateRequest(
    val enabled: Boolean? = null,
    @SerializedName("reminder_time")
    val reminderTime: String? = null,
    val timezone: String? = null
)

object FitnessWorkoutTypes {
    const val Running = "RUNNING"
    const val Lifting = "LIFTING"
    const val Cycling = "CYCLING"
}

object FitnessScheduledWorkoutStatuses {
    const val Planned = "PLANNED"
    const val Completed = "COMPLETED"
    const val Skipped = "SKIPPED"
    const val Rescheduled = "RESCHEDULED"
}

data class FitnessScheduledWorkout(
    val id: String = "",
    @SerializedName("workout_template_id")
    val workoutTemplateId: String = "",
    @SerializedName("plan_instance_id")
    val planInstanceId: String? = null,
    @SerializedName("scheduled_date")
    val scheduledDate: String = "",
    @SerializedName("original_scheduled_date")
    val originalScheduledDate: String? = null,
    val status: String = FitnessScheduledWorkoutStatuses.Planned,
    @SerializedName("replacement_scheduled_workout_id")
    val replacementScheduledWorkoutId: String? = null,
    @SerializedName("recurring_series_id")
    val recurringSeriesId: String? = null,
    @SerializedName("planned_distance_miles")
    val plannedDistanceMiles: BigDecimal? = null,
    @SerializedName("planned_duration_seconds")
    val plannedDurationSeconds: Int? = null,
    @SerializedName("workout_name")
    val workoutName: String = "",
    val type: String = "",
    val source: FitnessWorkoutSource? = null,
    @SerializedName("running_result")
    val runningResult: FitnessRunningResult? = null,
    @SerializedName("lifting_result")
    val liftingResult: FitnessLiftingResult? = null,
    @SerializedName("cycling_result")
    val cyclingResult: FitnessCyclingResult? = null,
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null
)

data class FitnessWorkoutSource(
    val type: String = "",
    val label: String = "",
    @SerializedName("recurring_series_id")
    val recurringSeriesId: String? = null,
    @SerializedName("plan_instance_id")
    val planInstanceId: String? = null,
    @SerializedName("plan_template_name")
    val planTemplateName: String? = null,
    @SerializedName("recurring_series_weekdays")
    val recurringSeriesWeekdays: List<Int>? = null
)

data class FitnessRunningResult(
    @SerializedName("planned_distance_miles")
    val plannedDistanceMiles: BigDecimal? = null,
    @SerializedName("completed_distance_miles")
    val completedDistanceMiles: BigDecimal? = null,
    @SerializedName("duration_seconds")
    val durationSeconds: Int? = null,
    val notes: String? = null,
    @SerializedName("external_provider")
    val externalProvider: String? = null,
    @SerializedName("external_activity_id")
    val externalActivityId: String? = null,
    @SerializedName("external_activity_uuid")
    val externalActivityUuid: String? = null,
    @SerializedName("external_activity_name")
    val externalActivityName: String? = null,
    @SerializedName("moving_duration_seconds")
    val movingDurationSeconds: Int? = null,
    @SerializedName("average_speed_meters_per_second")
    val averageSpeedMetersPerSecond: BigDecimal? = null,
    @SerializedName("average_hr")
    val averageHr: BigDecimal? = null,
    @SerializedName("max_hr")
    val maxHr: BigDecimal? = null,
    @SerializedName("training_load")
    val trainingLoad: BigDecimal? = null,
    @SerializedName("aerobic_training_effect")
    val aerobicTrainingEffect: BigDecimal? = null,
    @SerializedName("anaerobic_training_effect")
    val anaerobicTrainingEffect: BigDecimal? = null,
    @SerializedName("training_effect_label")
    val trainingEffectLabel: String? = null,
    @SerializedName("vo2_max")
    val vo2Max: BigDecimal? = null,
    @SerializedName("hr_zone_1_seconds")
    val hrZone1Seconds: Int? = null,
    @SerializedName("hr_zone_2_seconds")
    val hrZone2Seconds: Int? = null,
    @SerializedName("hr_zone_3_seconds")
    val hrZone3Seconds: Int? = null,
    @SerializedName("hr_zone_4_seconds")
    val hrZone4Seconds: Int? = null,
    @SerializedName("hr_zone_5_seconds")
    val hrZone5Seconds: Int? = null,
    @SerializedName("average_cadence_spm")
    val averageCadenceSpm: BigDecimal? = null,
    @SerializedName("average_power_watts")
    val averagePowerWatts: BigDecimal? = null,
    @SerializedName("average_stride_length_meters")
    val averageStrideLengthMeters: BigDecimal? = null,
    @SerializedName("elevation_gain_meters")
    val elevationGainMeters: BigDecimal? = null,
    @SerializedName("elevation_loss_meters")
    val elevationLossMeters: BigDecimal? = null,
    val calories: BigDecimal? = null,
    val steps: Int? = null,
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null
)

data class FitnessLiftingResult(
    @SerializedName("fitness_scheduled_workout_id")
    val fitnessScheduledWorkoutId: String = "",
    val entries: List<FitnessLiftingResultEntry> = emptyList()
)

data class FitnessLiftingResultEntry(
    @SerializedName("scheduled_workout_id")
    val scheduledWorkoutId: String = "",
    val id: String = "",
    @SerializedName("exercise_id")
    val exerciseId: String = "",
    @SerializedName("exercise_name")
    val exerciseName: String? = null,
    @SerializedName("weight_unit")
    val weightUnit: String? = null,
    @SerializedName("week_start")
    val weekStart: String? = null,
    @SerializedName("workout_day_slot")
    val workoutDaySlot: Int? = null,
    @SerializedName("workout_date")
    val workoutDate: String? = null,
    val weight: BigDecimal? = null,
    val reps: Int? = null,
    val sets: Int? = null,
    val notes: String? = null,
    val completed: Boolean = true,
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null
)

data class FitnessCyclingResult(
    @SerializedName("planned_duration_seconds")
    val plannedDurationSeconds: Int? = null,
    @SerializedName("external_provider")
    val externalProvider: String? = null,
    @SerializedName("external_activity_id")
    val externalActivityId: String? = null,
    @SerializedName("external_activity_uuid")
    val externalActivityUuid: String? = null,
    @SerializedName("external_activity_name")
    val externalActivityName: String? = null,
    @SerializedName("external_activity_type_key")
    val externalActivityTypeKey: String? = null,
    @SerializedName("external_manufacturer")
    val externalManufacturer: String? = null,
    @SerializedName("start_time_local")
    val startTimeLocal: String? = null,
    @SerializedName("duration_seconds")
    val durationSeconds: Int? = null,
    @SerializedName("moving_duration_seconds")
    val movingDurationSeconds: Int? = null,
    @SerializedName("completed_distance_miles")
    val completedDistanceMiles: BigDecimal? = null,
    val calories: BigDecimal? = null,
    @SerializedName("average_power_watts")
    val averagePowerWatts: BigDecimal? = null,
    @SerializedName("max_power_watts")
    val maxPowerWatts: BigDecimal? = null,
    @SerializedName("normalized_power_watts")
    val normalizedPowerWatts: BigDecimal? = null,
    @SerializedName("average_cadence_rpm")
    val averageCadenceRpm: BigDecimal? = null,
    @SerializedName("max_cadence_rpm")
    val maxCadenceRpm: BigDecimal? = null,
    @SerializedName("average_hr")
    val averageHr: BigDecimal? = null,
    @SerializedName("max_hr")
    val maxHr: BigDecimal? = null,
    @SerializedName("hr_zone_1_seconds")
    val hrZone1Seconds: Int? = null,
    @SerializedName("hr_zone_2_seconds")
    val hrZone2Seconds: Int? = null,
    @SerializedName("hr_zone_3_seconds")
    val hrZone3Seconds: Int? = null,
    @SerializedName("hr_zone_4_seconds")
    val hrZone4Seconds: Int? = null,
    @SerializedName("hr_zone_5_seconds")
    val hrZone5Seconds: Int? = null,
    @SerializedName("aerobic_training_effect")
    val aerobicTrainingEffect: BigDecimal? = null,
    @SerializedName("anaerobic_training_effect")
    val anaerobicTrainingEffect: BigDecimal? = null,
    @SerializedName("training_load")
    val trainingLoad: BigDecimal? = null,
    @SerializedName("training_effect_label")
    val trainingEffectLabel: String? = null,
    @SerializedName("resistance_min")
    val resistanceMin: BigDecimal? = null,
    @SerializedName("resistance_avg")
    val resistanceAvg: BigDecimal? = null,
    @SerializedName("resistance_max")
    val resistanceMax: BigDecimal? = null,
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null
)

data class FitnessWorkoutCompleteRequest(
    val running: FitnessRunningCompletionRequest? = null
)

data class FitnessRunningCompletionRequest(
    @SerializedName("completed_distance_miles")
    val completedDistanceMiles: BigDecimal,
    @SerializedName("duration_seconds")
    val durationSeconds: Int,
    val notes: String? = null
)

object FitnessGarminCompletionStatuses {
    const val Completed = "COMPLETED"
    const val NoMatch = "NO_MATCH"
    const val AmbiguousMatch = "AMBIGUOUS_MATCH"
}

data class FitnessGarminCompletionResponse(
    val status: String = "",
    val workout: FitnessScheduledWorkout? = null,
    val candidates: List<FitnessGarminActivityCandidate> = emptyList()
)

data class FitnessGarminActivityCandidate(
    val activityId: String = "",
    val activityName: String? = null,
    val startTimeLocal: String? = null,
    val distance: BigDecimal? = null,
    val duration: Int? = null
)

data class FitnessGarminActivitySelectionRequest(
    @SerializedName("activity_id")
    val activityId: String
)

data class HistoricalEffortsData(
    val workout: HistoricalWorkoutSummary = HistoricalWorkoutSummary(),
    @SerializedName("total_efforts")
    val totalEfforts: Int = 0,
    val metrics: List<HistoricalMetricDefinition> = emptyList(),
    val efforts: List<HistoricalEffort> = emptyList()
)

data class HistoricalWorkoutSummary(
    @SerializedName("workout_template_id")
    val workoutTemplateId: String = "",
    @SerializedName("workout_type")
    val workoutType: String = "",
    @SerializedName("workout_name")
    val workoutName: String = "",
    @SerializedName("planned_distance_miles")
    val plannedDistanceMiles: BigDecimal? = null,
    @SerializedName("planned_duration_seconds")
    val plannedDurationSeconds: Int? = null
)

data class HistoricalMetricDefinition(
    val key: String = "",
    val label: String = "",
    val format: String = "",
    @SerializedName("lower_is_better")
    val lowerIsBetter: Boolean? = null
)

data class HistoricalEffort(
    @SerializedName("scheduled_workout_id")
    val scheduledWorkoutId: String = "",
    @SerializedName("scheduled_date")
    val scheduledDate: String = "",
    val status: String = "",
    val values: Map<String, BigDecimal?> = emptyMap()
)
