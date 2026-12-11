package com.alex.remihub.agent

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.alex.remihub.common.RetrofitClient
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale

private val reportingPeriods = listOf("7d" to "Last 7 days", "30d" to "Last 30 days",
    "90d" to "Last 90 days", "all" to "All retained time")
private val historyZone = ZoneId.of("America/New_York")

internal fun observedDate(value: String?): String? = value?.let { timestamp ->
    runCatching { OffsetDateTime.parse(timestamp).atZoneSameInstant(historyZone).toLocalDate().toString() }.getOrNull()
}

private fun metricText(metric: StatisticsMetric?, suffix: String = ""): String =
    if (metric == null || metric.coverage == "unavailable" || metric.value == null) "Unavailable"
    else String.format(Locale.US, "%.1f%s", metric.value, suffix)

private fun durationText(metric: StatisticsMetric?): String =
    if (metric == null || metric.coverage == "unavailable" || metric.value == null) "Unavailable"
    else durationText(metric.value)

private fun durationText(seconds: Double): String = when {
    seconds < 60 -> "${seconds.toInt()} sec"
    seconds < 3600 -> "${(seconds / 60).toInt()} min"
    seconds < 86400 -> String.format(Locale.US, "%.1f hr", seconds / 3600)
    else -> String.format(Locale.US, "%.1f days", seconds / 86400)
}

@Composable
fun AgentStatisticsScreen() {
    var period by rememberSaveable { mutableStateOf("30d") }
    var refresh by remember { mutableIntStateOf(0) }
    var performance by remember { mutableStateOf<StatisticsData?>(null) }
    var lifetime by remember { mutableStateOf<StatisticsData?>(null) }
    var lifetimeGeneration by remember { mutableIntStateOf(-1) }
    var performanceError by remember { mutableStateOf<String?>(null) }
    var lifetimeError by remember { mutableStateOf<String?>(null) }
    var performanceLoading by remember { mutableStateOf(false) }
    var lifetimeLoading by remember { mutableStateOf(false) }
    var periodMenu by remember { mutableStateOf(false) }

    LaunchedEffect(refresh) {
        lifetimeLoading = true
        lifetime = null
        lifetimeError = null
        try {
            val result = RetrofitClient.agentService.statistics("all")
            require(result.success && result.data.period == "all")
            lifetime = result.data
            lifetimeGeneration = refresh
            if (period == "all") performance = result.data
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            lifetimeError = "Lifetime statistics could not be loaded."
        } finally { lifetimeLoading = false }
    }
    LaunchedEffect(period, refresh) {
        performanceLoading = true
        performanceError = null
        performance = null
        if (period == "all") {
            performance = lifetime.takeIf { lifetimeGeneration == refresh }
            performanceLoading = false
        } else {
            try {
                val result = RetrofitClient.agentService.statistics(period)
                require(result.success && result.data.period == period)
                performance = result.data
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                performanceError = "Performance statistics could not be loaded."
            } finally { performanceLoading = false }
        }
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Statistics", style = MaterialTheme.typography.headlineSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                OutlinedButton(onClick = { periodMenu = true }) {
                    Text(reportingPeriods.first { it.first == period }.second)
                }
                DropdownMenu(expanded = periodMenu, onDismissRequest = { periodMenu = false }) {
                    reportingPeriods.forEach { (code, label) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { period = code; periodMenu = false })
                    }
                }
            }
            OutlinedButton(onClick = { refresh++ }, enabled = !performanceLoading && !lifetimeLoading) { Text("Refresh") }
        }
        Text("Performance overview · ${reportingPeriods.first { it.first == period }.second}", style = MaterialTheme.typography.titleLarge)
        if (performanceLoading) CircularProgressIndicator()
        performanceError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        performance?.takeIf { it.period == period }?.let { PerformanceStatistics(it) }
        Divider()
        Text("Lifetime statistics", style = MaterialTheme.typography.titleLarge)
        Text("All retained Agent history, independent of the performance period.")
        if (lifetimeLoading) CircularProgressIndicator()
        lifetimeError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        lifetime?.let { LifetimeStatistics(it) }
    }
}

