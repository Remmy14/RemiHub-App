package com.alex.remihub.mead

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val shortDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")
private val shortDateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, h:mm a")
private val inputDateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

enum class MeadSection {
    Overview,
    Recipe,
    Timeline,
    Tasks
}

enum class MeadTaskPriority {
    Future,
    DueToday,
    Overdue,
    Completed,
    Cancelled
}

data class MeadRecipeItemDraft(
    val id: String? = null,
    val name: String = "",
    val amount: String = "",
    val unit: String = "",
    val notes: String = "",
    val displayOrder: Int? = null
)

data class MeadBatchForm(
    val name: String = "",
    val startAt: String = MeadPresentation.nowInputText(),
    val stage: String = MeadStages.Primary,
    val volume: String = "",
    val volumeUnit: String = "gal",
    val originalGravity: String = "",
    val targetFinalGravity: String = "",
    val notes: String = "",
    val recipeNotes: String = "",
    val tosnaEnabled: Boolean = false,
    val tosnaNutrientName: String = "",
    val tosnaTotalAmount: String = "",
    val tosnaUnit: String = "g",
    val initialDoseAlreadyAdded: Boolean = false,
    val recipeItems: List<MeadRecipeItemDraft> = listOf(MeadRecipeItemDraft())
)

data class MeadValidatedBatchForm(
    val batchRequest: MeadBatchCreateRequest,
    val updateRequest: MeadBatchUpdateRequest,
    val recipeItems: List<MeadRecipeItemCreateRequest>,
    val initialDoseAlreadyAdded: Boolean
)

object MeadPresentation {
    fun nowInputText(now: ZonedDateTime = ZonedDateTime.now()): String {
        return now.format(inputDateTimeFormatter)
    }

    fun batchForm(batch: MeadBatch? = null): MeadBatchForm {
        if (batch == null) return MeadBatchForm()
        return MeadBatchForm(
            name = batch.name,
            startAt = formatInputDateTime(batch.startAt),
            stage = batch.stage,
            volume = formatDecimal(batch.volume),
            volumeUnit = batch.volumeUnit,
            originalGravity = formatGravity(batch.originalGravity),
            targetFinalGravity = formatGravity(batch.targetFinalGravity),
            notes = batch.notes.orEmpty(),
            recipeNotes = batch.recipeNotes.orEmpty(),
            tosnaEnabled = batch.tosnaEnabled,
            tosnaNutrientName = batch.tosnaNutrientName.orEmpty(),
            tosnaTotalAmount = formatDecimal(batch.tosnaTotalAmount),
            tosnaUnit = batch.tosnaUnit ?: "g",
            recipeItems = batch.recipeItems.ifEmpty { listOf(MeadRecipeItem()) }.map {
                MeadRecipeItemDraft(
                    id = it.id.takeIf { id -> id.isNotBlank() },
                    name = it.name,
                    amount = formatDecimal(it.amount),
                    unit = it.unit.orEmpty(),
                    notes = it.notes.orEmpty(),
                    displayOrder = it.displayOrder
                )
            }
        )
    }

