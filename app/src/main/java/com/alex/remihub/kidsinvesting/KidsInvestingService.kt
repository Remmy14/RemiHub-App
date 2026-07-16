package com.alex.remihub.kidsinvesting

import com.google.gson.annotations.SerializedName
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Path

data class KidsInvestingResponse<T>(
    val success: Boolean,
    val data: T
)

data class KidInvestmentChild(
    val id: String,
    val name: String,
    val birthday: String?,
    @SerializedName("display_color")
    val displayColor: String?,
    @SerializedName("display_order")
    val displayOrder: Int?
)

data class KidInvestmentAccount(
    val id: String,
    @SerializedName("child_id")
    val childId: String,
    @SerializedName("account_label")
    val accountLabel: String,
    @SerializedName("account_type")
    val accountType: String,
    val custodian: String?,
    val notes: String?
)

data class KidInvestmentOverviewChild(
    @SerializedName("child_id")
    val childId: String,
    val name: String,
    @SerializedName("display_color")
    val displayColor: String?,
    @SerializedName("total_invested")
    val totalInvested: Double,
    @SerializedName("current_value")
    val currentValue: Double,
    @SerializedName("gain_loss")
    val gainLoss: Double,
    @SerializedName("gain_loss_percent")
    val gainLossPercent: Double?
)

data class KidsInvestingOverview(
    val children: List<KidInvestmentOverviewChild>,
    @SerializedName("total_invested")
    val totalInvested: Double,
    @SerializedName("current_value")
    val currentValue: Double,
    @SerializedName("gain_loss")
    val gainLoss: Double,
    @SerializedName("gain_loss_percent")
    val gainLossPercent: Double?
)

data class KidInvestmentLot(
    val id: String,
    @SerializedName("child_id")
    val childId: String,
    @SerializedName("account_id")
    val accountId: String?,
    val ticker: String,
    val shares: Double,
    @SerializedName("purchase_date")
    val purchaseDate: String,
    @SerializedName("purchase_price")
    val purchasePrice: Double,
    @SerializedName("total_investment")
    val totalInvestment: Double,
    @SerializedName("contribution_amount")
    val contributionAmount: Double?,
    @SerializedName("current_price")
    val currentPrice: Double?,
    @SerializedName("current_value")
    val currentValue: Double,
    @SerializedName("gain_loss")
    val gainLoss: Double,
    @SerializedName("gain_loss_percent")
    val gainLossPercent: Double?,
    val notes: String?
)

data class KidInvestmentHolding(
    val ticker: String,
    @SerializedName("total_shares")
    val totalShares: Double,
    @SerializedName("total_invested")
    val totalInvested: Double,
    @SerializedName("current_price")
    val currentPrice: Double?,
    @SerializedName("current_value")
    val currentValue: Double,
    @SerializedName("gain_loss")
    val gainLoss: Double,
    @SerializedName("gain_loss_percent")
    val gainLossPercent: Double?
)

data class KidInvestmentChildDetail(
    val child: KidInvestmentChild,
    val accounts: List<KidInvestmentAccount>,
    val holdings: List<KidInvestmentHolding>,
    val lots: List<KidInvestmentLot>,
    @SerializedName("total_invested")
    val totalInvested: Double,
    @SerializedName("current_value")
    val currentValue: Double,
    @SerializedName("gain_loss")
    val gainLoss: Double,
    @SerializedName("gain_loss_percent")
    val gainLossPercent: Double?
)

data class KidInvestmentHistoryPoint(
    @SerializedName("snapshot_date")
    val snapshotDate: String,
    @SerializedName("child_id")
    val childId: String?,
    @SerializedName("current_value")
    val currentValue: Double,
    @SerializedName("total_invested")
    val totalInvested: Double,
    @SerializedName("gain_loss")
    val gainLoss: Double
)

data class CreateKidInvestmentLotRequest(
    @SerializedName("account_id")
    val accountId: String,
    val ticker: String,
    @SerializedName("purchase_date")
    val purchaseDate: String,
    @SerializedName("total_investment")
    val totalInvestment: Double,
    @SerializedName("purchase_price")
    val purchasePrice: Double,
    val notes: String? = null
)

data class UpdateKidInvestmentLotRequest(
    val ticker: String? = null,
    @SerializedName("purchase_date")
    val purchaseDate: String? = null,
    @SerializedName("total_investment")
    val totalInvestment: Double? = null,
    @SerializedName("purchase_price")
    val purchasePrice: Double? = null,
    val notes: String? = null
)

interface KidsInvestingService {
    @GET("/kids-investing/overview")
    suspend fun getOverview(): KidsInvestingResponse<KidsInvestingOverview>

    @GET("/kids-investing/children")
    suspend fun getChildren(): KidsInvestingResponse<List<KidInvestmentChild>>

    @GET("/kids-investing/accounts")
    suspend fun getAccounts(): KidsInvestingResponse<List<KidInvestmentAccount>>

    @GET("/kids-investing/children/{child_id}")
    suspend fun getChildDetail(
        @Path("child_id") childId: String
    ): KidsInvestingResponse<KidInvestmentChildDetail>

    @GET("/kids-investing/history")
    suspend fun getHistory(
        @Query("child_id") childId: String? = null
    ): KidsInvestingResponse<List<KidInvestmentHistoryPoint>>

    @POST("/kids-investing/lots")
    suspend fun createLot(
        @Body request: CreateKidInvestmentLotRequest
    ): KidsInvestingResponse<KidInvestmentLot>

    @PATCH("/kids-investing/lots/{lot_id}")
    suspend fun updateLot(
        @Path("lot_id") lotId: String,
        @Body request: UpdateKidInvestmentLotRequest
    ): KidsInvestingResponse<KidInvestmentLot>
}