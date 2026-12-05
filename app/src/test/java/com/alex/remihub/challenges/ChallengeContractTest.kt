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
}
