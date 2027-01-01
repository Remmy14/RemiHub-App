package com.alex.remihub.agent

import androidx.compose.ui.unit.dp
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeeklyBurndownTest {
    private val now = Instant.parse("2026-12-30T12:00:00Z")
    private val reset = now.plusSeconds(6L * 24 * 3600).toString()
    private val window = CodexQuotaWindow("weekly", 13, 87, 10_080, reset, "available")
    private val quota = CodexQuota("available", "synthetic", now.toString(), null, null, null, 0,
        listOf(CodexQuotaBucket("qa", "QA", null, null, listOf(window), null)), null, null)
    private val preference = PacePreferenceState(confirmed = true)

    @Test fun targetPathAndActualMarkerAreDistinct() {
        val plot = weeklyChartPlot(reset, now, 87)!!
        assertEquals(8, plot.target.size)
        assertEquals(0f, plot.target.first().second, 0.0001f)
        assertEquals(1f, plot.target.last().second, 0.0001f)
        assertEquals(1f / 7f, plot.actual.first, 0.0001f)
        assertEquals(.13f, plot.actual.second, 0.0001f)
        assertEquals(.25f, plot.target[1].second, 0.0001f)
        val pace = weeklyComparison(window, quota, null, false, preference, now)!!
        assertTrue(weeklyChartDescription(pace, 87).contains("No actual history is shown"))
        assertTrue(weeklyChartDescription(pace, 87).contains("current actual 87 percent"))
    }

    @Test fun comparisonsRequireFreshCompleteUnexpiredReading() {
        assertNotNull(weeklyComparison(window, quota, null, false, preference, now))
        assertNull(weeklyComparison(window, quota, null, true, preference, now))
        assertNull(weeklyComparison(window, quota.copy(status = "stale"), null, false, preference, now))
        assertNull(weeklyComparison(window, quota.copy(status = "collection_failed"), null, false, preference, now))
        assertNull(weeklyComparison(window, null, null, false, preference, now))
        assertNull(weeklyComparison(window, quota, "refresh failed", false, preference, now))
        assertNull(weeklyComparison(window.copy(status = "unavailable"), quota, null, false, preference, now))
        assertNull(weeklyComparison(window.copy(usedPercent = null), quota, null, false, preference, now))
        assertNull(weeklyComparison(window.copy(resetAt = now.toString()), quota, null, false, preference, now))
        assertNull(weeklyComparison(window, quota, null, false, preference.copy(confirmed = false), now))
        assertNotNull(weeklyComparison(window, quota.copy(collectedAt = now.toString()), null, false, preference, now))
        assertNull(weeklyChartPlot(now.toString(), now, 87))
    }

    @Test fun phoneStacksAndTabletPairs() {
        assertFalse(weeklyPairSideBySide(320.dp))
        assertFalse(weeklyPairSideBySide(539.dp))
        assertTrue(weeklyPairSideBySide(540.dp))
        assertTrue(weeklyPairSideBySide(800.dp))
    }
}
