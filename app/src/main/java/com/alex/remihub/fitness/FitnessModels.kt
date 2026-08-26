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

object FitnessWorkoutTypes {
    const val Running = "RUNNING"
    const val Lifting = "LIFTING"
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
    @SerializedName("workout_name")
    val workoutName: String = "",
    val type: String = "",
    val source: FitnessWorkoutSource? = null,
    @SerializedName("running_result")
    val runningResult: FitnessRunningResult? = null,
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
