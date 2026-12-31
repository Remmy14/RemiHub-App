package com.alex.remihub.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class QuotaPaceMathTest {
    private val now = Instant.parse("2026-12-30T12:00:00Z")
    private val day = 86_400_000L

    private fun quota(status: String = "available", ageSeconds: Long = 0) =
        CodexQuota(status, "synthetic", now.minusSeconds(ageSeconds).toString(), null, null, null,
            ageSeconds.toInt(), emptyList(), null, null)

    private fun window(used: Int? = 25, remainingMinutes: Long = 6L * 24 * 60,
        duration: Int = 10_080, status: String = "available") =
        CodexQuotaWindow("weekly", used, null, duration,
            now.plusSeconds(remainingMinutes * 60).toString(), status)

    @Test fun weeklyTargetsAndFractionalInterpolation() {
        val targets = listOf(100.0, 75.0, 50.0, 30.0, 20.0, 15.0, 10.0, 0.0)
        targets.forEachIndexed { dayIndex, target ->
            assertEquals(target, QuotaPaceMath.weeklyTarget(dayIndex * day)!!, 0.00000001)
        }
        assertEquals(74.9479166667, QuotaPaceMath.forWindow(window(remainingMinutes = 5L * 24 * 60 + 23 * 60 + 57),
            quota(), null, 2, now)!!.targetRemaining, 0.0000001)
        assertNull(QuotaPaceMath.weeklyTarget(-1))
        assertNull(QuotaPaceMath.weeklyTarget(7 * day + 1))
    }

    @Test fun inclusiveBandUsesUnroundedDeviation() {
        assertEquals("Over pace", QuotaPaceMath.forWindow(window(used = 28), quota(), null, 2, now)?.label)
        for (remaining in 73..77) assertEquals("On pace",
            QuotaPaceMath.forWindow(window(used = 100 - remaining), quota(), null, 2, now)?.label)
        assertEquals("Under pace", QuotaPaceMath.forWindow(window(used = 22), quota(), null, 2, now)?.label)
        val fractional = QuotaPaceMath.forWindow(window(used = 27, remainingMinutes = 5L * 24 * 60 + 23 * 60 + 57),
            quota(), null, 2, now)!!
        assertEquals("On pace", fractional.label)
        assertEquals(1.9479166667, fractional.deviationPoints, 0.0000001)
    }

    @Test fun resetReanchorsOnlyFromNewConfirmedReset() {
        assertNull(QuotaPaceMath.forWindow(window(remainingMinutes = 0), quota(), null, 2, now))
        assertNull(QuotaPaceMath.forWindow(window(remainingMinutes = -1), quota(), null, 2, now))
        assertNull(QuotaPaceMath.forWindow(window(remainingMinutes = 10_081), quota(), null, 2, now))
        assertEquals(100.0, QuotaPaceMath.forWindow(window(used = 0, remainingMinutes = 10_080),
            quota(), null, 2, now)!!.targetRemaining, 0.0)
    }

    @Test fun rangeParsingReliabilityAndUnsupportedData() {
        for (value in listOf("0", "2", "100")) assertEquals(value.toInt(), QuotaPaceMath.parseRange(value))
        for (value in listOf("", "-1", "101", "1.5", " 2", "02", "999999999999999999"))
            assertNull(QuotaPaceMath.parseRange(value))
        assertTrue(QuotaPaceMath.reliable(quota(ageSeconds = 900), null, now))
        assertFalse(QuotaPaceMath.reliable(quota(ageSeconds = 901), null, now))
        assertFalse(QuotaPaceMath.reliable(quota(status = "stale"), null, now))
        assertFalse(QuotaPaceMath.reliable(quota(), "failed", now))
        assertFalse(QuotaPaceMath.reliable(quota(ageSeconds = -1), null, now))
        assertNull(QuotaPaceMath.forWindow(window(used = -1), quota(), null, 2, now))
        assertNull(QuotaPaceMath.forWindow(window(used = 101), quota(), null, 2, now))
        assertEquals("Usage to spare", QuotaPaceMath.forWindow(window(used = 10, remainingMinutes = 255,
            duration = 300), quota(), null, 2, now)?.label)
        assertEquals(85.0, QuotaPaceMath.forWindow(window(used = 18, remainingMinutes = 255,
            duration = 300), quota(), null, 2, now)!!.targetRemaining, 0.0)
        assertNull(QuotaPaceMath.forWindow(window(duration = 60), quota(), null, 2, now))
        assertNull(QuotaPaceMath.forWindow(window(status = "unavailable"), quota(), null, 2, now))
        assertNull(QuotaPaceMath.forWindow(window(), quota(status = "collection_failed"), null, 2, now))
    }
}
