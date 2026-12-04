package com.alex.remihub.agent

import com.alex.remihub.common.RetrofitClient
import com.google.gson.Gson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.IOException

internal fun agentRequestPart(gson: Gson, request: Any): RequestBody = gson.toJson(request)
    .toRequestBody("application/json; charset=utf-8".toMediaType())

internal fun agentImageParts(images: List<AgentSelectedImage>): List<MultipartBody.Part> {
    validateAgentSelection(images)
    return images.mapIndexed { index, image ->
        MultipartBody.Part.createFormData("images", "agent-$index.${image.extension}",
            image.bytes.toRequestBody(image.mime.toMediaType()))
    }
}

internal fun backlogUsesMultipart(id: String?, images: List<AgentSelectedImage>, replaceImages: Boolean): Boolean {
    require(id != null || !replaceImages)
    require(id == null || images.isEmpty() || replaceImages)
    return images.isNotEmpty() || id != null && replaceImages
}

class AgentRepository(
    private val service: AgentService = RetrofitClient.agentService,
    private val gson: Gson = Gson()
) {
    private fun requestPart(request: Any): RequestBody = agentRequestPart(gson, request)

    private fun imageParts(images: List<AgentSelectedImage>) = agentImageParts(images)

    suspend fun listBacklog(order: String): AgentBacklogListResponse {
        require(order in BacklogOrder.values)
        return service.listBacklog(order)
    }

    suspend fun getBacklogItem(id: String): AgentBacklogItem = service.getBacklogItem(id).data

    suspend fun saveBacklogItem(id: String?, write: AgentBacklogWrite,
                                images: List<AgentSelectedImage> = emptyList(), replaceImages: Boolean = false): AgentBacklogItem {
        require(backlogWriteError(write.title, write.prompt) == null)
        require(write.priority in BacklogPriority.values)
        backlogUsesMultipart(id, images, replaceImages)
        val body = if (id != null && replaceImages) write.copy(replaceImages = true) else write
        return when {
            id == null && images.isEmpty() -> service.createBacklogItem(body).data
            id == null -> service.createBacklogItemWithImages(requestPart(body), imageParts(images)).data
            replaceImages -> service.updateBacklogItemWithImages(id, requestPart(body), imageParts(images)).data
            else -> service.updateBacklogItem(id, body).data
        }
    }

    suspend fun deleteBacklogItem(id: String) = service.deleteBacklogItem(id)

    suspend fun reorderBacklog(ids: List<String>, revision: Int): Int {
        return service.reorderBacklog(AgentBacklogReorder(revision, ids)).revision
    }

    suspend fun sendBacklogToPlanning(id: String): String {
        val result = service.sendBacklogToPlanning(id).data
        require(result.backlogItemId == id) { "Backlog promotion returned the wrong item." }
        return result.cardId
    }

    private val cardStatuses = setOf("planning_queued", "planning", "awaiting_feedback",
        "awaiting_implementation_approval", "implementation_queued", "implementing", "review_queued",
        "reviewing", "review_ready", "review_corrections_paused", "deployment_queued", "deploying",
        "blocked", "completed", "failed", "cancelled", "closed")
    private val runStatuses = setOf("queued", "claimed", "running", "succeeded", "failed", "blocked", "cancelled")
    suspend fun listCards(includeClosed: Boolean): List<AgentCardSummary> {
        return validatedList(service.listCards(includeClosed))
    }

    internal fun validatedList(response: AgentCardListResponse): List<AgentCardSummary> {
        require(response.success) { "Agent card list response was unsuccessful." }
        val cards = response.data as List<AgentCardSummary?>?
            ?: error("Agent card list is missing required data.")
        return cards.map { card ->
            requireNotNull(card) { "Agent card list contains a null card." }
            validateCard(card)
            card
        }
    }

    suspend fun getCard(cardId: String): AgentCardDetail {
        return validatedDetail(service.getCard(cardId))
    }

    suspend fun createCard(request: AgentCardCreateRequest, images: List<AgentSelectedImage> = emptyList()): AgentCardDetail {
        return validatedDetail(if (images.isEmpty()) service.createCard(request)
            else service.createCardWithImages(requestPart(request), imageParts(images)))
    }

    suspend fun addFollowUp(cardId: String, request: AgentMessageCreateRequest,
                            images: List<AgentSelectedImage> = emptyList()): AgentCardDetail {
        return validatedDetail(if (images.isEmpty()) service.addFollowUp(cardId, request)
            else service.addFollowUpWithImages(cardId, requestPart(request), imageParts(images)))
    }

    suspend fun performAction(
        card: AgentCardDetail,
        action: String,
        notes: String?,
        findingIndexes: List<Int>? = null,
        images: List<AgentSelectedImage> = emptyList()
    ): AgentCardDetail {
        require(images.isEmpty() || action in setOf(AgentActions.RETRY, AgentActions.RETURN_TO_IMPLEMENTATION,
            AgentActions.CONTINUE_CORRECTIONS))
        require(images.isEmpty() || !notes.isNullOrBlank()) { "Instructions or notes are required with images." }
        val request = AgentDecisionRequest(notes = notes?.takeIf { it.isNotBlank() })
        val cardId = card.id
        return when (action) {
            AgentActions.APPROVE_IMPLEMENTATION -> validatedDetail(service.approveImplementation(cardId, request))
            AgentActions.APPROVE_DEPLOYMENT -> validatedDetail(service.approveDeployment(cardId, request))
            AgentActions.RETRY -> validatedDetail(if (images.isEmpty()) service.retryCard(cardId, request)
                else service.retryCardWithImages(cardId, requestPart(request), imageParts(images)))
            AgentActions.CANCEL -> validatedDetail(service.cancelCard(cardId, request))
            AgentActions.CLOSE -> validatedDetail(service.closeCard(cardId, request))
            AgentActions.RETURN_TO_IMPLEMENTATION -> {
                val body = AgentMessageCreateRequest(content = notes?.trim().orEmpty())
                validatedDetail(if (images.isEmpty()) service.returnToImplementation(cardId, body)
                    else service.returnToImplementationWithImages(cardId, requestPart(body), imageParts(images)))
            }
            AgentActions.RETRY_GITHUB_SYNC -> {
                val runId = card.deploymentRecovery?.deploymentRunId?.takeIf { it.isNotBlank() }
                    ?: error("Deployment recovery details are unavailable. Refresh the card.")
                validatedDetail(service.retryGithubSync(cardId, runId, request))
            }
            AgentActions.RETRY_REVIEW, AgentActions.CONTINUE_CORRECTIONS -> {
                val review = AgentReviewPolicy.request(card, action, notes, findingIndexes)
                if (action == AgentActions.RETRY_REVIEW) validatedDetail(service.retryReview(cardId, review.first, review.second))
                else validatedDetail(if (images.isEmpty()) service.continueCorrections(cardId, review.first, review.second)
                    else service.continueCorrectionsWithImages(cardId, review.first, requestPart(review.second), imageParts(images)))
            }
            else -> error("Unsupported Agent action: $action")
        }
    }

    private fun validatedDetail(response: AgentCardResponse): AgentCardDetail {
        require(response.success) { "Agent card response was unsuccessful." }
        val card = response.data as AgentCardDetail? ?: error("Agent card response is missing required data.")
        validateCardFields(card.id, card.title, card.description, card.status, card.repositoryScope,
            card.revision, card.baseBranch, card.createdBy, card.createdAt, card.updatedAt,
            card.allowedActions, card.latestRun)
        require((card.messages as List<AgentMessage>?) != null &&
            (card.runs as List<AgentRun>?) != null &&
            (card.approvals as List<AgentApproval>?) != null &&
            (card.events as List<AgentEvent>?) != null) { "Agent card history is malformed." }
        return card
    }

    private fun validateCard(card: AgentCardSummary) {
        validateCardFields(card.id, card.title, card.description, card.status, card.repositoryScope,
            card.revision, card.baseBranch, card.createdBy, card.createdAt, card.updatedAt,
            card.allowedActions, card.latestRun)
    }

    private fun validateCardFields(id: String?, title: String?, description: String?, status: String?,
        repositoryScope: String?, revision: Int, baseBranch: String?, createdBy: String?,
        createdAt: String?, updatedAt: String?, allowedActions: List<String>?, latestRun: AgentLatestRun?) {
        require(id?.isNotBlank() == true && title?.isNotBlank() == true && description != null &&
            status in cardStatuses && repositoryScope in setOf("auto", "backend", "android", "backend_and_android") && revision >= 1 &&
            baseBranch != null && createdBy?.isNotBlank() == true && createdAt?.isNotBlank() == true &&
            updatedAt?.isNotBlank() == true && allowedActions != null) { "Agent card response has missing or invalid required fields." }
        latestRun?.let { run ->
            require((run.id as String?)?.isNotBlank() == true &&
                run.phase in setOf("planning", "implementation", "review", "deployment") &&
                run.status in runStatuses &&
                run.cardRevision >= 1 && run.attemptCount >= 0 &&
                (run.createdAt as String?)?.isNotBlank() == true &&
                (run.updatedAt as String?)?.isNotBlank() == true) { "Agent latest run is malformed." }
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