@Composable
private fun CoverageNote(status: String?, sampleCount: Int? = null, denominator: Int? = null) {
    if (status == null || status == "complete") return
    Text((if (status == "partial") "Partial history" else "No usable history") +
        (if (sampleCount != null && denominator != null) " · $sampleCount of $denominator sampled" else ""),
        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Stat(label: String, value: String, coverage: String? = null, note: String? = null,
    samples: Int? = null, denominator: Int? = null) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(value, style = MaterialTheme.typography.titleLarge)
            note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            CoverageNote(coverage, samples, denominator)
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun PerformanceStatistics(data: StatisticsData) {
    val tokens = data.summary.periodTokenConsumption
    val efficiency = data.efficiency
    Stat("Cards completed", statisticsValue(data.summary.cardsCompleted, data.coverage.metrics["cards_completed"]),
        data.coverage.metrics["cards_completed"], "${data.summary.cardsCreated} created · ${data.summary.averageCardsCompletedPerWeek} completed per week")
    Stat("Successful deployments", statisticsValue(data.summary.successfulDeployments, data.coverage.metrics["successful_deployments"]),
        data.coverage.metrics["successful_deployments"])
    Stat("Reported tokens", statisticsValue(tokens.totalTokens, tokens.coverage), tokens.coverage,
        "${tokens.availableExecutionCount} turns with usage", tokens.totalTokenSampleCount, tokens.executionCount)
    Stat("Average completion", durationText(efficiency.creationToCompletionSeconds),
        efficiency.creationToCompletionSeconds.coverage)
    Stat("First-pass approval", metricText(efficiency.firstPassReviewApprovalRate?.let { it.copy(value = it.value?.times(100)) }, "%"),
        efficiency.firstPassReviewApprovalRate.coverage)

    var completionGroup by remember(data.period) { mutableStateOf(if (data.period == "7d" || data.period == "30d") "day" else "week") }
    var tokenGroup by remember(data.period) { mutableStateOf(if (data.period == "7d" || data.period == "30d") "day" else "week") }
    Section("Work over time") {
        GroupSelector("Completions", completionGroup, listOf("day", "week", "month")) { completionGroup = it }
        val rows = when (completionGroup) {
            "day" -> data.trends.dailyCompletions.map { it.day to it.completed.toLong() }
            "month" -> data.trends.dailyCompletions.groupBy { it.day.take(7) }.map { (month, values) -> month to values.sumOf { it.completed }.toLong() }
            else -> data.trends.weeklyCompletions.map { it.weekStart to it.completed.toLong() }
        }
        TrendRows(rows.map { it.first to it.second })
    }
    Section("Token use over time") {
        GroupSelector("Tokens", tokenGroup, listOf("day", "week")) { tokenGroup = it }
        val buckets = if (tokenGroup == "day") data.trends.dailyTokens else data.trends.weeklyTokens
        TrendRows(buckets.map { (it.day ?: it.weekStart ?: "Unknown") to it.totalTokens })
        buckets.takeLast(52).filter { (it.unavailableRecords ?: 0) > 0 }.forEach { bucket ->
            Text("${bucket.day ?: bucket.weekStart}: ${bucket.availableRecords ?: 0} available, ${bucket.unavailableRecords} unavailable records",
                style = MaterialTheme.typography.bodySmall)
        }
        CoverageNote(tokens.coverage, tokens.totalTokenSampleCount, tokens.executionCount)
    }
    Section("Where the work went") {
        Text("${tokens.availableExecutionCount} turns with usage · ${tokens.unavailableExecutionCount} unavailable turns · ${tokens.missingUsageRunCount} runs without usage")
        Breakdown("Cards created by platform", data.breakdowns.cardsCreatedByScope.map { it.repositoryScope to it.count.toLong() })
        Breakdown("Cards completed by platform", data.breakdowns.cardsCompletedByScope.map { it.repositoryScope to it.count.toLong() })
        Breakdown("Tokens by phase", data.breakdowns.tokensByLifecyclePhase.map { (it.stage ?: it.phase ?: "Unknown") to it.totalTokens })
        Breakdown("Tokens by actual model", data.breakdowns.tokensByActualModel.map { (it.actualModel ?: "Unknown") to it.totalTokens })
        Breakdown("Tokens by card", data.breakdowns.tokensByCard.map { (it.title ?: it.cardId) to it.totalTokens })
    }
    Section("How the Agent works") {
        Stat("Tokens per completed card", metricText(data.summary.completionCohortAverageTotalTokens),
            data.summary.completionCohortAverageTotalTokens.coverage)
        Stat("Cache hit rate", metricText(tokens.cacheHitRate.copy(value = tokens.cacheHitRate.value?.times(100)), "%"), tokens.cacheHitRate.coverage)
        Stat("Execution failure rate", metricText(efficiency.executionFailureRate.copy(value = efficiency.executionFailureRate.value?.times(100)), "%"), efficiency.executionFailureRate.coverage)
        Stat("Execution retry rate", metricText(efficiency.executionRetryRate.copy(value = efficiency.executionRetryRate.value?.times(100)), "%"), efficiency.executionRetryRate.coverage)
        listOf("fresh_input_tokens" to tokens.freshInputTokens, "cached_input_tokens" to tokens.cachedInputTokens,
            "output_tokens" to tokens.outputTokens).forEach { (key, value) ->
            val coverage = tokens.metricCoverage[key]
            Stat(key.replace('_', ' '), statisticsValue(value, coverage?.status), coverage?.status,
                samples = coverage?.sampleCount, denominator = coverage?.denominator)
        }
        Text("Implementation runs ${efficiency.implementationIterations} · Review runs ${efficiency.reviewIterations}")
        Text("Correction cycles ${efficiency.reviewCorrectionCycles} · Worker retries ${efficiency.workerExecutionRetries}")
        efficiency.phaseDurationsSeconds.forEach { (phase, metric) ->
            Stat("$phase run duration", durationText(metric), metric.coverage, samples = metric.sampleCount, denominator = metric.denominator)
        }
        Text("Review duration is not supplied by the Statistics API.", style = MaterialTheme.typography.bodySmall)
    }
    CoverageDetails(data.coverage)
}

@Composable
private fun GroupSelector(label: String, selected: String, options: List<String>, onSelect: (String) -> Unit) {
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("$label by:")
        options.forEach { option -> FilterChip(selected == option, { onSelect(option) }, label = { Text(option) }) }
    }
}

@Composable
private fun TrendRows(rows: List<Pair<String, Long?>>) {
    if (rows.isEmpty()) { Text("No retained data for this period."); return }
    val latest = rows.takeLast(52)
    val maximum = latest.mapNotNull { it.second }.maxOrNull()?.coerceAtLeast(1) ?: 1
    latest.forEach { (label, value) ->
        Text("$label: ${value?.toString() ?: "Unavailable"}", style = MaterialTheme.typography.bodySmall)
        if (value != null) LinearProgressIndicator(progress = (value.toFloat() / maximum).coerceIn(0f, 1f), modifier = Modifier.fillMaxWidth())
    }
    if (rows.size > 52) Text("Latest 52 periods", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Breakdown(title: String, rows: List<Pair<String, Long?>>) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    if (rows.isEmpty()) Text("No retained data.")
    rows.forEach { (label, value) -> Text("$label: ${value?.toString() ?: "Unavailable"}") }
}

@Composable
private fun LifetimeStatistics(data: StatisticsData) {
    val tokens = data.summary.periodTokenConsumption
    Text("Calendar: ${data.timezone}; weeks begin ${data.weekStartsOn}. Figures reflect retained records.")
    Stat("Total cards created", statisticsValue(data.summary.cardsCreated, data.coverage.metrics["cards_created"]), data.coverage.metrics["cards_created"])
    Stat("Total cards completed", statisticsValue(data.summary.cardsCompleted, data.coverage.metrics["cards_completed"]), data.coverage.metrics["cards_completed"])
    Stat("Total reported tokens", statisticsValue(tokens.totalTokens, tokens.coverage), tokens.coverage)
    Stat("Average creation to completion", durationText(data.efficiency.creationToCompletionSeconds), data.efficiency.creationToCompletionSeconds.coverage)
    ActivityCalendar(data)
    Section("All-time records") {
        val records = data.records
        Stat("Most cards in a day", records.mostCardsCompletedDay?.value?.toString() ?: "Unavailable", note = records.mostCardsCompletedDay?.date)
        Stat("Most cards in a week", records.mostCardsCompletedWeek?.value?.toString() ?: "Unavailable", note = records.mostCardsCompletedWeek?.weekStart)
        Stat("Most tokens in a day", records.mostTokensDay?.value?.toString() ?: "Unavailable", records.mostTokensDay?.coverage, records.mostTokensDay?.date)
        Stat("Most tokens in a week", records.mostTokensWeek?.value?.toString() ?: "Unavailable", records.mostTokensWeek?.coverage, records.mostTokensWeek?.weekStart)
        Stat("Highest-token card", records.highestTokensSingleCard?.totalTokens?.toString() ?: "Unavailable", records.highestTokensSingleCard?.coverage, records.highestTokensSingleCard?.title)
        Stat("Longest active-day streak", if (data.coverage.earliestObservedActivityAt == null) "Unavailable" else "${records.longestActivityStreakDays} days",
            note = "Current streak: ${records.currentActivityStreakDays} days · ${records.streakDefinition}")
        Stat("Fastest completed card", records.fastestCompletedCard?.let { durationText(it.durationSeconds) } ?: "Unavailable", note = records.fastestCompletedCard?.title)
        Stat("Longest completed card", records.longestCompletedCard?.let { durationText(it.durationSeconds) } ?: "Unavailable", note = records.longestCompletedCard?.title)
    }
    CoverageDetails(data.coverage)
}

@Composable
private fun CoverageDetails(coverage: StatisticsCoverage) {
    Section("About this history") {
        CoverageNote(coverage.status)
        Text("Earliest activity: ${observedDate(coverage.earliestObservedActivityAt) ?: "Unavailable"}")
        Text("Earliest completion: ${observedDate(coverage.earliestCompletionAt) ?: "Unavailable"}")
        Text("Earliest available tokens: ${observedDate(coverage.earliestTokenUsageAt) ?: "Unavailable"}")
        coverage.notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun ActivityCalendar(data: StatisticsData) {
    val today = remember { LocalDate.now(historyZone) }
    val earliest = observedDate(data.coverage.earliestObservedActivityAt)
    val firstYear = earliest?.take(4)?.toIntOrNull() ?: today.year
    var year by remember { mutableIntStateOf(today.year) }
    var selected by remember { mutableStateOf<String?>(null) }
    val byDate = remember(data.activity) { data.activity.associateBy { it.date } }
    val dates = remember(year) { (1..LocalDate.of(year, 1, 1).lengthOfYear()).map { LocalDate.ofYearDay(year, it) } }
    Section("Activity calendar") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { year--; selected = null }, enabled = year > firstYear) { Text("‹") }
            Text("$year")
            OutlinedButton(onClick = { year++; selected = null }, enabled = year < today.year) { Text("›") }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            val leading = LocalDate.of(year, 1, 1).dayOfWeek.value - 1
            (0 until (leading + dates.size + 6) / 7).forEach { week ->
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    (0..6).forEach { weekday ->
                        val index = week * 7 + weekday - leading
                        if (index in dates.indices) {
                            val date = dates[index].toString()
                            val day = byDate[date]
                            val status = activityStatus(date, earliest, today.toString(), day != null)
                            val color = when {
                                status == "future" -> Color.White
                                status == "unavailable" -> Color.LightGray
                                day!!.completedCards > 0 -> Color(0xFF2563EB)
                                day.cardsCreated > 0 -> Color(0xFF0F766E)
                                day.totalTokens != null || day.tokenDataStatus != "unavailable" -> Color(0xFFA78BFA)
                                else -> Color(0xFFF1F5F9)
                            }
                            Surface(onClick = { selected = date }, color = color, modifier = Modifier.size(16.dp)) {}
                        } else Spacer(Modifier.size(16.dp))
                    }
                }
            }
        }
        selected?.let { date ->
            val day = byDate[date]
            val status = activityStatus(date, earliest, today.toString(), day != null)
            Text(if (status != "observed") "$date: $status history" else
                "$date: ${day!!.completedCards} completed, ${day.cardsCreated} created, ${day.totalTokens?.toString() ?: "tokens unavailable"} (${day.tokenDataStatus} token coverage)")
        }
        Text("Blue: completed · Teal: created · Violet: reported tokens · Gray: unavailable · White: future", style = MaterialTheme.typography.bodySmall)
        Text("Dates before retained activity are unavailable, not zero. Token-active days require available usage data.", style = MaterialTheme.typography.bodySmall)
    }
}
