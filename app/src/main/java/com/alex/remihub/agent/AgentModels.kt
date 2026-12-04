package com.alex.remihub.agent

import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import com.google.gson.annotations.JsonAdapter

data class AgentAttachment(
    val id: String,
    @SerializedName("content_type") val contentType: String,
    val width: Int,
    val height: Int,
    @SerializedName("byte_size") val byteSize: Long,
    val sha256: String
)

data class AgentCardCreateRequest(
    val title: String,
    val description: String,
    @SerializedName("client_message_id")
    val clientMessageId: String? = null
)

data class AgentMessageCreateRequest(
    val content: String,
    @SerializedName("client_message_id")
    val clientMessageId: String? = null
)

data class AgentDecisionRequest(
    val notes: String? = null
)

data class AgentReviewActionRequest(
    @SerializedName("candidate_digest") val candidateDigest: String,
    val notes: String? = null,
    @SerializedName("finding_indexes") val findingIndexes: List<Int>? = null
)

data class AgentDeploymentRecovery(
    @SerializedName("github_sync_status") val githubSyncStatus: String = "",
    val retryable: Boolean = false,
    @SerializedName("blocker_code") val blockerCode: String? = null,
    @SerializedName("last_error") val lastError: String? = null,
    @SerializedName("candidate_commit") val candidateCommit: String? = null,
    @SerializedName("deployment_run_id") val deploymentRunId: String = "",
    @SerializedName("production_deployed") val productionDeployed: Boolean = false
)

@JsonAdapter(AgentCardListResponseAdapter::class)
data class AgentCardListResponse(
    val success: Boolean = false,
    val data: List<AgentCardSummary>
)

@JsonAdapter(AgentCardResponseAdapter::class)
data class AgentCardResponse(
    val success: Boolean = false,
    val data: AgentCardDetail
)

data class AgentErrorResponse(
    val detail: String = ""
)

data class AgentCardSummary(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    val status: String = "",
    @SerializedName("repository_scope")
    val repositoryScope: String = "auto",
    val revision: Int = 1,
    @SerializedName("base_branch")
    val baseBranch: String = "",
    @SerializedName("feature_branch")
    val featureBranch: String? = null,
    @SerializedName("worktree_path")
    val worktreePath: String? = null,
    @SerializedName("codex_thread_id")
    val codexThreadId: String? = null,
    @SerializedName("blocked_reason")
    val blockedReason: String? = null,
    @SerializedName("blocked_until")
    val blockedUntil: String? = null,
    @SerializedName("resume_status")
    val resumeStatus: String? = null,
    @SerializedName("created_by")
    val createdBy: String = "",
    @SerializedName("created_at")
    val createdAt: String = "",
    @SerializedName("updated_at")
    val updatedAt: String = "",
    @SerializedName("closed_at")
    val closedAt: String? = null,
    @SerializedName("allowed_actions")
    val allowedActions: List<String> = emptyList(),
    @SerializedName("latest_run")
    val latestRun: AgentLatestRun? = null,
    @SerializedName("deployment_recovery") val deploymentRecovery: AgentDeploymentRecovery? = null
)

data class AgentCardDetail(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    val status: String = "",
    @SerializedName("repository_scope")
    val repositoryScope: String = "auto",
    val revision: Int = 1,
    @SerializedName("base_branch")
    val baseBranch: String = "",
    @SerializedName("feature_branch")
    val featureBranch: String? = null,
    @SerializedName("worktree_path")
    val worktreePath: String? = null,
    @SerializedName("codex_thread_id")
    val codexThreadId: String? = null,
    @SerializedName("blocked_reason")
    val blockedReason: String? = null,
    @SerializedName("blocked_until")
    val blockedUntil: String? = null,
    @SerializedName("resume_status")
    val resumeStatus: String? = null,
    @SerializedName("created_by")
    val createdBy: String = "",
    @SerializedName("created_at")
    val createdAt: String = "",
    @SerializedName("updated_at")
    val updatedAt: String = "",
    @SerializedName("closed_at")
    val closedAt: String? = null,
    @SerializedName("allowed_actions")
    val allowedActions: List<String> = emptyList(),
    @SerializedName("latest_run")
    val latestRun: AgentLatestRun? = null,
    @SerializedName("deployment_recovery") val deploymentRecovery: AgentDeploymentRecovery? = null,
    val messages: List<AgentMessage> = emptyList(),
    val runs: List<AgentRun> = emptyList(),
    val approvals: List<AgentApproval> = emptyList(),
    val events: List<AgentEvent> = emptyList()
)

