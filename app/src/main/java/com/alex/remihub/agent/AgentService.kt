package com.alex.remihub.agent

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface AgentService {
    @GET("agent/cards")
    suspend fun listCards(
        @Query("include_closed") includeClosed: Boolean = false
    ): AgentCardListResponse

    @POST("agent/cards")
    suspend fun createCard(
        @Body request: AgentCardCreateRequest
    ): AgentCardResponse

    @GET("agent/cards/{card_id}")
    suspend fun getCard(
        @Path("card_id") cardId: String
    ): AgentCardResponse

    @POST("agent/cards/{card_id}/messages")
    suspend fun addFollowUp(
        @Path("card_id") cardId: String,
        @Body request: AgentMessageCreateRequest
    ): AgentCardResponse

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
}
