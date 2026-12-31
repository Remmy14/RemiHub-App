package com.alex.remihub.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class QuotaPaceMathTest {
    private val now = Instant.parse("2026-12-30T12:00:00Z")

    private fun quota(status: String = "available", ageSeconds: Long = 0, buckets: List<CodexQuotaBucket> = emptyList()) =
        CodexQuota(status, "synthetic", now.minusSeconds(ageSeconds).toString(), null, null, null,
            ageSeconds.toInt(), buckets, null, null)

    private fun window(duration: Int = 300, used: Int? = 18, resetMinutes: Long = 255) =
        CodexQuotaWindow("example", used, null, duration, now.plusSeconds(resetMinutes * 60).toString(), "available")

    @Test fun fiveHourAndWeeklyRoundingAndInclusiveBoundaries() {
        assertEquals(85, QuotaPaceMath.forWindow(window(), quota(), null, 2, now)?.idealRemaining)
        assertEquals(85, QuotaPaceMath.forWindow(window(10080, 13, 8568), quota(), null, 2, now)?.idealRemaining)
        assertEquals("Over pace", QuotaPaceMath.forWindow(window(used = 18), quota(), null, 2, now)?.label)
        assertEquals("On pace", QuotaPaceMath.forWindow(window(used = 17), quota(), null, 2, now)?.label)
        assertEquals("On pace", QuotaPaceMath.forWindow(window(used = 13), quota(), null, 2, now)?.label)
        assertEquals("Usage to spare", QuotaPaceMath.forWindow(window(used = 12), quota(), null, 2, now)?.label)
        assertEquals("On pace", QuotaPaceMath.forWindow(window(used = 18), quota(), null, 3, now)?.label)
        assertEquals(85, QuotaPaceMath.forWindow(window(resetMinutes = 254), quota(), null, 2, now)?.idealRemaining)
        assertEquals(84, QuotaPaceMath.forWindow(window(resetMinutes = 253), quota(), null, 2, now)?.idealRemaining)
    }

    @Test fun rangeParsingAndReliability() {
        for (value in listOf("0", "2", "100")) assertEquals(value.toInt(), QuotaPaceMath.parseRange(value))
        for (value in listOf("", "-1", "101", "1.5", " 2", "02", "999999999999999999"))
            assertNull(QuotaPaceMath.parseRange(value))
        assertTrue(QuotaPaceMath.reliable(quota(ageSeconds = 900), null, now))
        assertFalse(QuotaPaceMath.reliable(quota(ageSeconds = 901), null, now))
        assertFalse(QuotaPaceMath.reliable(quota(status = "stale"), null, now))
        assertFalse(QuotaPaceMath.reliable(quota(), "failed", now))
        assertFalse(QuotaPaceMath.reliable(quota(ageSeconds = -1), null, now))
        assertTrue(QuotaPaceMath.reliable(quota(), null, now)) // successful refresh recovers
    }

    @Test fun invalidAndExpiredWindowsHaveNoPace() {
        assertNull(QuotaPaceMath.forWindow(window(used = -1), quota(), null, 2, now))
        assertNull(QuotaPaceMath.forWindow(window(used = 101), quota(), null, 2, now))
        assertNull(QuotaPaceMath.forWindow(window(duration = 0), quota(), null, 2, now))
        assertNull(QuotaPaceMath.forWindow(window(resetMinutes = 0), quota(), null, 2, now))
        assertNull(QuotaPaceMath.forWindow(window(resetMinutes = 301), quota(), null, 2, now))
        assertNull(QuotaPaceMath.forWindow(window(), quota(status = "collection_failed"), null, 2, now))
        assertTrue(quota().buckets.isEmpty())
    }
}
