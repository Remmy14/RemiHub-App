package com.alex.remihub.weightlifting

import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val shortDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")

object WeightliftingPresentation {
    fun normalizeWeekStart(date: LocalDate): LocalDate {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }

    fun previousWeek(weekStart: LocalDate): LocalDate = weekStart.minusWeeks(1)

    fun nextWeek(weekStart: LocalDate): LocalDate = weekStart.plusWeeks(1)

    fun weekLabel(weekStart: LocalDate): String {
        val end = weekStart.plusDays(6)
        return "${weekStart.format(shortDateFormatter)} - ${end.format(shortDateFormatter)}"
    }

    fun dayHeader(day: WeightliftingDaySlot): String {
        val date = day.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val dateLabel = date?.format(shortDateFormatter)
        return listOfNotNull(day.label, dateLabel).joinToString("\n")
    }

    fun daySlotLabel(slot: Int, days: List<WeightliftingDaySlot>): String {
        return days.firstOrNull { it.slot == slot }?.label ?: "Slot $slot"
    }

    fun weekdayLabel(value: String?): String {
        return value?.replaceFirstChar { it.uppercase() } ?: "Unassigned"
    }

    fun weekdayOptions(): List<String?> {
        return listOf(
            "monday",
            "tuesday",
            "wednesday",
            "thursday",
            "friday",
            "saturday",
            "sunday",
            null
        )
    }

    fun dateForSlot(weekStart: String, day: WeightliftingDaySlot): String? {
        if (day.date != null) return day.date
        val parsedWeek = runCatching { LocalDate.parse(weekStart) }.getOrNull() ?: return null
        val weekday = day.weekday?.let { weekdayName ->
            DayOfWeek.values().firstOrNull {
                it.getDisplayName(TextStyle.FULL, Locale.US).lowercase(Locale.US) == weekdayName
            }
        }
        return when {
            weekday != null -> parsedWeek.with(TemporalAdjusters.nextOrSame(weekday)).toString()
            day.slot in 1..3 -> parsedWeek.plusDays((day.slot - 1).toLong()).toString()
            else -> null
        }
    }

    fun formatWeight(value: BigDecimal?, unit: String): String {
        if (value == null) return "-"
        return "${formatDecimal(value)} $unit"
    }

    fun formatCell(entry: WeightliftingEntry?, unit: String): String {
        if (entry == null) return "No entry"
        val setsPrefix = entry.sets?.let { "$it x " } ?: ""
        return "$setsPrefix${entry.reps} @ ${formatWeight(entry.weight, unit)}"
    }

    fun formatPrevious(entry: WeightliftingEntry?, unit: String): String {
        if (entry == null) return "No completed workout yet"
        return formatCell(entry, unit)
    }

    fun formatRecommendation(recommendation: WeightliftingRecommendation?, unit: String): String {
        if (recommendation == null) return "No recommendation available"
        val weight = recommendation.weight?.let { " at ${formatWeight(it, unit)}" } ?: ""
        val sets = recommendation.sets?.let { "$it sets x " } ?: ""
        return "${sets}${recommendation.reps} reps$weight"
    }

    fun recommendationLabel(reasonCode: String): String {
        return when (reasonCode) {
            "target_met_increase" -> "Target met. Increase weight next time."
            "target_not_met_repeat" -> "Repeat this weight until the target is met."
            "no_history" -> "No completed workout yet. Start with your planned weight."
            else -> "Use the backend recommendation."
        }
    }

    fun targetResultLabel(
        reps: Int,
        sets: Int?,
        targetReps: Int,
        targetSets: Int?
    ): String {
        val metReps = reps >= targetReps
        val metSets = targetSets == null || (sets ?: 0) >= targetSets
        return if (metReps && metSets) "Target met" else "Target not met"
    }

    fun archiveLabel(active: Boolean): String {
        return if (active) {
            "Archive exercise. History stays available."
        } else {
            "Restore exercise"
        }
    }

    fun buildReorderRequest(exercises: List<WeightliftingExercise>): WeightliftingExerciseReorderRequest {
        return WeightliftingExerciseReorderRequest(
            exercises = exercises.mapIndexed { index, exercise ->
                WeightliftingExerciseOrderItem(exercise.id, index + 1)
            }
        )
    }

    fun hasExactlyThreeDays(grid: WeightliftingWeeklyGrid): Boolean {
        return grid.days.map { it.slot }.sorted() == listOf(1, 2, 3)
    }

