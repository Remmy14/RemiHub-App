package com.alex.remihub.fitness

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

private val dayLabelFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d")
private val monthDayLabelFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val metersPerMile = BigDecimal("1609.344")
private val metersPerSecondToMilesPerHour = BigDecimal("2.2369362920544")

enum class FitnessActivityTab(val label: String) {
    Today("Today"),
    Weightlifting("Weightlifting"),
    Running("Running"),
    Weight("Weight")
}

enum class FitnessWeightRange(val label: String) {
    SevenDays("7D"),
    ThirtyDays("30D"),
    ThreeMonths("3M"),
    All("All");

    fun startDate(today: LocalDate): LocalDate? {
        return when (this) {
            SevenDays -> today.minusDays(6)
            ThirtyDays -> today.minusDays(29)
            ThreeMonths -> today.minusMonths(3)
            All -> null
        }
    }
}

data class FitnessScheduledLiftingContext(
    val scheduledWorkoutId: String,
    val scheduledDate: String
)

data class FitnessWeightSummary(
    val latestWeightLabel: String,
    val previousChangeLabel: String?,
    val sevenDayAverageLabel: String?
)

data class FitnessWeightChartPoint(
    val date: LocalDate,
    val dateLabel: String,
    val weight: BigDecimal
)

data class FitnessWeightChartData(
    val points: List<FitnessWeightChartPoint>,
    val minWeight: Float,
    val maxWeight: Float
)

object FitnessPresentation {
    fun activityTabs(): List<FitnessActivityTab> = listOf(
        FitnessActivityTab.Today,
        FitnessActivityTab.Weightlifting,
        FitnessActivityTab.Running,
        FitnessActivityTab.Weight
    )

    fun previousDay(date: LocalDate): LocalDate = date.minusDays(1)

    fun nextDay(date: LocalDate): LocalDate = date.plusDays(1)

    fun dateLabel(date: LocalDate): String = date.format(dayLabelFormatter)

    fun weekStart(date: LocalDate): LocalDate = date.minusDays((date.dayOfWeek.value - 1).toLong())

    fun weekEnd(weekStart: LocalDate): LocalDate = weekStart.plusDays(6)

    fun previousWeek(weekStart: LocalDate): LocalDate = weekStart.minusWeeks(1)

    fun nextWeek(weekStart: LocalDate): LocalDate = weekStart.plusWeeks(1)

    fun weekRangeLabel(weekStart: LocalDate): String {
        return "${weekStart.format(monthDayLabelFormatter)} - ${weekEnd(weekStart).format(monthDayLabelFormatter)}"
    }

    fun isTodaySelected(selectedDate: LocalDate, today: LocalDate): Boolean = selectedDate == today

    fun isPlanned(workout: FitnessScheduledWorkout): Boolean {
        return workout.status == FitnessScheduledWorkoutStatuses.Planned
    }

    fun canExecute(workout: FitnessScheduledWorkout): Boolean {
        return isPlanned(workout) &&
            (
                workout.type == FitnessWorkoutTypes.Running ||
                    workout.type == FitnessWorkoutTypes.Lifting ||
                    workout.type == FitnessWorkoutTypes.Cycling
                )
    }

