package com.alex.remihub.fitness

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class FitnessModelsTest {
    private val gson = Gson()

    @Test
    fun scheduledWorkoutModelDecodesTodayContract() {
        val response = gson.fromJson(todayJson, FitnessTodayResponse::class.java)
        val workouts = response.data

        assertTrue(response.success)
        assertEquals(2, workouts.size)
        assertEquals("Morning Run", workouts[0].workoutName)
        assertEquals(FitnessWorkoutTypes.Running, workouts[0].type)
        assertEquals(FitnessScheduledWorkoutStatuses.Planned, workouts[0].status)
        assertEquals(BigDecimal("5.00"), workouts[0].plannedDistanceMiles)
        assertEquals("Push Day", workouts[1].workoutName)
        assertEquals(FitnessWorkoutTypes.Lifting, workouts[1].type)
    }

    @Test
    fun runningCompletionUsesBackendFieldNames() {
        val request = FitnessWorkoutCompleteRequest(
            running = FitnessRunningCompletionRequest(
                completedDistanceMiles = BigDecimal("5.1"),
                durationSeconds = 1860,
                notes = "Felt good"
            )
        )
        val json = gson.toJson(request)

        assertTrue(json.contains("\"running\""))
        assertTrue(json.contains("\"completed_distance_miles\""))
        assertTrue(json.contains("\"duration_seconds\""))
        assertFalse(json.contains("completedDistanceMiles"))
    }

    private data class FitnessTodayResponse(
        val success: Boolean,
        val data: List<FitnessScheduledWorkout>
    )

    private val todayJson = """
        {
          "success": true,
          "data": [
            {
              "id": "11111111-1111-4111-8111-111111111111",
              "workout_template_id": "22222222-2222-4222-8222-222222222222",
              "scheduled_date": "2026-08-26",
              "original_scheduled_date": "2026-08-26",
              "status": "PLANNED",
              "planned_distance_miles": 5.00,
              "workout_name": "Morning Run",
              "type": "RUNNING",
              "source": {
                "type": "INDIVIDUAL",
                "label": "Individually scheduled"
              },
              "running_result": null
            },
            {
              "id": "33333333-3333-4333-8333-333333333333",
              "workout_template_id": "44444444-4444-4444-8444-444444444444",
              "scheduled_date": "2026-08-26",
              "original_scheduled_date": "2026-08-26",
              "status": "PLANNED",
              "planned_distance_miles": null,
              "workout_name": "Push Day",
              "type": "LIFTING",
              "source": {
                "type": "TRAINING_PLAN",
                "label": "Base plan"
              },
              "running_result": null
            }
          ]
        }
    """.trimIndent()
}
