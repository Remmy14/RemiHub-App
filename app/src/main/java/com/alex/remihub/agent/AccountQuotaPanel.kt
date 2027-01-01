package com.alex.remihub.agent

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.Duration
import kotlinx.coroutines.delay

private const val WEEK_MILLIS = 7L * 24L * 60L * 60L * 1000L

internal fun weeklyPairSideBySide(width: Dp): Boolean = width >= 540.dp

internal fun weeklyChartDescription(pace: QuotaPace, actualRemaining: Int): String =
    "Weekly target curve from 100 to 0 percent remaining. Current target " +
        "${QuotaPaceMath.points(pace.targetRemaining)} percent; current actual $actualRemaining percent. No actual history is shown."

internal fun weeklyComparison(window: CodexQuotaWindow, quota: CodexQuota?, error: String?,
    loading: Boolean, preference: PacePreferenceState, now: Instant): QuotaPace? =
    if (!loading && preference.paceReady) QuotaPaceMath.forWindow(window, quota, error, preference.points, now) else null

@Composable
private fun quotaClock(sampleNow: Instant?): Instant {
    val now by produceState(initialValue = sampleNow ?: Instant.now(), key1 = sampleNow) {
        if (sampleNow != null) value = sampleNow
        else while (true) { value = Instant.now(); delay(30_000) }
    }
    return now
}

@Composable
private fun QuotaProgress(remaining: Int, target: Double?, name: String) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(8.dp)) {
        LinearProgressIndicator(progress = remaining / 100f, modifier = Modifier.fillMaxWidth().height(8.dp)
            .semantics { contentDescription = "$name quota: $remaining percent remaining" })
        if (target != null) Box(modifier = Modifier.offset(x = (maxWidth - 2.dp) * (target / 100.0).toFloat())
            .width(2.dp).height(8.dp).background(MaterialTheme.colorScheme.onSurface)
            .semantics { contentDescription = "$name target ${QuotaPaceMath.points(target)} percent remaining" })
    }
}

@Composable
fun AccountQuotaPanel(quota: CodexQuota?, error: String?, loading: Boolean,
    preference: PacePreferenceState, sampleNow: Instant? = null) {
    QuotaPanelContent(quota, error, loading, preference, quotaClock(sampleNow))
}

