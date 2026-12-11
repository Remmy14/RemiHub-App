package com.alex.remihub.finance

import android.graphics.Paint
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.alex.remihub.common.RetrofitClient
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun FinanceScreen(
    refreshToken: Int = 0,
    canManageManualAccounts: Boolean = false,
    onManualAccountsClick: () -> Unit = {},
    onAccountHealthClick: () -> Unit = {}
) {
    var summary by remember { mutableStateOf<FinanceSummary?>(null) }
    var history by remember { mutableStateOf<List<FinanceHistoryPoint>>(emptyList()) }
    var summaryError by remember { mutableStateOf<String?>(null) }
    var historyError by remember { mutableStateOf<String?>(null) }
    var historyLoaded by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()

    suspend fun refresh() {
        isRefreshing = true
        summaryError = null
        historyError = null
        historyLoaded = false
        try {
            summary = RetrofitClient.financeService.getSummary()
        } catch (e: CancellationException) { isRefreshing = false; throw e }
        catch (e: Exception) {
            summary = null
            summaryError = if (e is HttpException && e.code() == 404) "No financial snapshot is available."
                else "Unable to load the latest financial snapshot."
            Log.e("FinanceScreen", "Failed to load finance summary", e)
        }
        try {
            history = orderedHistory(RetrofitClient.financeService.getHistory(limit = 36))
            historyLoaded = true
        } catch (e: CancellationException) { isRefreshing = false; throw e }
        catch (e: Exception) {
            historyError = "Financial history is unavailable. Pull to retry."
            Log.e("FinanceScreen", "Failed to load finance history", e)
        } finally {
            isRefreshing = false
        }
    }

    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = {
            coroutineScope.launch {
                refresh()
            }
        }
    )

    LaunchedEffect(refreshToken) {
        refresh()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pullRefresh(pullRefreshState)
    ) {
        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .background(MaterialTheme.colorScheme.background)
                .padding(20.dp)
        ) {
            Text(
                text = "Finance",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Monthly net worth snapshot",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )

            Spacer(modifier = Modifier.height(20.dp))

            if (canManageManualAccounts) {
                Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onAccountHealthClick),
                    shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Account Health", style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold)
                        Text("Review account evidence before the next monthly snapshot",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onManualAccountsClick),
                    shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Manual Accounts", style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold)
                        Text("View and update accounts you maintain yourself",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
            }

            when {
                summary == null && isRefreshing && summaryError == null -> {
                    LoadingCard()
                }
                else -> {
                    summaryError?.let { ErrorCard(errorMessage = it) }
                    summary?.let { currentSummary ->
                        FinanceSnapshotHeader(summary = currentSummary, history = history)
                        Spacer(modifier = Modifier.height(18.dp))
                    }
                    if (history.isNotEmpty()) {
                        NetWorthHistoryCard(history = history)
                        Spacer(modifier = Modifier.height(18.dp))
                    }
                    FinanceHistoryDetails(history, historyLoaded, historyError, isRefreshing)
                    summary?.let { currentSummary ->
                        Spacer(modifier = Modifier.height(18.dp))
                        FinanceCategorySection(summary = currentSummary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        PullRefreshIndicator(
            refreshing = isRefreshing,
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun FinanceHistoryDetails(
    history: List<FinanceHistoryPoint>, loaded: Boolean, error: String?, refreshing: Boolean
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Financial history", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
            if (!loaded && refreshing) Text("Loading persisted snapshots…")
            if (showEmptyHistory(loaded, history, error)) Text("No financial snapshots are available.")
            if (history.isNotEmpty()) {
                Text("Last successful snapshot: ${lastSuccessfulMonth(history)?.let(::formatMonth) ?: "None in loaded history"}",
                    style = MaterialTheme.typography.bodySmall)
                history.asReversed().forEach { point ->
                    Divider()
                    Text(formatMonth(point.snapshotMonth), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold)
                    Text("Assets: ${formatCurrency(point.totalAssets)}")
                    Text("Liabilities: ${formatCurrency(point.totalLiabilities)}")
                    Text("Net worth: ${formatCurrency(point.netWorth)}")
                    Text("Status: ${snapshotStatus(point.status)}",
                        color = if (point.status == "success") MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.error)
                }
                Text("Historical account details are not available. Account details elsewhere use the latest snapshot only.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun FinanceSnapshotHeader(
    summary: FinanceSummary,
    history: List<FinanceHistoryPoint>
) {
    val previous = history
        .filter { it.snapshotMonth < summary.snapshotMonth }
        .maxByOrNull { it.snapshotMonth }

    val delta = previous?.let { summary.netWorth - it.netWorth }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(6.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "Current Net Worth",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = formatCurrency(summary.netWorth),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Snapshot: ${formatMonth(summary.snapshotMonth)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
            )

            if (delta != null) {
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "${if (delta >= 0) "▲" else "▼"} ${formatCurrency(abs(delta))} since previous snapshot",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (delta >= 0) Color(0xFF2E7D32) else Color(0xFFC62828),
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniFinanceStat(
                    label = "Assets",
                    value = formatCurrency(summary.totalAssets),
                    modifier = Modifier.weight(1f)
                )

                MiniFinanceStat(
                    label = "Debt",
                    value = "-${formatCurrency(summary.totalLiabilities)}",
                    modifier = Modifier.weight(1f)
                )
            }

            if (summary.status != "success") {
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Status: ${snapshotStatus(summary.status)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
fun MiniFinanceStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun NetWorthHistoryCard(history: List<FinanceHistoryPoint>) {
    val first = history.firstOrNull()
    val latest = history.lastOrNull()
    val totalChange = if (first != null && latest != null) latest.netWorth - first.netWorth else null

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Net Worth Trend",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "${history.size} snapshots",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                }

                if (totalChange != null) {
                    Text(
                        text = "${if (totalChange >= 0) "+" else "-"}${formatCurrency(abs(totalChange))}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (totalChange >= 0) Color(0xFF2E7D32) else Color(0xFFC62828)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            NetWorthLineChart(
                history = history,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
            )
        }
    }
}

@Composable
fun NetWorthLineChart(
    history: List<FinanceHistoryPoint>,
    modifier: Modifier = Modifier
) {
    if (history.size < 2) {
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center
        ) {
            Text("Need at least two snapshots to show a trend.")
        }
        return
    }

    val values = history.map { it.netWorth }
    val trendValues = calculateTrendValues(values)

    val minValue = min(values.minOrNull() ?: 0.0, trendValues.minOrNull() ?: 0.0)
    val maxValue = max(values.maxOrNull() ?: 0.0, trendValues.maxOrNull() ?: 0.0)
    val range = (maxValue - minValue).takeIf { it > 0.0 } ?: 1.0

    val axisColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
    val textColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    val lineColor = MaterialTheme.colorScheme.primary
    val trendColor = MaterialTheme.colorScheme.tertiary

    Canvas(modifier = modifier) {
        val leftPad = 58.dp.toPx()
        val rightPad = 12.dp.toPx()
        val topPad = 16.dp.toPx()
        val bottomPad = 36.dp.toPx()

        val chartLeft = leftPad
        val chartRight = size.width - rightPad
        val chartTop = topPad
        val chartBottom = size.height - bottomPad
        val chartWidth = chartRight - chartLeft
        val chartHeight = chartBottom - chartTop

        fun xFor(index: Int): Float {
            return chartLeft + (index.toFloat() / (history.lastIndex.toFloat())) * chartWidth
        }

        fun yFor(value: Double): Float {
            val normalized = ((value - minValue) / range).toFloat()
            return chartBottom - normalized * chartHeight
        }

        // Horizontal grid lines
        repeat(4) { idx ->
            val y = chartTop + (idx / 3f) * chartHeight
            drawLine(
                color = axisColor,
                start = Offset(chartLeft, y),
                end = Offset(chartRight, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        // Actual net worth line
        values.indices.drop(1).filter { adjacentSnapshotMonths(history[it - 1].snapshotMonth, history[it].snapshotMonth) }.forEach { index ->
            drawLine(
                color = lineColor,
                start = Offset(xFor(index - 1), yFor(values[index - 1])),
                end = Offset(xFor(index), yFor(values[index])),
                strokeWidth = 3.dp.toPx()
            )
        }

        // Trend line
        trendValues.indices.drop(1).filter { adjacentSnapshotMonths(history[it - 1].snapshotMonth, history[it].snapshotMonth) }.forEach { index ->
            drawLine(
                color = trendColor,
                start = Offset(xFor(index - 1), yFor(trendValues[index - 1])),
                end = Offset(xFor(index), yFor(trendValues[index])),
                strokeWidth = 2.dp.toPx()
            )
        }

        // Points
        values.indices.forEach { index ->
            drawCircle(
                color = lineColor,
                radius = 4.dp.toPx(),
                center = Offset(xFor(index), yFor(values[index]))
            )
        }

        val labelPaint = Paint().apply {
            color = android.graphics.Color.GRAY
            textSize = 11.dp.toPx()
            isAntiAlias = true
        }

        drawContext.canvas.nativeCanvas.drawText(
            compactCurrency(maxValue),
            0f,
            chartTop + 6.dp.toPx(),
            labelPaint
        )

        drawContext.canvas.nativeCanvas.drawText(
            compactCurrency(minValue),
            0f,
            chartBottom,
            labelPaint
        )

        drawContext.canvas.nativeCanvas.drawText(
            formatShortMonth(history.first().snapshotMonth),
            chartLeft,
            size.height - 8.dp.toPx(),
            labelPaint
        )

        drawContext.canvas.nativeCanvas.drawText(
            formatShortMonth(history.last().snapshotMonth),
            chartRight - 58.dp.toPx(),
            size.height - 8.dp.toPx(),
            labelPaint
        )
    }

    Spacer(modifier = Modifier.height(6.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = "● Net Worth",
            style = MaterialTheme.typography.labelSmall,
            color = lineColor
        )

        Spacer(modifier = Modifier.width(16.dp))

        Text(
            text = "— Trend",
            style = MaterialTheme.typography.labelSmall,
            color = trendColor
        )
    }
}

@Composable
fun FinanceCategorySection(summary: FinanceSummary) {
    var expandedCategory by remember { mutableStateOf<String?>(null) }

    Text(
        text = "Breakdown",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold
    )

    Spacer(modifier = Modifier.height(10.dp))

    val sortedCategories = summary.categories.sortedWith(
        compareBy<FinanceSummaryCategory> {
            when (it.assetCategory) {
                "home" -> 0
                "retirement" -> 1
                "brokerage" -> 2
                "cash" -> 3
                "hsa" -> 4
                "vehicle" -> 5
                "liability" -> 6
                else -> 7
            }
        }.thenBy { it.assetCategory }
    )

    sortedCategories.forEach { category ->
        val items = summary.items
            .filter { it.assetCategory == category.assetCategory }
            .sortedByDescending { it.value }

        FinanceCategoryCard(
            category = category,
            items = items,
            expanded = expandedCategory == category.assetCategory,
            onClick = {
                expandedCategory =
                    if (expandedCategory == category.assetCategory) null
                    else category.assetCategory
            }
        )

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
fun FinanceCategoryCard(
    category: FinanceSummaryCategory,
    items: List<FinanceSnapshotItem>,
    expanded: Boolean,
    onClick: () -> Unit
) {
    val isDebt = category.assetCategory == "liability"
    val displayValue = if (isDebt) -category.value else category.value

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(3.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = categoryEmoji(category.assetCategory),
                    style = MaterialTheme.typography.headlineSmall
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = categoryLabel(category.assetCategory),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "${items.size} item${if (items.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatCurrency(displayValue),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isDebt) Color(0xFFC62828) else MaterialTheme.colorScheme.onSurface
                    )

                    Text(
                        text = if (expanded) "Hide" else "Details",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))
                    Divider()
                    Spacer(modifier = Modifier.height(8.dp))

                    items.forEach { item ->
                        FinanceBreakdownRow(item = item)
                    }
                }
            }
        }
    }
}

@Composable
fun FinanceBreakdownRow(item: FinanceSnapshotItem) {
    val isDebt = item.assetCategory == "liability"
    val displayValue = if (isDebt) -item.value else item.value

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )

            val subText = listOfNotNull(
                when (item.source) {
                    "manual" -> "Manual"
                    "plaid" -> "Plaid synced"
                    "kbb" -> "KBB valuation"
                    else -> item.institutionLabel
                },
                item.institutionLabel.takeIf { item.source != "manual" && it != null },
                item.confidence.takeIf { it.isNotBlank() && it != item.source }
            ).joinToString(" • ")

            if (subText.isNotBlank()) {
                Text(
                    text = subText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                )
            }
        }

        Text(
            text = formatCurrency(displayValue),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = if (isDebt) Color(0xFFC62828) else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun LoadingCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
    }
}

@Composable
fun ErrorCard(errorMessage: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Text(
            text = errorMessage,
            modifier = Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.onErrorContainer
        )
    }
}

fun calculateTrendValues(values: List<Double>): List<Double> {
    if (values.size < 2) return values

    val n = values.size
    val xMean = (0 until n).average()
    val yMean = values.average()

    val numerator = values.indices.sumOf { index ->
        (index - xMean) * (values[index] - yMean)
    }

    val denominator = values.indices.sumOf { index ->
        val diff = index - xMean
        diff * diff
    }.takeIf { it != 0.0 } ?: return values

    val slope = numerator / denominator
    val intercept = yMean - slope * xMean

    return values.indices.map { index ->
        intercept + slope * index
    }
}

fun formatCurrency(value: Double): String {
    return NumberFormat.getCurrencyInstance(Locale.US).format(value)
}

fun compactCurrency(value: Double): String {
    val absValue = abs(value)

    return when {
        absValue >= 1_000_000 -> "$${"%.2f".format(value / 1_000_000)}M"
        absValue >= 1_000 -> "$${"%.0f".format(value / 1_000)}K"
        else -> formatCurrency(value)
    }
}

fun formatMonth(dateString: String): String {
    return try {
        val date = LocalDate.parse(dateString)
        date.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
    } catch (_: Exception) {
        dateString
    }
}

fun formatShortMonth(dateString: String): String {
    return try {
        val date = LocalDate.parse(dateString)
        date.format(DateTimeFormatter.ofPattern("MMM yy"))
    } catch (_: Exception) {
        dateString
    }
}

fun categoryLabel(category: String): String {
    return when (category) {
        "cash" -> "Cash / Savings"
        "brokerage" -> "Brokerage"
        "retirement" -> "Retirement"
        "hsa" -> "HSA"
        "home" -> "Home"
        "vehicle" -> "Vehicles"
        "liability" -> "Debt"
        "education" -> "Education"
        else -> category.replaceFirstChar { it.uppercase() }
    }
}

fun categoryEmoji(category: String): String {
    return when (category) {
        "cash" -> "💵"
        "brokerage" -> "📈"
        "retirement" -> "🏦"
        "hsa" -> "⚕️"
        "home" -> "🏠"
        "vehicle" -> "🚗"
        "liability" -> "💳"
        "education" -> "🎓"
        else -> "📊"
    }
}
