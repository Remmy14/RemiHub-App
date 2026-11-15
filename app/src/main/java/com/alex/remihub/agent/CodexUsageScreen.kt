package com.alex.remihub.agent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek
import java.time.temporal.ChronoUnit

@Composable
fun CodexUsageScreen(cardId: String? = null, viewModel: CodexUsageViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    var trendStage by rememberSaveable { mutableStateOf("all") }
    LaunchedEffect(cardId) { viewModel.refresh(cardId = cardId) }
    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (cardId == null) "Codex Usage" else "Card Codex Usage", style = MaterialTheme.typography.headlineSmall)
                OutlinedButton(onClick = { viewModel.refresh(cardId = cardId) }, enabled = !state.loading) { Text("Refresh") }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(7, 30, 90, 365).forEach { days ->
                    TextButton(onClick = { viewModel.refresh(days, cardId) }) { Text(if (state.days == days) "• $days days" else "$days days") }
                }
            }
        }
        if (state.loading) item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        if (state.stale || state.loadedDays != null && state.loadedDays != state.days) item { Text("Showing previously loaded usage; refresh may be incomplete.", color = MaterialTheme.colorScheme.error) }
        state.error?.let { item { Text("Usage refresh failed: $it", color = MaterialTheme.colorScheme.error) } }
        state.quotaError?.let { item { Text("Quota refresh failed: $it", color = MaterialTheme.colorScheme.error) } }
        state.configurationError?.let { item { Text("Configuration refresh failed: $it", color = MaterialTheme.colorScheme.error) } }
        if (cardId == null) {
            item { Text("Account quota", style = MaterialTheme.typography.titleLarge) }
            val quota = state.quota
            if (quota == null) item { Text("Quota information unavailable") }
            else {
                item {
                    val age = quota.collectedAt?.let { runCatching { ChronoUnit.MINUTES.between(Instant.parse(it), Instant.now()) }.getOrNull() }
                    Text("Status: ${quota.status} · Last collected: ${quota.collectedAt ?: "unavailable"}" +
                        if (quota.status in setOf("stale", "collection_failed") || age == null || age > 15) " · Historical data" else "")
                    quota.errorCode?.let { Text("Collector error: $it") }
                    quota.availableResetCredits?.let { Text("Reset credits: $it") }
                    quota.ordinaryUsageAllowed?.let { Text("Ordinary usage: ${if (it) "allowed" else "unavailable"}") }
                }
                items(quota.buckets) { bucket ->
                    UsagePanel {
                        Text(bucket.limitName ?: bucket.limitId ?: "Codex limit", style = MaterialTheme.typography.titleMedium)
                        Text("Plan: ${bucket.planType ?: "unavailable"} · Model: ${bucket.modelSlug ?: "unavailable"}")
                        bucket.windows.forEach { window ->
                            val remaining = CodexUsageMath.remaining(window.usedPercent, window.status)
                            val name = when (window.durationMinutes) { 300 -> "Five-hour window"; 10080 -> "Weekly window"; else -> window.name }
                            Text("$name: ${remaining?.let { "$it% remaining" } ?: "unavailable"}")
                            Text("Resets: ${window.resetAt ?: "unavailable"}")
                            val minutes = window.resetAt?.let { runCatching { ChronoUnit.MINUTES.between(Instant.now(), Instant.parse(it)) }.getOrNull() }
                            if (minutes != null) Text(if (minutes > 0) "In ${minutes / 60}h ${minutes % 60}m" else "Reset time passed; refresh quota")
                        }
                        if (bucket.windows.isEmpty()) Text("No windows reported")
                        bucket.credits?.let { Text("Additional usage: $it") }
                    }
                }
            }
        }
        val summary = state.summary
        item { Text(if (cardId == null) "Execution tokens" else "Card execution tokens", style = MaterialTheme.typography.titleLarge) }
        if (summary == null) item { Text("Token summary unavailable") }
        else {
            item { Text("${summary.periodStart} – ${summary.periodEnd} · Reported turns, including retries; quota percentages are separate") }
            val accounting = summary.tokenAccounting
            val aggregates = if (cardId == null) listOf("All stages" to accounting.overall) +
                accounting.byStage.map { (it.stage ?: "Other") to it } + accounting.byModel.map { (it.actualModel ?: "Unknown model") to it }
            else accounting.byCard.filter { it.cardId == cardId }.map { "This card" to it }
            if (cardId != null && state.cardExecutions.size == state.cardExecutionTotal && state.cardExecutionTotal > 0) {
                val aggregate = accounting.byCard.firstOrNull { it.cardId == cardId }
                val available = state.cardExecutions.filter { it.usageStatus == "available" }
                if (aggregate == null || aggregate.executionCount != state.cardExecutionTotal ||
                    aggregate.availableCount != available.size || aggregate.totalTokens != available.sumOf { it.totalTokens ?: 0L }) {
                    item { Text("Card summary and execution totals differ. Refresh to reconcile them.", color = MaterialTheme.colorScheme.error) }
                }
            }
            if (aggregates.isEmpty()) item { Text("No token telemetry for this card in the selected period") }
            items(aggregates) { (label, aggregate) -> AggregatePanel(label, aggregate) }
            if (cardId != null) {
                item { Text("Loaded executions by stage", style = MaterialTheme.typography.titleMedium) }
                val stages = state.cardExecutions.groupBy { it.stage }
                items(stages.toList()) { (stage, executions) ->
                    Text("$stage: ${executions.filter { it.usageStatus == "available" }.sumOf { it.totalTokens ?: 0L }} reported tokens · ${executions.size} loaded executions")
                }
            }
        }
        if (cardId == null) {
            item { Text("Token trend · loaded executions", style = MaterialTheme.typography.titleLarge) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("all", "planning", "implementation", "review").forEach { stage ->
                        TextButton(onClick = { trendStage = stage }) { Text(if (trendStage == stage) "• $stage" else stage) }
                    }
                }
            }
            val groups = state.executions.filter { it.usageStatus == "available" && (trendStage == "all" || it.stage == trendStage) }
                .groupBy { execution ->
                    val date = runCatching { LocalDate.parse(execution.recordedAt.take(10)) }.getOrNull()
                    when {
                        date == null -> "Unknown date"
                        state.days <= 30 -> date.toString()
                        state.days <= 90 -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)).toString()
                        else -> date.toString().take(7)
                    }
                }
            if (groups.isEmpty()) item { Text("No reported token usage in loaded executions") }
            else items(groups.toSortedMap().toList()) { (date, rows) -> Text("$date: ${rows.sumOf { it.totalTokens ?: 0 }} tokens") }
            item { Text("${if (state.days <= 30) "Daily" else if (state.days <= 90) "Weekly" else "Monthly"} reported totals. Cached input is already part of input tokens.") }
        }
        val rows = if (cardId == null) state.executions else state.cardExecutions
        val total = if (cardId == null) state.executionTotal else state.cardExecutionTotal
        item { Text("Execution details (${rows.size} of $total loaded)", style = MaterialTheme.typography.titleLarge) }
        if (total > rows.size) item { Text("Execution details and trend are partial until more records load") }
        if (rows.isEmpty()) item { Text("No executions for this period") }
        items(rows, key = { "${it.runId}-${it.attemptCount}-${it.turnId}" }) { execution ->
            UsagePanel {
                Text("${execution.stage} · Revision ${execution.cardRevision} · Attempt ${execution.attemptCount}")
                execution.reviewAttempt?.let { Text("Review attempt $it") }
                Text("Card ${execution.cardId} · Run ${execution.runId} · Turn ${execution.turnId}")
                Text("${execution.recordedAt} · ${execution.usageStatus}")
                Text("Model: ${execution.actualModel ?: execution.configuredModel ?: "unavailable"} · Reasoning: ${execution.reasoningEffort ?: "unavailable"}")
                Text("Total ${execution.totalTokens ?: "unavailable"} · Input ${execution.inputTokens ?: "unavailable"} · Output ${execution.outputTokens ?: "unavailable"} · Cached input ${execution.cachedInputTokens ?: "unavailable"}")
            }
        }
        if (rows.size < total) item { Button(onClick = { viewModel.loadMore(cardId != null) }, enabled = !state.loadingMore) { Text("Load more executions") } }
        if (cardId == null) {
            item { Text("Model configuration", style = MaterialTheme.typography.titleLarge) }
            val config = state.configuration?.filter { it.stage != "deployment" }
            if (config.isNullOrEmpty()) item { Text("No worker configuration available") }
            else items(config) { model ->
                UsagePanel {
                    Text("${model.stage} · ${model.status}", style = MaterialTheme.typography.titleMedium)
                    Text("Configured: ${if (model.status == "stale") model.lastReportedConfiguredModel ?: "unavailable" else model.configuredModel ?: "unavailable"}")
                    Text("Reasoning: ${if (model.status == "stale") model.lastReportedReasoningEffort ?: "unavailable" else model.configuredReasoningEffort ?: "unavailable"}")
                    Text("Last actual: ${model.actualModelLastExecution ?: "unavailable"} · ${model.reasoningEffortLastExecution ?: "unavailable"}")
                    Text("Reported: ${model.configurationReportedAt ?: "unavailable"} · Observed: ${model.actualModelObservedAt ?: "unavailable"}")
                }
            }
        }
    }
}

@Composable private fun AggregatePanel(label: String, aggregate: CodexTokenAggregate) {
    UsagePanel {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Text("${aggregate.totalTokens ?: "Unavailable"} tokens · ${aggregate.executionCount} executions · ${aggregate.unavailableCount} without usage")
        Text("Input ${aggregate.inputTokens ?: "unavailable"} · Output ${aggregate.outputTokens ?: "unavailable"}")
        Text("Cached input ${aggregate.cachedInputTokens ?: "unavailable"} · Fresh input ${CodexUsageMath.freshInput(aggregate.inputTokens, aggregate.cachedInputTokens) ?: "unavailable"}")
        Text("Cached % ${CodexUsageMath.cachedPercent(aggregate.inputTokens, aggregate.cachedInputTokens)?.let { "%.1f".format(it) } ?: "unavailable"} · Reasoning ${aggregate.reasoningTokens ?: "unavailable"}")
    }
}

@Composable private fun UsagePanel(content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) { Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() } }
}
