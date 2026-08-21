package com.alex.remihub.mead

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

data class MeadResponse<T>(
    val success: Boolean = false,
    val data: T
)

data class MeadErrorResponse(
    val detail: String = ""
)

object MeadStages {
    const val Primary = "primary"
    const val Secondary = "secondary"
    const val Aging = "aging"
    const val Bottled = "bottled"
    const val Archived = "archived"

    val All = listOf(Primary, Secondary, Aging, Bottled, Archived)
}

object MeadEventTypes {
    const val GravityReading = "gravity_reading"
    const val Note = "note"
    const val Racking = "racking"
    const val NutrientAddition = "nutrient_addition"
    const val StageChange = "stage_change"
    const val Other = "other"
}

object MeadTaskTypes {
    const val CheckGravity = "check_gravity"
    const val AddNutrients = "add_nutrients"
    const val ConsiderRacking = "consider_racking"
    const val CheckClarityTaste = "check_clarity_taste"
    const val ConsiderBottling = "consider_bottling"
    const val Custom = "custom"

    val All = listOf(
        CheckGravity,
        AddNutrients,
        ConsiderRacking,
        CheckClarityTaste,
        ConsiderBottling,
        Custom
    )
}

object MeadTaskStatuses {
    const val Pending = "pending"
    const val Completed = "completed"
    const val Cancelled = "cancelled"
}

data class MeadBatch(
    val id: String = "",
    val name: String = "",
    @SerializedName("start_at")
    val startAt: String = "",
    val stage: String = MeadStages.Primary,
    val volume: BigDecimal? = null,
    @SerializedName("volume_unit")
    val volumeUnit: String = "",
    @SerializedName("original_gravity")
    val originalGravity: BigDecimal? = null,
    @SerializedName("target_final_gravity")
    val targetFinalGravity: BigDecimal? = null,
    val notes: String? = null,
    @SerializedName("recipe_notes")
    val recipeNotes: String? = null,
    @SerializedName("tosna_enabled")
    val tosnaEnabled: Boolean = false,
    @SerializedName("tosna_nutrient_name")
    val tosnaNutrientName: String? = null,
    @SerializedName("tosna_total_amount")
    val tosnaTotalAmount: BigDecimal? = null,
    @SerializedName("tosna_unit")
    val tosnaUnit: String? = null,
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null,
    @SerializedName("latest_gravity")
    val latestGravity: BigDecimal? = null,
    @SerializedName("latest_gravity_event")
    val latestGravityEvent: MeadTimelineEvent? = null,
    @SerializedName("estimated_current_abv")
    val estimatedCurrentAbv: BigDecimal? = null,
    @SerializedName("projected_final_abv")
    val projectedFinalAbv: BigDecimal? = null,
    @SerializedName("next_pending_task")
    val nextPendingTask: MeadTask? = null,
    @SerializedName("tosna_summary")
    val tosnaSummary: MeadTosnaSummary? = null,
    @SerializedName("recipe_items")
    val recipeItems: List<MeadRecipeItem> = emptyList(),
    val timeline: List<MeadTimelineEvent> = emptyList(),
    val tasks: List<MeadTask> = emptyList()
)

data class MeadTosnaSummary(
    val enabled: Boolean = false,
    @SerializedName("nutrient_name")
    val nutrientName: String? = null,
    @SerializedName("total_amount")
    val totalAmount: BigDecimal? = null,
    val unit: String? = null,
    @SerializedName("per_dose_amount")
    val perDoseAmount: BigDecimal? = null,
    val doses: List<MeadTosnaDose> = emptyList()
)

data class MeadTosnaDose(
    @SerializedName("dose_number")
    val doseNumber: Int = 0,
    @SerializedName("due_at")
    val dueAt: String = "",
    val amount: BigDecimal? = null,
    val unit: String? = null,
    val initial: Boolean = false,
    @SerializedName("source_key")
    val sourceKey: String? = null
)

data class MeadRecipeItem(
    val id: String = "",
    @SerializedName("batch_id")
    val batchId: String = "",
    val name: String = "",
    val amount: BigDecimal? = null,
    val unit: String? = null,
    val notes: String? = null,
    @SerializedName("display_order")
    val displayOrder: Int? = null,
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null
)

