package com.alex.remihub.speedtest
import com.alex.remihub.ui.ModuleIntro

import android.graphics.Paint
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.alex.remihub.common.RetrofitClient
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

import java.time.LocalDateTime

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun SpeedTestScreen() {
    var latestReading by remember { mutableStateOf<SpeedTestReading?>(null) }
    var readings by remember { mutableStateOf<List<SpeedTestReading>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var lastUpdated by remember { mutableStateOf("") }
    var selectedRange by remember { mutableStateOf(6) }
    var chartKey by remember { mutableStateOf(0) }

    val coroutineScope = rememberCoroutineScope()
    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = {
            isRefreshing = true
            coroutineScope.launch {
                refreshSpeedTestData(
                    onSuccess = { latest, data ->
                        latestReading = latest
                        readings = data.map { it.copy() }
                        isRefreshing = false
                        chartKey++
                        lastUpdated = "Last updated: ${ZonedDateTime.now().toLocalTime()}"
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
        val ts = LocalDateTime.parse(it.recorded_at).atOffset(ZoneOffset.UTC)
        ts.isAfter(cutoff.toOffsetDateTime())
    }

    val downloadMin = filteredReadings.minOfOrNull { it.download_mbps } ?: 0.0
    val downloadMax = filteredReadings.maxOfOrNull { it.download_mbps } ?: 0.0

    val uploadMin = filteredReadings.minOfOrNull { it.upload_mbps } ?: 0.0
    val uploadMax = filteredReadings.maxOfOrNull { it.upload_mbps } ?: 0.0

    val pingMin = filteredReadings.minOfOrNull { it.ping_ms } ?: 0.0
    val pingMax = filteredReadings.maxOfOrNull { it.ping_ms } ?: 0.0

    LaunchedEffect(Unit) {
        isRefreshing = true
        refreshSpeedTestData(
            onSuccess = { latest, data ->
                latestReading = latest
                readings = data
                isRefreshing = false
                chartKey++
                lastUpdated = "Last updated: ${ZonedDateTime.now().toLocalTime()}"
            },
            onError = { msg ->
                errorMessage = msg
                isRefreshing = false
            }
        )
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
                .padding(24.dp)
        ) {
            ModuleIntro("Network", "Speed Test", "Connection speed over time")
            Spacer(modifier = Modifier.height(22.dp))
            Text(lastUpdated, style = MaterialTheme.typography.labelSmall)
            Spacer(modifier = Modifier.height(24.dp))

            if (latestReading != null) {
                SpeedMetricsCardRow(
                    current = latestReading!!,
                    downloadMin = downloadMin,
                    downloadMax = downloadMax,
                    uploadMin = uploadMin,
                    uploadMax = uploadMax,
                    pingMin = pingMin,
                    pingMax = pingMax
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            SpeedTimeRangeSelector(
                selectedRange = selectedRange,
                onRangeSelected = {
                    selectedRange = it
                    chartKey++
                }
            )

            Spacer(modifier = Modifier.height(24.dp))

            if (filteredReadings.isNotEmpty()) {
                key(chartKey) {
                    SpeedTestChart(readings = filteredReadings)
                }
            } else {
                Text("Loading chart...", style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(modifier = Modifier.height(22.dp))

            Button(
                onClick = {
                    coroutineScope.launch {
                        refreshSpeedTestData(
                            onSuccess = { latest, data ->
                                latestReading = latest
                                readings = data.map { it.copy() }
                                lastUpdated = "Last updated: ${ZonedDateTime.now().toLocalTime()}"
                                chartKey++
                            },
                            onError = { msg ->
                                errorMessage = msg
                            }
                        )
                    }
                }
            ) {
                Text("Force Refresh")
            }

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = errorMessage!!,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        PullRefreshIndicator(
            refreshing = isRefreshing,
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

suspend fun refreshSpeedTestData(
    onSuccess: (SpeedTestReading, List<SpeedTestReading>) -> Unit,
    onError: (String) -> Unit
) {
    Log.d("RemiHub", "Starting refreshSpeedTestData")
    try {
        val latestResponse = RetrofitClient.speedTestService.getLatestSpeedTest()
        val latest = latestResponse.data

        val now = ZonedDateTime.now(ZoneOffset.UTC)
        val start = now.minusHours(24)
        val formatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME
        val startStr = start.format(formatter)
        val endStr = now.format(formatter)

        val result = RetrofitClient.speedTestService.getReadings(startStr, endStr)

        if (latestResponse.success && result.success) {
            onSuccess(latest, result.data)
        } else {
            onError("One or more requests failed")
        }
    } catch (e: Exception) {
        onError("Failed to load speed test data: ${e.localizedMessage}")
    }
}

@Composable
fun SpeedTimeRangeSelector(selectedRange: Int, onRangeSelected: (Int) -> Unit) {
    val options = listOf(1, 6, 12, 24)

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
fun SpeedMetricsCardRow(
    current: SpeedTestReading,
    downloadMin: Double,
    downloadMax: Double,
    uploadMin: Double,
    uploadMax: Double,
    pingMin: Double,
    pingMax: Double
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SpeedMetricCard(
            modifier = Modifier.weight(1f),
            emoji = "⬇️",
            value = "${"%.1f".format(current.download_mbps)}",
            unit = "Mbps",
            label = "Download",
            high = downloadMax,
            low = downloadMin
        )

        SpeedMetricCard(
            modifier = Modifier.weight(1f),
            emoji = "⬆️",
            value = "${"%.1f".format(current.upload_mbps)}",
            unit = "Mbps",
            label = "Upload",
            high = uploadMax,
            low = uploadMin
        )

        SpeedMetricCard(
            modifier = Modifier.weight(1f),
            emoji = "📶",
            value = "${"%.1f".format(current.ping_ms)}",
            unit = "ms",
            label = "Latency",
            high = pingMax,
            low = pingMin
        )
    }
}

@Composable
fun SpeedMetricCard(
    modifier: Modifier = Modifier,
    emoji: String,
    value: String,
    unit: String,
    label: String,
    high: Double,
    low: Double
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(emoji)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "$value $unit",
                style = MaterialTheme.typography.headlineMedium
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(12.dp))
            Text("High: ${"%.1f".format(high)}", style = MaterialTheme.typography.labelSmall)
            Text("Low: ${"%.1f".format(low)}", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun SpeedTestChart(readings: List<SpeedTestReading>) {
    val timestamps = readings.map {
        LocalDateTime.parse(it.recorded_at).toEpochSecond(ZoneOffset.UTC)
    }
    val startSec = timestamps.first()
    val duration = (timestamps.last() - startSec).takeIf { it != 0L } ?: 1L

    val downloadValues = readings.map { it.download_mbps }
    val uploadValues = readings.map { it.upload_mbps }
    val pingValues = readings.map { it.ping_ms }

    val speedMin = minOf(
        downloadValues.minOrNull() ?: 0.0,
        uploadValues.minOrNull() ?: 0.0
    )
    val speedMax = maxOf(
        downloadValues.maxOrNull() ?: 1.0,
        uploadValues.maxOrNull() ?: 1.0
    )
    val speedRange = (speedMax - speedMin).takeIf { it != 0.0 } ?: 1.0

    val pingMin = pingValues.minOrNull() ?: 0.0
    val pingMax = pingValues.maxOrNull() ?: 1.0
    val pingRange = (pingMax - pingMin).takeIf { it != 0.0 } ?: 1.0

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Latency (ms)", style = MaterialTheme.typography.titleMedium)
            Text("Speed (Mbps)", style = MaterialTheme.typography.titleMedium)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
        ) {
            val width = size.width
            val height = size.height

            fun xForIndex(index: Int): Float {
                return ((timestamps[index] - startSec).toFloat() / duration.toFloat()) * width
            }

            fun mapSpeed(value: Double): Float {
                return height - ((value - speedMin) / speedRange).toFloat() * height
            }

            fun mapPing(value: Double): Float {
                return height - ((value - pingMin) / pingRange).toFloat() * height
            }

            val axisPaint = Paint().apply {
                color = android.graphics.Color.GRAY
                textSize = 28f
            }

            drawLine(
                color = Color.Gray,
                start = Offset(0f, height),
                end = Offset(width, height)
            )

            drawLine(
                color = Color.Gray,
                start = Offset(0f, 0f),
                end = Offset(0f, height)
            )

            if (readings.size > 1) {
                for (i in 0 until readings.lastIndex) {
                    drawLine(
                        color = Color.Blue,
                        start = Offset(xForIndex(i), mapDownload(readings[i].download_mbps, speedMin, speedRange, height)),
                        end = Offset(xForIndex(i + 1), mapDownload(readings[i + 1].download_mbps, speedMin, speedRange, height)),
                        strokeWidth = 4f
                    )

                    drawLine(
                        color = Color(0xFF2E8B57),
                        start = Offset(xForIndex(i), mapUpload(readings[i].upload_mbps, speedMin, speedRange, height)),
                        end = Offset(xForIndex(i + 1), mapUpload(readings[i + 1].upload_mbps, speedMin, speedRange, height)),
                        strokeWidth = 4f
                    )

                    drawLine(
                        color = Color.Red,
                        start = Offset(xForIndex(i), mapPing(readings[i].ping_ms)),
                        end = Offset(xForIndex(i + 1), mapPing(readings[i + 1].ping_ms)),
                        strokeWidth = 3f
                    )
                }
            }

            drawContext.canvas.nativeCanvas.drawText(
                "${"%.1f".format(pingMax)}",
                8f,
                28f,
                axisPaint
            )
            drawContext.canvas.nativeCanvas.drawText(
                "${"%.1f".format(pingMin)}",
                8f,
                height - 8f,
                axisPaint
            )
            drawContext.canvas.nativeCanvas.drawText(
                "${"%.1f".format(speedMax)}",
                width - 90f,
                28f,
                axisPaint
            )
            drawContext.canvas.nativeCanvas.drawText(
                "${"%.1f".format(speedMin)}",
                width - 90f,
                height - 8f,
                axisPaint
            )
        }
    }
}

private fun mapDownload(value: Double, min: Double, range: Double, height: Float): Float {
    return height - ((value - min) / range).toFloat() * height
}

private fun mapUpload(value: Double, min: Double, range: Double, height: Float): Float {
    return height - ((value - min) / range).toFloat() * height
}
