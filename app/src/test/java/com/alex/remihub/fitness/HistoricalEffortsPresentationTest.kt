package com.alex.remihub.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class HistoricalEffortsPresentationTest {
    @Test
    fun limitsMapToExactBackendQueryValues() {
        assertEquals("5", HistoricalEffortsLimit.Five.queryValue)
        assertEquals("10", HistoricalEffortsLimit.Ten.queryValue)
        assertEquals("all", HistoricalEffortsLimit.All.queryValue)
    }

    @Test
    fun defaultMetricSelectsFirstMetricWithUsableData() {
        val data = historicalData(
            metrics = listOf(metric("empty"), metric("pace_seconds_per_mile"), metric("average_hr")),
            efforts = listOf(
                effort("new", "2026-08-29", "empty" to null, "pace_seconds_per_mile" to BigDecimal("883.5")),
                effort("old", "2026-08-25", "empty" to null, "pace_seconds_per_mile" to BigDecimal("901.0"))
            )
        )

        assertEquals(
            "pace_seconds_per_mile",
            HistoricalEffortsPresentation.selectedMetricFor(data, null)!!.key
        )
    }

    @Test
    fun selectedMetricSurvivesReloadWhenStillAvailable() {
        val data = historicalData(metrics = listOf(metric("pace_seconds_per_mile"), metric("average_hr")))

        assertEquals(
            "average_hr",
            HistoricalEffortsPresentation.selectedMetricFor(data, "average_hr")!!.key
        )
    }

    @Test
    fun chartDataKeepsChronologicalOrderAndBreaksSegmentsOnNulls() {
        val chart = HistoricalEffortsPresentation.chartData(
            effortsNewestFirst = listOf(
                effort("new", "2026-08-29", "average_hr" to BigDecimal("149")),
                effort("middle", "2026-08-27", "average_hr" to null),
                effort("old", "2026-08-25", "average_hr" to BigDecimal("146"))
            ),
            metricKey = "average_hr"
        )

        assertEquals(listOf("Aug 25", "Aug 27", "Aug 29"), chart.points.map { it.dateLabel })
        assertEquals(listOf(BigDecimal("146"), null, BigDecimal("149")), chart.points.map { it.value })
        assertEquals(2, chart.segments.size)
        assertEquals(listOf("Aug 25"), chart.segments[0].points.map { it.dateLabel })
        assertEquals(listOf("Aug 29"), chart.segments[1].points.map { it.dateLabel })
    }

    @Test
    fun effortListStaysNewestFirstAndUsesBackendMetricOrderForSecondaryValues() {
        val pace = metric("pace_seconds_per_mile", label = "Pace", format = "PACE_PER_MILE")
        val avgHr = metric("average_hr", label = "Avg HR", format = "BPM")
        val maxHr = metric("max_hr", label = "Max HR", format = "BPM")
        val items = HistoricalEffortsPresentation.effortListItems(
            effortsNewestFirst = listOf(
                effort(
                    "new",
                    "2026-08-29",
                    "pace_seconds_per_mile" to BigDecimal("883.5"),
                    "average_hr" to BigDecimal("149"),
                    "max_hr" to BigDecimal("187")
                ),
                effort("old", "2026-08-25", "pace_seconds_per_mile" to BigDecimal("901"))
            ),
            metrics = listOf(pace, avgHr, maxHr),
            selectedMetric = pace
        )

        assertEquals(listOf("new", "old"), items.map { it.scheduledWorkoutId })
        assertEquals("14:44 / mi", items[0].primaryValue)
        assertEquals(listOf("Avg HR 149 bpm", "Max HR 187 bpm"), items[0].secondaryMetrics)
        assertEquals("-", items[1].secondaryMetrics.getOrNull(0) ?: "-")
    }

    @Test
    fun metricFormattingCoversDeployedFormatsAndFallback() {
        assertEquals("14:44 / mi", HistoricalEffortsPresentation.formatMetricValue(BigDecimal("883.5"), "PACE_PER_MILE"))
        assertEquals("25:02", HistoricalEffortsPresentation.formatMetricValue(BigDecimal("1502"), "SECONDS"))
        assertEquals("1:02:15", HistoricalEffortsPresentation.formatMetricValue(BigDecimal("3735"), "SECONDS"))
        assertEquals("1.7 mi", HistoricalEffortsPresentation.formatMetricValue(BigDecimal("1.7007"), "MILES"))
        assertEquals("149 bpm", HistoricalEffortsPresentation.formatMetricValue(BigDecimal("149"), "BPM"))
        assertEquals("120.3 spm", HistoricalEffortsPresentation.formatMetricValue(BigDecimal("120.328"), "SPM"))
        assertEquals("82.3 rpm", HistoricalEffortsPresentation.formatMetricValue(BigDecimal("82.328"), "RPM"))
        assertEquals("231 W", HistoricalEffortsPresentation.formatMetricValue(BigDecimal("231"), "WATTS"))
        assertEquals("0.88 m", HistoricalEffortsPresentation.formatMetricValue(BigDecimal("0.8809"), "METERS"))
        assertEquals("3.6", HistoricalEffortsPresentation.formatMetricValue(BigDecimal("3.5999999"), "DECIMAL"))
        assertEquals("3,006", HistoricalEffortsPresentation.formatMetricValue(BigDecimal("3006"), "INTEGER"))
        assertEquals("42.12", HistoricalEffortsPresentation.formatMetricValue(BigDecimal("42.1234"), "FUTURE_FORMAT"))
    }

    @Test
    fun summariesCalculateLatestChangeAndBestSemantics() {
        val pace = metric("pace_seconds_per_mile", label = "Pace", format = "PACE_PER_MILE", lowerIsBetter = true)
        val data = historicalData(
            metrics = listOf(pace),
            efforts = listOf(
                effort("new", "2026-08-29", "pace_seconds_per_mile" to BigDecimal("883")),
                effort("old", "2026-08-25", "pace_seconds_per_mile" to BigDecimal("901"))
            )
        )

        val summaries = HistoricalEffortsPresentation.summaries(data, pace)

        assertEquals("Latest", summaries[0].label)
        assertEquals("14:43 / mi", summaries[0].value)
        assertEquals("Change", summaries[1].label)
        assertEquals("-0:18 / mi", summaries[1].value)
        assertEquals("Best", summaries[2].label)
        assertEquals("14:43 / mi", summaries[2].value)
    }

    @Test
    fun bestUsesMaximumWhenHigherIsBetterAndNoBestWhenNeutral() {
        val power = metric("average_power_watts", label = "Power", format = "WATTS", lowerIsBetter = false)
        val heartRate = metric("average_hr", label = "Avg HR", format = "BPM", lowerIsBetter = null)
        val data = historicalData(
            efforts = listOf(
                effort("new", "2026-08-29", "average_power_watts" to BigDecimal("231"), "average_hr" to BigDecimal("149")),
                effort("old", "2026-08-25", "average_power_watts" to BigDecimal("220"), "average_hr" to BigDecimal("146"))
            )
        )

        val powerSummaries = HistoricalEffortsPresentation.summaries(data, power)
        val heartRateSummaries = HistoricalEffortsPresentation.summaries(data, heartRate)

        assertEquals("Best", powerSummaries[2].label)
        assertEquals("231 W", powerSummaries[2].value)
        assertEquals(2, heartRateSummaries.size)
        assertFalse(heartRateSummaries.any { it.label == "Best" })
    }

    @Test
    fun totalEffortsRemainsDistinctFromReturnedRows() {
        val data = historicalData(totalEfforts = 17, efforts = listOf(effort("new", "2026-08-29")))

        assertEquals(17, data.totalEfforts)
        assertEquals(1, data.efforts.size)
        assertEquals("17 efforts", HistoricalEffortsPresentation.effortCountLabel(data.totalEfforts))
    }

    @Test
    fun runningAndCyclingCompletedAreSupportedHistoricalEntryPoints() {
        val completedRun = workout(FitnessWorkoutTypes.Running, FitnessScheduledWorkoutStatuses.Completed)
        val completedRide = workout(FitnessWorkoutTypes.Cycling, FitnessScheduledWorkoutStatuses.Completed)
        val plannedRun = workout(FitnessWorkoutTypes.Running, FitnessScheduledWorkoutStatuses.Planned)
        val plannedRide = workout(FitnessWorkoutTypes.Cycling, FitnessScheduledWorkoutStatuses.Planned)
        val completedLift = workout(FitnessWorkoutTypes.Lifting, FitnessScheduledWorkoutStatuses.Completed)

        assertTrue(HistoricalEffortsPresentation.canOpenHistoricalEffortsFromRunning(completedRun))
        assertTrue(HistoricalEffortsPresentation.canOpenHistoricalEffortsFromRunning(completedRide))
        assertFalse(HistoricalEffortsPresentation.canOpenHistoricalEffortsFromRunning(plannedRun))
        assertFalse(HistoricalEffortsPresentation.canOpenHistoricalEffortsFromRunning(plannedRide))
        assertFalse(HistoricalEffortsPresentation.canOpenHistoricalEffortsFromRunning(completedLift))
    }

    @Test
    fun cyclingHistoricalEffortsUseBackendMetricDefinitions() {
        val duration = metric("duration_seconds", label = "Duration", format = "SECONDS", lowerIsBetter = true)
        val power = metric("average_power_watts", label = "Avg Power", format = "WATTS")
        val cadence = metric("average_cadence_rpm", label = "Avg Cadence", format = "RPM")
        val resistance = metric("resistance_avg", label = "Avg Resistance", format = "DECIMAL")
        val items = HistoricalEffortsPresentation.effortListItems(
            effortsNewestFirst = listOf(
                effort(
                    "ride-new",
                    "2026-09-02",
                    "duration_seconds" to BigDecimal("1212"),
                    "average_power_watts" to BigDecimal("125"),
                    "average_cadence_rpm" to BigDecimal("82.3"),
                    "resistance_avg" to BigDecimal("39.49")
                )
            ),
            metrics = listOf(duration, power, cadence, resistance),
            selectedMetric = duration
        )

        assertEquals("20:12", items.single().primaryValue)
        assertEquals(listOf("Avg Power 125 W", "Avg Cadence 82.3 rpm"), items.single().secondaryMetrics)
    }

    @Test
    fun staleHistoricalResponsesCannotInstallAfterCloseOrReferenceChange() {
        val loading = FitnessUiState().withHistoricalEffortsLoading("run-a", HistoricalEffortsLimit.Five, initial = true)
        val closed = loading.copy(historicalEfforts = null)
        val changedReference = loading.withHistoricalEffortsLoading("run-b", HistoricalEffortsLimit.Five, initial = true)
        val data = historicalData()

        assertNull(
            closed.withHistoricalEffortsLoadSuccessIfCurrent(
                referenceScheduledWorkoutId = "run-a",
                limit = HistoricalEffortsLimit.Five,
                data = data,
                responseGeneration = 1,
                currentGeneration = 2
            ).historicalEfforts
        )
        assertEquals(
            "run-b",
            changedReference.withHistoricalEffortsLoadSuccessIfCurrent(
                referenceScheduledWorkoutId = "run-a",
                limit = HistoricalEffortsLimit.Five,
                data = data,
                responseGeneration = 1,
                currentGeneration = 1
            ).historicalEfforts!!.referenceScheduledWorkoutId
        )
    }

    private fun historicalData(
        totalEfforts: Int = 3,
        metrics: List<HistoricalMetricDefinition> = listOf(metric("pace_seconds_per_mile")),
        efforts: List<HistoricalEffort> = emptyList()
    ): HistoricalEffortsData {
        return HistoricalEffortsData(
            workout = HistoricalWorkoutSummary(
                workoutTemplateId = "template",
                workoutType = FitnessWorkoutTypes.Running,
                workoutName = "C25K W3",
                plannedDistanceMiles = BigDecimal("2.0")
            ),
            totalEfforts = totalEfforts,
            metrics = metrics,
            efforts = efforts
        )
    }

    private fun metric(
        key: String,
        label: String = key,
        format: String = "DECIMAL",
        lowerIsBetter: Boolean? = null
    ): HistoricalMetricDefinition {
        return HistoricalMetricDefinition(
            key = key,
            label = label,
            format = format,
            lowerIsBetter = lowerIsBetter
        )
    }

    private fun effort(
        id: String,
        date: String,
        vararg values: Pair<String, BigDecimal?>
    ): HistoricalEffort {
        return HistoricalEffort(
            scheduledWorkoutId = id,
            scheduledDate = date,
            status = FitnessScheduledWorkoutStatuses.Completed,
            values = values.toMap()
        )
    }

    private fun workout(type: String, status: String): FitnessScheduledWorkout {
        return FitnessScheduledWorkout(
            id = "scheduled-$type-$status",
            workoutTemplateId = "template",
            scheduledDate = "2026-08-29",
            status = status,
            workoutName = "Workout",
            type = type
        )
    }
}