@Composable
internal fun QuotaPanelContent(quota: CodexQuota?, error: String?, loading: Boolean,
    preference: PacePreferenceState, now: Instant) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Account quota", style = MaterialTheme.typography.titleLarge)
            if (loading && quota == null) Text("Loading quota…")
            if (error != null) Text("Quota refresh failed: $error. Showing previously loaded data where available.",
                color = MaterialTheme.colorScheme.error)
            if (preference.error != null) Text("Pace preference unavailable. Retry in Settings.",
                color = MaterialTheme.colorScheme.error)
            if (quota == null && !loading) Text("Pace unavailable · Quota information unavailable. Refresh to try again.")
            if (quota != null) {
                val reliable = !loading && QuotaPaceMath.reliable(quota, error, now)
                Text(if (reliable) "Quota status: ${quota.status.replace('_', ' ')}" else "Historical or unavailable quota data",
                    style = MaterialTheme.typography.titleMedium)
                if (quota.buckets.isEmpty()) Text("Pace unavailable · No quota windows reported. Refresh to check again.")
                quota.buckets.forEach { bucket ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(bucket.limitName ?: bucket.limitId ?: "Codex limit", style = MaterialTheme.typography.titleMedium)
                        Text("Plan: ${bucket.planType ?: "Unavailable"}" + (bucket.modelSlug?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall)
                        if (bucket.windows.isEmpty()) Text("No windows reported")
                        bucket.windows.forEach { window ->
                            if (window.durationMinutes == 10_080) WeeklyQuotaPair(window, quota, error, loading, preference, now)
                            else QuotaWindowPanel(window, quota, error, loading, preference, now)
                        }
                        CodexUsagePresentation.credits(bucket.credits)?.let { Text("Additional usage: $it") }
                    }
                }
                Text("Last successful collection: ${CodexUsagePresentation.localTime(quota.collectedAt)} · ${CodexUsagePresentation.freshness(quota.collectedAt, now)}",
                    style = MaterialTheme.typography.bodySmall)
                quota.lastAttemptAt?.let { Text("Last attempt: ${CodexUsagePresentation.localTime(it)}", style = MaterialTheme.typography.bodySmall) }
                quota.accountId?.takeIf { it.isNotBlank() }?.let { Text("Account: $it", style = MaterialTheme.typography.bodySmall) }
                quota.availableResetCredits?.let { Text("Available reset credits: ${CodexUsagePresentation.number(it)}", style = MaterialTheme.typography.bodySmall) }
                quota.ordinaryUsageAllowed?.let { Text("Ordinary usage: ${if (it) "Allowed" else "Not allowed"}", style = MaterialTheme.typography.bodySmall) }
                quota.errorCode?.let { Text("Collector error: $it", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun QuotaWindowPanel(window: CodexQuotaWindow, quota: CodexQuota, error: String?, loading: Boolean,
    preference: PacePreferenceState, now: Instant) {
    val remaining = window.usedPercent?.takeIf { it in 0..100 && window.status == "available" }
        ?.let { 100 - it }
    val pace = if (!loading && preference.paceReady) QuotaPaceMath.forWindow(window, quota, error, preference.points, now) else null
    val name = CodexUsagePresentation.windowName(window)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(name, style = MaterialTheme.typography.titleSmall)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(remaining?.let { "$it% remaining" } ?: "Allowance unavailable", modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(pace?.label ?: "Pace unavailable", style = MaterialTheme.typography.labelLarge)
        }
        if (pace != null) Text("Target ${QuotaPaceMath.points(pace.targetRemaining)}% remaining · ${pace.deviationText()} · ±${preference.points} points",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (remaining != null) QuotaProgress(remaining, pace?.targetRemaining, name)
        Text("Resets: ${CodexUsagePresentation.localTime(window.resetAt)} · ${CodexUsagePresentation.countdown(window.resetAt, now)}",
            style = MaterialTheme.typography.bodySmall)
    }
}

internal data class WeeklyChartPlot(val target: List<Pair<Float, Float>>, val actual: Pair<Float, Float>)

/** Fractions of the plot size. The only historical path is the fixed weekly target. */
internal fun weeklyChartPlot(resetAt: String?, now: Instant, actualRemaining: Int): WeeklyChartPlot? {
    if (actualRemaining !in 0..100) return null
    val reset = resetAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
    val elapsed = runCatching { Duration.between(reset.minusMillis(WEEK_MILLIS), now).toMillis() }.getOrNull() ?: return null
    if (elapsed < 0 || elapsed >= WEEK_MILLIS) return null
    return WeeklyChartPlot(
        target = (0..7).map { day ->
            day / 7f to (1f - (QuotaPaceMath.weeklyTarget(day * WEEK_MILLIS / 7) ?: return null).toFloat() / 100f)
        },
        actual = elapsed.toFloat() / WEEK_MILLIS.toFloat() to (1f - actualRemaining / 100f)
    )
}

@Composable
private fun WeeklyQuotaPair(window: CodexQuotaWindow, quota: CodexQuota, error: String?, loading: Boolean,
    preference: PacePreferenceState, now: Instant) {
    val remaining = window.usedPercent?.takeIf { it in 0..100 && window.status == "available" }?.let { 100 - it }
    val pace = weeklyComparison(window, quota, error, loading, preference, now)
    val plot = if (pace != null && remaining != null) weeklyChartPlot(window.resetAt, now, remaining) else null
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        if (weeklyPairSideBySide(maxWidth)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(1.25f)) { WeeklyUsageCard(window, remaining, now) }
                Box(modifier = Modifier.weight(0.75f)) { WeeklyBurndownCard(pace, plot, preference.points, window, now) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WeeklyUsageCard(window, remaining, now)
                WeeklyBurndownCard(pace, plot, preference.points, window, now)
            }
        }
    }
}

@Composable
private fun WeeklyUsageCard(window: CodexQuotaWindow, remaining: Int?, now: Instant) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Weekly Usage", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(remaining?.let { "$it% remaining" } ?: "Allowance unavailable",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (remaining != null) {
                QuotaProgress(remaining, null, "Weekly Usage")
                Text("${100 - remaining}% used", style = MaterialTheme.typography.bodySmall)
            }
            Text("Resets: ${CodexUsagePresentation.localTime(window.resetAt)} · ${CodexUsagePresentation.countdown(window.resetAt, now)}",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun WeeklyBurndownCard(pace: QuotaPace?, plot: WeeklyChartPlot?, tolerance: Int,
    window: CodexQuotaWindow, now: Instant) {
    val expired = window.resetAt?.let { runCatching { !Instant.parse(it).isAfter(now) }.getOrDefault(false) } ?: false
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Burndown", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (pace != null && plot != null) {
                val actual = 100 - (window.usedPercent ?: 0)
                val description = weeklyChartDescription(pace, actual)
                val pathColor = MaterialTheme.colorScheme.onSurfaceVariant
                val dotColor = MaterialTheme.colorScheme.primary
                Canvas(modifier = Modifier.fillMaxWidth().height(72.dp).semantics { contentDescription = description }) {
                    val inset = 6.dp.toPx()
                    val chartWidth = size.width - inset * 2
                    val chartHeight = size.height - inset * 2
                    val path = Path()
                    plot.target.forEachIndexed { index, (x, y) ->
                        val point = Offset(inset + x * chartWidth, inset + y * chartHeight)
                        if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                    }
                    drawPath(path, pathColor, style = Stroke(width = 2.dp.toPx()))
                    drawCircle(dotColor, radius = 5.dp.toPx(),
                        center = Offset(inset + plot.actual.first * chartWidth,
                            inset + plot.actual.second * chartHeight))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Start", style = MaterialTheme.typography.labelSmall)
                    Text("Reset", style = MaterialTheme.typography.labelSmall)
                }
                Text("Target path · dot is current remaining", style = MaterialTheme.typography.bodySmall)
                Text(pace.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text("Target now ${QuotaPaceMath.points(pace.targetRemaining)}% remaining",
                    style = MaterialTheme.typography.bodySmall)
                Text("Remaining is ${pace.deviationText().replaceFirstChar { it.lowercase() }} · ±$tolerance points on pace",
                    style = MaterialTheme.typography.bodySmall)
            } else {
                Text(if (expired) "Awaiting refreshed quota after reset."
                    else "Comparison available after a fresh weekly reading and pace preference.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
