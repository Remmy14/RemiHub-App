package com.alex.remihub.agent

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.Part
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface AgentService {
    @GET("agent/statistics")
    suspend fun statistics(@Query("period") period: String): StatisticsEnvelope
    @GET("agent/attachments/{id}")
    suspend fun attachment(@Path("id") id: String): okhttp3.ResponseBody

    @GET("agent/backlog")
    suspend fun listBacklog(@Query("order") order: String): AgentBacklogListResponse

    @POST("agent/backlog")
    suspend fun createBacklogItem(@Body request: AgentBacklogWrite): AgentBacklogItemResponse
    @Multipart @POST("agent/backlog")
    suspend fun createBacklogItemWithImages(@Part("request") request: RequestBody, @Part images: List<MultipartBody.Part>): AgentBacklogItemResponse

    @GET("agent/backlog/{item_id}")
    suspend fun getBacklogItem(@Path("item_id") itemId: String): AgentBacklogItemResponse

    @PUT("agent/backlog/{item_id}")
    suspend fun updateBacklogItem(@Path("item_id") itemId: String, @Body request: AgentBacklogWrite): AgentBacklogItemResponse
    @Multipart @PUT("agent/backlog/{item_id}")
    suspend fun updateBacklogItemWithImages(@Path("item_id") itemId: String, @Part("request") request: RequestBody, @Part images: List<MultipartBody.Part>): AgentBacklogItemResponse

    @DELETE("agent/backlog/{item_id}")
    suspend fun deleteBacklogItem(@Path("item_id") itemId: String)

    @PUT("agent/backlog/order")
    suspend fun reorderBacklog(@Body request: AgentBacklogReorder): AgentBacklogOrderResponse

    @POST("agent/backlog/{item_id}/send-to-planning")
    suspend fun sendBacklogToPlanning(@Path("item_id") itemId: String): AgentBacklogPromotionResponse

    @GET("agent/cards")
    suspend fun listCards(
        @Query("include_closed") includeClosed: Boolean = false
    ): AgentCardListResponse

    @POST("agent/cards")
    suspend fun createCard(
        @Body request: AgentCardCreateRequest
    ): AgentCardResponse
    @Multipart @POST("agent/cards")
    suspend fun createCardWithImages(@Part("request") request: RequestBody, @Part images: List<MultipartBody.Part>): AgentCardResponse

    @GET("agent/cards/{card_id}")
    suspend fun getCard(
        @Path("card_id") cardId: String
    ): AgentCardResponse

    @POST("agent/cards/{card_id}/messages")
    suspend fun addFollowUp(
        @Path("card_id") cardId: String,
        @Body request: AgentMessageCreateRequest
    ): AgentCardResponse
    @Multipart @POST("agent/cards/{card_id}/messages")
    suspend fun addFollowUpWithImages(@Path("card_id") cardId: String, @Part("request") request: RequestBody, @Part images: List<MultipartBody.Part>): AgentCardResponse

    @POST("agent/cards/{card_id}/approve-implementation")
    suspend fun approveImplementation(
        @Path("card_id") cardId: String,
        @Body request: AgentDecisionRequest
    ): AgentCardResponse

    @POST("agent/cards/{card_id}/approve-deployment")
    suspend fun approveDeployment(
        @Path("card_id") cardId: String,
        @Body request: AgentDecisionRequest
    ): AgentCardResponse

    @POST("agent/cards/{card_id}/retry")
    suspend fun retryCard(
        @Path("card_id") cardId: String,
        @Body request: AgentDecisionRequest
    ): AgentCardResponse
    @Multipart @POST("agent/cards/{card_id}/retry")
    suspend fun retryCardWithImages(@Path("card_id") cardId: String, @Part("request") request: RequestBody, @Part images: List<MultipartBody.Part>): AgentCardResponse

    @POST("agent/cards/{card_id}/cancel")
    suspend fun cancelCard(
        @Path("card_id") cardId: String,
        @Body request: AgentDecisionRequest
    ): AgentCardResponse

    @POST("agent/cards/{card_id}/close")
    suspend fun closeCard(
        @Path("card_id") cardId: String,
        @Body request: AgentDecisionRequest
    ): AgentCardResponse

    @POST("agent/cards/{card_id}/return-to-implementation")
    suspend fun returnToImplementation(@Path("card_id") cardId: String, @Body request: AgentMessageCreateRequest): AgentCardResponse
    @Multipart @POST("agent/cards/{card_id}/return-to-implementation")
    suspend fun returnToImplementationWithImages(@Path("card_id") cardId: String, @Part("request") request: RequestBody, @Part images: List<MultipartBody.Part>): AgentCardResponse

    @POST("agent/cards/{card_id}/reviews/{review_run_id}/retry")
    suspend fun retryReview(@Path("card_id") cardId: String, @Path("review_run_id") runId: String,
                            @Body request: AgentReviewActionRequest): AgentCardResponse

    @POST("agent/cards/{card_id}/reviews/{review_run_id}/continue-corrections")
    suspend fun continueCorrections(@Path("card_id") cardId: String, @Path("review_run_id") runId: String,
                                    @Body request: AgentReviewActionRequest): AgentCardResponse
    @Multipart @POST("agent/cards/{card_id}/reviews/{review_run_id}/continue-corrections")
    suspend fun continueCorrectionsWithImages(@Path("card_id") cardId: String, @Path("review_run_id") runId: String,
                                               @Part("request") request: RequestBody, @Part images: List<MultipartBody.Part>): AgentCardResponse

    @POST("agent/cards/{card_id}/deployments/{deployment_run_id}/retry-github-sync")
    suspend fun retryGithubSync(@Path("card_id") cardId: String, @Path("deployment_run_id") runId: String,
                                @Body request: AgentDecisionRequest): AgentCardResponse

    @GET("agent/usage/quota") suspend fun quota(): CodexQuotaResponse
    @GET("agent/usage/summary") suspend fun usageSummary(@Query("from_time") from: String, @Query("to_time") to: String): CodexSummaryResponse
    @GET("agent/usage/executions") suspend fun executions(@Query("from_time") from: String, @Query("to_time") to: String,
        @Query("card_id") cardId: String?, @Query("limit") limit: Int, @Query("offset") offset: Int): CodexExecutionsResponse
    @GET("agent/usage/configuration") suspend fun configuration(): CodexConfigurationResponse
}
