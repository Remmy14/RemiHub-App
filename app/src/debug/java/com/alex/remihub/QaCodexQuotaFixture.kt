package com.alex.remihub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.alex.remihub.agent.AccountQuotaPanel
import com.alex.remihub.agent.CodexQuota
import com.alex.remihub.agent.CodexQuotaBucket
import com.alex.remihub.agent.CodexQuotaWindow
import com.alex.remihub.agent.QuotaPanelContent
import java.time.Instant

private val scenarios = listOf("Populated", "Stale", "Failed", "Empty", "Recovery")

@Composable
internal fun QaCodexHomeEntry(onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text("Synthetic Codex quota · QA") }
}

/** Local QA sample. It deliberately has no Agent repository, ViewModel, or service dependency. */
@Composable
internal fun QaCodexQuotaFixtureScreen(onBack: () -> Unit) {
    var scenario by remember { mutableStateOf("Populated") }
    var sampleTime by remember { mutableStateOf(Instant.now()) }
    val quota = syntheticQuota(scenario, sampleTime)
    val error = if (scenario == "Failed") "Synthetic collector failure" else null
    LazyColumn(modifier = Modifier.fillMaxWidth(), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
                TextButton(onClick = onBack) { Text("‹ Home") }
                Text("Synthetic Codex quota", style = MaterialTheme.typography.headlineSmall)
                Text("QA example · no Agent service or live quota", style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
                Text("Sample state: $scenario", style = MaterialTheme.typography.titleSmall)
                scenarios.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { name ->
                            FilterChip(selected = scenario == name, onClick = {
                                scenario = name
                                sampleTime = Instant.now()
                            }, label = { Text(name) })
                        }
                    }
                }
            }
        }
        item { Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
            AccountQuotaPanel(quota, error, loading = false, sampleNow = sampleTime)
        } }
        if (scenario == "Empty") item {
            TextButton(onClick = { scenario = "Populated"; sampleTime = Instant.now() }) {
                Text("Show populated example")
            }
        }
    }
}

private fun syntheticQuota(scenario: String, now: Instant): CodexQuota {
    val stale = scenario == "Stale"
    val failed = scenario == "Failed"
    val buckets = if (scenario == "Empty") emptyList() else listOf(
        CodexQuotaBucket("synthetic-codex", "Synthetic Codex allowance for a long named example limit",
            null, "QA example", listOf(
                CodexQuotaWindow("five_hour", 18, 82, 300, now.plusSeconds(255L * 60).toString(), "available"),
                CodexQuotaWindow("weekly", 13, 87, 10_080, now.plusSeconds(8_568L * 60).toString(), "available"),
                CodexQuotaWindow("unavailable", null, null, null, null, "unavailable")
            ), null)
    )
    return CodexQuota(
        status = if (failed) "collection_failed" else if (stale) "stale" else "available",
        source = "synthetic-local-qa", collectedAt = (if (stale || failed) now.minusSeconds(961) else now).toString(),
        lastAttemptAt = if (failed) now.toString() else null,
        errorCode = if (failed) "synthetic_failure" else null,
        accountId = null, freshnessSeconds = if (stale || failed) 961 else 0,
        buckets = buckets, ordinaryUsageAllowed = null, availableResetCredits = null
    )
}

@Preview(name = "Synthetic quota · tablet", widthDp = 800, heightDp = 1000)
@Composable
fun QaCodexQuotaTabletPreview() {
    MaterialTheme {
        Column(modifier = Modifier.padding(16.dp).widthIn(max = 840.dp)) {
            QuotaPanelContent(syntheticQuota("Populated", Instant.parse("2026-12-30T12:00:00Z")),
                null, false, 2, "2", false, Instant.parse("2026-12-30T12:00:00Z"), {}, {})
        }
    }
}
