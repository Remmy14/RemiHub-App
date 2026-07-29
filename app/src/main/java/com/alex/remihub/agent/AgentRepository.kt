package com.alex.remihub.agent

import com.alex.remihub.common.RetrofitClient
import com.google.gson.Gson
import retrofit2.HttpException
import java.io.IOException

class AgentRepository(
    private val service: AgentService = RetrofitClient.agentService,
    private val gson: Gson = Gson()
) {
    suspend fun listCards(includeClosed: Boolean): List<AgentCardSummary> {
        return service.listCards(includeClosed).data
    }

    suspend fun getCard(cardId: String): AgentCardDetail {
        return service.getCard(cardId).data
    }

    suspend fun createCard(request: AgentCardCreateRequest): AgentCardDetail {
        return service.createCard(request).data
    }

    suspend fun addFollowUp(cardId: String, request: AgentMessageCreateRequest): AgentCardDetail {
        return service.addFollowUp(cardId, request).data
    }

    suspend fun performAction(
        cardId: String,
        action: String,
        notes: String?
    ): AgentCardDetail {
        val request = AgentDecisionRequest(notes = notes?.takeIf { it.isNotBlank() })
        return when (action) {
            AgentActions.APPROVE_IMPLEMENTATION -> service.approveImplementation(cardId, request).data
            AgentActions.APPROVE_DEPLOYMENT -> service.approveDeployment(cardId, request).data
            AgentActions.RETRY -> service.retryCard(cardId, request).data
            AgentActions.CANCEL -> service.cancelCard(cardId, request).data
            AgentActions.CLOSE -> service.closeCard(cardId, request).data
            else -> error("Unsupported Agent action: $action")
        }
    }

    fun userMessage(throwable: Throwable): String {
        return when (throwable) {
            is HttpException -> {
                val detail = runCatching {
                    throwable.response()
                        ?.errorBody()
                        ?.string()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { gson.fromJson(it, AgentErrorResponse::class.java).detail }
                }.getOrNull()

                detail?.takeIf { it.isNotBlank() }
                    ?: "Agent request failed (${throwable.code()})"
            }

            is IOException -> throwable.message ?: "Unable to reach RemiHub"
            else -> throwable.message ?: "Unexpected Agent error"
        }
    }
}
