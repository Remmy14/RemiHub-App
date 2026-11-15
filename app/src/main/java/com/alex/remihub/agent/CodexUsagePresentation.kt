package com.alex.remihub.agent

import com.google.gson.JsonObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

object CodexUsagePresentation {
    fun number(value: Number?, locale: Locale = Locale.getDefault()): String =
        value?.let { java.text.NumberFormat.getIntegerInstance(locale).format(it) } ?: "Unavailable"

    fun localTime(value: String?, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String =
        value?.let { runCatching {
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(locale).withZone(zone).format(Instant.parse(it))
        }.getOrNull() } ?: "Unavailable"

    fun localDate(value: String?, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String =
        value?.let { runCatching {
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(locale).withZone(zone).format(Instant.parse(it))
        }.getOrNull() } ?: "Unavailable"

    fun countdown(value: String?, now: Instant = Instant.now()): String {
        val reset = value?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return "Reset time unavailable"
        val minutes = (java.time.Duration.between(now, reset).seconds + 59) / 60
        return if (minutes <= 0) "Reset time reached; refresh quota" else "In ${minutes / 60}h ${minutes % 60}m"
    }

    fun freshness(value: String?, now: Instant = Instant.now()): String {
        val collected = value?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return "Collection time unavailable"
        val minutes = java.time.Duration.between(collected, now).toMinutes().coerceAtLeast(0)
        return when { minutes < 1 -> "Just now"; minutes < 60 -> "$minutes min ago"; else -> "${minutes / 60}h ${minutes % 60}m ago" }
    }

    fun credits(credits: JsonObject?): String? {
        if (credits == null) return null
        val unlimited = credits.get("unlimited")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean
        val hasCredits = credits.get("has_credits")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean
        val balance = credits.get("balance")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString?.trim()
        return when {
            unlimited == true -> "Unlimited additional usage"
            balance != null && balance.isNotEmpty() && balance != "0" -> "Balance $balance"
            balance == "0" || hasCredits == false -> "No available balance"
            hasCredits == true -> "Additional usage available"
            else -> "Additional usage unavailable"
        }
    }

    fun windowName(window: CodexQuotaWindow): String = when (window.durationMinutes) {
        300 -> "Five-hour window"
        10080 -> "Weekly window"
        else -> window.name
    }
}
