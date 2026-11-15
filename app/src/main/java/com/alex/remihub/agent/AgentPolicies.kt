package com.alex.remihub.agent

object AgentAccessPolicy {
    fun isAdmin(role: String): Boolean {
        return role.trim().equals("admin", ignoreCase = true)
    }
}

fun AgentUiState.canActOnCard(): Boolean = !cardStale && !isLoadingCard

object AgentPresentation {
    private val activeStatuses = setOf(
        "planning_queued",
        "planning",
        "implementation_queued",
        "implementing",
        "deployment_queued",
        "deploying"
    )

    fun statusLabel(value: String): String = humanize(value)

    fun phaseLabel(value: String): String = humanize(value)

    fun scopeLabel(value: String): String {
        return when (value) {
            "backend" -> "Backend"
            "android" -> "Android"
            "backend_and_android" -> "Backend + Android"
            "auto" -> "Automatic"
            else -> humanize(value)
        }
    }

    fun actionLabel(value: String): String {
        return when (value) {
            AgentActions.APPROVE_IMPLEMENTATION -> "Approve Implementation"
            AgentActions.APPROVE_DEPLOYMENT -> "Approve Deployment"
            AgentActions.RETRY -> "Retry Failed Run"
            AgentActions.CANCEL -> "Cancel Card"
            AgentActions.CLOSE -> "Close Card"
            AgentActions.ADD_FOLLOW_UP -> "Send Follow-up"
            AgentActions.RETRY_REVIEW -> "Retry Review"
            AgentActions.CONTINUE_CORRECTIONS -> "Continue Corrections"
            AgentActions.RETURN_TO_IMPLEMENTATION -> "Return to Implementation"
            AgentActions.RETRY_GITHUB_SYNC -> "Retry GitHub Sync"
            else -> humanize(value)
        }
    }

    fun authorLabel(value: String): String {
        return when (value.lowercase()) {
            "user" -> "You"
            "assistant" -> "Codex"
            "system" -> "RemiHub"
            else -> humanize(value)
        }
    }

    fun isActivelyRunning(status: String): Boolean = status in activeStatuses

    fun isDestructiveAction(action: String): Boolean {
        return action == AgentActions.CANCEL || action == AgentActions.CLOSE
    }

    private fun humanize(value: String): String {
        return value
            .trim()
            .split('_', '-', ' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.lowercase().replaceFirstChar { character -> character.titlecase() }
            }
            .ifBlank { "Unknown" }
    }
}
