package com.alex.remihub.fitness

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Query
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
        assertNull(workouts[1].liftingResult)
    }

    @Test
    fun scheduledWorkoutModelDecodesCyclingContract() {
        val response = gson.fromJson(cyclingTodayJson, FitnessTodayResponse::class.java)
        val workout = response.data.single()

        assertTrue(response.success)
        assertEquals("Easy Ride", workout.workoutName)
        assertEquals(FitnessWorkoutTypes.Cycling, workout.type)
        assertEquals(FitnessScheduledWorkoutStatuses.Planned, workout.status)
        assertEquals(1200, workout.plannedDurationSeconds)
        assertNull(workout.plannedDistanceMiles)
        assertNull(workout.cyclingResult)
    }

    @Test
    fun workoutTypesStayRemiHubDisciplines() {
        assertEquals("RUNNING", FitnessWorkoutTypes.Running)
        assertEquals("LIFTING", FitnessWorkoutTypes.Lifting)
        assertEquals("CYCLING", FitnessWorkoutTypes.Cycling)
    }

    @Test
    fun scheduledWorkoutModelDecodesLiftingResultContract() {
        val response = gson.fromJson(liftingCompletedJson, FitnessTodayResponse::class.java)
        val workout = response.data.single()
        val result = requireNotNull(workout.liftingResult)
        val entries = result.entries

        assertTrue(response.success)
        assertEquals(FitnessScheduledWorkoutStatuses.Completed, workout.status)
        assertEquals(FitnessWorkoutTypes.Lifting, workout.type)
        assertEquals("11111111-1111-4111-8111-111111111111", result.fitnessScheduledWorkoutId)
        assertEquals(2, entries.size)
        assertEquals("Bench Press", entries[0].exerciseName)
        assertEquals("lb", entries[0].weightUnit)
        assertEquals(BigDecimal("135.00"), entries[0].weight)
        assertEquals(10, entries[0].reps)
        assertEquals(3, entries[0].sets)
        assertEquals("Controlled reps", entries[0].notes)
        assertEquals("11111111-1111-4111-8111-111111111111", entries[0].scheduledWorkoutId)
        assertEquals("Lat Pulldown", entries[1].exerciseName)
        assertEquals(BigDecimal("120.0"), entries[1].weight)
        assertEquals(10, entries[1].reps)
        assertEquals(3, entries[1].sets)
    }

    @Test
    fun nullableLiftingResultRemainsBackwardCompatible() {
        val explicitNull = gson.fromJson(liftingResultNullJson, FitnessTodayResponse::class.java)
        val missing = gson.fromJson(todayJson, FitnessTodayResponse::class.java)

        assertNull(explicitNull.data.single().liftingResult)
        assertNull(missing.data[0].liftingResult)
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
    fun historicalEffortsUsesBackendGetPathAndLimitQuery() {
        val method = FitnessService::class.java.methods.single {
            it.name == "getHistoricalEfforts"
        }
        val get = requireNotNull(method.getAnnotation(GET::class.java))
        val queryNames = method.parameterAnnotations
            .flatMap { annotations -> annotations.filterIsInstance<Query>() }
            .map { it.value }

        assertEquals("fitness/scheduled-workouts/{scheduled_workout_id}/historical-efforts", get.value)
        assertEquals(listOf("limit"), queryNames)
    }

    @Test
    fun weightEndpointsUseDeployedBackendContract() {
        val upsert = FitnessService::class.java.methods.single { it.name == "upsertWeightMeasurement" }
        val history = FitnessService::class.java.methods.single { it.name == "listWeightMeasurements" }
        val latest = FitnessService::class.java.methods.single { it.name == "getLatestWeightMeasurement" }
        val reminder = FitnessService::class.java.methods.single { it.name == "getWeightReminderSettings" }
        val updateReminder = FitnessService::class.java.methods.single { it.name == "updateWeightReminderSettings" }

        assertEquals("fitness/weight-measurements", requireNotNull(upsert.getAnnotation(PUT::class.java)).value)
        assertEquals("fitness/weight-measurements", requireNotNull(history.getAnnotation(GET::class.java)).value)
        assertEquals("fitness/weight-measurements/latest", requireNotNull(latest.getAnnotation(GET::class.java)).value)
        assertEquals("fitness/weight-reminder", requireNotNull(reminder.getAnnotation(GET::class.java)).value)
        assertEquals("fitness/weight-reminder", requireNotNull(updateReminder.getAnnotation(PUT::class.java)).value)
        assertEquals(
            listOf("start_date", "end_date"),
            history.parameterAnnotations.flatMap { annotations -> annotations.filterIsInstance<Query>() }.map { it.value }
        )
    }

    @Test
    fun weightModelsUseBackendJsonNames() {
        val requestJson = gson.toJson(
            FitnessWeightMeasurementUpsertRequest(
                date = "2026-09-22",
                weight = BigDecimal("238.6")
            )
        )
        val reminderJson = gson.toJson(
            FitnessWeightReminderUpdateRequest(
                enabled = true,
                reminderTime = "06:30",
                timezone = "America/New_York"
            )
        )
        val response = gson.fromJson(weightHistoryJson, WeightHistoryResponse::class.java)

        assertEquals("""{"date":"2026-09-22","weight":238.6}""", requestJson)
        assertTrue(reminderJson.contains("\"reminder_time\""))
        assertFalse(reminderJson.contains("reminderTime"))
        assertEquals(BigDecimal("238.6"), response.data.single().weight)
        assertEquals("lb", response.data.single().unit)
    }

    @Test
    fun historicalEffortsResponseParsesGenericMetricsAndValues() {
        val response = gson.fromJson(historicalEffortsJson, HistoricalResponse::class.java)
        val data = response.data
        val metrics = data.metrics.associateBy { it.key }

        assertTrue(response.success)
        assertEquals("template", data.workout.workoutTemplateId)
        assertEquals(FitnessWorkoutTypes.Running, data.workout.workoutType)
        assertEquals("C25K W3", data.workout.workoutName)
        assertEquals(BigDecimal("2.0"), data.workout.plannedDistanceMiles)
        assertEquals(17, data.totalEfforts)
        assertEquals("Pace", metrics["pace_seconds_per_mile"]!!.label)
        assertEquals("PACE_PER_MILE", metrics["pace_seconds_per_mile"]!!.format)
        assertEquals(true, metrics["pace_seconds_per_mile"]!!.lowerIsBetter)
        assertNull(metrics["average_hr"]!!.lowerIsBetter)
        assertEquals("scheduled-3", data.efforts[0].scheduledWorkoutId)
        assertEquals(BigDecimal("883.5"), data.efforts[0].values["pace_seconds_per_mile"])
        assertEquals(BigDecimal("149"), data.efforts[0].values["average_hr"])
        assertNull(data.efforts[1].values["average_hr"])
        assertFalse(data.efforts[0].values.containsKey("pace"))
    }

    @Test
    fun cyclingHistoricalEffortsResponseParsesDurationSummaryAndBackendMetrics() {
        val response = gson.fromJson(cyclingHistoricalEffortsJson, HistoricalResponse::class.java)
        val data = response.data
        val metrics = data.metrics.associateBy { it.key }

        assertTrue(response.success)
        assertEquals(FitnessWorkoutTypes.Cycling, data.workout.workoutType)
        assertEquals("Easy Ride", data.workout.workoutName)
        assertEquals(1200, data.workout.plannedDurationSeconds)
        assertNull(data.workout.plannedDistanceMiles)
        assertEquals("Avg Cadence", metrics["average_cadence_rpm"]!!.label)
        assertEquals("RPM", metrics["average_cadence_rpm"]!!.format)
        assertEquals(BigDecimal("125"), data.efforts[0].values["average_power_watts"])
        assertEquals(BigDecimal("39.49"), data.efforts[0].values["resistance_avg"])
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
    fun garminCompletedCyclingResponseParsesWorkoutAndCyclingResultFields() {
        val response = gson.fromJson(garminCyclingCompletedJson, FitnessGarminResponse::class.java)
        val data = response.data
        val workout = requireNotNull(data.workout)
        val result = requireNotNull(workout.cyclingResult)

        assertTrue(response.success)
        assertEquals(FitnessGarminCompletionStatuses.Completed, data.status)
        assertEquals(FitnessWorkoutTypes.Cycling, workout.type)
        assertEquals(FitnessScheduledWorkoutStatuses.Completed, workout.status)
        assertEquals(1200, workout.plannedDurationSeconds)
        assertEquals(1200, result.plannedDurationSeconds)
        assertEquals("GARMIN", result.externalProvider)
        assertEquals("ride-1", result.externalActivityId)
        assertEquals("Peloton Indoor Ride", result.externalActivityName)
        assertEquals("indoor_cycling", result.externalActivityTypeKey)
        assertEquals("PELOTON", result.externalManufacturer)
        assertEquals("2026-09-02 07:10:00", result.startTimeLocal)
        assertEquals(1212, result.durationSeconds)
        assertEquals(1201, result.movingDurationSeconds)
        assertEquals(BigDecimal("8.60"), result.completedDistanceMiles)
        assertEquals(BigDecimal("125"), result.averagePowerWatts)
        assertEquals(BigDecimal("220"), result.maxPowerWatts)
        assertEquals(BigDecimal("132"), result.normalizedPowerWatts)
        assertEquals(BigDecimal("82"), result.averageCadenceRpm)
        assertEquals(BigDecimal("105"), result.maxCadenceRpm)
        assertEquals(BigDecimal("148"), result.averageHr)
        assertEquals(BigDecimal("165"), result.maxHr)
        assertEquals(BigDecimal("41"), result.resistanceAvg)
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

    private data class HistoricalResponse(
        val success: Boolean,
        val data: HistoricalEffortsData
    )

    private data class WeightHistoryResponse(
        val success: Boolean,
        val data: List<FitnessWeightMeasurement>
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

    private val weightHistoryJson = """
        {
          "success": true,
          "data": [
            {
              "id": "weight-1",
              "user_id": "user-1",
              "date": "2026-09-22",
              "weight": 238.6,
              "unit": "lb",
              "created_at": "2026-09-22T09:00:00Z",
              "updated_at": "2026-09-22T09:00:00Z"
            }
          ]
        }
    """.trimIndent()

    private val cyclingTodayJson = """
        {
          "success": true,
          "data": [
            {
              "id": "12121212-1212-4212-8212-121212121212",
              "workout_template_id": "23232323-2323-4232-8232-232323232323",
              "scheduled_date": "2026-09-02",
              "original_scheduled_date": "2026-09-02",
              "status": "PLANNED",
              "planned_distance_miles": null,
              "planned_duration_seconds": 1200,
              "workout_name": "Easy Ride",
              "type": "CYCLING",
              "source": {
                "type": "TRAINING_PLAN",
                "label": "Base plan"
              },
              "running_result": null,
              "lifting_result": null,
              "cycling_result": null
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

    private val garminCyclingCompletedJson = """
        {
          "success": true,
          "data": {
            "status": "COMPLETED",
            "workout": {
              "id": "12121212-1212-4212-8212-121212121212",
              "workout_template_id": "23232323-2323-4232-8232-232323232323",
              "scheduled_date": "2026-09-02",
              "status": "COMPLETED",
              "planned_distance_miles": null,
              "planned_duration_seconds": 1200,
              "workout_name": "Easy Ride",
              "type": "CYCLING",
              "cycling_result": {
                "planned_duration_seconds": 1200,
                "external_provider": "GARMIN",
                "external_activity_id": "ride-1",
                "external_activity_uuid": "ride-uuid",
                "external_activity_name": "Peloton Indoor Ride",
                "external_activity_type_key": "indoor_cycling",
                "external_manufacturer": "PELOTON",
                "start_time_local": "2026-09-02 07:10:00",
                "duration_seconds": 1212,
                "moving_duration_seconds": 1201,
                "completed_distance_miles": 8.60,
                "calories": 260,
                "average_power_watts": 125,
                "max_power_watts": 220,
                "normalized_power_watts": 132,
                "average_cadence_rpm": 82,
                "max_cadence_rpm": 105,
                "average_hr": 148,
                "max_hr": 165,
                "hr_zone_1_seconds": 11,
                "hr_zone_2_seconds": 20,
                "hr_zone_3_seconds": 31,
                "hr_zone_4_seconds": 40,
                "hr_zone_5_seconds": 51,
                "aerobic_training_effect": 3.6,
                "anaerobic_training_effect": 0.1,
                "training_load": 41.4,
                "training_effect_label": "TEMPO",
                "resistance_min": 25,
                "resistance_avg": 41,
                "resistance_max": 58
              }
            }
          }
        }
    """.trimIndent()

    private val liftingCompletedJson = """
        {
          "success": true,
          "data": [
            {
              "id": "11111111-1111-4111-8111-111111111111",
              "workout_template_id": "22222222-2222-4222-8222-222222222222",
              "scheduled_date": "2026-08-31",
              "status": "COMPLETED",
              "planned_distance_miles": null,
              "workout_name": "Regular Lifting Day",
              "type": "LIFTING",
              "running_result": null,
              "lifting_result": {
                "fitness_scheduled_workout_id": "11111111-1111-4111-8111-111111111111",
                "entries": [
                  {
                    "scheduled_workout_id": "11111111-1111-4111-8111-111111111111",
                    "id": "33333333-3333-4333-8333-333333333333",
                    "exercise_id": "44444444-4444-4444-8444-444444444444",
                    "exercise_name": "Bench Press",
                    "weight_unit": "lb",
                    "week_start": "2026-08-31",
                    "workout_day_slot": 1,
                    "workout_date": "2026-08-31",
                    "weight": 135.00,
                    "reps": 10,
                    "sets": 3,
                    "notes": "Controlled reps",
                    "completed": true
                  },
                  {
                    "scheduled_workout_id": "11111111-1111-4111-8111-111111111111",
                    "id": "55555555-5555-4555-8555-555555555555",
                    "exercise_id": "66666666-6666-4666-8666-666666666666",
                    "exercise_name": "Lat Pulldown",
                    "weight_unit": "lb",
                    "week_start": "2026-08-31",
                    "workout_day_slot": 1,
                    "workout_date": "2026-08-31",
                    "weight": 120.0,
                    "reps": 10,
                    "sets": 3,
                    "notes": null,
                    "completed": true
                  }
                ]
              }
            }
          ]
        }
    """.trimIndent()

    private val liftingResultNullJson = """
        {
          "success": true,
          "data": [
            {
              "id": "11111111-1111-4111-8111-111111111111",
              "workout_template_id": "22222222-2222-4222-8222-222222222222",
              "scheduled_date": "2026-08-31",
              "status": "COMPLETED",
              "planned_distance_miles": null,
              "workout_name": "Regular Lifting Day",
              "type": "LIFTING",
              "running_result": null,
              "lifting_result": null
            }
          ]
        }
    """.trimIndent()

    private val historicalEffortsJson = """
        {
          "success": true,
          "data": {
            "workout": {
              "workout_template_id": "template",
              "workout_type": "RUNNING",
              "workout_name": "C25K W3",
              "planned_distance_miles": 2.0
            },
            "total_efforts": 17,
            "metrics": [
              {
                "key": "pace_seconds_per_mile",
                "label": "Pace",
                "format": "PACE_PER_MILE",
                "lower_is_better": true
              },
              {
                "key": "average_hr",
                "label": "Avg HR",
                "format": "BPM",
                "lower_is_better": null
              }
            ],
            "efforts": [
              {
                "scheduled_workout_id": "scheduled-3",
                "scheduled_date": "2026-08-29",
                "status": "COMPLETED",
                "values": {
                  "pace_seconds_per_mile": 883.5,
                  "average_hr": 149
                }
              },
              {
                "scheduled_workout_id": "scheduled-2",
                "scheduled_date": "2026-08-27",
                "status": "COMPLETED",
                "values": {
                  "pace_seconds_per_mile": 893.2,
                  "average_hr": null
                }
              }
            ]
          }
        }
    """.trimIndent()

    private val cyclingHistoricalEffortsJson = """
        {
          "success": true,
          "data": {
            "workout": {
              "workout_template_id": "template",
              "workout_type": "CYCLING",
              "workout_name": "Easy Ride",
              "planned_distance_miles": null,
              "planned_duration_seconds": 1200
            },
            "total_efforts": 3,
            "metrics": [
              {
                "key": "duration_seconds",
                "label": "Duration",
                "format": "SECONDS",
                "lower_is_better": true
              },
              {
                "key": "average_power_watts",
                "label": "Avg Power",
                "format": "WATTS",
                "lower_is_better": null
              },
              {
                "key": "average_cadence_rpm",
                "label": "Avg Cadence",
                "format": "RPM",
                "lower_is_better": null
              },
              {
                "key": "resistance_avg",
                "label": "Avg Resistance",
                "format": "DECIMAL",
                "lower_is_better": null
              }
            ],
            "efforts": [
              {
                "scheduled_workout_id": "ride-3",
                "scheduled_date": "2026-09-02",
                "status": "COMPLETED",
                "values": {
                  "duration_seconds": 1212,
                  "average_power_watts": 125,
                  "average_cadence_rpm": 82,
                  "resistance_avg": 39.49
                }
              }
            ]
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