data class AgentLatestRun(
    val id: String = "",
    val phase: String = "",
    val status: String = "",
    @SerializedName("card_revision")
    val cardRevision: Int = 1,
    @SerializedName("attempt_count")
    val attemptCount: Int = 0,
    @SerializedName("blocked_reason")
    val blockedReason: String? = null,
    @SerializedName("error_message")
    val errorMessage: String? = null,
    @SerializedName("created_at")
    val createdAt: String = "",
    @SerializedName("updated_at")
    val updatedAt: String = "",
    @JsonAdapter(OptionalJsonObjectAdapter::class)
    @SerializedName("independent_review") val independentReview: JsonObject? = null
)

data class AgentMessage(
    val id: String = "",
    @SerializedName("card_id")
    val cardId: String = "",
    @SerializedName("author_type")
    val authorType: String = "",
    val content: String = "",
    val attachments: List<AgentAttachment>? = null,
    @SerializedName("created_by")
    val createdBy: String? = null,
    @SerializedName("client_message_id")
    val clientMessageId: String? = null,
    @SerializedName("created_at")
    val createdAt: String = ""
)

data class AgentRun(
    val id: String = "",
    @SerializedName("card_id")
    val cardId: String = "",
    val phase: String = "",
    val status: String = "",
    @SerializedName("card_revision")
    val cardRevision: Int = 1,
    @SerializedName("requested_by")
    val requestedBy: String = "",
    @SerializedName("input_message_id")
    val inputMessageId: String? = null,
    @SerializedName("result_message_id")
    val resultMessageId: String? = null,
    @SerializedName("attempt_count")
    val attemptCount: Int = 0,
    @SerializedName("available_at")
    val availableAt: String = "",
    @SerializedName("started_at")
    val startedAt: String? = null,
    @SerializedName("finished_at")
    val finishedAt: String? = null,
    @SerializedName("last_heartbeat_at")
    val lastHeartbeatAt: String? = null,
    @SerializedName("lease_expires_at")
    val leaseExpiresAt: String? = null,
    @SerializedName("worker_id")
    val workerId: String? = null,
    @SerializedName("blocked_reason")
    val blockedReason: String? = null,
    @SerializedName("error_message")
    val errorMessage: String? = null,
    @SerializedName("result_metadata")
    val resultMetadata: JsonObject = JsonObject(),
    @JsonAdapter(OptionalJsonObjectAdapter::class)
    @SerializedName("independent_review") val independentReview: JsonObject? = null,
    @SerializedName("created_at")
    val createdAt: String = "",
    @SerializedName("updated_at")
    val updatedAt: String = ""
)

data class AgentApproval(
    val id: String = "",
    @SerializedName("card_id")
    val cardId: String = "",
    @SerializedName("approval_type")
    val approvalType: String = "",
    val decision: String = "",
    val notes: String? = null,
    @SerializedName("card_revision")
    val cardRevision: Int = 1,
    @SerializedName("decided_by")
    val decidedBy: String = "",
    @SerializedName("created_at")
    val createdAt: String = ""
)

data class AgentEvent(
    val id: String = "",
    @SerializedName("card_id")
    val cardId: String = "",
    @SerializedName("event_type")
    val eventType: String = "",
    @SerializedName("actor_type")
    val actorType: String = "",
    @SerializedName("actor_user_id")
    val actorUserId: String? = null,
    val payload: JsonObject = JsonObject(),
    @SerializedName("created_at")
    val createdAt: String = ""
)

object AgentActions {
    const val ADD_FOLLOW_UP = "add_follow_up"
    const val APPROVE_IMPLEMENTATION = "approve_implementation"
    const val APPROVE_DEPLOYMENT = "approve_deployment"
    const val RETRY = "retry"
    const val CANCEL = "cancel"
    const val CLOSE = "close"
    const val RETRY_REVIEW = "retry_review"
    const val CONTINUE_CORRECTIONS = "continue_corrections"
    const val RETURN_TO_IMPLEMENTATION = "return_to_implementation"
    const val RETRY_GITHUB_SYNC = "retry_github_sync"
}
