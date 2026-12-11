package com.alex.remihub.challenges

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.alex.remihub.settings.EnrolledUser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ChallengeContractTest {
    @Test fun challengePayloadKeepsPrivateWeightFieldsAndWeeklyProgress() {
        val json = """{"success":true,"data":{"id":"c","name":"Goal","description":null,"challenge_type":"percentage_weight_loss","activity":null,"activity_description":null,"start_date":"2026-01-01","deadline":"2026-12-31","target_distance_miles":null,"required_workouts_per_week":null,"weekly_checkin_day":0,"target_weight_loss_percent":5,"status":"active","today":"2026-02-01","participants":[{"user_id":"u","display_name":"Sam","email":"s@example.com"}],"rankings":[{"user_id":"u","display_name":"Sam","percentage_lost":2.5,"current_weight_lb":null,"absolute_change_lb":null,"photos":[]}]}}"""
        val type = object : TypeToken<ChallengeEnvelope<Challenge>>() {}.type
        val detail: Challenge = Gson().fromJson<ChallengeEnvelope<Challenge>>(json, type).data
        assertEquals("percentage_weight_loss", detail.type)
        assertEquals(0, detail.checkinDay)
        assertNull(detail.rankings.single().currentWeight)
    }

    @Test fun bodyIncludesExplicitNullForClears() {
        val body = challengeBody("notes" to null, "duration_seconds" to 65, "activity_date" to "2026-02-01")
        assertTrue(body.has("notes"))
        assertTrue(body.get("notes").isJsonNull)
        assertEquals(65, body.get("duration_seconds").asInt)
    }

    @Test fun stepsPayloadUsesServerStandingsAndResult() {
        val json = """{"success":true,"data":{"id":"c","name":"Steps","description":null,"challenge_type":"cumulative_steps","activity":null,"activity_description":null,"start_date":"2026-12-01","deadline":"2026-12-03","target_distance_miles":null,"required_workouts_per_week":null,"weekly_checkin_day":null,"target_weight_loss_percent":null,"competition_mode":"first_to_goal","target_steps":10000,"status":"completed","today":"2026-12-04","participants":[{"user_id":"u","display_name":"Sam","email":"s@example.com","total_steps":12000,"rank":1,"daily_average_steps":4000,"steps_behind_leader":0,"recorded_days":2,"zero_step_days":1,"unreported_elapsed_days":1,"goal_percent_complete":100,"steps_to_goal":0,"goal_reached_on":"2026-12-02"}],"competition_result":{"status":"decided","winner_ids":["u"],"winning_date":"2026-12-02","leading_steps":12000}}}"""
        val type = object : TypeToken<ChallengeEnvelope<Challenge>>() {}.type
        val detail = Gson().fromJson<ChallengeEnvelope<Challenge>>(json, type).data
        assertEquals("first_to_goal", detail.competitionMode)
        assertEquals(10000, detail.targetSteps)
        assertEquals("decided", detail.competitionResult?.status)
        assertEquals(listOf("u"), detail.competitionResult?.winnerIds)
        assertEquals(12000L, detail.participants.single().totalSteps)
        assertEquals(4000L, detail.participants.single().dailyAverageSteps)
        assertEquals("2026-12-02", detail.participants.single().goalReachedOn)
        assertEquals("12,000", stepsLabel(detail.competitionResult?.leadingSteps))
    }

    @Test fun stepsEntryContractAndUnsupportedType() {
        val entry = Gson().fromJson("""{"id":"e","user_id":"u","display_name":null,"email":"u@example.com","activity_date":"2026-12-01","distance_miles":null,"workout_details":null,"duration_seconds":null,"step_count":0,"notes":"Rest","photos":[]}""", ChallengeEntry::class.java)
        assertEquals(0, entry.stepCount)
        assertEquals("0", stepsLabel(entry.stepCount?.toLong()))
        assertEquals(0, wholeSteps("0"))
        assertEquals(2147483647, wholeSteps("2147483647"))
        assertNull(wholeSteps("2147483648"))
        assertNull(wholeSteps("1.5"))
        assertNull(wholeSteps("0", false))
        assertEquals("unsupported", challengePresentation("future_challenge"))
        assertEquals("cumulative_steps", challengePresentation("cumulative_steps"))
        val body = challengeBody("activity_date" to "2026-12-01", "step_count" to wholeSteps("0"), "notes" to null)
        assertFalse(body.has("distance_miles"))
        assertFalse(body.has("duration_seconds"))
        assertEquals(0, body.get("step_count").asInt)
    }

    @Test fun consentDefaultsArePrivate() {
        val consent = WeightConsent()
        assertFalse(consent.sharePercentage)
        assertFalse(consent.shareCurrentWeight)
        assertFalse(consent.shareAbsoluteChange)
    }

    @Test fun activityInputsRespectBackendBounds() {
        assertEquals(864000, durationSeconds("240", "0", "0"))
        assertNull(durationSeconds("0", "60", "0"))
        assertNull(durationSeconds("x", "1", "0"))
        assertEquals(1.01, parsedDecimal("1.01", 100000.0)!!, 0.0)
        assertNull(parsedDecimal("0", 100000.0))
        assertNull(parsedDecimal("1.001", 100000.0))
    }

    @Test fun failedPhotosRetainOriginalPositionsForRetry() = runBlocking {
        val uploaded = mutableListOf<String>()
        val first = failedUploads(listOf("first", "second", "third").withIndex().toList()) { photo ->
            if (photo == "second") error("upload failed")
            uploaded += photo
        }
        assertEquals(listOf(1), first.map { it.index })
        assertEquals(listOf("first", "third"), uploaded)
        val retry = failedUploads(first) { uploaded += it }
        assertTrue(retry.isEmpty())
        assertEquals(listOf("first", "third", "second"), uploaded)
    }

    @Test fun inactiveExistingParticipantRemainsVisibleForRemoval() {
        fun user(id: String, active: Boolean) = EnrolledUser(id, id, "$id@example.com", null, "member", active, emptyList(), null)
        val visible = visibleChallengeUsers(listOf(user("active", true), user("existing", false), user("other", false)), setOf("existing"))
        assertEquals(listOf("active", "existing"), visible.map { it.id })
    }

    @Test fun challengePresentationUsesAuthorizedTotalsAndServerDate() {
        val people = listOf(
            ChallengeParticipant("a", "Alex", "a@example.com", totalMiles = 12.25),
            ChallengeParticipant("b", null, "b@example.com", totalMiles = 3.5)
        )
        assertEquals(15.75, combinedMiles(people), 0.0)
        assertEquals("b@example.com", people[1].label)
        assertEquals(2L, countdown("2026-12-07", "2026-12-05"))
        assertNull(countdown("2026-12-05", "2026-12-05"))
        assertEquals(1f, progressFraction(120.0), 0f)
        assertEquals(0f, progressFraction(null), 0f)
        assertEquals("8:00/mi", paceLabel(3.0, 1440))
        assertNull(paceLabel(0.0, 1440))
        val entries = listOf(
            ChallengeEntry("new", "a", "Alex", "a@example.com", "2026-12-05", 3.0, null, 1440, null),
            ChallengeEntry("same", "b", null, "b@example.com", "2026-12-05", 1.0, null, null, null),
            ChallengeEntry("old", "a", "Alex", "a@example.com", "2026-12-04", 2.0, null, null, null)
        )
        assertEquals(listOf("2026-12-05", "2026-12-04"), groupEntriesByDate(entries).keys.toList())
        assertEquals(listOf("new", "same"), groupEntriesByDate(entries).getValue("2026-12-05").map { it.id })
    }
}
