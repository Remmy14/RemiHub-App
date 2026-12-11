package com.alex.remihub.race

import java.util.Locale
import kotlin.math.roundToLong

/** A positive movement means the driver finished ahead of their starting position. */
fun positionMovement(start: Int?, finish: Int?): String? {
    if (start == null || finish == null || start <= 0 || finish <= 0) return null
    val change = start - finish
    return "${if (change > 0) "+" else ""}$change"
}

data class AverageComparison(
    val draft: String,
    val final: String,
    val change: String,
    val direction: String
)

fun averageComparison(status: String?, original: Number?, final: Number?): AverageComparison? {
    if (status != "RACE_COMPLETED") return null
    val start = original?.toDouble() ?: return null
    val end = final?.toDouble() ?: return null
    if (!start.isFinite() || !end.isFinite() || start < 0 || end < 0) return null
    if (start > Long.MAX_VALUE / 100.0 || end > Long.MAX_VALUE / 100.0) return null
    val startCents = (start * 100).roundToLong()
    val endCents = (end * 100).roundToLong()
    val difference = startCents - endCents
    return AverageComparison(
        formatCents(startCents), formatCents(endCents),
        formatCents(kotlin.math.abs(difference)),
        when {
            difference > 0 -> "better"
            difference < 0 -> "worse"
            else -> "equal"
        }
    )
}

private fun formatCents(cents: Long): String = String.format(Locale.US, "%.2f", cents / 100.0)

fun savedAvailableDrivers(drivers: List<Driver>, savedNumbers: Set<String>): List<Driver> =
    drivers.filter { it.takenBy.isNullOrBlank() && it.number in savedNumbers }

fun draftOverviewLabel(status: DraftStatus?): String = when (status?.status) {
    null, "NOT_INITIALIZED" -> "Draft setup pending"
    "DRAFT_READY" -> "Draft ready"
    "PRE_RACE", "RACE_ACTIVE", "RACE_COMPLETED" -> "Draft completed"
    else -> "On the clock"
}

fun companionParticipants(
    status: DraftStatus?, assignments: PoolAssignments, draftOrder: List<DraftSlot> = emptyList()
): List<String> =
    (draftOrder.sortedBy { it.position }.map { it.name } + status?.participants.orEmpty() + assignments.keys)
        .filter { it.isNotBlank() }.distinct()

fun orderedRecentPicks(status: DraftStatus?, picks: List<RecentPick>): List<RecentPick> =
    if (status?.status in setOf("PRE_RACE", "RACE_ACTIVE", "RACE_COMPLETED"))
        picks.sortedBy { it.pick_number } else picks
