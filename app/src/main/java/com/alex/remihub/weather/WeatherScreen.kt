package com.alex.remihub.weather

import android.graphics.Paint
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.alex.remihub.common.RetrofitClient
import kotlinx.coroutines.launch
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import com.alex.remihub.ui.ModuleIntro
import com.alex.remihub.ui.StatePanel

enum class WeatherChartType(
    val label: String,
    val unit: String
) {
    TEMP("Temp", "°F"),
    HUMIDITY("Humidity", "%"),
    WIND("Wind", "mph"),
    RAIN("Rain", "in"),
    UV_SOLAR("UV / Solar", "")
}

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun WeatherScreen() {
    var latestReading by remember { mutableStateOf<WeatherReading?>(null) }
    var readings by remember { mutableStateOf<List<WeatherReading>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var lastUpdated by remember { mutableStateOf("") }
    var selectedRange by remember { mutableStateOf(24) }
    var selectedChartType by remember { mutableStateOf(WeatherChartType.TEMP) }
    var chartKey by remember { mutableStateOf(0) }

    val selectedReadingState = remember { mutableStateOf<WeatherReading?>(null) }
    val touchXState = remember { mutableStateOf<Float?>(null) }
    val coroutineScope = rememberCoroutineScope()

    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = {
            isRefreshing = true
            coroutineScope.launch {
                refreshWeatherData(
                    maxHours = 72,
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
        ZonedDateTime.parse(it.timestamp).isAfter(cutoff)
    }

    LaunchedEffect(Unit) {
        isRefreshing = true
        refreshWeatherData(
            maxHours = 72,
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            ModuleIntro("Conditions", "Weather", "Current readings and trends")
            Spacer(modifier = Modifier.height(8.dp))
            Text(lastUpdated, style = MaterialTheme.typography.labelSmall)

            errorMessage?.let {
                Spacer(modifier = Modifier.height(12.dp))
                StatePanel("Weather unavailable", it, isError = true)
            }

            Spacer(modifier = Modifier.height(20.dp))

            latestReading?.let {
                WeatherCurrentCards(it, filteredReadings)
                Spacer(modifier = Modifier.height(20.dp))
            }

            WeatherTimeRangeSelector(
                selectedRange = selectedRange,
                onRangeSelected = {
                    selectedRange = it
                    chartKey++
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            WeatherChartSelector(
                selectedChartType = selectedChartType,
                onChartSelected = {
                    selectedChartType = it
                    selectedReadingState.value = null
                    touchXState.value = null
                    chartKey++
                }
            )

            Spacer(modifier = Modifier.height(24.dp))

            if (filteredReadings.isNotEmpty()) {
                key(chartKey, selectedChartType, selectedRange) {
                    WeatherTrendChart(
                        readings = filteredReadings,
                        chartType = selectedChartType,
                        selectedReadingState = selectedReadingState,
                        touchXState = touchXState
                    )
                }
            } else {
                Text("Loading chart...", style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = {
                    coroutineScope.launch {
                        isRefreshing = true
                        refreshWeatherData(
                            maxHours = 72,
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
            ) {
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

@RequiresApi(Build.VERSION_CODES.O)
suspend fun refreshWeatherData(
    maxHours: Int,
    onSuccess: (WeatherReading, List<WeatherReading>) -> Unit,
    onError: (String) -> Unit
) {
    try {
        val latestResponse = RetrofitClient.weatherService.getLatestWeather()

        val now = ZonedDateTime.now(ZoneOffset.UTC)
        val start = now.minusHours(maxHours.toLong())
        val formatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME

        val readingsResponse = RetrofitClient.weatherService.getReadings(
            start = start.format(formatter),
            end = now.format(formatter)
        )

        val latest = latestResponse.data

        if (latestResponse.success && readingsResponse.success && latest != null) {
            onSuccess(latest, readingsResponse.data)
        } else {
            onError("Weather data request failed")
        }
    } catch (e: Exception) {
        Log.e("RemiHub", "Failed to load weather data: ${e.localizedMessage}")
        onError("Failed to load weather data: ${e.localizedMessage}")
    }
}

@Composable
fun WeatherTimeRangeSelector(
    selectedRange: Int,
    onRangeSelected: (Int) -> Unit
) {
    val options = listOf(12, 24, 48, 72)

    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherChartSelector(
    selectedChartType: WeatherChartType,
    onChartSelected: (WeatherChartType) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Column {
        Text("Chart", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            OutlinedTextField(
                value = selectedChartType.label,
                onValueChange = {},
                readOnly = true,
                label = { Text("Select chart") },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                },
                modifier = Modifier
                    .menuAnchor()
                    .fillMaxWidth()
            )

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                WeatherChartType.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        onClick = {
                            onChartSelected(option)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun WeatherCurrentCards(
    current: WeatherReading,
    readings: List<WeatherReading>
) {
    val tempMin = readings.mapNotNull { it.tempF }.minOrNull()
    val tempMax = readings.mapNotNull { it.tempF }.maxOrNull()
    val humidityMin = readings.mapNotNull { it.humidity }.minOrNull()
    val humidityMax = readings.mapNotNull { it.humidity }.maxOrNull()
    val gustMax = readings.mapNotNull { it.windGustMph }.maxOrNull()
    val rainMax = readings.mapNotNull { it.dailyRainIn }.maxOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            WeatherMetricCard(
                icon = "🌡️",
                value = current.tempF,
                label = "Temp",
                suffix = "°",
                low = tempMin,
                high = tempMax,
                modifier = Modifier.weight(1f)
            )

            WeatherMetricCard(
                icon = "💧",
                value = current.humidity,
                label = "Humidity",
                suffix = "%",
                low = humidityMin,
                high = humidityMax,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            WeatherMetricCard(
                icon = "💨",
                value = current.windGustMph,
                label = "Gust",
                suffix = " mph",
                low = null,
                high = gustMax,
                modifier = Modifier.weight(1f)
            )

            WeatherMetricCard(
                icon = "🌧️",
                value = current.dailyRainIn,
                label = "Rain Today",
                suffix = " in",
                low = null,
                high = rainMax,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            WeatherMetricCard(
                icon = "☀️",
                value = current.uv,
                label = "UV",
                suffix = "",
                low = null,
                high = readings.mapNotNull { it.uv }.maxOrNull(),
                modifier = Modifier.weight(1f)
            )

            WeatherMetricCard(
                icon = "🔆",
                value = current.solarRadiation,
                label = "Solar",
                suffix = " W/m²",
                low = null,
                high = readings.mapNotNull { it.solarRadiation }.maxOrNull(),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun WeatherMetricCard(
    icon: String,
    value: Double?,
    label: String,
    suffix: String,
    low: Double?,
    high: Double?,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(6.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(icon, style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(4.dp))
            Text(formatWeatherValue(value, suffix), style = MaterialTheme.typography.headlineSmall)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
            Spacer(modifier = Modifier.height(8.dp))

            high?.let {
                Text("High: ${formatWeatherValue(it, suffix)}", style = MaterialTheme.typography.labelSmall)
            }

            low?.let {
                Text("Low: ${formatWeatherValue(it, suffix)}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

fun formatWeatherValue(value: Double?, suffix: String): String {
    if (value == null) {
        return "--"
    }

    return when (suffix) {
        "%", "" -> "%.0f%s".format(value, suffix)
        " in" -> "%.2f%s".format(value, suffix)
        " W/m²" -> "%.0f%s".format(value, suffix)
        else -> "%.1f%s".format(value, suffix)
    }
}

data class WeatherChartSeries(
    val label: String,
    val color: Color,
    val valueSelector: (WeatherReading) -> Double?
)

fun getWeatherChartSeries(chartType: WeatherChartType): List<WeatherChartSeries> {
    return when (chartType) {
        WeatherChartType.TEMP -> listOf(
            WeatherChartSeries("Temp", Color(0xFFE53935)) { it.tempF },
            WeatherChartSeries("Feels Like", Color(0xFFFF9800)) { it.feelsLikeF },
            WeatherChartSeries("Dew Point", Color(0xFF1E88E5)) { it.dewPointF }
        )

        WeatherChartType.HUMIDITY -> listOf(
            WeatherChartSeries("Humidity", Color(0xFF1E88E5)) { it.humidity }
        )

        WeatherChartType.WIND -> listOf(
            WeatherChartSeries("Wind", Color(0xFF43A047)) { it.windSpeedMph },
            WeatherChartSeries("Gust", Color(0xFF8E24AA)) { it.windGustMph },
            WeatherChartSeries("Max Daily Gust", Color(0xFFD81B60)) { it.maxDailyGustMph }
        )

        WeatherChartType.RAIN -> listOf(
            WeatherChartSeries("Hourly Rain", Color(0xFF1E88E5)) { it.hourlyRainIn },
            WeatherChartSeries("Daily Rain", Color(0xFF3949AB)) { it.dailyRainIn }
        )

        WeatherChartType.UV_SOLAR -> listOf(
            WeatherChartSeries("UV", Color(0xFFFDD835)) { it.uv },
            WeatherChartSeries("Solar", Color(0xFFFF9800)) { it.solarRadiation }
        )
    }
}

@Composable
fun WeatherTrendChart(
    readings: List<WeatherReading>,
    chartType: WeatherChartType,
    selectedReadingState: MutableState<WeatherReading?>,
    touchXState: MutableState<Float?>
) {
    val series = getWeatherChartSeries(chartType)
    val formatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    val validReadings = readings.filter {
        try {
            ZonedDateTime.parse(it.timestamp, formatter)
            true
        } catch (_: Exception) {
            false
        }
    }

    if (validReadings.size < 2) {
        Text("Not enough data to draw chart")
        return
    }

    val timestamps = validReadings.map {
        ZonedDateTime.parse(it.timestamp, formatter).toEpochSecond()
    }

    val startSec = timestamps.first()
    val duration = (timestamps.last() - startSec).takeIf { it > 0 } ?: 1L

    val allValues = series.flatMap { chartSeries ->
        validReadings.mapNotNull { chartSeries.valueSelector(it) }
    }

    if (allValues.isEmpty()) {
        Text("No ${chartType.label.lowercase()} values available")
        return
    }

    val minValue = allValues.minOrNull() ?: 0.0
    val maxValue = allValues.maxOrNull() ?: 1.0
    val valueRange = (maxValue - minValue).takeIf { it != 0.0 } ?: 1.0

    Card(
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "${chartType.label} Trend",
                style = MaterialTheme.typography.titleLarge
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                series.forEach {
                    Text(it.label, color = it.color, style = MaterialTheme.typography.labelMedium)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .pointerInput(validReadings, chartType) {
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
                                    touchXState.value = tapX
                                    selectedReadingState.value = validReadings[closestIdx]
                                }
                            }
                        }
                    }
            ) {
                val boxWidthPx = with(LocalDensity.current) { maxWidth.toPx() }

                Canvas(modifier = Modifier.matchParentSize()) {
                    val width = size.width
                    val height = size.height

                    fun mapY(value: Double): Float {
                        return height - ((value - minValue) / valueRange).toFloat() * height
                    }

                    fun mapX(index: Int): Float {
                        return ((timestamps[index] - startSec).toFloat() / duration) * width
                    }

                    val axisPaint = Paint().apply {
                        color = android.graphics.Color.DKGRAY
                        textSize = 30f
                        textAlign = Paint.Align.RIGHT
                    }

                    val labelValues = listOf(minValue, (minValue + maxValue) / 2, maxValue)
                    labelValues.forEach { value ->
                        drawContext.canvas.nativeCanvas.drawText(
                            formatAxisValue(value, chartType),
                            width - 4.dp.toPx(),
                            mapY(value),
                            axisPaint
                        )
                    }

                    drawLine(
                        color = Color.Gray,
                        start = Offset(0f, height),
                        end = Offset(width, height),
                        strokeWidth = 2f
                    )

                    drawLine(
                        color = Color.Gray,
                        start = Offset(0f, 0f),
                        end = Offset(0f, height),
                        strokeWidth = 2f
                    )

                    series.forEach { chartSeries ->
                        val points = validReadings.mapIndexedNotNull { index, reading ->
                            val value = chartSeries.valueSelector(reading) ?: return@mapIndexedNotNull null
                            Offset(mapX(index), mapY(value))
                        }

                        for (i in 0 until points.size - 1) {
                            drawLine(
                                color = chartSeries.color,
                                start = points[i],
                                end = points[i + 1],
                                strokeWidth = 4f
                            )
                        }
                    }

                    touchXState.value?.let { x ->
                        drawLine(
                            color = Color.Gray,
                            start = Offset(x, 0f),
                            end = Offset(x, height),
                            strokeWidth = 2f
                        )
                    }
                }

                selectedReadingState.value?.let { reading ->
                    val offsetX = touchXState.value ?: 0f
                    val tooltipWidthPx = with(LocalDensity.current) { 170.dp.toPx() }

                    val tooltipOffsetX = if (offsetX + tooltipWidthPx + 8f > boxWidthPx) {
                        (offsetX - tooltipWidthPx - 8f).coerceAtLeast(0f)
                    } else {
                        offsetX + 8f
                    }

                    Column(
                        modifier = Modifier
                            .absoluteOffset(
                                x = with(LocalDensity.current) { tooltipOffsetX.toDp() },
                                y = 8.dp
                            )
                            .background(Color.White, shape = RoundedCornerShape(6.dp))
                            .border(1.dp, Color.Gray, shape = RoundedCornerShape(6.dp))
                            .padding(8.dp)
                    ) {
                        Text(reading.timestamp.take(16), style = MaterialTheme.typography.labelMedium)

                        series.forEach { chartSeries ->
                            Text(
                                "${chartSeries.label}: ${formatWeatherValue(chartSeries.valueSelector(reading), chartType.unit)}",
                                color = chartSeries.color,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }
    }
}

fun formatAxisValue(value: Double, chartType: WeatherChartType): String {
    return when (chartType) {
        WeatherChartType.TEMP -> "%.1f°".format(value)
        WeatherChartType.HUMIDITY -> "%.0f%%".format(value)
        WeatherChartType.WIND -> "%.1f".format(value)
        WeatherChartType.RAIN -> "%.2f".format(value)
        WeatherChartType.UV_SOLAR -> "%.0f".format(value)
    }
}
