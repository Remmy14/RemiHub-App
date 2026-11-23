package com.alex.remihub.finance

import com.google.gson.annotations.SerializedName
import com.google.gson.JsonObject
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

data class FinanceSnapshotItem(
    val source: String,
    @SerializedName("source_account_id")
    val sourceAccountId: String? = null,
    val label: String,
    @SerializedName("institution_label")
    val institutionLabel: String? = null,
    @SerializedName("asset_category")
    val assetCategory: String,
    val value: Double,
    val confidence: String
)

data class FinanceSummaryCategory(
    @SerializedName("asset_category")
    val assetCategory: String,
    val value: Double
)

data class FinanceSummary(
    @SerializedName("snapshot_id")
    val snapshotId: String,
    @SerializedName("snapshot_month")
    val snapshotMonth: String,
    val status: String,
    @SerializedName("total_assets")
    val totalAssets: Double,
    @SerializedName("total_liabilities")
    val totalLiabilities: Double,
    @SerializedName("net_worth")
    val netWorth: Double,
    val notes: String? = null,
    val items: List<FinanceSnapshotItem>,
    val categories: List<FinanceSummaryCategory>
)

data class FinanceHistoryPoint(
    @SerializedName("snapshot_id")
    val snapshotId: String,
    @SerializedName("snapshot_month")
    val snapshotMonth: String,
    @SerializedName("total_assets")
    val totalAssets: Double,
    @SerializedName("total_liabilities")
    val totalLiabilities: Double,
    @SerializedName("net_worth")
    val netWorth: Double,
    val status: String
)

data class ManualAccount(
    val id: String,
    val name: String,
    val classification: String,
    @SerializedName("asset_category") val assetCategory: String,
    @SerializedName("current_balance") val currentBalance: String,
    @SerializedName("as_of_date") val asOfDate: String,
    @SerializedName("updated_at") val updatedAt: String,
    @SerializedName("include_in_net_worth") val includeInNetWorth: Boolean,
    val notes: String?,
    val active: Boolean
)

data class ManualAccountListResponse(val success: Boolean, val data: List<ManualAccount>)
data class ManualAccountResponse(val success: Boolean, val data: ManualAccount)

data class FinanceEnvelope<T>(val success: Boolean, val data: T)

data class FinanceDirectoryAccount(
    val id: String, val source: String,
    @SerializedName("source_account_id") val sourceAccountId: String,
    @SerializedName("institution_label") val institutionLabel: String?,
    val name: String, @SerializedName("official_name") val officialName: String?,
    val mask: String?, val type: String?, val subtype: String?,
    @SerializedName("asset_category") val assetCategory: String,
    @SerializedName("include_in_net_worth") val includeInNetWorth: Boolean,
    @SerializedName("display_name") val displayName: String?,
    @SerializedName("display_order") val displayOrder: Int?,
    @SerializedName("updated_at") val updatedAt: String?
)

data class FinanceIssue(val code: String, val description: String, val action: String?)

data class FinanceAccountVerification(
    @SerializedName("connection_status") val connectionStatus: String,
    @SerializedName("inventory_status") val inventoryStatus: String,
    @SerializedName("item_inventory_status") val itemInventoryStatus: String,
    @SerializedName("attempted_at") val attemptedAt: String?,
    @SerializedName("succeeded_at") val succeededAt: String?,
    val method: String?, val outcome: String,
    @SerializedName("live_balance_tested") val liveBalanceTested: Boolean,
    @SerializedName("cached_balance_status") val cachedBalanceStatus: String,
    @SerializedName("collection_readiness") val collectionReadiness: String
)

data class FinanceAccountHealth(
    @SerializedName("account_id") val accountId: String,
    @SerializedName("display_name") val displayName: String,
    val category: String?, @SerializedName("source_type") val sourceType: String,
    @SerializedName("included_in_net_worth") val includedInNetWorth: Boolean,
    val health: String, val freshness: String,
    @SerializedName("last_successful_update") val lastSuccessfulUpdate: String?,
    @SerializedName("last_monthly_balance_collection") val lastMonthlyBalanceCollection: String?,
    val verification: FinanceAccountVerification?, val issues: List<FinanceIssue>,
    val explanation: String, @SerializedName("recommended_action") val recommendedAction: String?
)

data class FinanceHealthCounts(val healthy: Int, val warning: Int, val blocked: Int, val unknown: Int)
data class FinanceSnapshotReadiness(
    val readiness: String, @SerializedName("snapshot_month") val snapshotMonth: String,
    @SerializedName("blocking_conditions") val blockingConditions: List<FinanceIssue>,
    val warnings: List<FinanceIssue>, val explanation: String
)
data class FinanceHealthAssessment(
    val readiness: String, @SerializedName("assessed_at") val assessedAt: String,
    @SerializedName("data_as_of") val dataAsOf: String?,
    @SerializedName("sufficient_evidence") val sufficientEvidence: Boolean,
    val counts: FinanceHealthCounts,
    @SerializedName("actionable_issues") val actionableIssues: List<FinanceIssue>,
    val accounts: List<FinanceAccountHealth>, val snapshot: FinanceSnapshotReadiness
)

