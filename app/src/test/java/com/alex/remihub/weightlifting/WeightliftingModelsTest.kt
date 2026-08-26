package com.alex.remihub.weightlifting

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class WeightliftingModelsTest {
    private val gson = Gson()

    @Test
    fun weeklyGridModelDecodesBackendContract() {
        val response = gson.fromJson(gridJson, WeightliftingGridResponse::class.java)
        val grid = response.data

        assertTrue(response.success)
        assertEquals("2026-08-03", grid.weekStart)
        assertEquals("lb", grid.weightUnit)
        assertEquals(3, grid.days.size)
        assertEquals("Wednesday", grid.days[1].label)
        assertEquals("2026-08-05", grid.days[1].date)
        assertEquals("Bench Press", grid.exercises.single().name)
        assertEquals(BigDecimal("2.5"), grid.exercises.single().weightIncrement)
        assertEquals("target_met_increase", grid.exercises.single().suggestedNext!!.reasonCode)
    }

    @Test
    fun gridHasExactlyThreeColumnsAndSameExerciseRowsAcrossColumns() {
        val grid = gson.fromJson(gridJson, WeightliftingGridResponse::class.java).data

        assertTrue(WeightliftingPresentation.hasExactlyThreeDays(grid))
        assertTrue(WeightliftingPresentation.sameExerciseRowsAcrossColumns(grid))
        assertEquals(setOf("1", "2", "3"), grid.exercises.single().entries.keys)
    }

    @Test
    fun emptyAndPopulatedCellsRemainDistinctAndTappable() {
        val grid = gson.fromJson(gridJson, WeightliftingGridResponse::class.java).data
        val exercise = grid.exercises.single()

        assertEquals("3 x 12 @ 50 lb", WeightliftingPresentation.formatCell(exercise.entries["1"], grid.weightUnit))
        assertEquals("No entry", WeightliftingPresentation.formatCell(exercise.entries["2"], grid.weightUnit))
        assertNotNull(WeightliftingPresentation.cellFor(exercise, grid.days[0]))
        assertNull(WeightliftingPresentation.cellFor(exercise, grid.days[1]))
    }

    @Test
    fun decimalWeightEntryPayloadPreservesBackendFields() {
        val request = WeightliftingEntryUpsertRequest(
            exerciseId = "22222222-2222-4222-8222-222222222222",
            weekStart = "2026-08-03",
            workoutDaySlot = 1,
            workoutDate = "2026-08-03",
            weight = BigDecimal("47.5"),
            reps = 12,
            sets = 3,
            notes = "Controlled reps",
            completed = true
        )
        val json = gson.toJson(request)

        assertTrue(json.contains("\"exercise_id\""))
        assertTrue(json.contains("\"workout_day_slot\""))
        assertTrue(!json.contains("\"fitness_scheduled_workout_id\""))
        assertTrue(json.contains("47.5"))
    }

    @Test
    fun scheduledFitnessLinkageIsSerializedOnlyWhenSupplied() {
        val request = WeightliftingEntryUpsertRequest(
            exerciseId = "22222222-2222-4222-8222-222222222222",
            weekStart = "2026-08-24",
            workoutDaySlot = 1,
            workoutDate = "2026-08-26",
            weight = BigDecimal("47.5"),
            reps = 12,
            sets = 3,
            notes = null,
            completed = true,
            fitnessScheduledWorkoutId = "33333333-3333-4333-8333-333333333333"
        )
        val json = gson.toJson(request)

        assertTrue(json.contains("\"fitness_scheduled_workout_id\""))
        assertTrue(json.contains("33333333-3333-4333-8333-333333333333"))
    }

    @Test
    fun historyModelDecodesChronologicalSeriesAndRecommendation() {
        val history = gson.fromJson(historyJson, WeightliftingHistoryResponse::class.java).data

        assertEquals("Bench Press", history.exercise.name)
        assertEquals(2, history.entries.size)
        assertEquals("2026-07-28", history.series.first().workoutDate)
        assertEquals(
            "Monday",
            WeightliftingPresentation.daySlotLabel(
                history.entries.first().workoutDaySlot,
                listOf(WeightliftingDaySlot(slot = 1, label = "Monday"))
            )
        )
        val suggestedNext = requireNotNull(history.suggestedNext)

        assertEquals(BigDecimal("52.5"), suggestedNext.weight)
        assertEquals(
            "Target met. Increase weight next time.",
            WeightliftingPresentation.recommendationLabel(
                suggestedNext.reasonCode
            )
        )
    }

    private data class WeightliftingGridResponse(
        val success: Boolean,
        val data: WeightliftingWeeklyGrid
    )

    private data class WeightliftingHistoryResponse(
        val success: Boolean,
        val data: WeightliftingExerciseHistory
    )

    private val gridJson = """
        {
          "success": true,
          "data": {
            "week_start": "2026-08-03",
            "weight_unit": "lb",
            "days": [
              {"slot": 1, "label": "Monday", "weekday": "monday", "date": "2026-08-03"},
              {"slot": 2, "label": "Wednesday", "weekday": "wednesday", "date": "2026-08-05"},
              {"slot": 3, "label": "Friday", "weekday": "friday", "date": "2026-08-07"}
            ],
            "exercises": [
              {
                "id": "22222222-2222-4222-8222-222222222222",
                "name": "Bench Press",
                "display_order": 1,
                "active": true,
                "notes": "Main lift",
                "target_reps": 12,
                "target_sets": 3,
                "weight_increment": 2.5,
                "weight_unit": "lb",
                "previous_performance": {
                  "id": "33333333-3333-4333-8333-333333333333",
                  "exercise_id": "22222222-2222-4222-8222-222222222222",
                  "week_start": "2026-07-27",
                  "workout_day_slot": 3,
                  "workout_date": "2026-07-31",
                  "weight": 50,
                  "reps": 12,
                  "sets": 3,
                  "completed": true
                },
                "suggested_next": {
                  "weight": 52.5,
                  "reps": 12,
                  "sets": 3,
                  "reason_code": "target_met_increase",
                  "reason": "Previous completed entry met the configured target."
                },
                "entries": {
                  "1": {
                    "id": "44444444-4444-4444-8444-444444444444",
                    "exercise_id": "22222222-2222-4222-8222-222222222222",
                    "week_start": "2026-08-03",
                    "workout_day_slot": 1,
                    "workout_date": "2026-08-03",
                    "weight": 50,
                    "reps": 12,
                    "sets": 3,
                    "completed": true
                  },
                  "2": null,
                  "3": null
                }
              }
            ]
          }
        }
    """.trimIndent()

    private val historyJson = """
        {
          "success": true,
          "data": {
            "exercise": {
              "id": "22222222-2222-4222-8222-222222222222",
              "name": "Bench Press",
              "display_order": 1,
              "active": true,
              "target_reps": 12,
              "target_sets": 3,
              "weight_increment": 2.5,
              "weight_unit": "lb"
            },
            "entries": [
              {
                "id": "2",
                "exercise_id": "22222222-2222-4222-8222-222222222222",
                "week_start": "2026-08-03",
                "workout_day_slot": 1,
                "workout_date": "2026-08-03",
                "weight": 50,
                "reps": 12,
                "sets": 3,
                "notes": "Strong",
                "completed": true,
                "recommendation_after": {
                  "weight": 52.5,
                  "reps": 12,
                  "sets": 3,
                  "reason_code": "target_met_increase",
                  "reason": "Previous completed entry met the configured target."
                }
              },
              {
                "id": "1",
                "exercise_id": "22222222-2222-4222-8222-222222222222",
                "week_start": "2026-07-27",
                "workout_day_slot": 1,
                "workout_date": "2026-07-28",
                "weight": 47.5,
                "reps": 10,
                "sets": 3,
                "completed": true
              }
            ],
            "series": [
              {
                "entry_id": "1",
                "week_start": "2026-07-27",
                "workout_date": "2026-07-28",
                "workout_day_slot": 1,
                "weight": 47.5,
                "reps": 10,
                "sets": 3,
                "completed": true
              },
              {
                "entry_id": "2",
                "week_start": "2026-08-03",
                "workout_date": "2026-08-03",
                "workout_day_slot": 1,
                "weight": 50,
                "reps": 12,
                "sets": 3,
                "completed": true
              }
            ],
            "suggested_next": {
              "weight": 52.5,
              "reps": 12,
              "sets": 3,
              "reason_code": "target_met_increase",
              "reason": "Previous completed entry met the configured target."
            },
            "limit": 100,
            "offset": 0
          }
        }
    """.trimIndent()
}
