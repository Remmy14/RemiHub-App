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
        card: AgentCardDetail,
        action: String,
        notes: String?,
        findingIndexes: List<Int>? = null
    ): AgentCardDetail {
        val request = AgentDecisionRequest(notes = notes?.takeIf { it.isNotBlank() })
        val cardId = card.id
        return when (action) {
            AgentActions.APPROVE_IMPLEMENTATION -> service.approveImplementation(cardId, request).data
            AgentActions.APPROVE_DEPLOYMENT -> service.approveDeployment(cardId, request).data
            AgentActions.RETRY -> service.retryCard(cardId, request).data
            AgentActions.CANCEL -> service.cancelCard(cardId, request).data
            AgentActions.CLOSE -> service.closeCard(cardId, request).data
            AgentActions.RETURN_TO_IMPLEMENTATION -> service.returnToImplementation(cardId,
                AgentMessageCreateRequest(content = notes?.trim().orEmpty())).data
            AgentActions.RETRY_GITHUB_SYNC -> {
                val runId = card.deploymentRecovery?.deploymentRunId?.takeIf { it.isNotBlank() }
                    ?: error("Deployment recovery details are unavailable. Refresh the card.")
                service.retryGithubSync(cardId, runId, request).data
            }
            AgentActions.RETRY_REVIEW, AgentActions.CONTINUE_CORRECTIONS -> {
                val review = AgentReviewPolicy.request(card, action, notes, findingIndexes)
                if (action == AgentActions.RETRY_REVIEW) service.retryReview(cardId, review.first, review.second).data
                else service.continueCorrections(cardId, review.first, review.second).data
            }
            else -> error("Unsupported Agent action: $action")
        }
    }

    suspend fun quota() = service.quota().data
    suspend fun usageSummary(from: String, to: String) = service.usageSummary(from, to).data
    suspend fun executions(from: String, to: String, cardId: String?, offset: Int) =
        service.executions(from, to, cardId, 100, offset).data
    suspend fun configuration() = service.configuration().data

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
