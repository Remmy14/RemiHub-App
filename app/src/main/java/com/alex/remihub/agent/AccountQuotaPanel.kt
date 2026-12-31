package com.alex.remihub.agent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Shared by the administrator screen and the isolated debug fixture. No service access lives here. */
@Composable
fun AccountQuotaPanel(quota: CodexQuota?, error: String?, loading: Boolean, sampleNow: Instant? = null) {
    val context = LocalContext.current
    val preferences = remember(context) { QuotaPacePreferences(context) }
    val saved by preferences.range.collectAsState(initial = QuotaPaceMath.DEFAULT_RANGE)
    var range by remember { mutableIntStateOf(QuotaPaceMath.DEFAULT_RANGE) }
    var draft by rememberSaveable { mutableStateOf(QuotaPaceMath.DEFAULT_RANGE.toString()) }
    var invalid by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val now by produceState(initialValue = sampleNow ?: Instant.now(), key1 = sampleNow) {
        if (sampleNow != null) value = sampleNow
        else while (true) { value = Instant.now(); delay(1_000) }
    }
    LaunchedEffect(saved) {
        range = saved
        if (!invalid) draft = saved.toString()
    }
    QuotaPanelContent(quota, error, loading, range, draft, invalid, now,
        onDraftChange = { value ->
            draft = value
            val parsed = QuotaPaceMath.parseRange(value)
            invalid = parsed == null
            if (parsed != null) {
                range = parsed
                scope.launch { preferences.save(parsed) }
            }
        },
        onEditDone = {
            if (invalid) { draft = range.toString(); invalid = false }
            focus.clearFocus()
            keyboard?.hide()
        })
}

@Composable
internal fun QuotaPanelContent(
    quota: CodexQuota?, error: String?, loading: Boolean, range: Int, draft: String,
    invalid: Boolean, now: Instant, onDraftChange: (String) -> Unit, onEditDone: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Account quota", style = MaterialTheme.typography.titleLarge)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("On pace range", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft, onValueChange = onDraftChange,
                        modifier = Modifier.width(100.dp).semantics { contentDescription = "On pace range, percentage points" },
                        prefix = { Text("±") }, singleLine = true, isError = invalid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { onEditDone() })
                    )
                    Text("percentage points", modifier = Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodySmall)
                }
                Text(if (invalid) "Enter a whole number from 0 to 100. Previous range still applies."
                    else "Applies to all windows · saved on this device", style = MaterialTheme.typography.bodySmall,
                    color = if (invalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (loading && quota == null) Text("Loading quota…")
            if (error != null) Text("Quota refresh failed: $error. Showing previously loaded data where available.",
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
                        bucket.windows.forEach { window -> QuotaWindowPanel(window, quota, error, range, now) }
                        CodexUsagePresentation.credits(bucket.credits)?.let { Text("Additional usage: $it") }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuotaWindowPanel(window: CodexQuotaWindow, quota: CodexQuota, error: String?, range: Int, now: Instant) {
    val remaining = CodexUsageMath.remaining(window.usedPercent, window.status)
    val pace = QuotaPaceMath.forWindow(window, quota, error, range, now)
    val name = CodexUsagePresentation.windowName(window)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(name, style = MaterialTheme.typography.titleSmall)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(remaining?.let { "$it% remaining" } ?: "Allowance unavailable", modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold)
            Text(pace?.label ?: "Pace unavailable", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface)
        }
        if (pace != null) Text("Ideal ${pace.idealRemaining}% remaining · ±$range points", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (remaining != null) LinearProgressIndicator(progress = remaining / 100f, modifier = Modifier.fillMaxWidth()
            .semantics { contentDescription = "$name quota: $remaining percent remaining" })
        Text("Resets: ${CodexUsagePresentation.localTime(window.resetAt)} · ${CodexUsagePresentation.countdown(window.resetAt, now)}",
            style = MaterialTheme.typography.bodySmall)
    }
}
