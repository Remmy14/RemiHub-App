package com.alex.remihub.agent

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class AgentStatisticsContractTest {
    @Test fun parsesCoverageAndIndependentLifetimePeriod() {
        val json = """{"success":true,"data":{"period":"all","summary":{"cards_completed":0,"period_token_consumption":{"total_tokens":null,"coverage":"unavailable","available_execution_count":0}},"coverage":{"status":"partial","earliest_observed_activity_at":"2026-01-01T01:00:00Z","metrics":{"cards_completed":"complete"},"notes":["Retained history"]},"activity":[{"date":"2025-12-31","completed_cards":0,"cards_created":0,"total_tokens":null,"token_data_status":"unavailable"}]}}"""
        val data = Gson().fromJson(json, StatisticsEnvelope::class.java).data
        assertEquals("all", data.period)
        assertEquals("0", statisticsValue(data.summary.cardsCompleted, data.coverage.metrics["cards_completed"]))
        assertEquals("Unavailable", statisticsValue(data.summary.periodTokenConsumption.totalTokens, data.summary.periodTokenConsumption.coverage))
        assertEquals("partial", data.coverage.status)
        assertEquals("2025-12-31", observedDate(data.coverage.earliestObservedActivityAt))
        assertEquals("unavailable", activityStatus("2025-12-30", "2025-12-31", "2026-01-01", false))
        assertEquals("future", activityStatus("2026-01-02", "2025-12-31", "2026-01-01", false))
    }
}
