package com.alex.remihub.poolmonitor
import com.alex.remihub.ui.ModuleIntro

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.alex.remihub.common.RetrofitClient
import java.time.ZonedDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

// Chart Imports
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.nativeCanvas
import android.graphics.Paint
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll

// Compose + Canvas
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs

// Swipe to refresh
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException


@OptIn(ExperimentalMaterialApi::class)
@Composable
fun SwimmingPoolScreen() {
    var latestReading by remember { mutableStateOf<PoolReading?>(null) }
    var readings by remember { mutableStateOf<List<PoolReading>>(emptyList()) }
    var dashboardSummary by remember { mutableStateOf<PoolDashboardSummary?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var lastUpdated by remember { mutableStateOf("") }
    val selectedReadingState = remember { mutableStateOf<PoolReading?>(null) }
    val touchXState = remember { mutableStateOf<Float?>(null) }
    var chartKey by remember { mutableStateOf(0) }
    val chartBounds = remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var selectedRange by remember { mutableStateOf(24) }  // default to 24 hours
    val modeRepository = remember { PoolModeRepository() }
    var summerMode by remember { mutableStateOf<Boolean?>(null) }
    var isModeLoading by remember { mutableStateOf(true) }

    suspend fun refreshMode() {
        isModeLoading = true
        try {
            summerMode = modeRepository.getMode()
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            summerMode = null
        } finally {
            isModeLoading = false
        }
    }

    // Swipe to refresh
    val coroutineScope = rememberCoroutineScope()
    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = {
            isRefreshing = true
            coroutineScope.launch {
                refreshMode()
                refreshPoolData(
                    onSuccess = { latest, data, summary ->
                        latestReading = latest
                        readings = data.map { it.copy() }
                        dashboardSummary = summary
                        errorMessage = null
                        isRefreshing = false
                        chartKey++  // bump to force redraw
                        lastUpdated = formattedLastUpdated()
                    },
                    onError = { msg ->
                        errorMessage = msg
                        isRefreshing = false
                    }
                )
            }
        }
    )

    val now = ZonedDateTime.now(ZoneOffset.UTC)
    val cutoff = now.minusHours(selectedRange.toLong())

    val filteredReadings = readings.filter {
        val ts = ZonedDateTime.parse(it.timestamp)
        ts.isAfter(cutoff)
    }

    // Calculate mins/maxes from filtered data
    val inletMin = filteredReadings.minOfOrNull { it.inletTemp } ?: 0.0
    val inletMax = filteredReadings.maxOfOrNull { it.inletTemp } ?: 0.0

    val nonNullSetTemps = filteredReadings.mapNotNull { it.setTemp }
    val setMin = nonNullSetTemps.minOrNull()
    val setMax = nonNullSetTemps.maxOrNull()

    val airMin = filteredReadings.minOfOrNull { it.airTemp } ?: 0.0
    val airMax = filteredReadings.maxOfOrNull { it.airTemp } ?: 0.0


    // Auto-load on first render
    LaunchedEffect(Unit) {
        isRefreshing = true
        refreshMode()
        refreshPoolData(
            onSuccess = { latest, data, summary ->
                latestReading = latest
                readings = data
                dashboardSummary = summary
                errorMessage = null
                isRefreshing = false
                chartKey++  // bump to force redraw
                lastUpdated = formattedLastUpdated()
            },
            onError = { msg ->
                errorMessage = msg
                isRefreshing = false
            }
        )
    }

    key(chartKey) {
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
                    .padding(24.dp)
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val position = event.changes.firstOrNull()?.position ?: continue

                                val inChart = chartBounds.value?.contains(position) ?: false
                                if (!inChart) {
                                    touchXState.value = null
                                    selectedReadingState.value = null
                                }
                            }
                        }
                    }
            ) {
                ModuleIntro("Backyard", "Pool Monitor", "Water conditions and trends")
                Spacer(modifier = Modifier.height(12.dp))
                when (summerMode) {
                    false -> Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer
                        )
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            Text("Winter mode — scraping paused", style = MaterialTheme.typography.titleMedium)
                            Text("Readings below are historical; new pool readings are not being collected.")
                        }
                    }
                    null -> Text(
                        if (isModeLoading) "Checking pool mode..." else "Pool mode unavailable. Refresh to try again.",
                        color = MaterialTheme.colorScheme.error
                    )
                    true -> Unit
                }
                Spacer(modifier = Modifier.height(22.dp))
                Text(lastUpdated, style = MaterialTheme.typography.labelSmall)
                errorMessage?.let { message ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))

                // Granular metrics at top of screen
                if (latestReading != null) {
                    PoolMetricsCardRow(
                        current = latestReading!!,
                        inletMin = inletMin,
                        inletMax = inletMax,
                        setMin ?: Double.NaN,
                        setMax ?: Double.NaN,
                        airMin = airMin,
                        airMax = airMax
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    PoolSummaryCardRow(
                        summary = dashboardSummary,
                        selectedRange = selectedRange
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Time range selector buttons
                TimeRangeSelector(
                    selectedRange = selectedRange,
                    onRangeSelected = {
                        selectedRange = it
                        chartKey++ // Trigger redraw
                    }
                )
                Spacer(modifier = Modifier.height(24.dp))

                // Pool Temperature chart
                if (readings.isNotEmpty()) {
                    key(chartKey) {
                        PoolTemperatureChart(
                            readings = filteredReadings,
                            selectedReadingState = selectedReadingState,
                            touchXState,
                            onBoundsChanged = { chartBounds.value = it }
                        )
                    }
                } else {
                    Text(
                        if (summerMode == false) "No recent readings. Pool scraping is paused."
                        else "Loading chart...",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(modifier = Modifier.height(22.dp))
                Button(onClick = {
                    coroutineScope.launch {
                        Log.d("RemiHub", "Button clicked")
                        refreshMode()
                        refreshPoolData(
                            onSuccess = { latest, data, summary ->
                                latestReading = latest
                                readings = data.map { it.copy() }
                                dashboardSummary = summary
                                errorMessage = null
                                chartKey++
                                lastUpdated = formattedLastUpdated()
                            },
                            onError = { msg ->
                                errorMessage = msg
                            }
                        )
                    }
                }) {
                    Text("Force Refresh")
                }
            }
            PullRefreshIndicator(
                refreshing = isRefreshing,
                state = pullRefreshState,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}

suspend fun refreshPoolData(
    onSuccess: (PoolReading, List<PoolReading>, PoolDashboardSummary?) -> Unit,
    onError: (String) -> Unit
) {
    Log.d("RemiHub", "Starting refreshPoolData")
    try {
        val dashboardResponse = RetrofitClient.poolMonitorService.getDashboard()
        val dashboard = dashboardResponse.data

        if (dashboardResponse.success && dashboard != null) {
            Log.d("RemiHub", "Dashboard refresh success: updating state")
            onSuccess(dashboard.latest, dashboard.readings, dashboard.summary)
            return
        }

        Log.w("RemiHub", "Dashboard request failed; falling back to legacy pool endpoints")
        refreshPoolDataLegacy(onSuccess, onError)
    } catch (e: Exception) {
        Log.e(
            "RemiHub",
            "Dashboard request failed: ${e.localizedMessage}; falling back to legacy pool endpoints"
        )
        refreshPoolDataLegacy(onSuccess, onError)
    }
}

private suspend fun refreshPoolDataLegacy(
    onSuccess: (PoolReading, List<PoolReading>, PoolDashboardSummary?) -> Unit,
    onError: (String) -> Unit
) {
    try {
        val latestResponse = RetrofitClient.poolMonitorService.getLatestTemp()
        val latest = latestResponse.data

        val now = ZonedDateTime.now(ZoneOffset.UTC)

        // We will always pull 72 hours worth of data
        val start = now.minusHours(72)
        val formatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME
        val startStr = start.format(formatter)
        val endStr = now.format(formatter)

        val result = RetrofitClient.poolMonitorService.getReadings(startStr, endStr)
        if (latestResponse.success && result.success) {
            Log.d("RemiHub", "Legacy refresh success: updating state")
            onSuccess(latest, result.data, null)
        } else {
            Log.w("RemiHub", "One or more legacy requests failed")
            onError("One or more requests failed")
        }
    } catch (e: Exception) {
        Log.e("RemiHub", "Failed to load pool data: ${e.localizedMessage}")
        onError("Failed to load pool data: ${e.localizedMessage}")
    }
}

@Composable
fun TimeRangeSelector(selectedRange: Int, onRangeSelected: (Int) -> Unit) {
    val options = listOf(12, 24, 48, 72)
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        options.forEach { option ->
            val isSelected = selectedRange == option
            Button(
                onClick = { onRangeSelected(option) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.LightGray
                    }
                ),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("${option}h")
            }
        }
    }
}

@Composable
fun PoolMetricsCardRow(
    current: PoolReading,
    inletMin: Double,
    inletMax: Double,
    setMin: Double,
    setMax: Double,
    airMin: Double,
    airMax: Double
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PoolMetricCardStyled(
            icon = "💧",
            temp = current.inletTemp,
            label = "H2O Temp",
            high = inletMax,
            low = inletMin,
            modifier = Modifier.weight(1f)
        )
        PoolMetricCardStyled(
            icon = "🔥",
            temp = current.setTemp,
            label = "Set Temp",
            high = setMax,
            low = setMin,
            modifier = Modifier.weight(1f)
        )
        PoolMetricCardStyled(
            icon = "🌫️",
            temp = current.airTemp,
            label = "Air Temp",
            high = airMax,
            low = airMin,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun PoolMetricCardStyled(
    icon: String,
    temp: Double?,
    label: String,
    high: Double,
    low: Double,
    modifier: Modifier = Modifier
) {
    val tempDisplay = temp?.takeIf { !it.isNaN() }?.let {
        "%.1f°".format(it)
    } ?: "--°"

    val highDisplay = high.takeIf { !it.isNaN() }?.let {
        "%.1f°".format(it)
    } ?: "--°"

    val lowDisplay = low.takeIf { !it.isNaN() }?.let {
        "%.1f°".format(it)
    } ?: "--°"

    val valueFontSize = when {
        tempDisplay.length >= 6 -> 28.sp   // 105.4°
        tempDisplay.length >= 5 -> 34.sp   // 87.8°
        else -> 38.sp
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(6.dp),
        modifier = modifier.height(176.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = icon,
                    fontSize = 28.sp,
                    lineHeight = 28.sp,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = tempDisplay,
                    fontSize = valueFontSize,
                    lineHeight = valueFontSize,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 15.sp,
                    lineHeight = 18.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "High: $highDisplay",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Low: $lowDisplay",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun PoolSummaryCardRow(
    summary: PoolDashboardSummary?,
    selectedRange: Int
) {
    val selectedChange = summary?.rangeChanges?.get("${selectedRange}h")
    val trend = summary?.trend
    val predictedPeak = summary?.predictedPeak
    val peakTime = formatPeakTime(predictedPeak?.time)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PoolSummaryCardStyled(
            icon = "↕️",
            value = formatSignedDegrees(selectedChange),
            label = "${selectedRange}h Δ",
            detail = changeDetail(selectedChange),
            modifier = Modifier.weight(1f)
        )

        PoolSummaryCardStyled(
            icon = "📈",
            value = formatTrendDegrees(trend?.degreesPerHour),
            label = "per hr",
            detail = trend?.label ?: "Unknown",
            modifier = Modifier.weight(1f)
        )

        PoolSummaryCardStyled(
            icon = "🎯",
            value = formatDegrees(predictedPeak?.temp),
            label = if (predictedPeak?.peakReached == true) "Peak" else "Est. Peak",
            detail = peakTime,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun PoolSummaryCardStyled(
    icon: String,
    value: String,
    label: String,
    detail: String,
    modifier: Modifier = Modifier
) {
    val valueFontSize = when {
        value.length >= 7 -> 26.sp
        value.length >= 6 -> 28.sp   // +0.55°
        else -> 34.sp
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(6.dp),
        modifier = modifier.height(150.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = icon,
                    fontSize = 28.sp,
                    lineHeight = 28.sp,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = value,
                    fontSize = valueFontSize,
                    lineHeight = valueFontSize,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 15.sp,
                    lineHeight = 17.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun PoolTemperatureChart(
    readings: List<PoolReading>,
    selectedReadingState: MutableState<PoolReading?>,
    touchXState: MutableState<Float?>,
    onBoundsChanged: (androidx.compose.ui.geometry.Rect) -> Unit
) {
    if (readings.size < 2) {
        Text("Not enough chart data yet", style = MaterialTheme.typography.bodyMedium)
        return
    }

    // Split temp charts
    val inletTemps = readings.map { it.inletTemp }
    val setTemps = readings.mapNotNull { it.setTemp }
    val airTemps = readings.map { it.airTemp }

    val waterTemps = inletTemps + setTemps
    val minWater = waterTemps.minOrNull() ?: Double.NaN
    val maxWater = waterTemps.maxOrNull() ?: Double.NaN

    val minAir = airTemps.minOrNull() ?: Double.NaN
    val maxAir = airTemps.maxOrNull() ?: Double.NaN

    val airRange = (maxAir - minAir).takeIf { it != 0.0 } ?: 1.0
    val waterRange = (maxWater - minWater).takeIf { it != 0.0 } ?: 1.0

    val formatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME
    val timestamps = readings.map {
        ZonedDateTime.parse(it.timestamp, formatter).toEpochSecond()
    }
    val startSec = timestamps.first()
    val duration = timestamps.last() - startSec

    if (duration <= 0) {
        Text("Not enough chart data yet", style = MaterialTheme.typography.bodyMedium)
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(250.dp)
            .onGloballyPositioned { coords ->
                onBoundsChanged(coords.boundsInRoot())
            }
            .pointerInput(readings) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val position = event.changes.firstOrNull()?.position ?: continue
                        val tapX = position.x
                        val tappedSec = (tapX / size.width) * duration + startSec
                        val closestIdx = timestamps.indices.minByOrNull { i ->
                            abs(timestamps[i] - tappedSec)
                        }
                        if (closestIdx != null) {
                            val closestX = (
                                    (timestamps[closestIdx] - startSec).toFloat() / duration
                                    ) * size.width
                            if (abs(tapX - closestX) < 15f) {
                                touchXState.value = tapX
                                selectedReadingState.value = readings[closestIdx]
                            } else {
                                touchXState.value = null
                                selectedReadingState.value = null
                            }
                        } else {
                            touchXState.value = null
                            selectedReadingState.value = null
                        }
                    }
                }
            }
    ) {
        val boxWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val tooltipWidthPx = with(LocalDensity.current) { 150.dp.toPx() }

        Canvas(
            modifier = Modifier
                .matchParentSize()
        ) {
            val width = size.width
            val height = size.height

            fun mapAir(y: Double): Float =
                height - ((y - minAir) / airRange).toFloat() * height

            fun mapWater(y: Double): Float =
                height - ((y - minWater) / waterRange).toFloat() * height

            fun mapPoints(
                selector: (PoolReading) -> Double?,
                yMapper: (Double) -> Float,
                color: Color
            ): List<Pair<Offset, Color>> {
                return readings.mapIndexedNotNull { i, r ->
                    val v = selector(r) ?: return@mapIndexedNotNull null
                    val x = ((timestamps[i] - startSec).toFloat() / duration) * width
                    Offset(x, yMapper(v)) to color
                }
            }

            val inletPoints = mapPoints({ it.inletTemp }, ::mapWater, Color.Blue)
            val setPoints = mapPoints({ it.setTemp }, ::mapWater, Color.Red)
            val airPoints = mapPoints({ it.airTemp }, ::mapAir, Color(0xFF00897B)) // Teal

            fun drawLine(points: List<Pair<Offset, Color>>) {
                for (i in 0 until points.size - 1) {
                    drawLine(
                        color = points[i].second,
                        start = points[i].first,
                        end = points[i + 1].first,
                        strokeWidth = 4f
                    )
                }
            }

            fun drawYAxisLabels(min: Double, max: Double, isRight: Boolean) {
                val values = listOf(min, (min + max) / 2, max)
                val x = if (isRight) width - 12.dp.toPx() else 12.dp.toPx()
                val align = if (isRight) Paint.Align.LEFT else Paint.Align.RIGHT
                val paint = Paint().apply {
                    color = android.graphics.Color.DKGRAY
                    textSize = 32f
                    textAlign = align
                }

                values.forEach { value ->
                    val y = if (isRight) mapWater(value) else mapAir(value)
                    drawContext.canvas.nativeCanvas.drawText(
                        String.format("%.1f°", value),
                        x,
                        y,
                        paint
                    )
                }
            }

            drawYAxisLabels(minAir, maxAir, isRight = false)
            drawYAxisLabels(minWater, maxWater, isRight = true)

            val axisLabelPaint = Paint().apply {
                color = android.graphics.Color.DKGRAY
                textSize = 34f
                textAlign = Paint.Align.LEFT
                isFakeBoldText = true
            }

            drawContext.canvas.nativeCanvas.drawText(
                "Air Temp (°F)",
                0f,
                0f - 8.dp.toPx(),
                axisLabelPaint
            )

            axisLabelPaint.textAlign = Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(
                "Water Temp (°F)",
                width,
                0f - 8.dp.toPx(),
                axisLabelPaint
            )

            drawLine(Color.Gray, Offset(0f, height), Offset(width, height), strokeWidth = 2f) // X axis
            drawLine(Color.Gray, Offset(0f, 0f), Offset(0f, height), strokeWidth = 2f)  // Y axis

            drawLine(inletPoints)
            drawLine(setPoints)
            drawLine(airPoints)

            touchXState.value?.let { x ->
                drawLine(
                    color = Color.Gray,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 2f
                )
            }
        }

        selectedReadingState.value?.let { reading ->
            val offsetX = touchXState.value ?: 0f
            val tooltipOffsetX = if (offsetX + tooltipWidthPx + 8f > boxWidthPx) {
                // place to left of touch point
                (offsetX - tooltipWidthPx - 8f).coerceAtLeast(0f)
            } else {
                // place to right of touch point
                offsetX + 8f
            }

            val tooltipModifier = Modifier
                .absoluteOffset(
                    x = with(LocalDensity.current) { tooltipOffsetX.toDp() },
                    y = 8.dp
                )

            Column(
                modifier = tooltipModifier
                    .background(Color.White, shape = RoundedCornerShape(6.dp))
                    .border(1.dp, Color.Gray, shape = RoundedCornerShape(6.dp))
                    .padding(8.dp)
            ) {
                Text(reading.timestamp.take(16), style = MaterialTheme.typography.labelMedium)
                Text("Inlet: ${reading.inletTemp}°", color = Color.Blue)
                Text("Set: ${reading.setTemp?.toString() ?: "–"}°", color = Color.Red)
                Text("Air: ${reading.airTemp}°", color = Color(0xFF00897B))
            }
        }
    }
}

private fun formattedLastUpdated(): String {
    val formatter = DateTimeFormatter.ofPattern("h:mm:ss a")
    return "Last updated: ${ZonedDateTime.now().format(formatter)}"
}

private fun formatDegrees(value: Double?): String {
    return value?.let { "%.1f°".format(it) } ?: "--°"
}

private fun formatSignedDegrees(value: Double?): String {
    return value?.let {
        val sign = if (it > 0) "+" else ""
        "$sign${"%.1f".format(it)}°"
    } ?: "--°"
}

private fun changeDetail(value: Double?): String {
    return when {
        value == null -> "Unknown"
        value > 0.05 -> "Warmer"
        value < -0.05 -> "Cooler"
        else -> "No change"
    }
}

private fun formatPeakTime(value: String?): String {
    if (value.isNullOrBlank()) {
        return "Unknown"
    }

    return try {
        val formatter = DateTimeFormatter.ofPattern("h:mm a")
        ZonedDateTime.parse(value).format(formatter)
    } catch (e: Exception) {
        value.take(16)
    }
}

private fun formatPeakTimeShort(value: String?): String {
    if (value.isNullOrBlank()) {
        return "Unknown"
    }

    return try {
        val formatter = DateTimeFormatter.ofPattern("h a")
        ZonedDateTime.parse(value).format(formatter)
    } catch (e: Exception) {
        value.take(16)
    }
}

private fun formatTrendDegrees(value: Double?): String {
    return value?.let {
        val sign = if (it > 0) "+" else ""
        "$sign${"%.2f".format(it)}°"
    } ?: "--°"
}
