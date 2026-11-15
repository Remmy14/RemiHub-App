package com.alex.remihub.agent

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class CodexUsagePresentationTest {
    @Test fun quotaBarsDepleteFromFullToEmpty() {
        assertEquals(100, CodexUsageMath.remaining(0, "available"))
        assertEquals(65, CodexUsageMath.remaining(35, "available"))
        assertEquals(0, CodexUsageMath.remaining(100, "available"))
        assertNull(CodexUsageMath.remaining(null, "available"))
        assertNull(CodexUsageMath.remaining(35, "unavailable"))
    }

    @Test fun creditsAndNullQuotaMetadataAreReadable() {
        val quota = Gson().fromJson("""{"data":{"status":"stale","source":"collector","collected_at":null,
          "account_id":null,"freshness_seconds":null,"buckets":[{"windows":[],"credits":null}],"metric_statuses":{}}}""",
            CodexQuotaResponse::class.java)
        assertNull(quota.data.accountId)
        assertNull(quota.data.buckets.single().credits)
        assertNull(CodexUsagePresentation.credits(null))
        assertEquals("No available balance", CodexUsagePresentation.credits(JsonParser.parseString("""{"balance":"0","unlimited":false,"has_credits":false}""").asJsonObject))
        assertEquals("Unlimited additional usage", CodexUsagePresentation.credits(JsonParser.parseString("""{"unlimited":true}""").asJsonObject))
        val identified = Gson().fromJson("""{"data":{"status":"available","source":"collector","account_id":"account-1",
          "freshness_seconds":90,"buckets":[{"plan_type":"pro","windows":[],"credits":{"balance":"0","has_credits":false}}],"metric_statuses":{}}}""",
            CodexQuotaResponse::class.java)
        assertEquals("account-1", identified.data.accountId)
        assertEquals(90, identified.data.freshnessSeconds)
        assertEquals("pro", identified.data.buckets.single().planType)
    }

    @Test fun tokenValuesAndLocalTimesUseExplicitZone() {
        assertEquals("3,340,173", CodexUsagePresentation.number(3_340_173, Locale.US))
        assertEquals("Unavailable", CodexUsagePresentation.number(null, Locale.US))
        assertEquals(80L, CodexUsageMath.freshInput(100, 20))
        assertEquals(20.0, CodexUsageMath.cachedPercent(100, 20)!!, 0.001)
        assertNull(CodexUsageMath.freshInput(10, 20))
        assertEquals("Dec 31, 2025", CodexUsagePresentation.localDate("2026-01-01T02:00:00Z", ZoneId.of("America/New_York"), Locale.US))
        assertEquals("In 1h 0m", CodexUsagePresentation.countdown("2026-01-01T01:00:00Z", Instant.parse("2026-01-01T00:00:00Z")))
        assertEquals("Reset time reached; refresh quota", CodexUsagePresentation.countdown("2026-01-01T00:00:00Z", Instant.parse("2026-01-01T01:00:00Z")))
    }
}
