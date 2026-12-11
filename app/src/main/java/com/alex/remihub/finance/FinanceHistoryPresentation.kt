package com.alex.remihub.finance

import java.time.YearMonth

internal fun orderedHistory(points: List<FinanceHistoryPoint>): List<FinanceHistoryPoint> =
    points.sortedBy { it.snapshotMonth }

internal fun adjacentSnapshotMonths(earlier: String, later: String): Boolean = runCatching {
    YearMonth.parse(later.take(7)) == YearMonth.parse(earlier.take(7)).plusMonths(1)
}.getOrDefault(false)

internal fun snapshotStatus(status: String): String =
    if (status == "success") "Complete" else "${status.replace('_', ' ')} · may be incomplete"

internal fun lastSuccessfulMonth(points: List<FinanceHistoryPoint>): String? =
    points.lastOrNull { it.status == "success" }?.snapshotMonth

internal fun showEmptyHistory(loaded: Boolean, points: List<FinanceHistoryPoint>, error: String?): Boolean =
    loaded && error == null && points.isEmpty()
