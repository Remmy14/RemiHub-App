package com.alex.remihub.agent

import com.google.gson.annotations.JsonAdapter
import com.google.gson.annotations.SerializedName

object BacklogOrder {
    const val CUSTOM = "custom"
    const val PRIORITY = "priority"
    const val NEWEST = "created_at"
    val values = setOf(CUSTOM, PRIORITY, NEWEST)
}

object BacklogPriority {
    const val HIGH = "High"
    const val MEDIUM = "Medium"
    const val LOW = "Low"
    val values = setOf(HIGH, MEDIUM, LOW)
}

data class AgentBacklogItem(
    val id: String,
    val title: String,
    val prompt: String,
    val priority: String,
    val attachments: List<AgentAttachment>? = null,
    @SerializedName("created_by") val createdBy: String,
    @SerializedName("created_at") val createdAt: String,
    @SerializedName("updated_at") val updatedAt: String,
    @SerializedName("sort_order") val sortOrder: Long?,
    @SerializedName("promoted_card_id") val promotedCardId: String?,
    @SerializedName("promoted_at") val promotedAt: String?
)

data class AgentBacklogWrite(
    val title: String, val prompt: String, val priority: String,
    @SerializedName("replace_images") val replaceImages: Boolean? = null
)

data class AgentBacklogReorder(
    val revision: Int,
    @SerializedName("item_ids") val itemIds: List<String>
)

@JsonAdapter(AgentBacklogListResponseAdapter::class)
data class AgentBacklogListResponse(val success: Boolean, val data: List<AgentBacklogItem>, val revision: Int)

@JsonAdapter(AgentBacklogItemResponseAdapter::class)
data class AgentBacklogItemResponse(val success: Boolean, val data: AgentBacklogItem)

@JsonAdapter(AgentBacklogOrderResponseAdapter::class)
data class AgentBacklogOrderResponse(val success: Boolean, val revision: Int)

data class AgentBacklogPromotion(
    @SerializedName("backlog_item_id") val backlogItemId: String,
    @SerializedName("card_id") val cardId: String
)

@JsonAdapter(AgentBacklogPromotionResponseAdapter::class)
data class AgentBacklogPromotionResponse(val success: Boolean, val data: AgentBacklogPromotion)

/** Validation only trims for checks. The request keeps prompt whitespace verbatim. */
fun backlogWriteError(title: String, prompt: String): String? = when {
    title.isBlank() -> "A title is required."
    title.length > 160 -> "Title must be at most 160 characters."
    prompt.isBlank() -> "A full prompt is required."
    prompt.length > 20_000 -> "Prompt must be at most 20,000 characters."
    else -> null
}
