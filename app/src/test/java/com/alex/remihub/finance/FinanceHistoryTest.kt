package com.alex.remihub.finance

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceHistoryTest {
    private fun point(month: String, status: String = "success") =
        FinanceHistoryPoint(month, month, 150.0, 50.0, 100.0, status)

    @Test fun historyUsesPersistedTotalsAndStatus() {
        val response = """[{"snapshot_id":"one","snapshot_month":"2026-10-01","total_assets":150.0,
            "total_liabilities":50.0,"net_worth":100.0,"status":"partial"}]"""
        val rows = Gson().fromJson(response, Array<FinanceHistoryPoint>::class.java).toList()
        assertEquals(150.0, rows.single().totalAssets, 0.0)
        assertEquals(50.0, rows.single().totalLiabilities, 0.0)
        assertEquals(100.0, rows.single().netWorth, 0.0)
        assertEquals("partial · may be incomplete", snapshotStatus(rows.single().status))
    }

    @Test fun historySortsAndDoesNotConnectMissingMonths() {
        val rows = orderedHistory(listOf(point("2026-03-01"), point("2026-01-01"), point("2026-02-01", "partial")))
        assertEquals(listOf("2026-01-01", "2026-02-01", "2026-03-01"), rows.map { it.snapshotMonth })
        assertTrue(adjacentSnapshotMonths(rows[0].snapshotMonth, rows[1].snapshotMonth))
        assertFalse(adjacentSnapshotMonths("2026-01-01", "2026-03-01"))
        assertEquals("2026-03-01", lastSuccessfulMonth(rows))
        assertEquals("Complete", snapshotStatus("success"))
        assertNull(lastSuccessfulMonth(listOf(point("2026-02-01", "partial"))))
        assertNull(lastSuccessfulMonth(emptyList()))
    }

    @Test fun failedRetryDoesNotClaimEmptyHistory() {
        val empty = emptyList<FinanceHistoryPoint>()
        assertTrue(showEmptyHistory(loaded = true, points = empty, error = null))
        assertFalse(showEmptyHistory(loaded = false, points = empty, error = "Unavailable"))
        assertFalse(showEmptyHistory(loaded = true, points = empty, error = "Unavailable"))
    }
}
