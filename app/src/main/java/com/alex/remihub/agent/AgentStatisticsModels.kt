package com.alex.remihub.agent

import com.google.gson.annotations.SerializedName

data class StatisticsEnvelope(val success: Boolean, val data: StatisticsData)
data class StatisticsMetric(
    val value: Double?,
    @SerializedName("sample_count") val sampleCount: Int,
    val denominator: Int?,
    val coverage: String
)
data class StatisticsTokenCoverage(val status: String, @SerializedName("sample_count") val sampleCount: Int,
    val denominator: Int?)
data class StatisticsTokens(
    @SerializedName("input_tokens") val inputTokens: Long?,
    @SerializedName("cached_input_tokens") val cachedInputTokens: Long?,
    @SerializedName("fresh_input_tokens") val freshInputTokens: Long?,
    @SerializedName("output_tokens") val outputTokens: Long?,
    @SerializedName("total_tokens") val totalTokens: Long?,
    @SerializedName("execution_count") val executionCount: Int,
    @SerializedName("available_execution_count") val availableExecutionCount: Int,
    @SerializedName("unavailable_execution_count") val unavailableExecutionCount: Int,
    @SerializedName("missing_usage_run_count") val missingUsageRunCount: Int,
    val coverage: String,
    @SerializedName("cache_hit_rate") val cacheHitRate: StatisticsMetric,
    @SerializedName("total_token_sample_count") val totalTokenSampleCount: Int,
    @SerializedName("metric_coverage") val metricCoverage: Map<String, StatisticsTokenCoverage>
)
data class StatisticsSummary(
    @SerializedName("cards_created") val cardsCreated: Int,
    @SerializedName("cards_completed") val cardsCompleted: Int,
    @SerializedName("successful_deployments") val successfulDeployments: Int,
    @SerializedName("average_cards_completed_per_week") val averageCardsCompletedPerWeek: Double,
    @SerializedName("completion_cohort_average_total_tokens") val completionCohortAverageTotalTokens: StatisticsMetric,
    @SerializedName("period_token_consumption") val periodTokenConsumption: StatisticsTokens
)
data class StatisticsScopeRow(@SerializedName("repository_scope") val repositoryScope: String, val count: Int)
data class StatisticsPhaseRow(val stage: String?, val phase: String?, @SerializedName("total_tokens") val totalTokens: Long?)
data class StatisticsModelRow(@SerializedName("actual_model") val actualModel: String?, @SerializedName("total_tokens") val totalTokens: Long?)
data class StatisticsCardRow(@SerializedName("card_id") val cardId: String, val title: String?, @SerializedName("total_tokens") val totalTokens: Long?)
data class StatisticsBreakdowns(
    @SerializedName("cards_created_by_scope") val cardsCreatedByScope: List<StatisticsScopeRow>,
    @SerializedName("cards_completed_by_scope") val cardsCompletedByScope: List<StatisticsScopeRow>,
    @SerializedName("tokens_by_lifecycle_phase") val tokensByLifecyclePhase: List<StatisticsPhaseRow>,
    @SerializedName("tokens_by_actual_model") val tokensByActualModel: List<StatisticsModelRow>,
    @SerializedName("tokens_by_card") val tokensByCard: List<StatisticsCardRow>
)
data class StatisticsCompletionDay(val day: String, val completed: Int)
data class StatisticsCompletionWeek(@SerializedName("week_start") val weekStart: String, val completed: Int)
data class StatisticsTokenBucket(val day: String?, @SerializedName("week_start") val weekStart: String?,
    @SerializedName("total_tokens") val totalTokens: Long?,
    @SerializedName("available_records") val availableRecords: Int?,
    @SerializedName("unavailable_records") val unavailableRecords: Int?)
data class StatisticsTrends(
    @SerializedName("daily_completions") val dailyCompletions: List<StatisticsCompletionDay>,
    @SerializedName("weekly_completions") val weeklyCompletions: List<StatisticsCompletionWeek>,
    @SerializedName("daily_tokens") val dailyTokens: List<StatisticsTokenBucket>,
    @SerializedName("weekly_tokens") val weeklyTokens: List<StatisticsTokenBucket>
)
data class StatisticsActivityDay(val date: String,
    @SerializedName("completed_cards") val completedCards: Int,
    @SerializedName("cards_created") val cardsCreated: Int,
    @SerializedName("total_tokens") val totalTokens: Long?,
    @SerializedName("token_data_status") val tokenDataStatus: String)
