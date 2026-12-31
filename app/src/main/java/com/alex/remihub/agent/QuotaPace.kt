package com.alex.remihub.agent

import java.time.Duration
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt

data class QuotaPace(val targetRemaining: Double, val deviationPoints: Double, val label: String) {
    val idealRemaining: Int get() = targetRemaining.roundToInt()
    fun deviationText(): String = when {
        abs(deviationPoints) < 0.000001 -> "At target"
        deviationPoints > 0 -> "${QuotaPaceMath.points(abs(deviationPoints))} points below target"
        else -> "${QuotaPaceMath.points(abs(deviationPoints))} points above target"
    }
}

object QuotaPaceMath {
    const val DEFAULT_RANGE = 2
    private const val DAY_MILLIS = 86_400_000L
    private const val WEEK_MILLIS = 7 * DAY_MILLIS
    private val weeklyTargets = intArrayOf(100, 75, 50, 30, 20, 15, 10, 0)

    fun points(value: Double): String = java.text.DecimalFormat("0.##").format(value)

    fun parseRange(text: String): Int? =
        if (text.matches(Regex("(?:0|[1-9][0-9]*)"))) text.toIntOrNull()?.takeIf { it in 0..100 } else null

    fun weeklyTarget(elapsedMillis: Long): Double? {
        if (elapsedMillis !in 0..WEEK_MILLIS) return null
        if (elapsedMillis == WEEK_MILLIS) return 0.0
        val day = (elapsedMillis / DAY_MILLIS).toInt()
        val fraction = (elapsedMillis % DAY_MILLIS).toDouble() / DAY_MILLIS
        return weeklyTargets[day] + (weeklyTargets[day + 1] - weeklyTargets[day]) * fraction
    }

    fun reliable(quota: CodexQuota?, error: String?, now: Instant): Boolean {
        val reading = quota ?: return false
        if (reading.status != "available" || error != null) return false
        val collected = reading.collectedAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return false
        val age = Duration.between(collected, now)
        return !age.isNegative && age <= Duration.ofMinutes(15) &&
            (reading.freshnessSeconds == null || reading.freshnessSeconds in 0..900)
    }

    fun forWindow(window: CodexQuotaWindow, quota: CodexQuota?, error: String?, range: Int, now: Instant): QuotaPace? {
        if (!reliable(quota, error, now) || window.status != "available" || range !in 0..100) return null
        val used = window.usedPercent?.takeIf { it in 0..100 } ?: return null
        val durationMinutes = window.durationMinutes ?: return null
        if (durationMinutes != 10_080 && durationMinutes != 300) return null
        val reset = window.resetAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
        val remainingMillis = runCatching { Duration.between(now, reset).toMillis() }.getOrNull() ?: return null
        val durationMillis = durationMinutes.toLong() * 60_000
        if (remainingMillis <= 0 || remainingMillis > durationMillis) return null
        val target = if (durationMinutes == 10_080) weeklyTarget(WEEK_MILLIS - remainingMillis) ?: return null
            else (100.0 * remainingMillis / durationMillis).roundToInt().toDouble()
        val deviation = target - (100 - used)
        return QuotaPace(target, deviation, when {
            deviation > range -> "Over pace"
            deviation < -range -> if (durationMinutes == 10_080) "Under pace" else "Usage to spare"
            else -> "On pace"
        })
    }
}
