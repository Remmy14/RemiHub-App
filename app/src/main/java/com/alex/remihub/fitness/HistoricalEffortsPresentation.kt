package com.alex.remihub.fitness

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class HistoricalEffortsLimit(val label: String, val queryValue: String) {
    Five("5", "5"),
    Ten("10", "10"),
    All("All", "all")
}

data class HistoricalEffortsUiState(
    val referenceScheduledWorkoutId: String,
    val referenceWorkoutName: String = "",
    val limit: HistoricalEffortsLimit = HistoricalEffortsLimit.Five,
    val data: HistoricalEffortsData? = null,
    val selectedMetricKey: String? = null,
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)

data class HistoricalSummaryItem(
    val label: String,
    val value: String
)

data class HistoricalChartPoint(
    val effortIndex: Int,
    val dateLabel: String,
    val value: BigDecimal?
)

data class HistoricalChartSegment(
    val points: List<HistoricalChartPoint>
)

data class HistoricalChartData(
    val points: List<HistoricalChartPoint>,
    val segments: List<HistoricalChartSegment>
)

data class HistoricalEffortListItem(
    val scheduledWorkoutId: String,
    val dateLabel: String,
    val primaryValue: String,
    val secondaryMetrics: List<String>
)

object HistoricalEffortsPresentation {
    private val monthDayFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)

    fun limits(): List<HistoricalEffortsLimit> = HistoricalEffortsLimit.values().toList()

    fun effortCountLabel(totalEfforts: Int): String {
        return "$totalEfforts ${if (totalEfforts == 1) "effort" else "efforts"}"
    }

    fun canOpenHistoricalEffortsFromRunning(workout: FitnessScheduledWorkout): Boolean {
        return (
            workout.type == FitnessWorkoutTypes.Running ||
                workout.type == FitnessWorkoutTypes.Cycling
            ) &&
            workout.status == FitnessScheduledWorkoutStatuses.Completed
    }

    fun selectedMetricFor(
        data: HistoricalEffortsData,
        currentSelectedKey: String?
    ): HistoricalMetricDefinition? {
        if (currentSelectedKey != null) {
            data.metrics.firstOrNull { it.key == currentSelectedKey }?.let { return it }
        }
        return data.metrics.firstOrNull { metric ->
            data.efforts.any { effort -> effort.values[metric.key] != null }
        } ?: data.metrics.firstOrNull()
    }

    fun summaries(
        data: HistoricalEffortsData,
        metric: HistoricalMetricDefinition
    ): List<HistoricalSummaryItem> {
        val chronological = chronologicalEfforts(data.efforts)
        val nonNullValues = chronological.mapNotNull { it.values[metric.key] }
        val latest = nonNullValues.lastOrNull()
        val earliest = nonNullValues.firstOrNull()
        val items = mutableListOf<HistoricalSummaryItem>()
        items += HistoricalSummaryItem("Latest", latest?.let { formatMetricValue(it, metric.format) } ?: "-")
        items += HistoricalSummaryItem(
            "Change",
            if (latest != null && earliest != null && nonNullValues.size >= 2) {
                formatMetricChange(latest - earliest, metric.format)
            } else {
                "-"
            }
        )
        metric.lowerIsBetter?.let { lowerIsBetter ->
            val best = if (lowerIsBetter) nonNullValues.minOrNull() else nonNullValues.maxOrNull()
            items += HistoricalSummaryItem("Best", best?.let { formatMetricValue(it, metric.format) } ?: "-")
        }
        return items
    }

    fun chartData(
        effortsNewestFirst: List<HistoricalEffort>,
        metricKey: String
    ): HistoricalChartData {
        val points = chronologicalEfforts(effortsNewestFirst).mapIndexed { index, effort ->
            HistoricalChartPoint(
                effortIndex = index,
                dateLabel = formatDate(effort.scheduledDate),
                value = effort.values[metricKey]
            )
        }
        val segments = mutableListOf<HistoricalChartSegment>()
        var current = mutableListOf<HistoricalChartPoint>()
        points.forEach { point ->
            if (point.value == null) {
                if (current.isNotEmpty()) {
                    segments += HistoricalChartSegment(current)
                    current = mutableListOf()
                }
            } else {
                current += point
            }
        }
        if (current.isNotEmpty()) {
            segments += HistoricalChartSegment(current)
        }
        return HistoricalChartData(points = points, segments = segments)
    }

    fun effortListItems(
        effortsNewestFirst: List<HistoricalEffort>,
        metrics: List<HistoricalMetricDefinition>,
        selectedMetric: HistoricalMetricDefinition,
        secondaryLimit: Int = 2
    ): List<HistoricalEffortListItem> {
        return effortsNewestFirst.map { effort ->
            val primary = effort.values[selectedMetric.key]
                ?.let { formatMetricValue(it, selectedMetric.format) }
                ?: "-"
            val secondary = metrics
                .asSequence()
                .filter { it.key != selectedMetric.key }
                .mapNotNull { metric ->
                    effort.values[metric.key]?.let { value ->
                        "${metric.label} ${formatMetricValue(value, metric.format)}"
                    }
                }
                .take(secondaryLimit)
                .toList()
            HistoricalEffortListItem(
                scheduledWorkoutId = effort.scheduledWorkoutId,
                dateLabel = formatDate(effort.scheduledDate),
                primaryValue = primary,
                secondaryMetrics = secondary
            )
        }
    }

    fun formatMetricValue(value: BigDecimal, format: String): String {
        return when (format.uppercase(Locale.US)) {
            "PACE_PER_MILE" -> "${formatDurationSeconds(value)} / mi"
            "SECONDS" -> formatDurationSeconds(value)
            "MILES" -> "${formatDecimal(value, 2)} mi"
            "BPM" -> "${formatDecimal(value, 0)} bpm"
            "SPM" -> "${formatDecimal(value, 1)} spm"
            "RPM" -> "${formatDecimal(value, 1)} rpm"
            "WATTS" -> "${formatDecimal(value, 0)} W"
            "METERS" -> "${formatDecimal(value, 2)} m"
            "DECIMAL" -> formatDecimal(value, 1)
            "INTEGER" -> NumberFormat.getIntegerInstance(Locale.US).format(value.setScale(0, RoundingMode.HALF_UP))
            else -> formatDecimal(value, 2)
        }
    }

    fun formatMetricChange(value: BigDecimal, format: String): String {
        val sign = if (value >= BigDecimal.ZERO) "+" else "-"
        return sign + formatMetricValue(value.abs(), format)
    }

    fun formatDate(value: String): String {
        return runCatching { LocalDate.parse(value).format(monthDayFormatter) }
            .getOrDefault(value)
    }

    private fun chronologicalEfforts(effortsNewestFirst: List<HistoricalEffort>): List<HistoricalEffort> {
        return effortsNewestFirst.asReversed()
    }

    private fun formatDecimal(value: BigDecimal, scale: Int): String {
        return value.setScale(scale, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    }

    private fun formatDurationSeconds(value: BigDecimal): String {
        val totalSeconds = value.setScale(0, RoundingMode.HALF_UP).toInt()
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(Locale.US, hours, minutes, seconds)
        } else {
            "%d:%02d".format(Locale.US, minutes, seconds)
        }
    }
}