data class MeadTimelineEvent(
    val id: String = "",
    @SerializedName("batch_id")
    val batchId: String = "",
    @SerializedName("event_at")
    val eventAt: String = "",
    @SerializedName("event_type")
    val eventType: String = "",
    val gravity: BigDecimal? = null,
    val notes: String? = null,
    val metadata: Map<String, Any>? = null,
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null
)

data class MeadTask(
    val id: String = "",
    @SerializedName("batch_id")
    val batchId: String = "",
    @SerializedName("task_type")
    val taskType: String = MeadTaskTypes.Custom,
    val title: String = "",
    val description: String? = null,
    @SerializedName("due_at")
    val dueAt: String = "",
    val status: String = MeadTaskStatuses.Pending,
    @SerializedName("completed_at")
    val completedAt: String? = null,
    @SerializedName("notified_at")
    val notifiedAt: String? = null,
    @SerializedName("notified_due_at")
    val notifiedDueAt: String? = null,
    val source: String? = null,
    @SerializedName("source_key")
    val sourceKey: String? = null,
    val metadata: Map<String, Any>? = null,
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null
)

data class MeadBatchCreateRequest(
    val name: String,
    @SerializedName("start_at")
    val startAt: String,
    val stage: String,
    val volume: BigDecimal,
    @SerializedName("volume_unit")
    val volumeUnit: String,
    @SerializedName("original_gravity")
    val originalGravity: BigDecimal,
    @SerializedName("target_final_gravity")
    val targetFinalGravity: BigDecimal? = null,
    val notes: String? = null,
    @SerializedName("recipe_notes")
    val recipeNotes: String? = null,
    @SerializedName("tosna_enabled")
    val tosnaEnabled: Boolean = false,
    @SerializedName("tosna_nutrient_name")
    val tosnaNutrientName: String? = null,
    @SerializedName("tosna_total_amount")
    val tosnaTotalAmount: BigDecimal? = null,
    @SerializedName("tosna_unit")
    val tosnaUnit: String? = null
)

data class MeadBatchUpdateRequest(
    val name: String? = null,
    @SerializedName("start_at")
    val startAt: String? = null,
    val stage: String? = null,
    val volume: BigDecimal? = null,
    @SerializedName("volume_unit")
    val volumeUnit: String? = null,
    @SerializedName("original_gravity")
    val originalGravity: BigDecimal? = null,
    @SerializedName("target_final_gravity")
    val targetFinalGravity: BigDecimal? = null,
    val notes: String? = null,
    @SerializedName("recipe_notes")
    val recipeNotes: String? = null,
    @SerializedName("tosna_enabled")
    val tosnaEnabled: Boolean? = null,
    @SerializedName("tosna_nutrient_name")
    val tosnaNutrientName: String? = null,
    @SerializedName("tosna_total_amount")
    val tosnaTotalAmount: BigDecimal? = null,
    @SerializedName("tosna_unit")
    val tosnaUnit: String? = null
)

data class MeadRecipeItemCreateRequest(
    val name: String,
    val amount: BigDecimal? = null,
    val unit: String? = null,
    val notes: String? = null,
    @SerializedName("display_order")
    val displayOrder: Int? = null
)

data class MeadRecipeItemUpdateRequest(
    val name: String? = null,
    val amount: BigDecimal? = null,
    val unit: String? = null,
    val notes: String? = null,
    @SerializedName("display_order")
    val displayOrder: Int? = null
)

data class MeadRecipeItemsReplaceRequest(
    val items: List<MeadRecipeItemCreateRequest>
)

data class MeadEventCreateRequest(
    @SerializedName("event_at")
    val eventAt: String,
    @SerializedName("event_type")
    val eventType: String,
    val gravity: BigDecimal? = null,
    val notes: String? = null
)

data class MeadGravityReadingCreateRequest(
    @SerializedName("event_at")
    val eventAt: String,
    val gravity: BigDecimal,
    val notes: String? = null
)

data class MeadTaskCreateRequest(
    @SerializedName("task_type")
    val taskType: String = MeadTaskTypes.Custom,
    val title: String,
    val description: String? = null,
    @SerializedName("due_at")
    val dueAt: String
)

data class MeadTaskCompleteRequest(
    @SerializedName("completed_at")
    val completedAt: String? = null,
    val notes: String? = null
)

data class MeadTaskRescheduleRequest(
    @SerializedName("due_at")
    val dueAt: String
)

data class MeadDeletedResult(
    val deleted: Boolean = false,
    val id: String = "",
    @SerializedName("batch_id")
    val batchId: String? = null
)