    fun validateBatchForm(form: MeadBatchForm): Result<MeadValidatedBatchForm> {
        val cleanName = form.name.trim()
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Batch name is required."))
        val startAt = parseInputDateTime(form.startAt)
            ?: return Result.failure(IllegalArgumentException("Start date/time must use yyyy-MM-dd HH:mm."))
        val volume = parseDecimal(form.volume)
            ?: return Result.failure(IllegalArgumentException("Batch volume is required."))
        val originalGravity = parseDecimal(form.originalGravity)
            ?: return Result.failure(IllegalArgumentException("Original gravity is required."))
        val targetFinalGravity = parseDecimal(form.targetFinalGravity)
        if (form.volumeUnit.trim().isBlank()) {
            return Result.failure(IllegalArgumentException("Volume unit is required."))
        }
        if (form.tosnaEnabled) {
            if (parseDecimal(form.tosnaTotalAmount) == null) {
                return Result.failure(IllegalArgumentException("TOSNA total nutrient amount is required."))
            }
            if (form.tosnaUnit.trim().isBlank()) {
                return Result.failure(IllegalArgumentException("TOSNA unit is required."))
            }
        }

        val recipe = form.recipeItems
            .mapIndexedNotNull { index, item ->
                val itemName = item.name.trim()
                if (itemName.isBlank()) return@mapIndexedNotNull null
                MeadRecipeItemCreateRequest(
                    name = itemName,
                    amount = parseDecimal(item.amount),
                    unit = item.unit.trim().takeIf { it.isNotBlank() },
                    notes = item.notes.trim().takeIf { it.isNotBlank() },
                    displayOrder = item.displayOrder ?: index + 1
                )
            }

        val isoStartAt = startAt.toOffsetDateTime().toString()
        val batchRequest = MeadBatchCreateRequest(
            name = cleanName,
            startAt = isoStartAt,
            stage = form.stage,
            volume = volume,
            volumeUnit = form.volumeUnit.trim(),
            originalGravity = originalGravity,
            targetFinalGravity = targetFinalGravity,
            notes = form.notes.trim().takeIf { it.isNotBlank() },
            recipeNotes = form.recipeNotes.trim().takeIf { it.isNotBlank() },
            tosnaEnabled = form.tosnaEnabled,
            tosnaNutrientName = form.tosnaNutrientName.trim().takeIf { it.isNotBlank() },
            tosnaTotalAmount = if (form.tosnaEnabled) parseDecimal(form.tosnaTotalAmount) else null,
            tosnaUnit = if (form.tosnaEnabled) form.tosnaUnit.trim() else null
        )
        val updateRequest = MeadBatchUpdateRequest(
            name = batchRequest.name,
            startAt = batchRequest.startAt,
            stage = batchRequest.stage,
            volume = batchRequest.volume,
            volumeUnit = batchRequest.volumeUnit,
            originalGravity = batchRequest.originalGravity,
            targetFinalGravity = batchRequest.targetFinalGravity,
            notes = batchRequest.notes,
            recipeNotes = batchRequest.recipeNotes,
            tosnaEnabled = batchRequest.tosnaEnabled,
            tosnaNutrientName = batchRequest.tosnaNutrientName,
            tosnaTotalAmount = batchRequest.tosnaTotalAmount,
            tosnaUnit = batchRequest.tosnaUnit
        )
        return Result.success(
            MeadValidatedBatchForm(
                batchRequest = batchRequest,
                updateRequest = updateRequest,
                recipeItems = recipe,
                initialDoseAlreadyAdded = form.initialDoseAlreadyAdded
            )
        )
    }

    fun initialDoseEventRequest(batch: MeadBatch): MeadEventCreateRequest {
        val summary = batch.tosnaSummary
        val nutrientName = summary?.nutrientName ?: batch.tosnaNutrientName ?: "nutrients"
        val amount = summary?.perDoseAmount ?: batch.tosnaTotalAmount?.divide(BigDecimal("4"))
        val unit = summary?.unit ?: batch.tosnaUnit
        val amountText = listOfNotNull(formatDecimal(amount).takeIf { it.isNotBlank() }, unit)
            .joinToString(" ")
        val notes = listOf("Dose 1 of 4", amountText, nutrientName)
            .filter { it.isNotBlank() }
            .joinToString(" - ")
        return MeadEventCreateRequest(
            eventAt = batch.startAt,
            eventType = MeadEventTypes.NutrientAddition,
            notes = notes
        )
    }

    fun parseDecimal(text: String): BigDecimal? {
        return text.trim().takeIf { it.isNotBlank() }?.let {
            runCatching { BigDecimal(it) }.getOrNull()
        }
    }

    fun formatDecimal(value: BigDecimal?): String {
        if (value == null) return ""
        return value.stripTrailingZeros().toPlainString()
    }

    fun formatGravity(value: BigDecimal?): String {
        if (value == null) return ""
        return value.setScale(3, RoundingMode.HALF_UP).toPlainString()
    }

    fun formatAbv(value: BigDecimal?): String {
        if (value == null) return ""
        return "${value.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()}%"
    }

    fun stageLabel(stage: String?): String {
        return enumLabel(stage, fallback = "Unknown")
    }

    fun taskTypeLabel(taskType: String?): String {
        return when (taskType) {
            MeadTaskTypes.CheckGravity -> "Check gravity"
            MeadTaskTypes.AddNutrients -> "Add nutrients"
            MeadTaskTypes.ConsiderRacking -> "Evaluate for racking"
            MeadTaskTypes.CheckClarityTaste -> "Check clarity or taste"
            MeadTaskTypes.ConsiderBottling -> "Consider bottling"
            MeadTaskTypes.Custom -> "Custom reminder"
            else -> enumLabel(taskType, fallback = "Task")
        }
    }

    fun eventTypeLabel(eventType: String?): String {
        return when (eventType) {
            MeadEventTypes.GravityReading -> "Gravity reading"
            MeadEventTypes.Note -> "Note"
            MeadEventTypes.Racking -> "Racked"
            MeadEventTypes.NutrientAddition -> "Nutrient addition"
            MeadEventTypes.StageChange -> "Stage change"
            MeadEventTypes.Other -> "Other"
            else -> enumLabel(eventType, fallback = "Event")
        }
    }