    fun canCompleteWithGarmin(workout: FitnessScheduledWorkout): Boolean {
        return isPlanned(workout) &&
            (workout.type == FitnessWorkoutTypes.Running || workout.type == FitnessWorkoutTypes.Cycling)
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
            FitnessWorkoutTypes.Cycling -> "Cycling"
            else -> type.ifBlank { "Workout" }
        }
    }

    fun runningWorkoutsOnly(workouts: List<FitnessScheduledWorkout>): List<FitnessScheduledWorkout> {
        return workouts.filter { it.type == FitnessWorkoutTypes.Running }
    }

    fun statusLabel(status: String): String {
        return status.lowercase().replaceFirstChar { it.uppercase() }
    }

    fun plannedTargetLabel(workout: FitnessScheduledWorkout): String? {
        return when (workout.type) {
            FitnessWorkoutTypes.Running -> formatDistance(workout.plannedDistanceMiles)?.let { "Planned distance: $it" }
            FitnessWorkoutTypes.Cycling -> formatPlannedDuration(workout.plannedDurationSeconds)?.let { "Planned: $it" }
            else -> null
        }
    }

    fun formatDistance(value: BigDecimal?): String? {
        return value?.stripTrailingZeros()?.toPlainString()?.let { "$it mi" }
    }

    fun formatDisplayDistance(value: BigDecimal?): String? {
        return value?.setScale(2, RoundingMode.HALF_UP)
            ?.stripTrailingZeros()
            ?.toPlainString()
            ?.let { "$it mi" }
    }

    fun formatGarminCandidateDistanceMeters(value: BigDecimal?): String? {
        return value
            ?.divide(metersPerMile, 2, RoundingMode.HALF_UP)
            ?.stripTrailingZeros()
            ?.toPlainString()
            ?.let { "$it mi" }
    }

    fun formatDuration(value: Int?): String? {
        val totalSeconds = value ?: return null
        if (totalSeconds < 0) return null
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(Locale.US, hours, minutes, seconds)
        } else {
            "%d:%02d".format(Locale.US, minutes, seconds)
        }
    }

    fun formatPlannedDuration(value: Int?): String? {
        val totalSeconds = value ?: return null
        if (totalSeconds < 0) return null
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        val parts = mutableListOf<String>()
        if (hours > 0) parts += "$hours hr"
        if (minutes > 0) parts += "$minutes min"
        if (parts.isEmpty()) parts += "$seconds sec"
        return parts.joinToString(" ")
    }

    fun formatAveragePace(durationSeconds: Int?, completedDistanceMiles: BigDecimal?): String? {
        val duration = durationSeconds ?: return null
        val distance = completedDistanceMiles ?: return null
        if (duration < 0 || distance <= BigDecimal.ZERO) return null
        val paceSeconds = BigDecimal(duration)
            .divide(distance, 0, RoundingMode.HALF_UP)
            .toInt()
        return "${formatDuration(paceSeconds)} / mi"
    }

    fun formatAverageSpeedMph(metersPerSecond: BigDecimal?): String? {
        return metersPerSecond
            ?.multiply(metersPerSecondToMilesPerHour)
            ?.setScale(1, RoundingMode.HALF_UP)
            ?.stripTrailingZeros()
            ?.toPlainString()
            ?.let { "$it mph" }
    }

    fun formatDecimal(value: BigDecimal?, scale: Int = 1): String? {
        return value
            ?.setScale(scale, RoundingMode.HALF_UP)
            ?.stripTrailingZeros()
            ?.toPlainString()
    }

    fun formatWholeNumber(value: BigDecimal?, suffix: String): String? {
        return value
            ?.setScale(0, RoundingMode.HALF_UP)
            ?.toPlainString()
            ?.let { "$it $suffix" }
    }

    fun formatDecimalWithSuffix(value: BigDecimal?, suffix: String, scale: Int = 1): String? {
        return formatDecimal(value, scale)?.let { "$it $suffix" }
    }

    fun parseWeight(value: String): BigDecimal? {
        val trimmed = value.trim()
        if (trimmed.isBlank()) return null
        return runCatching { BigDecimal(trimmed) }
            .getOrNull()
            ?.takeIf { it > BigDecimal.ZERO && it <= BigDecimal("1000") }
    }

    fun validateWeightEntry(value: String): String? {
        val trimmed = value.trim()
        if (trimmed.isBlank()) return "Enter a weight."
        val parsed = runCatching { BigDecimal(trimmed) }.getOrNull()
            ?: return "Enter a valid weight."
        if (parsed <= BigDecimal.ZERO) return "Weight must be greater than zero."
        if (parsed > BigDecimal("1000")) return "Weight is outside the supported range."
        return null
    }

    fun formatWeight(value: BigDecimal?): String? {
        return formatDecimal(value, 1)?.let { "$it lb" }
    }

    fun weightInputValue(value: BigDecimal?): String {
        return value?.setScale(1, RoundingMode.HALF_UP)?.stripTrailingZeros()?.toPlainString().orEmpty()
    }

    fun weightHistoryDescending(measurements: List<FitnessWeightMeasurement>): List<FitnessWeightMeasurement> {
        return measurements.sortedWith(
            compareByDescending<FitnessWeightMeasurement> { LocalDate.parse(it.date) }
                .thenByDescending { it.updatedAt.orEmpty() }
                .thenByDescending { it.id }
        )
    }

    fun todayWeight(measurements: List<FitnessWeightMeasurement>, today: LocalDate): FitnessWeightMeasurement? {
        return measurements.lastOrNull { it.date == today.toString() }
    }

    fun weightSummary(
        latest: FitnessWeightMeasurement?,
        measurements: List<FitnessWeightMeasurement>,
        today: LocalDate
    ): FitnessWeightSummary? {
        val latestMeasurement = latest ?: weightHistoryDescending(measurements).firstOrNull() ?: return null
        val chronological = measurements.sortedBy { LocalDate.parse(it.date) }
        val previous = chronological
            .filter { it.date != latestMeasurement.date || it.id != latestMeasurement.id }
            .lastOrNull { LocalDate.parse(it.date) <= LocalDate.parse(latestMeasurement.date) }
            ?: chronological.dropLast(1).lastOrNull()
        val change = previous?.let { latestMeasurement.weight.subtract(it.weight) }
        val changeLabel = change?.takeIf { it.compareTo(BigDecimal.ZERO) != 0 }?.let { delta ->
            val direction = if (delta < BigDecimal.ZERO) "Down" else "Up"
            "$direction ${formatWeight(delta.abs())} since last entry"
        } ?: previous?.let { "No change since last entry" }

        val sevenDayStart = today.minusDays(6)
        val sevenDayWeights = measurements
            .filter {
                val date = LocalDate.parse(it.date)
                !date.isBefore(sevenDayStart) && !date.isAfter(today)
            }
            .map { it.weight }
        val averageLabel = if (sevenDayWeights.isNotEmpty()) {
            val average = sevenDayWeights.fold(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal(sevenDayWeights.size), 1, RoundingMode.HALF_UP)
            "7-day avg: ${formatWeight(average)}"
        } else {
            null
        }

        return FitnessWeightSummary(
            latestWeightLabel = formatWeight(latestMeasurement.weight) ?: "",
            previousChangeLabel = changeLabel,
            sevenDayAverageLabel = averageLabel
        )
    }

    fun weightChartData(measurements: List<FitnessWeightMeasurement>): FitnessWeightChartData {
        val points = measurements
            .sortedBy { LocalDate.parse(it.date) }
            .map {
                val date = LocalDate.parse(it.date)
                FitnessWeightChartPoint(
                    date = date,
                    dateLabel = date.format(monthDayLabelFormatter),
                    weight = it.weight
                )
            }
        if (points.isEmpty()) {
            return FitnessWeightChartData(emptyList(), 0f, 1f)
        }
        val weights = points.map { it.weight.toFloat() }
        val observedMin = weights.minOrNull() ?: 0f
        val observedMax = weights.maxOrNull() ?: observedMin
        val spread = max(observedMax - observedMin, 2f)
        val padding = max(spread * 0.15f, 1f)
        return FitnessWeightChartData(
            points = points,
            minWeight = floor((observedMin - padding).toDouble()).toFloat(),
            maxWeight = ceil((observedMax + padding).toDouble()).toFloat()
        )
    }

    fun rangeFilteredMeasurements(
        measurements: List<FitnessWeightMeasurement>,
        range: FitnessWeightRange,
        today: LocalDate
    ): List<FitnessWeightMeasurement> {
        val start = range.startDate(today) ?: return measurements
        return measurements.filter {
            val date = LocalDate.parse(it.date)
            !date.isBefore(start) && !date.isAfter(today)
        }
    }

    fun weightHistoryStartDate(range: FitnessWeightRange, today: LocalDate): String? {
        return range.startDate(today)?.toString()
    }

    fun formatWeightDate(date: String): String {
        return LocalDate.parse(date).format(monthDayLabelFormatter)
    }

    fun formatReminderTime(value: String): String {
        val time = runCatching { LocalTime.parse(value) }.getOrNull() ?: return value
        val hour = time.hour
        val minute = time.minute
        val suffix = if (hour < 12) "AM" else "PM"
        val displayHour = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        return "%d:%02d %s".format(Locale.US, displayHour, minute, suffix)
    }

    fun parseReminderTime(value: String): LocalTime? {
        return try {
            LocalTime.parse(value)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun deviceTimezoneId(): String {
        return ZoneId.systemDefault().id
    }

    fun chartXFraction(point: FitnessWeightChartPoint, points: List<FitnessWeightChartPoint>): Float {
        if (points.size <= 1) return 0.5f
        val first = points.first().date
        val totalDays = max(ChronoUnit.DAYS.between(first, points.last().date), 1L).toFloat()
        return ChronoUnit.DAYS.between(first, point.date).toFloat() / totalDays
    }

    fun humanizeTrainingEffectLabel(value: String?): String? {
        val normalized = value?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return normalized
            .lowercase(Locale.US)
            .split('_', '-', ' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word -> word.replaceFirstChar { it.uppercaseChar() } }
    }

    fun liftingResultItems(workout: FitnessScheduledWorkout): List<FitnessLiftingResultItem> {
        if (workout.status != FitnessScheduledWorkoutStatuses.Completed ||
            workout.type != FitnessWorkoutTypes.Lifting
        ) {
            return emptyList()
        }
        return workout.liftingResult
            ?.entries
            .orEmpty()
            .mapNotNull(::liftingResultItem)
    }

    fun formatLiftingResultSummary(entry: FitnessLiftingResultEntry): String? {
        val sets = entry.sets?.takeIf { it > 0 }?.let { "$it sets" }
        val reps = entry.reps?.takeIf { it > 0 }?.let { "$it reps" }
        val work = listOfNotNull(sets, reps).joinToString(" x ").takeIf { it.isNotBlank() }
        val weight = formatDecimal(entry.weight, 2)
            ?.let { value ->
                entry.weightUnit
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { unit -> "$value $unit" }
                    ?: value
            }

        return listOfNotNull(
            work,
            weight?.let { "@ $it" }
        ).joinToString(" ")
            .takeIf { it.isNotBlank() }
    }

    private fun liftingResultItem(entry: FitnessLiftingResultEntry): FitnessLiftingResultItem? {
        val summary = formatLiftingResultSummary(entry) ?: return null
        return FitnessLiftingResultItem(
            exerciseName = entry.exerciseName?.takeIf { it.isNotBlank() } ?: "Exercise",
            summary = summary,
            notes = entry.notes?.takeIf { it.isNotBlank() }
        )
    }

    fun runningDetailSections(workout: FitnessScheduledWorkout): List<FitnessRunDetailSection> {
        val result = workout.runningResult ?: return emptyList()
        val sections = mutableListOf<FitnessRunDetailSection>()

        val performance = listOfNotNull(
            formatDisplayDistance(result.completedDistanceMiles)?.let { FitnessRunDetailMetric("Distance", it) },
            formatDuration(result.durationSeconds)?.let { FitnessRunDetailMetric("Duration", it) },
            formatAveragePace(result.durationSeconds, result.completedDistanceMiles)?.let {
                FitnessRunDetailMetric("Average pace", it)
            },
            formatAverageSpeedMph(result.averageSpeedMetersPerSecond)?.let {
                FitnessRunDetailMetric("Average speed", it)
            }
        )
        if (performance.isNotEmpty()) sections += FitnessRunDetailSection("Performance", performance)

        val hrZones = listOfNotNull(
            formatDuration(result.hrZone1Seconds)?.let { FitnessRunDetailMetric("Zone 1", it) },
            formatDuration(result.hrZone2Seconds)?.let { FitnessRunDetailMetric("Zone 2", it) },
            formatDuration(result.hrZone3Seconds)?.let { FitnessRunDetailMetric("Zone 3", it) },
            formatDuration(result.hrZone4Seconds)?.let { FitnessRunDetailMetric("Zone 4", it) },
            formatDuration(result.hrZone5Seconds)?.let { FitnessRunDetailMetric("Zone 5", it) }
        )
        val cardiovascular = listOfNotNull(
            formatWholeNumber(result.averageHr, "bpm")?.let { FitnessRunDetailMetric("Average HR", it) },
            formatWholeNumber(result.maxHr, "bpm")?.let { FitnessRunDetailMetric("Max HR", it) },
            formatDecimal(result.trainingLoad)?.let { FitnessRunDetailMetric("Training load", it) },
            formatDecimal(result.aerobicTrainingEffect)?.let { FitnessRunDetailMetric("Aerobic effect", it) }
        ) + hrZones
        if (cardiovascular.isNotEmpty()) {
            sections += FitnessRunDetailSection("Cardiovascular effort", cardiovascular)
        }

        val efficiency = listOfNotNull(
            formatWholeNumber(result.averageCadenceSpm, "spm")?.let { FitnessRunDetailMetric("Average cadence", it) },
            formatWholeNumber(result.averagePowerWatts, "W")?.let { FitnessRunDetailMetric("Average power", it) },
            formatDecimalWithSuffix(result.averageStrideLengthMeters, "m", 2)?.let {
                FitnessRunDetailMetric("Stride length", it)
            },
            formatDecimalWithSuffix(result.elevationGainMeters, "m", 0)?.let {
                FitnessRunDetailMetric("Elevation gain", it)
            }
        )
        if (efficiency.isNotEmpty()) sections += FitnessRunDetailSection("Running efficiency", efficiency)

        val secondary = listOfNotNull(
            formatDecimal(result.calories, 0)?.let { FitnessRunDetailMetric("Calories", it) },
            result.steps?.let { FitnessRunDetailMetric("Steps", it.toString()) },
            formatDecimal(result.vo2Max, 1)?.let { FitnessRunDetailMetric("VO2 max", it) },
            formatDecimal(result.anaerobicTrainingEffect)?.let {
                FitnessRunDetailMetric("Anaerobic effect", it)
            },
            humanizeTrainingEffectLabel(result.trainingEffectLabel)?.let {
                FitnessRunDetailMetric("Training effect", it)
            },
            formatDecimalWithSuffix(result.elevationLossMeters, "m", 0)?.let {
                FitnessRunDetailMetric("Elevation loss", it)
            },
            formatDuration(result.movingDurationSeconds)?.let { FitnessRunDetailMetric("Moving duration", it) }
        )
        if (secondary.isNotEmpty()) sections += FitnessRunDetailSection("Secondary details", secondary)

        return sections
    }

    fun cyclingDetailSections(workout: FitnessScheduledWorkout): List<FitnessRunDetailSection> {
        val result = workout.cyclingResult ?: return emptyList()
        val sections = mutableListOf<FitnessRunDetailSection>()

        val performance = listOfNotNull(
            formatPlannedDuration(result.plannedDurationSeconds)?.let { FitnessRunDetailMetric("Planned duration", it) },
            formatDuration(result.durationSeconds)?.let { FitnessRunDetailMetric("Duration", it) },
            formatDuration(result.movingDurationSeconds)?.let { FitnessRunDetailMetric("Moving duration", it) },
            formatDisplayDistance(result.completedDistanceMiles)?.let { FitnessRunDetailMetric("Distance", it) },
            formatDecimal(result.calories, 0)?.let { FitnessRunDetailMetric("Calories", it) }
        )
        if (performance.isNotEmpty()) sections += FitnessRunDetailSection("Performance", performance)

        val powerAndCadence = listOfNotNull(
            formatWholeNumber(result.averagePowerWatts, "W")?.let { FitnessRunDetailMetric("Average power", it) },
            formatWholeNumber(result.maxPowerWatts, "W")?.let { FitnessRunDetailMetric("Max power", it) },
            formatWholeNumber(result.normalizedPowerWatts, "W")?.let { FitnessRunDetailMetric("Normalized power", it) },
            formatWholeNumber(result.averageCadenceRpm, "rpm")?.let { FitnessRunDetailMetric("Average cadence", it) },
            formatWholeNumber(result.maxCadenceRpm, "rpm")?.let { FitnessRunDetailMetric("Max cadence", it) }
        )
        if (powerAndCadence.isNotEmpty()) sections += FitnessRunDetailSection("Power and cadence", powerAndCadence)

        val hrZones = listOfNotNull(
            formatDuration(result.hrZone1Seconds)?.let { FitnessRunDetailMetric("Zone 1", it) },
            formatDuration(result.hrZone2Seconds)?.let { FitnessRunDetailMetric("Zone 2", it) },
            formatDuration(result.hrZone3Seconds)?.let { FitnessRunDetailMetric("Zone 3", it) },
            formatDuration(result.hrZone4Seconds)?.let { FitnessRunDetailMetric("Zone 4", it) },
            formatDuration(result.hrZone5Seconds)?.let { FitnessRunDetailMetric("Zone 5", it) }
        )
        val effort = listOfNotNull(
            formatWholeNumber(result.averageHr, "bpm")?.let { FitnessRunDetailMetric("Average HR", it) },
            formatWholeNumber(result.maxHr, "bpm")?.let { FitnessRunDetailMetric("Max HR", it) },
            formatDecimal(result.trainingLoad)?.let { FitnessRunDetailMetric("Training load", it) },
            formatDecimal(result.aerobicTrainingEffect)?.let { FitnessRunDetailMetric("Aerobic effect", it) },
            formatDecimal(result.anaerobicTrainingEffect)?.let { FitnessRunDetailMetric("Anaerobic effect", it) },
            humanizeTrainingEffectLabel(result.trainingEffectLabel)?.let { FitnessRunDetailMetric("Training effect", it) }
        ) + hrZones
        if (effort.isNotEmpty()) sections += FitnessRunDetailSection("Cardiovascular effort", effort)

        val resistance = listOfNotNull(
            formatDecimal(result.resistanceMin)?.let { FitnessRunDetailMetric("Min resistance", it) },
            formatDecimal(result.resistanceAvg)?.let { FitnessRunDetailMetric("Average resistance", it) },
            formatDecimal(result.resistanceMax)?.let { FitnessRunDetailMetric("Max resistance", it) }
        )
        if (resistance.isNotEmpty()) sections += FitnessRunDetailSection("Resistance", resistance)

        val source = listOfNotNull(
            result.startTimeLocal?.takeIf { it.isNotBlank() }?.let { FitnessRunDetailMetric("Start time", it) },
            result.externalActivityTypeKey?.takeIf { it.isNotBlank() }?.let { FitnessRunDetailMetric("Activity type", humanizeTrainingEffectLabel(it) ?: it) }
        )
        if (source.isNotEmpty()) sections += FitnessRunDetailSection("Source", source)

        return sections
    }

    fun externalManufacturerLabel(value: String?): String? {
        val normalized = value?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return if (normalized.uppercase(Locale.US) == "PELOTON") {
            "Peloton"
        } else {
            humanizeTrainingEffectLabel(normalized)
        }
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

    fun garminNoMatchMessage(workout: FitnessScheduledWorkout): String {
        return "No Garmin ${garminActivityNoun(workout)} found for this workout."
    }

    fun garminRecoverableErrorMessage(workout: FitnessScheduledWorkout? = null): String {
        val type = workout?.let(::garminActivityNoun) ?: "activity"
        return "Couldn't retrieve this $type from Garmin."
    }

    private fun garminActivityNoun(workout: FitnessScheduledWorkout): String {
        return when (workout.type) {
            FitnessWorkoutTypes.Running -> "run"
            FitnessWorkoutTypes.Cycling -> "cycling activity"
            else -> "activity"
        }
    }
}

data class FitnessRunDetailMetric(
    val label: String,
    val value: String
)

data class FitnessRunDetailSection(
    val title: String,
    val metrics: List<FitnessRunDetailMetric>
)

data class FitnessLiftingResultItem(
    val exerciseName: String,
    val summary: String,
    val notes: String? = null
)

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

    fun garminComplete(scheduledWorkoutId: String): String = "garmin:$scheduledWorkoutId"

    fun garminSelection(scheduledWorkoutId: String): String = "garmin-selection:$scheduledWorkoutId"

    fun skip(scheduledWorkoutId: String): String = "skip:$scheduledWorkoutId"

    fun weightUpsert(date: String): String = "weight:$date"

    const val weightReminder: String = "weight:reminder"
}
