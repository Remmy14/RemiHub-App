package com.alex.remihub.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.text.NumberFormat

@Composable
fun ModuleIntro(eyebrow: String, title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(eyebrow.uppercase(Locale.getDefault()), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun MetricStrip(metrics: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Three values need more room than a phone column provides, especially for currency.
        val compact = maxWidth < 480.dp || LocalDensity.current.fontScale >= 1.3f
        if (compact && metrics.size > 2) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                metrics.forEach { (label, value) ->
                    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer,
                        RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(value, style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(label, style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            metrics.forEach { (label, value) ->
                Column(Modifier.weight(1f).background(MaterialTheme.colorScheme.primaryContainer,
                    RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 12.dp)) {
                    Text(value, style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(label, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
    }
}

@Composable
fun StatePanel(title: String, detail: String, modifier: Modifier = Modifier,
               isError: Boolean = false, action: String? = null, onAction: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().background(
        if (isError) colors.errorContainer else colors.surfaceVariant,
        RoundedCornerShape(16.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium,
            color = if (isError) colors.onErrorContainer else colors.onSurfaceVariant)
        Text(detail, style = MaterialTheme.typography.bodyMedium,
            color = if (isError) colors.onErrorContainer else colors.onSurfaceVariant)
        if (action != null && onAction != null) OutlinedButton(onClick = onAction) { Text(action) }
    }
}

fun displayTimestamp(raw: String?): String {
    if (raw.isNullOrBlank()) return "Time unavailable"
    return runCatching {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(Locale.getDefault()).withZone(ZoneId.systemDefault())
            .format(Instant.parse(raw))
    }.getOrDefault(raw)
}

fun displayCount(value: Int): String = NumberFormat.getIntegerInstance(Locale.getDefault()).format(value)
