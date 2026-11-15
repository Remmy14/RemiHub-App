package com.alex.remihub.agent

import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import com.google.gson.annotations.JsonAdapter

data class CodexQuotaResponse(val data: CodexQuota)
data class CodexSummaryResponse(val data: CodexSummary)
data class CodexExecutionsResponse(val data: CodexExecutionList)
data class CodexConfigurationResponse(val data: List<CodexStageConfiguration>)

data class CodexQuota(
    val status: String, val source: String,
    @SerializedName("collected_at") val collectedAt: String?,
    @SerializedName("last_attempt_at") val lastAttemptAt: String?,
    @SerializedName("error_code") val errorCode: String?,
    @SerializedName("account_id") val accountId: String?,
    @SerializedName("freshness_seconds") val freshnessSeconds: Int?,
    val buckets: List<CodexQuotaBucket>,
    @SerializedName("ordinary_usage_allowed") val ordinaryUsageAllowed: Boolean?,
    @SerializedName("available_reset_credits") val availableResetCredits: Int?,
    @SerializedName("metric_statuses") val metricStatuses: Map<String, String> = emptyMap()
)
data class CodexQuotaBucket(
    @SerializedName("limit_id") val limitId: String?, @SerializedName("limit_name") val limitName: String?,
    @SerializedName("model_slug") val modelSlug: String?, @SerializedName("plan_type") val planType: String?,
    val windows: List<CodexQuotaWindow>, @JsonAdapter(OptionalJsonObjectAdapter::class) val credits: JsonObject?
)
data class CodexQuotaWindow(
    val name: String, @SerializedName("used_percent") val usedPercent: Int?,
    @SerializedName("remaining_percent") val remainingPercent: Int?,
    @SerializedName("duration_minutes") val durationMinutes: Int?,
    @SerializedName("reset_at") val resetAt: String?, val status: String
)
data class CodexTokenAggregate(
    @SerializedName("execution_count") val executionCount: Int,
    @SerializedName("available_count") val availableCount: Int,
    @SerializedName("unavailable_count") val unavailableCount: Int,
    @SerializedName("input_tokens") val inputTokens: Long?,
    @SerializedName("output_tokens") val outputTokens: Long?,
    @SerializedName("cached_input_tokens") val cachedInputTokens: Long?,
    @SerializedName("reasoning_tokens") val reasoningTokens: Long?,
    @SerializedName("total_tokens") val totalTokens: Long?,
    val stage: String?, @SerializedName("card_id") val cardId: String?,
    @SerializedName("actual_model") val actualModel: String?,
    @SerializedName("reasoning_effort") val reasoningEffort: String?
)
data class CodexTokenAccounting(
    val overall: CodexTokenAggregate,
    @SerializedName("by_stage") val byStage: List<CodexTokenAggregate>,
    @SerializedName("by_card") val byCard: List<CodexTokenAggregate>,
    @SerializedName("by_model") val byModel: List<CodexTokenAggregate>
)
data class CodexSummary(
    @SerializedName("period_start") val periodStart: String,
    @SerializedName("period_end") val periodEnd: String,
    @SerializedName("token_accounting") val tokenAccounting: CodexTokenAccounting
)
data class CodexExecutionList(val total: Int, val items: List<CodexExecution>, val limit: Int, val offset: Int)
data class CodexExecution(
    @SerializedName("run_id") val runId: String, @SerializedName("attempt_count") val attemptCount: Int,
    @SerializedName("turn_id") val turnId: String, @SerializedName("card_id") val cardId: String,
    @SerializedName("card_revision") val cardRevision: Int, val stage: String,
    @SerializedName("review_attempt") val reviewAttempt: Int?,
    @SerializedName("configured_model") val configuredModel: String?,
    @SerializedName("actual_model") val actualModel: String?,
    @SerializedName("reasoning_effort") val reasoningEffort: String?,
    @SerializedName("input_tokens") val inputTokens: Long?,
    @SerializedName("output_tokens") val outputTokens: Long?,
    @SerializedName("cached_input_tokens") val cachedInputTokens: Long?,
    @SerializedName("reasoning_tokens") val reasoningTokens: Long?,
    @SerializedName("total_tokens") val totalTokens: Long?,
    @SerializedName("usage_status") val usageStatus: String,
    @SerializedName("usage_source") val usageSource: String,
    @SerializedName("started_at") val startedAt: String?,
    @SerializedName("finished_at") val finishedAt: String?,
    @SerializedName("recorded_at") val recordedAt: String
)
data class CodexStageConfiguration(
    val stage: String, val status: String,
    @SerializedName("configured_model") val configuredModel: String?,
    @SerializedName("configured_reasoning_effort") val configuredReasoningEffort: String?,
    @SerializedName("last_reported_configured_model") val lastReportedConfiguredModel: String?,
    @SerializedName("last_reported_reasoning_effort") val lastReportedReasoningEffort: String?,
    @SerializedName("actual_model_last_execution") val actualModelLastExecution: String?,
    @SerializedName("reasoning_effort_last_execution") val reasoningEffortLastExecution: String?,
    @SerializedName("configuration_reported_at") val configurationReportedAt: String?,
    @SerializedName("actual_model_observed_at") val actualModelObservedAt: String?
)

object CodexUsageMath {
    fun remaining(used: Int?, status: String): Int? = if (status == "available" && used != null) 100 - used.coerceIn(0, 100) else null
    fun freshInput(input: Long?, cached: Long?): Long? = if (input != null && cached != null && input >= 0 && cached >= 0 && cached <= input) input - cached else null
    fun cachedPercent(input: Long?, cached: Long?): Double? = if (input != null && cached != null && input > 0 && freshInput(input, cached) != null) cached.toDouble() / input * 100 else null
}