    fun batchAgeLabel(startAt: String, now: Instant = Instant.now()): String {
        val started = parseInstant(startAt) ?: return formatShortDate(startAt)
        val days = Duration.between(started, now).toDays().coerceAtLeast(0)
        return "Day ${days + 1}"
    }

    fun taskPriority(task: MeadTask?, now: LocalDate = LocalDate.now()): MeadTaskPriority? {
        if (task == null) return null
        if (task.status == MeadTaskStatuses.Completed) return MeadTaskPriority.Completed
        if (task.status == MeadTaskStatuses.Cancelled) return MeadTaskPriority.Cancelled
        val due = parseLocalDate(task.dueAt) ?: return MeadTaskPriority.Future
        return when {
            due.isBefore(now) -> MeadTaskPriority.Overdue
            due == now -> MeadTaskPriority.DueToday
            else -> MeadTaskPriority.Future
        }
    }

    fun taskDueLabel(task: MeadTask): String {
        val date = formatShortDateTime(task.dueAt)
        return when (taskPriority(task)) {
            MeadTaskPriority.Overdue -> "Overdue - $date"
            MeadTaskPriority.DueToday -> "Due today - $date"
            MeadTaskPriority.Completed -> task.completedAt?.let { "Completed ${formatShortDateTime(it)}" } ?: "Completed"
            MeadTaskPriority.Cancelled -> "Cancelled"
            else -> "Due $date"
        }
    }

    fun formatShortDate(value: String): String {
        return parseZoned(value)?.format(shortDateFormatter) ?: value
    }

    fun formatShortDateTime(value: String): String {
        return parseZoned(value)?.format(shortDateTimeFormatter) ?: value
    }

    fun formatInputDateTime(value: String): String {
        return parseZoned(value)?.format(inputDateTimeFormatter) ?: value
    }

    fun parseInputDateTime(value: String): ZonedDateTime? {
        return runCatching {
            LocalDateTime.parse(value.trim(), inputDateTimeFormatter).atZone(ZoneId.systemDefault())
        }.getOrNull()
    }

    fun parseInstant(value: String): Instant? {
        return parseZoned(value)?.toInstant()
    }

    fun parseLocalDate(value: String): LocalDate? {
        return parseZoned(value)?.toLocalDate()
    }

    fun tosnaDoseLabel(dose: MeadTosnaDose): String {
        val timing = if (dose.initial) "at pitch/start" else formatShortDateTime(dose.dueAt)
        return "Dose ${dose.doseNumber} - $timing"
    }

    fun tosnaSummaryLine(summary: MeadTosnaSummary): String {
        val nutrient = summary.nutrientName ?: "nutrients"
        val total = listOfNotNull(formatDecimal(summary.totalAmount).takeIf { it.isNotBlank() }, summary.unit)
            .joinToString(" ")
        val perDose = listOfNotNull(formatDecimal(summary.perDoseAmount).takeIf { it.isNotBlank() }, summary.unit)
            .joinToString(" ")
        return "Total $nutrient: $total. Each addition: $perDose."
    }

    private fun parseZoned(value: String): ZonedDateTime? {
        return runCatching { ZonedDateTime.parse(value) }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.systemDefault()) }.getOrNull()
            ?: runCatching { Instant.parse(value).atZone(ZoneId.systemDefault()) }.getOrNull()
            ?: runCatching { LocalDateTime.parse(value).atZone(ZoneId.systemDefault()) }.getOrNull()
    }

    private fun enumLabel(value: String?, fallback: String): String {
        if (value.isNullOrBlank()) return fallback
        return value.split("_").joinToString(" ") { segment ->
            segment.replaceFirstChar {
                if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
            }
        }
    }
}

class MeadMutationGate {
    private val inFlight = mutableSetOf<String>()

    fun tryStart(key: String): Boolean = inFlight.add(key)

    fun finish(key: String) {
        inFlight.remove(key)
    }

    fun isRunning(key: String): Boolean = key in inFlight
}

object MeadMutationKeys {
    const val CreateBatch = "batch:create"
    fun updateBatch(batchId: String): String = "batch:update:$batchId"
    fun recipe(batchId: String): String = "recipe:$batchId"
    fun gravity(batchId: String): String = "gravity:$batchId"
    fun event(batchId: String): String = "event:$batchId"
    fun task(taskId: String, action: String): String = "task:$action:$taskId"
    fun createTask(batchId: String): String = "task:create:$batchId"
}
