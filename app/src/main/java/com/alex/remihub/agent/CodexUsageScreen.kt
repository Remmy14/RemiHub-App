package com.alex.remihub.agent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek
import java.util.Locale

@Composable
fun CodexUsageScreen(cardId: String? = null, viewModel: CodexUsageViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    var trendStage by rememberSaveable { mutableStateOf("all") }
    LaunchedEffect(cardId) { viewModel.refresh(cardId = cardId) }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(16.dp)
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (cardId == null) "Codex Usage" else "Card Codex Usage", style = MaterialTheme.typography.headlineSmall)
                    OutlinedButton(onClick = { viewModel.refresh(cardId = cardId) }, enabled = !state.loading) { Text("Refresh") }
                }
            }
            if (state.loading) item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            if (state.summary != null && (state.stale || state.loadedDays != null && state.loadedDays != state.days))
                item { Notice("Showing previously loaded usage. Refresh may be incomplete.") }
            state.error?.let { item { Notice("Usage refresh failed: $it") } }
            state.quotaError?.let { item { Notice("Quota refresh failed: $it") } }
            state.configurationError?.let { item { Notice("Configuration refresh failed: $it") } }

            if (cardId == null) {
                item { SectionTitle("Account quota") }
                val quota = state.quota
                if (quota == null) item { UsagePanel { Text(if (state.loading) "Loading quota…" else "Quota information unavailable") } }
                else {
                    item {
                        UsagePanel {
                            val historical = quota.status in setOf("stale", "collection_failed") ||
                                (quota.collectedAt?.let { runCatching { java.time.Duration.between(Instant.parse(it), Instant.now()).toMinutes() > 15 }.getOrDefault(true) } ?: true)
                            Text(if (historical) "Historical quota data" else "Quota status: ${quota.status.replace('_', ' ')}",
                                style = MaterialTheme.typography.titleMedium)
                            quota.accountId?.takeIf { it.isNotBlank() }?.let { Text("Account: $it") }
                            Text("Last successful collection: ${CodexUsagePresentation.localTime(quota.collectedAt)} · ${CodexUsagePresentation.freshness(quota.collectedAt)}",
                                style = MaterialTheme.typography.bodySmall)
                            quota.lastAttemptAt?.let { Text("Last attempt: ${CodexUsagePresentation.localTime(it)}", style = MaterialTheme.typography.bodySmall) }
                            quota.availableResetCredits?.let { Text("Available reset credits: ${CodexUsagePresentation.number(it)}") }
                            quota.ordinaryUsageAllowed?.let { Text("Ordinary usage: ${if (it) "Allowed" else "Not allowed"}") }
                            quota.errorCode?.let { Text("Collector error: $it", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    if (quota.buckets.isEmpty()) item { UsagePanel { Text("No quota windows reported") } }
                    items(quota.buckets) { bucket ->
                        UsagePanel {
                            Text(bucket.limitName ?: bucket.limitId ?: "Codex limit", style = MaterialTheme.typography.titleMedium)
                            Text("Plan: ${bucket.planType ?: "Unavailable"}" +
                                (bucket.modelSlug?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodySmall)
                            if (bucket.windows.isEmpty()) Text("No windows reported")
                            bucket.windows.forEach { window -> QuotaWindowPanel(window) }
                            CodexUsagePresentation.credits(bucket.credits)?.let { Text("Additional usage: $it") }
                        }
                    }
                }
            }

            item {
                UsagePanel {
                    Text("Reporting period", style = MaterialTheme.typography.titleMedium)
                    listOf(listOf(7, 30), listOf(90, 365)).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            pair.forEach { days ->
                                FilterChip(selected = state.days == days,
                                    onClick = { viewModel.refresh(days, cardId) },
                                    label = { Text("$days days") }, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    state.summary?.let { summary ->
                        Text("${CodexUsagePresentation.localDate(summary.periodStart)} – ${CodexUsagePresentation.localDate(summary.periodEnd)}",
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            item { SectionTitle(if (cardId == null) "Token usage overview" else "Card token usage") }
            val summary = state.summary
            if (summary == null) item { UsagePanel { Text(if (state.loading) "Loading token summary…" else "Token summary unavailable") } }
            else {
                val accounting = summary.tokenAccounting
                val overview = if (cardId == null) accounting.overall else accounting.byCard.firstOrNull { it.cardId == cardId }
                if (overview == null) item { UsagePanel { Text("No token telemetry for this card in the selected period") } }
                else item { AggregatePanel("Reported usage", overview, showNote = true) }
                if (cardId == null) {
                    item { SectionTitle("Usage by stage") }
                    if (accounting.byStage.isEmpty()) item { UsagePanel { Text("No stage usage reported") } }
                    items(accounting.byStage.sortedBy { listOf("planning", "implementation", "review").indexOf(it.stage).let { n -> if (n < 0) 99 else n } }) { aggregate ->
                        AggregatePanel(aggregate.stage?.replaceFirstChar { it.titlecase(Locale.getDefault()) } ?: "Other", aggregate)
                    }
                    item { SectionTitle("Usage by model") }
                    if (accounting.byModel.isEmpty()) item { UsagePanel { Text("No model usage reported") } }
                    items(accounting.byModel) { aggregate -> AggregatePanel(aggregate.actualModel ?: "Unknown model", aggregate) }
                } else {
                    val rows = state.cardExecutions
                    if (rows.size == state.cardExecutionTotal && state.cardExecutionTotal > 0) {
                        val available = rows.filter { it.usageStatus == "available" }
                        if (overview == null || overview.executionCount != state.cardExecutionTotal ||
                            overview.availableCount != available.size || overview.totalTokens != available.sumOf { it.totalTokens ?: 0L }) {
                            item { Notice("Card summary and execution totals differ. Refresh to reconcile them.") }
                        }
                    }
                    item { SectionTitle("Loaded executions by stage") }
                    items(rows.groupBy { it.stage }.toList()) { (stage, executions) ->
                        UsagePanel {
                            Text(stage.replaceFirstChar { it.titlecase(Locale.getDefault()) }, style = MaterialTheme.typography.titleMedium)
                            Text("${CodexUsagePresentation.number(executions.filter { it.usageStatus == "available" }.sumOf { it.totalTokens ?: 0L })} reported tokens · ${CodexUsagePresentation.number(executions.size)} loaded executions")
                        }
                    }
                }
            }

            if (cardId == null) {
                item { SectionTitle("Token trend · loaded executions") }
                item {
                    UsagePanel {
                        listOf(listOf("all", "planning"), listOf("implementation", "review")).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                pair.forEach { stage ->
                                    FilterChip(selected = trendStage == stage, onClick = { trendStage = stage },
                                        label = { Text(stage.replaceFirstChar { it.titlecase(Locale.getDefault()) }) }, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                val groups = state.executions.filter { it.usageStatus == "available" && (trendStage == "all" || it.stage == trendStage) }
                    .groupBy { row ->
                        val date = runCatching { Instant.parse(row.recordedAt).atZone(ZoneId.systemDefault()).toLocalDate() }.getOrNull()
                        when {
                            date == null -> "Unknown date"
                            state.days <= 30 -> date.toString()
                            state.days <= 90 -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)).toString()
                            else -> date.toString().take(7)
                        }
                    }
                if (groups.isEmpty()) item { UsagePanel { Text("No reported token usage in loaded executions") } }
                else items(groups.toSortedMap().toList()) { (date, rows) ->
                    UsagePanel { Text("$date · ${CodexUsagePresentation.number(rows.sumOf { it.totalTokens ?: 0L })} tokens") }
                }
                item { Text("${if (state.days <= 30) "Daily" else if (state.days <= 90) "Weekly" else "Monthly"} totals from loaded executions. Cached input is included in input tokens.", style = MaterialTheme.typography.bodySmall) }
            }

            val rows = if (cardId == null) state.executions else state.cardExecutions
            val total = if (cardId == null) state.executionTotal else state.cardExecutionTotal
            item { SectionTitle("Execution details · ${CodexUsagePresentation.number(rows.size)} of ${CodexUsagePresentation.number(total)} loaded") }
            if (total > rows.size) item { Notice("Execution details and trend are partial until more records load") }
            if (rows.isEmpty()) item { UsagePanel { Text("No executions for this period") } }
            items(rows, key = { "${it.runId}-${it.attemptCount}-${it.turnId}" }) { execution ->
                UsagePanel {
                    Text("${execution.stage.replaceFirstChar { it.titlecase(Locale.getDefault()) }} · Revision ${execution.cardRevision} · Attempt ${execution.attemptCount}", style = MaterialTheme.typography.titleMedium)
                    Text("${CodexUsagePresentation.localTime(execution.recordedAt)} · ${execution.usageStatus.replace('_', ' ')}", style = MaterialTheme.typography.bodySmall)
                    execution.reviewAttempt?.let { Text("Review attempt $it") }
                    Text("Actual model: ${execution.actualModel ?: "Unavailable"}" +
                        (if (execution.actualModel == null && execution.configuredModel != null) " · Configured: ${execution.configuredModel}" else ""))
                    Text("Reasoning effort: ${execution.reasoningEffort ?: "Unavailable"}")
                    if (execution.usageStatus == "available") {
                        Text("Total ${CodexUsagePresentation.number(execution.totalTokens)} · Input ${CodexUsagePresentation.number(execution.inputTokens)} · Output ${CodexUsagePresentation.number(execution.outputTokens)}")
                        Text("Cached input ${CodexUsagePresentation.number(execution.cachedInputTokens)} · Reasoning ${CodexUsagePresentation.number(execution.reasoningTokens)}")
                    } else Text("Token telemetry unavailable")
                    Text("Card ${execution.cardId} · Run ${execution.runId} · Turn ${execution.turnId}", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (rows.size < total) item { Button(onClick = { viewModel.loadMore(cardId != null) }, enabled = !state.loadingMore) { Text("Load more executions") } }
            if (cardId == null) {
                item { SectionTitle("Model configuration") }
                val config = state.configuration?.filter { it.stage != "deployment" }
                if (config.isNullOrEmpty()) item { UsagePanel { Text("No worker configuration available") } }
                else items(config) { model ->
                    UsagePanel {
                        Text("${model.stage.replaceFirstChar { it.titlecase(Locale.getDefault()) }} · ${model.status}", style = MaterialTheme.typography.titleMedium)
                        Text("${if (model.status == "stale") "Last reported" else "Configured"} model: ${if (model.status == "stale") model.lastReportedConfiguredModel ?: "Unavailable" else model.configuredModel ?: "Unavailable"}")
                        Text("Reasoning: ${if (model.status == "stale") model.lastReportedReasoningEffort ?: "Unavailable" else model.configuredReasoningEffort ?: "Unavailable"}")
                        Text("Last actual model: ${model.actualModelLastExecution ?: "Unavailable"}")
                        Text("Reported: ${CodexUsagePresentation.localTime(model.configurationReportedAt)} · Observed: ${CodexUsagePresentation.localTime(model.actualModelObservedAt)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable private fun QuotaWindowPanel(window: CodexQuotaWindow) {
    val remaining = CodexUsageMath.remaining(window.usedPercent, window.status)
    val name = CodexUsagePresentation.windowName(window)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(name, style = MaterialTheme.typography.titleSmall)
        Text(remaining?.let { "$it% remaining" } ?: "Allowance unavailable", style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold)
        if (remaining != null) LinearProgressIndicator(progress = remaining / 100f, modifier = Modifier.fillMaxWidth()
            .semantics { contentDescription = "$name quota: $remaining percent remaining" })
        Text("Resets: ${CodexUsagePresentation.localTime(window.resetAt)} · ${CodexUsagePresentation.countdown(window.resetAt)}",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable private fun AggregatePanel(label: String, aggregate: CodexTokenAggregate, showNote: Boolean = false) {
    UsagePanel {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Text("${CodexUsagePresentation.number(aggregate.totalTokens)} reported tokens", style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold)
        Text("${CodexUsagePresentation.number(aggregate.executionCount)} executions · ${CodexUsagePresentation.number(aggregate.availableCount)} with telemetry · ${CodexUsagePresentation.number(aggregate.unavailableCount)} without telemetry")
        MetricRow("Input", aggregate.inputTokens, "Output", aggregate.outputTokens)
        MetricRow("Cached input", aggregate.cachedInputTokens, "Fresh input", CodexUsageMath.freshInput(aggregate.inputTokens, aggregate.cachedInputTokens))
        val cached = CodexUsageMath.cachedPercent(aggregate.inputTokens, aggregate.cachedInputTokens)
        Text("Cached input: ${cached?.let { String.format(Locale.getDefault(), "%.1f%%", it) } ?: "Unavailable"} · Reasoning: ${CodexUsagePresentation.number(aggregate.reasoningTokens)}")
        if (showNote) Text("Cached input is part of input tokens; do not add it again. Totals include reported retries and are separate from account quota.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable private fun MetricRow(left: String, leftValue: Number?, right: String, rightValue: Number?) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(modifier = Modifier.weight(1f)) { Text(left, style = MaterialTheme.typography.labelMedium); Text(CodexUsagePresentation.number(leftValue)) }
        Column(modifier = Modifier.weight(1f)) { Text(right, style = MaterialTheme.typography.labelMedium); Text(CodexUsagePresentation.number(rightValue)) }
    }
}

@Composable private fun SectionTitle(text: String) { Text(text, style = MaterialTheme.typography.titleLarge) }
@Composable private fun Notice(text: String) { Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
@Composable private fun UsagePanel(content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}
