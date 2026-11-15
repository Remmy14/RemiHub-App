package com.alex.remihub.agent

import com.google.gson.JsonObject

object AgentReviewPolicy {
    private val digestPattern = Regex("^[0-9a-f]{64}$")

    fun request(card: AgentCardDetail, action: String, notes: String?, selected: List<Int>?): Pair<String, AgentReviewActionRequest> {
        require(action in card.allowedActions) { "This action is no longer available. Refresh the card." }
        val run = card.runs.firstOrNull { it.id == card.latestRun?.id }
            ?: error("The latest review run is unavailable. Refresh the card.")
        require(run.phase == "review" && run.cardRevision == card.revision) { "The review revision changed. Refresh the card." }
        val evidence = run.independentReview ?: run.resultMetadata.objectAt("independent_review")
        val source = run.resultMetadata.objectAt("review_source")
        val implementation = source?.objectAt("implementation_metadata")
        val digest = if (action == AgentActions.RETRY_REVIEW)
            evidence?.stringAt("candidate_digest") ?: implementation?.stringAt("candidate_digest")
        else evidence?.stringAt("candidate_digest")
        require(digest != null && digestPattern.matches(digest)) { "A verified candidate digest is required. Refresh the card." }
        if (action == AgentActions.CONTINUE_CORRECTIONS) {
            require(run.status == "succeeded") { "The review is no longer ready for corrections." }
            val count = evidence?.get("findings")?.takeIf { it.isJsonArray }?.asJsonArray?.size() ?: 0
            require(count > 0) { "No review findings are available." }
            val indexes = selected ?: (0 until count).toList()
            require(indexes.isNotEmpty() && indexes.size <= 50 && indexes.distinct().size == indexes.size && indexes.all { it in 0 until count }) {
                "Select valid findings for corrections."
            }
            require(indexes.size == count || !notes.isNullOrBlank()) { "Explain excluded findings in notes." }
            return run.id to AgentReviewActionRequest(digest, notes?.trim()?.takeIf { it.isNotEmpty() }, indexes)
        }
        require(action == AgentActions.RETRY_REVIEW && run.status in setOf("failed", "succeeded")) { "The review is no longer retryable." }
        return run.id to AgentReviewActionRequest(digest, notes?.trim()?.takeIf { it.isNotEmpty() })
    }
}

internal fun JsonObject.objectAt(key: String): JsonObject? = get(key)?.takeIf { it.isJsonObject }?.asJsonObject
internal fun JsonObject.stringAt(key: String): String? = get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
