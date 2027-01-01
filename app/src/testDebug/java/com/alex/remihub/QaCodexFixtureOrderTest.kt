package com.alex.remihub

import com.alex.remihub.agent.PacePreferenceState
import com.alex.remihub.agent.weeklyChartPlot
import com.alex.remihub.agent.weeklyComparison
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QaCodexFixtureOrderTest {
    @Test fun syntheticLauncherStartsWithAgentAndKeepsServiceHealth() {
        val synthetic = qaCodexDefaultModules()
        assertEquals(Screen.Agent.route, synthetic.first().route)
        assertEquals(Screen.ServiceHealth.route, synthetic[1].route)
        assertTrue(synthetic.any { it.route == Screen.Challenges.route })
        assertEquals(Screen.Settings.route, synthetic.last().route)
        assertTrue(synthetic.first().defaultOrder < synthetic.last().defaultOrder)
        val production = defaultRemiHubModules(includeAgent = true)
        assertTrue(production.any { it.route == Screen.Agent.route })
        assertTrue(production.any { it.route == Screen.ServiceHealth.route })
        assertTrue(production.none { it.route == "codex_usage" })
    }

    @Test fun syntheticFirstViewLeadsWithRealWeeklyWindowAndKeepsScrollContent() {
        val now = Instant.parse("2026-12-30T12:00:00Z")
        val quota = syntheticQuota("Populated", now)!!
        assertEquals(2, quota.buckets.size)
        assertEquals("QA allowance", quota.buckets.first().limitName)
        assertTrue(quota.buckets.first().credits != null)
        assertEquals(listOf("weekly", "five_hour", "unavailable"),
            quota.buckets.first().windows.map { it.name })
        assertTrue(quota.buckets[1].limitName!!.length > quota.buckets.first().limitName!!.length)
        val weekly = quota.buckets.first().windows.first()
        assertEquals(10_080, weekly.durationMinutes ?: -1)
        val pace = weeklyComparison(weekly, quota, null, false, PacePreferenceState(confirmed = true), now)!!
        assertEquals("Under pace", pace.label)
        assertEquals(75.0, pace.targetRemaining, 0.0001)
        val plot = weeklyChartPlot(weekly.resetAt, now, 87)!!
        assertEquals(8, plot.target.size)
        assertEquals(1f / 7f, plot.actual.first, 0.0001f)
        assertEquals("stale", syntheticQuota("Stale", now)!!.status)
        assertEquals("unavailable", syntheticQuota("Unavailable", now)!!.status)
        assertEquals("available", syntheticQuota("Recovery", now)!!.status)
    }
}
