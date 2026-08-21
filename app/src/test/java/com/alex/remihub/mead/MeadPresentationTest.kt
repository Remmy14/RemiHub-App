package com.alex.remihub.mead

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class MeadPresentationTest {
    private val gson = Gson()

    @Test
    fun batchSummaryFormatsServerDerivedValuesWithoutZeros() {
        val batch = sampleBatch(
            latestGravity = BigDecimal("1.034"),
            estimatedCurrentAbv = BigDecimal("10.24"),
            projectedFinalAbv = BigDecimal("13.39")
        )

        assertEquals("Primary", MeadPresentation.stageLabel(batch.stage))
        assertEquals("1.034", MeadPresentation.formatGravity(batch.latestGravity))
        assertEquals("10.2%", MeadPresentation.formatAbv(batch.estimatedCurrentAbv))
        assertEquals("13.4%", MeadPresentation.formatAbv(batch.projectedFinalAbv))
        assertEquals("3.25", MeadPresentation.formatDecimal(BigDecimal("3.2500")))
    }

    @Test
    fun missingOptionalBatchValuesStayBlankRatherThanZero() {
        val batch = sampleBatch(
            latestGravity = null,
            estimatedCurrentAbv = null,
            projectedFinalAbv = null
        )

        assertEquals("", MeadPresentation.formatGravity(batch.latestGravity))
        assertEquals("", MeadPresentation.formatAbv(batch.estimatedCurrentAbv))
        assertNull(batch.latestGravity)
    }

    @Test
    fun taskPriorityRecognizesFutureTodayAndOverdue() {
        val today = LocalDate.of(2026, 8, 21)

        assertEquals(
            MeadTaskPriority.Future,
            MeadPresentation.taskPriority(sampleTask(dueAt = "2026-08-23T19:00:00+00:00"), today)
        )
        assertEquals(
            MeadTaskPriority.DueToday,
            MeadPresentation.taskPriority(sampleTask(dueAt = "2026-08-21T19:00:00+00:00"), today)
        )
        assertEquals(
            MeadTaskPriority.Overdue,
            MeadPresentation.taskPriority(sampleTask(dueAt = "2026-08-20T19:00:00+00:00"), today)
        )
    }

    @Test
    fun tosnaScheduleUsesBackendSummaryDoseData() {
        val summary = MeadTosnaSummary(
            enabled = true,
            nutrientName = "Fermaid O",
            totalAmount = BigDecimal("4.8"),
            unit = "g",
            perDoseAmount = BigDecimal("1.2"),
            doses = listOf(
                MeadTosnaDose(1, "2026-08-17T19:00:00+00:00", BigDecimal("1.2"), "g", initial = true),
                MeadTosnaDose(2, "2026-08-18T19:00:00+00:00", BigDecimal("1.2"), "g", sourceKey = "dose_2_of_4"),
                MeadTosnaDose(3, "2026-08-19T19:00:00+00:00", BigDecimal("1.2"), "g", sourceKey = "dose_3_of_4"),
                MeadTosnaDose(4, "2026-08-20T19:00:00+00:00", BigDecimal("1.2"), "g", sourceKey = "dose_4_of_4")
            )
        )

        assertEquals("Total Fermaid O: 4.8 g. Each addition: 1.2 g.", MeadPresentation.tosnaSummaryLine(summary))
        assertEquals("Dose 1 - at pitch/start", MeadPresentation.tosnaDoseLabel(summary.doses[0]))
        assertEquals(listOf("dose_2_of_4", "dose_3_of_4", "dose_4_of_4"), summary.doses.drop(1).map { it.sourceKey })
    }

    @Test
    fun createFormPreservesHistoricalStartDateAndSerializesRecipeAndTosna() {
        val form = MeadBatchForm(
            name = "Blackberry Mead",
            startAt = "2026-08-17 19:00",
            stage = MeadStages.Primary,
            volume = "1",
            volumeUnit = "gal",
            originalGravity = "1.112",
            targetFinalGravity = "1.010",
            notes = "process notes",
            recipeItems = listOf(
                MeadRecipeItemDraft(name = "Orange blossom honey", amount = "3", unit = "lb"),
                MeadRecipeItemDraft(name = "Fermaid O", amount = "4.8", unit = "g")
            ),
            tosnaEnabled = true,
            tosnaNutrientName = "Fermaid O",
            tosnaTotalAmount = "4.8",
            tosnaUnit = "g",
            initialDoseAlreadyAdded = true
        )

        val validated = MeadPresentation.validateBatchForm(form).getOrThrow()

        assertTrue(validated.batchRequest.startAt.startsWith("2026-08-17T19:00"))
        assertEquals(BigDecimal("1.112"), validated.batchRequest.originalGravity)
        assertEquals(BigDecimal("4.8"), validated.batchRequest.tosnaTotalAmount)
        assertEquals("Fermaid O", validated.batchRequest.tosnaNutrientName)
        assertEquals(listOf("Orange blossom honey", "Fermaid O"), validated.recipeItems.map { it.name })
        assertTrue(validated.initialDoseAlreadyAdded)
    }

    @Test
    fun invalidCreateFormReturnsActionableValidationError() {
        val result = MeadPresentation.validateBatchForm(MeadBatchForm(name = ""))

        assertTrue(result.isFailure)
        assertEquals("Batch name is required.", result.exceptionOrNull()?.message)
    }

    @Test
    fun requestModelsUseBackendFieldNames() {
        val request = MeadGravityReadingCreateRequest(
            eventAt = "2026-08-18T19:00:00Z",
            gravity = BigDecimal("1.064"),
            notes = "Still active"
        )
        val json = gson.toJson(request)

        assertTrue(json.contains("\"event_at\""))
        assertTrue(json.contains("\"gravity\""))
        assertFalse(json.contains("eventAt"))
    }

    @Test
    fun initialDoseEventIsOnlyBuiltWhenExplicitFlowCallsIt() {
        val batch = sampleBatch(
            tosnaSummary = MeadTosnaSummary(
                enabled = true,
                nutrientName = "Fermaid O",
                totalAmount = BigDecimal("4.8"),
                unit = "g",
                perDoseAmount = BigDecimal("1.2")
            )
        )

        val request = MeadPresentation.initialDoseEventRequest(batch)

        assertEquals(MeadEventTypes.NutrientAddition, request.eventType)
        assertEquals(batch.startAt, request.eventAt)
        assertEquals("Dose 1 of 4 - 1.2 g - Fermaid O", request.notes)
    }

    @Test
    fun completingTosnaTaskNeedsOnlyTaskCompletionRequest() {
        val request = MeadTaskCompleteRequest(notes = "Done")
        val json = gson.toJson(request)

        assertTrue(json.contains("\"notes\""))
        assertFalse(json.contains("nutrient_addition"))
        assertFalse(json.contains("event_type"))
    }

    @Test
    fun mutationGateReturnsToUsableStateAfterFailure() {
        val gate = MeadMutationGate()

        assertTrue(gate.tryStart(MeadMutationKeys.CreateBatch))
        assertFalse(gate.tryStart(MeadMutationKeys.CreateBatch))
        gate.finish(MeadMutationKeys.CreateBatch)
        assertTrue(gate.tryStart(MeadMutationKeys.CreateBatch))
    }

    @Test
    fun batchAgeSupportsBackdatedBatches() {
        val now = Instant.parse("2026-08-21T19:00:00Z")

        assertEquals("Day 5", MeadPresentation.batchAgeLabel("2026-08-17T19:00:00+00:00", now))
    }

    private fun sampleBatch(
        latestGravity: BigDecimal? = BigDecimal("1.034"),
        estimatedCurrentAbv: BigDecimal? = BigDecimal("10.24"),
        projectedFinalAbv: BigDecimal? = BigDecimal("13.39"),
        tosnaSummary: MeadTosnaSummary? = null
    ): MeadBatch {
        return MeadBatch(
            id = "batch-1",
            name = "Blackberry Mead",
            startAt = ZonedDateTime.of(2026, 8, 17, 19, 0, 0, 0, ZoneId.of("UTC")).toString(),
            stage = MeadStages.Primary,
            volume = BigDecimal("1.0"),
            volumeUnit = "gal",
            originalGravity = BigDecimal("1.112"),
            targetFinalGravity = BigDecimal("1.010"),
            latestGravity = latestGravity,
            estimatedCurrentAbv = estimatedCurrentAbv,
            projectedFinalAbv = projectedFinalAbv,
            tosnaSummary = tosnaSummary
        )
    }

    private fun sampleTask(dueAt: String): MeadTask {
        return MeadTask(
            id = "task-1",
            batchId = "batch-1",
            taskType = MeadTaskTypes.CheckGravity,
            title = "Check gravity",
            dueAt = dueAt,
            status = MeadTaskStatuses.Pending
        )
    }
}
