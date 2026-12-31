package com.alex.remihub.agent

import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt

data class QuotaPace(val idealRemaining: Int, val label: String)

object QuotaPaceMath {
    const val DEFAULT_RANGE = 2

    fun parseRange(text: String): Int? =
        if (text.matches(Regex("(?:0|[1-9][0-9]*)"))) text.toIntOrNull()?.takeIf { it in 0..100 } else null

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
        val duration = window.durationMinutes?.takeIf { it > 0 } ?: return null
        val reset = window.resetAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
        val remainingMillis = Duration.between(now, reset).toMillis()
        val durationMillis = duration.toLong() * 60_000
        if (remainingMillis <= 0 || remainingMillis > durationMillis) return null
        val ideal = (100.0 * remainingMillis / durationMillis).roundToInt()
        val actual = 100 - used
        return QuotaPace(ideal, when {
            actual < ideal - range -> "Over pace"
            actual > ideal + range -> "Usage to spare"
            else -> "On pace"
        })
    }
}