    fun cellFor(
        exercise: WeightliftingExercise,
        day: WeightliftingDaySlot
    ): WeightliftingEntry? {
        return exercise.entries[day.slot.toString()]
    }

    fun buildEntryUpsertRequest(
        selection: WeightliftingCellSelection,
        weekStart: String,
        weight: BigDecimal,
        reps: Int,
        sets: Int?,
        notes: String?,
        completed: Boolean,
        fitnessScheduledWorkoutId: String?,
        fitnessScheduledWorkoutDate: String? = null
    ): WeightliftingEntryUpsertRequest {
        val workoutDate = dateForSlot(weekStart, selection.day)
        return WeightliftingEntryUpsertRequest(
            exerciseId = selection.exercise.id,
            weekStart = weekStart,
            workoutDaySlot = selection.day.slot,
            workoutDate = workoutDate,
            weight = weight,
            reps = reps,
            sets = sets,
            notes = notes?.takeIf { it.isNotBlank() },
            completed = completed,
            fitnessScheduledWorkoutId = scheduledLinkageForWorkoutDate(
                fitnessScheduledWorkoutId = fitnessScheduledWorkoutId,
                fitnessScheduledWorkoutDate = fitnessScheduledWorkoutDate,
                workoutDate = workoutDate
            )
        )
    }

    fun scheduledLinkageForWorkoutDate(
        fitnessScheduledWorkoutId: String?,
        fitnessScheduledWorkoutDate: String?,
        workoutDate: String?
    ): String? {
        return fitnessScheduledWorkoutId
            ?.takeIf { it.isNotBlank() && workoutDate == fitnessScheduledWorkoutDate }
    }

    fun isScheduledFitnessContext(fitnessScheduledWorkoutId: String?): Boolean {
        return !fitnessScheduledWorkoutId.isNullOrBlank()
    }

    fun sameExerciseRowsAcrossColumns(grid: WeightliftingWeeklyGrid): Boolean {
        if (!hasExactlyThreeDays(grid)) return false
        return grid.exercises.all { exercise ->
            grid.days.all { day -> exercise.entries.containsKey(day.slot.toString()) }
        }
    }

    fun parseDecimal(text: String): BigDecimal? {
        return text.trim().takeIf { it.isNotBlank() }?.let {
            runCatching { BigDecimal(it) }.getOrNull()
        }
    }

    fun formatDecimal(value: BigDecimal): String {
        return value.stripTrailingZeros().toPlainString()
    }
}

class WeightliftingMutationGate {
    private val inFlight = mutableSetOf<String>()

    fun tryStart(key: String): Boolean = inFlight.add(key)

    fun finish(key: String) {
        inFlight.remove(key)
    }

    fun isRunning(key: String): Boolean = key in inFlight
}

object WeightliftingGridLayout {
    const val ExerciseColumnWidth = 128
    const val DayColumnWidth = 118
    const val ColumnGap = 8

    const val EffectiveExerciseColumnWidth = ExerciseColumnWidth - ColumnGap
}

object WeightliftingExerciseActionsLayout {
    const val ArchiveButtonSize = 48
    const val ArchiveIconSize = 24
}

object WeightliftingMutationKeys {
    fun entrySave(exerciseId: String, slot: Int): String = mutationKey("entry", exerciseId, slot)

    fun entryClear(exerciseId: String, slot: Int): String = mutationKey("clear", exerciseId, slot)

    fun exercise(exerciseId: String): String = mutationKey("exercise", exerciseId, 0)

    fun newExercise(): String = mutationKey("exercise", "new", 0)

    fun reorder(exerciseId: String): String = mutationKey("reorder", exerciseId, 0)

    fun archive(exerciseId: String): String = mutationKey("archive", exerciseId, 0)

    fun restore(exerciseId: String): String = mutationKey("restore", exerciseId, 0)

    const val Settings = "settings"
    const val FitnessComplete = "fitness:complete"

    private fun mutationKey(prefix: String, id: String, slot: Int): String {
        return "$prefix:$id:$slot"
    }
}

fun WeightliftingUiState.isEntrySaveInProgress(selection: WeightliftingCellSelection): Boolean {
    return mutationInProgress == WeightliftingMutationKeys.entrySave(
        selection.exercise.id,
        selection.day.slot
    )
}

fun WeightliftingUiState.isEntryClearInProgress(selection: WeightliftingCellSelection): Boolean {
    return mutationInProgress == WeightliftingMutationKeys.entryClear(
        selection.exercise.id,
        selection.day.slot
    )
}
