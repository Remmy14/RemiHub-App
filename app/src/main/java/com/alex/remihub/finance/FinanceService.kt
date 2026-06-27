package com.alex.remihub.finance

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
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

interface FinanceService {
    @GET("/finance/summary")
    suspend fun getSummary(): FinanceSummary

    @GET("/finance/history")
    suspend fun getHistory(
        @Query("limit") limit: Int = 24
    ): List<FinanceHistoryPoint>
}