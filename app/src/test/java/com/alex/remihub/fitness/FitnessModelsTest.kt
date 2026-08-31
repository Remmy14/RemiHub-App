package com.alex.remihub.fitness

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.http.Body
import retrofit2.http.POST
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

    @Test
    fun garminAutomaticCompletionUsesPostPathWithoutBody() {
        val method = FitnessService::class.java.methods.single {
            it.name == "completeScheduledWorkoutWithGarmin"
        }
        val post = requireNotNull(method.getAnnotation(POST::class.java))
        val hasBody = method.parameterAnnotations.any { annotations ->
            annotations.any { it is Body }
        }

        assertEquals("fitness/scheduled-workouts/{scheduled_workout_id}/garmin/complete", post.value)
        assertFalse(hasBody)
    }

    @Test
    fun garminSelectionUsesBackendFieldNameAndExactActivityId() {
        val method = FitnessService::class.java.methods.single {
            it.name == "completeScheduledWorkoutWithGarminSelection"
        }
        val post = requireNotNull(method.getAnnotation(POST::class.java))
        val hasBody = method.parameterAnnotations.any { annotations ->
            annotations.any { it is Body }
        }
        val json = gson.toJson(FitnessGarminActivitySelectionRequest(activityId = "24161999923"))

        assertEquals("fitness/scheduled-workouts/{scheduled_workout_id}/garmin/complete-selection", post.value)
        assertTrue(hasBody)
        assertEquals("""{"activity_id":"24161999923"}""", json)
    }

    @Test
    fun garminCompletedResponseParsesWorkoutAndRunningResultFields() {
        val response = gson.fromJson(garminCompletedJson, FitnessGarminResponse::class.java)
        val data = response.data
        val workout = requireNotNull(data.workout)
        val result = requireNotNull(workout.runningResult)

        assertTrue(response.success)
        assertEquals(FitnessGarminCompletionStatuses.Completed, data.status)
        assertEquals(FitnessScheduledWorkoutStatuses.Completed, workout.status)
        assertEquals("GARMIN", result.externalProvider)
        assertEquals("24161999923", result.externalActivityId)
        assertEquals("Liberty - C25k Week 3", result.externalActivityName)
        assertEquals(BigDecimal("3.10"), result.completedDistanceMiles)
        assertEquals(1860, result.durationSeconds)
        assertEquals(1710, result.movingDurationSeconds)
        assertEquals(BigDecimal("3.5999999046325684"), result.aerobicTrainingEffect)
        assertEquals(BigDecimal("0.8809000244140626"), result.averageStrideLengthMeters)
        assertEquals(11, result.hrZone1Seconds)
        assertEquals(231, result.averagePowerWatts!!.toInt())
        assertEquals(4210, result.steps)
    }

    @Test
    fun garminNoMatchResponseParses() {
        val response = gson.fromJson(garminNoMatchJson, FitnessGarminResponse::class.java)

        assertTrue(response.success)
        assertEquals(FitnessGarminCompletionStatuses.NoMatch, response.data.status)
        assertNull(response.data.workout)
        assertTrue(response.data.candidates.isEmpty())
    }

    @Test
    fun garminAmbiguousResponseParsesCandidateFields() {
        val response = gson.fromJson(garminAmbiguousJson, FitnessGarminResponse::class.java)
        val candidate = response.data.candidates.single()

        assertEquals(FitnessGarminCompletionStatuses.AmbiguousMatch, response.data.status)
        assertEquals("24161999923", candidate.activityId)
        assertEquals("Liberty - C25k Week 3", candidate.activityName)
        assertEquals("2026-08-29 11:00:39", candidate.startTimeLocal)
        assertEquals(BigDecimal("2737.04"), candidate.distance)
        assertEquals(1502, candidate.duration)
    }

    private data class FitnessTodayResponse(
        val success: Boolean,
        val data: List<FitnessScheduledWorkout>
    )

    private data class FitnessGarminResponse(
        val success: Boolean,
        val data: FitnessGarminCompletionResponse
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

    private val garminCompletedJson = """
        {
          "success": true,
          "data": {
            "status": "COMPLETED",
            "workout": {
              "id": "11111111-1111-4111-8111-111111111111",
              "workout_template_id": "22222222-2222-4222-8222-222222222222",
              "scheduled_date": "2026-08-29",
              "status": "COMPLETED",
              "planned_distance_miles": 3.00,
              "workout_name": "Morning Run",
              "type": "RUNNING",
              "running_result": {
                "planned_distance_miles": 3.00,
                "completed_distance_miles": 3.10,
                "duration_seconds": 1860,
                "notes": null,
                "external_provider": "GARMIN",
                "external_activity_id": "24161999923",
                "external_activity_uuid": "activity-uuid",
                "external_activity_name": "Liberty - C25k Week 3",
                "moving_duration_seconds": 1710,
                "average_speed_meters_per_second": 2.68,
                "average_hr": 149,
                "max_hr": 171,
                "training_load": 66.4,
                "aerobic_training_effect": 3.5999999046325684,
                "anaerobic_training_effect": 0.1,
                "training_effect_label": "TEMPO",
                "vo2_max": 42.7,
                "hr_zone_1_seconds": 11,
                "hr_zone_2_seconds": 20,
                "hr_zone_3_seconds": 31,
                "hr_zone_4_seconds": 40,
                "hr_zone_5_seconds": 51,
                "average_cadence_spm": 164.2,
                "average_power_watts": 231,
                "average_stride_length_meters": 0.8809000244140626,
                "elevation_gain_meters": 18.7,
                "elevation_loss_meters": 17.2,
                "calories": 322,
                "steps": 4210
              }
            }
          }
        }
    """.trimIndent()

    private val garminNoMatchJson = """
        {
          "success": true,
          "data": {
            "status": "NO_MATCH"
          }
        }
    """.trimIndent()

    private val garminAmbiguousJson = """
        {
          "success": true,
          "data": {
            "status": "AMBIGUOUS_MATCH",
            "candidates": [
              {
                "activityId": "24161999923",
                "activityName": "Liberty - C25k Week 3",
                "startTimeLocal": "2026-08-29 11:00:39",
                "distance": 2737.04,
                "duration": 1502
              }
            ]
          }
        }
    """.trimIndent()
}
