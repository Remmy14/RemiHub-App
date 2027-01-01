package com.alex.remihub.challenges

import com.google.gson.annotations.SerializedName

data class ChallengeEnvelope<T>(val success: Boolean, val data: T)

data class Challenge(
    val id: String, val name: String, val description: String?,
    @SerializedName("challenge_type") val type: String,
    val activity: String?, @SerializedName("activity_description") val activityDescription: String?,
    @SerializedName("start_date") val startDate: String, val deadline: String,
    @SerializedName("target_distance_miles") val targetMiles: Double?,
    @SerializedName("required_workouts_per_week") val weeklyGoal: Int?,
    @SerializedName("weekly_checkin_day") val checkinDay: Int?,
    @SerializedName("target_weight_loss_percent") val weightGoal: Double?,
    val status: String, val today: String,
    val participants: List<ChallengeParticipant> = emptyList(),
    val rankings: List<WeightRanking> = emptyList(),
    @SerializedName("competition_mode") val competitionMode: String? = null,
    @SerializedName("target_steps") val targetSteps: Int? = null,
    @SerializedName("competition_result") val competitionResult: StepsResult? = null
)

data class StepsResult(
    val status: String,
    @SerializedName("winner_ids") val winnerIds: List<String>,
    @SerializedName("winning_date") val winningDate: String?,
    @SerializedName("leading_steps") val leadingSteps: Long
)

data class ChallengeParticipant(
    @SerializedName("user_id") val userId: String,
    @SerializedName("display_name") val displayName: String?, val email: String,
    @SerializedName("total_distance_miles") val totalMiles: Double? = null,
    @SerializedName("percent_complete") val percentComplete: Double? = null,
    @SerializedName("remaining_miles") val remainingMiles: Double? = null,
    @SerializedName("average_daily_miles_needed") val dailyMilesNeeded: Double? = null,
    @SerializedName("current_week") val currentWeek: ChallengeWeek? = null,
    @SerializedName("weekly_results") val weeklyResults: List<ChallengeWeek> = emptyList(),
    @SerializedName("successful_weeks") val successfulWeeks: Int? = null,
    @SerializedName("completed_weeks") val completedWeeks: Int? = null,
    @SerializedName("success_percentage") val successPercentage: Double? = null,
    @SerializedName("current_success_streak") val currentStreak: Int? = null,
    @SerializedName("longest_success_streak") val longestStreak: Int? = null,
    @SerializedName("total_workouts") val totalWorkouts: Int? = null,
    @SerializedName("total_steps") val totalSteps: Long? = null,
    val rank: Int? = null,
    @SerializedName("daily_average_steps") val dailyAverageSteps: Long? = null,
    @SerializedName("steps_behind_leader") val stepsBehindLeader: Long? = null,
    @SerializedName("recorded_days") val recordedDays: Int? = null,
    @SerializedName("zero_step_days") val zeroStepDays: Int? = null,
    @SerializedName("unreported_elapsed_days") val unreportedElapsedDays: Int? = null,
    @SerializedName("goal_percent_complete") val goalPercentComplete: Double? = null,
    @SerializedName("steps_to_goal") val stepsToGoal: Long? = null,
    @SerializedName("goal_reached_on") val goalReachedOn: String? = null
) { val label: String get() = displayName?.takeIf { it.isNotBlank() } ?: email }

data class ChallengeWeek(
    @SerializedName("week_start") val weekStart: String,
    @SerializedName("eligible_start") val eligibleStart: String,
    @SerializedName("eligible_end") val eligibleEnd: String,
    @SerializedName("required_workouts") val required: Int,
    @SerializedName("workout_count") val count: Int,
    @SerializedName("percent_complete") val percent: Double,
    val successful: Boolean
)

data class ChallengePhoto(
    val id: String, @SerializedName("thumbnail_url") val thumbnailUrl: String,
    @SerializedName("original_url") val originalUrl: String,
    @SerializedName("share_photo") val sharePhoto: Boolean = false
)

data class ChallengeEntry(
    val id: String, @SerializedName("user_id") val userId: String,
    @SerializedName("display_name") val displayName: String?, val email: String,
    @SerializedName("activity_date") val date: String,
    @SerializedName("distance_miles") val miles: Double?,
    @SerializedName("workout_details") val workoutDetails: String?,
    @SerializedName("duration_seconds") val durationSeconds: Int?,
    val notes: String?, val photos: List<ChallengePhoto> = emptyList(),
    @SerializedName("step_count") val stepCount: Int? = null
)

data class Weighin(
    val id: String, @SerializedName("checkin_date") val date: String,
    @SerializedName("weight_lb") val weight: Double,
    val photos: List<ChallengePhoto>? = emptyList()
)

data class WeightConsent(
    @SerializedName("share_percentage") val sharePercentage: Boolean = false,
    @SerializedName("share_current_weight") val shareCurrentWeight: Boolean = false,
    @SerializedName("share_absolute_change") val shareAbsoluteChange: Boolean = false
)

data class WeightHistory(
    val weighins: List<Weighin>, val consent: WeightConsent,
    @SerializedName("percentage_lost") val percentageLost: Double?,
    @SerializedName("checkin_status") val checkinStatus: String
)

data class WeightRanking(
    @SerializedName("user_id") val userId: String,
    @SerializedName("display_name") val displayName: String,
    @SerializedName("percentage_lost") val percentageLost: Double,
    @SerializedName("current_weight_lb") val currentWeight: Double?,
    @SerializedName("absolute_change_lb") val absoluteChange: Double?,
    val photos: List<ChallengePhoto>? = emptyList()
)
