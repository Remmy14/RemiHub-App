package com.alex.remihub.agent

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import kotlinx.coroutines.delay

@Composable
private fun quotaClock(sampleNow: Instant?): Instant {
    val now by produceState(initialValue = sampleNow ?: Instant.now(), key1 = sampleNow) {
        if (sampleNow != null) value = sampleNow
        else while (true) { value = Instant.now(); delay(30_000) }
    }
    return now
}

/** Used by the normal home tile and by the synthetic QA home. The clock updates presentation only. */
@Composable
fun WeeklyQuotaCard(
    quota: CodexQuota?, error: String?, loading: Boolean, preference: PacePreferenceState,
    onOpen: () -> Unit, onRetry: () -> Unit, sampleNow: Instant? = null
) {
    val now = quotaClock(sampleNow)
    val window = quota?.buckets?.flatMap { it.windows }?.firstOrNull { it.durationMinutes == 10_080 }
    val remaining = window?.let { item ->
        item.usedPercent?.takeIf { it in 0..100 && item.status == "available" }?.let { 100 - it }
    }
    val pace = if (preference.paceReady && window != null)
        QuotaPaceMath.forWindow(window, quota, error, preference.points, now) else null
    val resetPassed = window?.resetAt?.let { runCatching { !Instant.parse(it).isAfter(now) }.getOrDefault(false) } ?: false
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Codex Usage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(remaining?.let { "$it%" } ?: if (loading) "Loading…" else "—",
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("weekly remaining", style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(bottom = 4.dp))
            }
            if (remaining != null) QuotaProgress(remaining, pace?.targetRemaining, "Weekly")
            if (pace != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Target ${QuotaPaceMath.points(pace.targetRemaining)}%",
                        style = MaterialTheme.typography.bodySmall)
                    Text(pace.label, style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold)
                }
                Text(pace.deviationText(), style = MaterialTheme.typography.bodySmall)
            } else {
                Text(when {
                    loading && quota == null -> "Loading quota…"
                    preference.loading || !preference.confirmed && preference.error == null -> "Loading pace preference…"
                    else -> "Pace unavailable"
                }, style = MaterialTheme.typography.bodySmall)
            }
            if (window != null) {
                Text(CodexUsagePresentation.countdown(window.resetAt, now), style = MaterialTheme.typography.bodySmall)
                Text("Reset ${CodexUsagePresentation.localTime(window.resetAt)}", style = MaterialTheme.typography.bodySmall)
            }
            if (quota != null) Text("Updated ${CodexUsagePresentation.freshness(quota.collectedAt, now)}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (loading && quota != null) Text("Refreshing quota…", style = MaterialTheme.typography.bodySmall)
            if (preference.error != null) Text("Pace preference unavailable · retry in Settings",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            val needsRefresh = error != null || !loading &&
                (quota == null || !QuotaPaceMath.reliable(quota, error, now) || window == null || resetPassed)
            if (needsRefresh) {
                Text(when {
                    error != null -> "Quota refresh failed"
                    quota?.status == "stale" -> "Quota is stale"
                    resetPassed -> "Weekly reset reached"
                    window == null && quota != null -> "No weekly window available"
                    else -> "Quota unavailable"
                },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                if (needsRefresh) TextButton(onClick = onRetry) { Text("Retry quota") }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onOpen) { Text("Open usage") }
            }
        }
    }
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
                val reliable = QuotaPaceMath.reliable(quota, error, now)
                Text(if (reliable) "Quota status: ${quota.status.replace('_', ' ')}" else "Historical or unavailable quota data",
                    style = MaterialTheme.typography.titleMedium)
                quota.accountId?.takeIf { it.isNotBlank() }?.let { Text("Account: $it") }
                Text("Last successful collection: ${CodexUsagePresentation.localTime(quota.collectedAt)} · ${CodexUsagePresentation.freshness(quota.collectedAt, now)}",
                    style = MaterialTheme.typography.bodySmall)
                quota.lastAttemptAt?.let { Text("Last attempt: ${CodexUsagePresentation.localTime(it)}", style = MaterialTheme.typography.bodySmall) }
                quota.availableResetCredits?.let { Text("Available reset credits: ${CodexUsagePresentation.number(it)}") }
                quota.ordinaryUsageAllowed?.let { Text("Ordinary usage: ${if (it) "Allowed" else "Not allowed"}") }
                quota.errorCode?.let { Text("Collector error: $it", color = MaterialTheme.colorScheme.error) }
                if (quota.buckets.isEmpty()) Text("Pace unavailable · No quota windows reported. Refresh to check again.")
                quota.buckets.forEach { bucket ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(bucket.limitName ?: bucket.limitId ?: "Codex limit", style = MaterialTheme.typography.titleMedium)
                        Text("Plan: ${bucket.planType ?: "Unavailable"}" + (bucket.modelSlug?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall)
                        if (bucket.windows.isEmpty()) Text("No windows reported")
                        bucket.windows.forEach { window -> QuotaWindowPanel(window, quota, error, preference, now) }
                        CodexUsagePresentation.credits(bucket.credits)?.let { Text("Additional usage: $it") }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuotaWindowPanel(window: CodexQuotaWindow, quota: CodexQuota, error: String?,
    preference: PacePreferenceState, now: Instant) {
    val remaining = window.usedPercent?.takeIf { it in 0..100 && window.status == "available" }
        ?.let { 100 - it }
    val pace = if (preference.paceReady) QuotaPaceMath.forWindow(window, quota, error, preference.points, now) else null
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
