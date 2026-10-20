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
