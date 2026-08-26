package com.alex.remihub.fitness

import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val dayLabelFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d")

object FitnessPresentation {
    fun previousDay(date: LocalDate): LocalDate = date.minusDays(1)

    fun nextDay(date: LocalDate): LocalDate = date.plusDays(1)

    fun dateLabel(date: LocalDate): String = date.format(dayLabelFormatter)

    fun isTodaySelected(selectedDate: LocalDate, today: LocalDate): Boolean = selectedDate == today

    fun isPlanned(workout: FitnessScheduledWorkout): Boolean {
        return workout.status == FitnessScheduledWorkoutStatuses.Planned
    }

    fun canExecute(workout: FitnessScheduledWorkout): Boolean {
        return isPlanned(workout) &&
            (workout.type == FitnessWorkoutTypes.Running || workout.type == FitnessWorkoutTypes.Lifting)
    }

    fun canLaunchScheduledLifting(
        workout: FitnessScheduledWorkout,
        selectedDate: LocalDate
    ): Boolean {
        return canExecute(workout) &&
            workout.type == FitnessWorkoutTypes.Lifting &&
            workout.scheduledDate == selectedDate.toString()
    }

    fun canStartMutation(state: FitnessUiState): Boolean {
        return !state.isInitialLoading &&
            !state.isRefreshing &&
            state.mutationInProgress == null
    }

    fun typeLabel(type: String): String {
        return when (type) {
            FitnessWorkoutTypes.Running -> "Running"
            FitnessWorkoutTypes.Lifting -> "Lifting"
            else -> type.ifBlank { "Workout" }
        }
    }

    fun statusLabel(status: String): String {
        return status.lowercase().replaceFirstChar { it.uppercase() }
    }

    fun formatDistance(value: BigDecimal?): String? {
        return value?.stripTrailingZeros()?.toPlainString()?.let { "$it mi" }
    }

    fun parseDistance(text: String): BigDecimal? {
        return text.trim().takeIf { it.isNotBlank() }?.let {
            runCatching { BigDecimal(it) }.getOrNull()
        }
    }

    fun parseDurationSeconds(minutes: String, seconds: String): Int? {
        if (minutes.isBlank() && seconds.isBlank()) return null
        val parsedMinutes = minutes.trim().takeIf { it.isNotBlank() }?.toIntOrNull() ?: 0
        val parsedSeconds = seconds.trim().takeIf { it.isNotBlank() }?.toIntOrNull() ?: 0
        if (parsedMinutes < 0 || parsedSeconds !in 0..59) return null
        val total = (parsedMinutes * 60) + parsedSeconds
        return total.takeIf { it in 0..864000 }
    }

    fun validateRunningCompletion(
        completedDistance: BigDecimal?,
        durationSeconds: Int?,
        notes: String
    ): String? {
        return when {
            completedDistance == null -> "Completed distance is required."
            completedDistance < BigDecimal.ZERO -> "Completed distance cannot be negative."
            completedDistance > BigDecimal("10000") -> "Completed distance is too large."
            durationSeconds == null -> "Duration is required."
            durationSeconds < 0 -> "Duration cannot be negative."
            durationSeconds > 864000 -> "Duration is too long."
            notes.length > 4000 -> "Notes must be 4000 characters or fewer."
            else -> null
        }
    }
}

class FitnessMutationGate {
    private val inFlight = mutableSetOf<String>()

    fun tryStart(key: String): Boolean = inFlight.add(key)

    fun finish(key: String) {
        inFlight.remove(key)
    }

    fun isRunning(key: String): Boolean = key in inFlight
}

object FitnessMutationKeys {
    fun liftingStart(scheduledWorkoutId: String): String = "lifting:$scheduledWorkoutId"

    fun runningComplete(scheduledWorkoutId: String): String = "running:$scheduledWorkoutId"

    fun skip(scheduledWorkoutId: String): String = "skip:$scheduledWorkoutId"
}