data class FinanceMonitorIssue(
    @SerializedName("issue_key") val issueKey: String, val code: String,
    @SerializedName("source_type") val sourceType: String, val severity: String,
    @SerializedName("source_id") val sourceId: String,
    val occurrence: Int, @SerializedName("opened_at") val openedAt: String,
    @SerializedName("last_seen_at") val lastSeenAt: String
)
data class FinanceMonitorEvent(
    @SerializedName("event_type") val eventType: String,
    @SerializedName("target_month") val targetMonth: String?,
    @SerializedName("created_at") val createdAt: String
)
data class FinanceMonitoring(
    @SerializedName("assessed_at") val assessedAt: String?,
    val readiness: String?, @SerializedName("previous_readiness") val previousReadiness: String?,
    @SerializedName("outstanding_issues") val outstandingIssues: List<FinanceMonitorIssue>,
    val history: List<FinanceMonitorEvent>
)

data class FinanceVerificationConnection(
    val label: String, val outcome: String,
    @SerializedName("connection_status") val connectionStatus: String,
    @SerializedName("inventory_status") val inventoryStatus: String,
    val method: String, @SerializedName("included_accounts") val includedAccounts: Int,
    @SerializedName("missing_accounts") val missingAccounts: Int,
    @SerializedName("invalid_cached_balances") val invalidCachedBalances: Int,
    @SerializedName("live_balance_tested") val liveBalanceTested: Boolean,
    @SerializedName("issue_code") val issueCode: String?, val explanation: String,
    @SerializedName("recommended_action") val recommendedAction: String?
)
data class FinanceVerificationSummary(
    @SerializedName("connections_checked") val connectionsChecked: Int?,
    @SerializedName("connections_with_problems") val connectionsWithProblems: Int?,
    @SerializedName("connections_uncertain") val connectionsUncertain: Int?,
    @SerializedName("included_accounts") val includedAccounts: Int?,
    @SerializedName("accounts_with_actionable_issues") val accountsWithActionableIssues: Int?,
    @SerializedName("methods_used") val methodsUsed: List<String>?,
    @SerializedName("live_balance_tested") val liveBalanceTested: Boolean?
)
data class FinanceVerificationAccountResult(
    @SerializedName("account_id") val accountId: String,
    @SerializedName("display_name") val displayName: String,
    val health: String,
    val verification: FinanceAccountVerification?,
    val issues: List<FinanceIssue>?,
    @SerializedName("recommended_action") val recommendedAction: String?
)
data class FinanceVerificationResults(
    val connections: List<FinanceVerificationConnection>?,
    val accounts: List<FinanceVerificationAccountResult>?
)
data class FinanceVerificationExecution(
    @SerializedName("execution_id") val executionId: String?, val trigger: String,
    val status: String, val reused: Boolean,
    @SerializedName("retry_at") val retryAt: String?,
    @SerializedName("completed_at") val completedAt: String?,
    val summary: FinanceVerificationSummary?, val results: FinanceVerificationResults?,
    @SerializedName("error_code") val errorCode: String?
)

data class ManualAccountCreateRequest(
    val name: String,
    val classification: String,
    @SerializedName("asset_category") val assetCategory: String,
    @SerializedName("current_balance") val currentBalance: String,
    @SerializedName("as_of_date") val asOfDate: String,
    @SerializedName("include_in_net_worth") val includeInNetWorth: Boolean,
    val notes: String?
)

interface FinanceService {
    @GET("/finance/preflight")
    suspend fun getPreflight(): FinanceEnvelope<FinanceHealthAssessment>

    @GET("/finance/monitoring")
    suspend fun getMonitoring(): FinanceEnvelope<FinanceMonitoring>

    @POST("/finance/verification/run")
    suspend fun startVerification(@Body request: JsonObject = JsonObject()): FinanceEnvelope<FinanceVerificationExecution>

    @GET("/finance/verification/runs/{run_id}")
    suspend fun getVerificationRun(@Path("run_id") runId: String): FinanceEnvelope<FinanceVerificationExecution>

    @GET("/finance/accounts")
    suspend fun getAccounts(): FinanceEnvelope<List<FinanceDirectoryAccount>>

    @PATCH("/finance/accounts/{account_id}")
    suspend fun updateAccount(@Path("account_id") accountId: String, @Body patch: JsonObject): FinanceEnvelope<FinanceDirectoryAccount>

    @GET("/finance/summary")
    suspend fun getSummary(): FinanceSummary

    @GET("/finance/history")
    suspend fun getHistory(
        @Query("limit") limit: Int = 24
    ): List<FinanceHistoryPoint>

    @GET("/finance/manual-accounts")
    suspend fun getManualAccounts(
        @Query("include_archived") includeArchived: Boolean = true
    ): ManualAccountListResponse

    @GET("/finance/manual-accounts/{account_id}")
    suspend fun getManualAccount(@Path("account_id") accountId: String): ManualAccountResponse

    @POST("/finance/manual-accounts")
    suspend fun createManualAccount(@Body request: ManualAccountCreateRequest): ManualAccountResponse

    @PATCH("/finance/manual-accounts/{account_id}")
    suspend fun updateManualAccount(
        @Path("account_id") accountId: String,
        @Body request: JsonObject
    ): ManualAccountResponse
}