data class StatisticsEfficiency(
    @SerializedName("creation_to_completion_seconds") val creationToCompletionSeconds: StatisticsMetric,
    @SerializedName("phase_durations_seconds") val phaseDurationsSeconds: Map<String, StatisticsMetric>,
    @SerializedName("first_pass_review_approval_rate") val firstPassReviewApprovalRate: StatisticsMetric,
    @SerializedName("first_pass_review_approved") val firstPassReviewApproved: Int,
    @SerializedName("implementation_iterations") val implementationIterations: Int,
    @SerializedName("review_iterations") val reviewIterations: Int,
    @SerializedName("review_correction_cycles") val reviewCorrectionCycles: Int,
    @SerializedName("worker_execution_retries") val workerExecutionRetries: Int,
    @SerializedName("execution_failure_rate") val executionFailureRate: StatisticsMetric,
    @SerializedName("execution_retry_rate") val executionRetryRate: StatisticsMetric
)
data class StatisticsDayRecord(val date: String, val value: Int)
data class StatisticsWeekRecord(@SerializedName("week_start") val weekStart: String, @SerializedName("week_end") val weekEnd: String, val value: Int)
data class StatisticsTokenDayRecord(val date: String, val value: Long, val coverage: String)
data class StatisticsTokenWeekRecord(@SerializedName("week_start") val weekStart: String,
    @SerializedName("week_end") val weekEnd: String, val value: Long, val coverage: String)
data class StatisticsTokenCardRecord(@SerializedName("card_id") val cardId: String, val title: String,
    @SerializedName("total_tokens") val totalTokens: Long, val coverage: String)
data class StatisticsDurationRecord(@SerializedName("card_id") val cardId: String, val title: String,
    @SerializedName("duration_seconds") val durationSeconds: Double)
data class StatisticsRecords(
    @SerializedName("most_cards_completed_day") val mostCardsCompletedDay: StatisticsDayRecord?,
    @SerializedName("most_cards_completed_week") val mostCardsCompletedWeek: StatisticsWeekRecord?,
    @SerializedName("most_tokens_day") val mostTokensDay: StatisticsTokenDayRecord?,
    @SerializedName("most_tokens_week") val mostTokensWeek: StatisticsTokenWeekRecord?,
    @SerializedName("highest_tokens_single_card") val highestTokensSingleCard: StatisticsTokenCardRecord?,
    @SerializedName("fastest_completed_card") val fastestCompletedCard: StatisticsDurationRecord?,
    @SerializedName("longest_completed_card") val longestCompletedCard: StatisticsDurationRecord?,
    @SerializedName("current_activity_streak_days") val currentActivityStreakDays: Int,
    @SerializedName("longest_activity_streak_days") val longestActivityStreakDays: Int,
    @SerializedName("streak_definition") val streakDefinition: String
)
data class StatisticsCoverage(
    val status: String,
    @SerializedName("earliest_observed_activity_at") val earliestObservedActivityAt: String?,
    @SerializedName("earliest_completion_at") val earliestCompletionAt: String?,
    @SerializedName("earliest_token_usage_at") val earliestTokenUsageAt: String?,
    val metrics: Map<String, String>, val notes: List<String>
)
data class StatisticsData(
    val period: String,
    @SerializedName("period_start") val periodStart: String,
    @SerializedName("period_end") val periodEnd: String,
    val timezone: String,
    @SerializedName("week_starts_on") val weekStartsOn: String,
    @SerializedName("metric_definitions") val metricDefinitions: Map<String, String>,
    val summary: StatisticsSummary,
    val breakdowns: StatisticsBreakdowns,
    val trends: StatisticsTrends,
    val activity: List<StatisticsActivityDay>,
    val efficiency: StatisticsEfficiency,
    val records: StatisticsRecords,
    val coverage: StatisticsCoverage
)

internal fun statisticsValue(value: Number?, coverage: String?): String =
    if (coverage == null || coverage == "unavailable" || value == null) "Unavailable" else value.toString()

internal fun activityStatus(date: String, earliest: String?, today: String, reported: Boolean): String = when {
    date > today -> "future"
    earliest == null || date < earliest -> "unavailable"
    reported -> "observed"
    else -> "unavailable"
}
