package com.alex.remihub.humidor

import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val displayDate = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
private val displayTime = DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a", Locale.US)

internal fun friendlyDate(value: String): String =
    runCatching { LocalDate.parse(value).format(displayDate) }.getOrDefault(value)

internal fun friendlyTimestamp(value: String, zone: ZoneId = ZoneId.systemDefault()): String =
    runCatching { OffsetDateTime.parse(value).atZoneSameInstant(zone).format(displayTime) }
        .getOrDefault(value)

internal fun localOffsetTimestamp(date: LocalDate, time: LocalTime,
    zone: ZoneId = ZoneId.systemDefault()): String =
    date.atTime(time.withSecond(0).withNano(0)).atZone(zone).toOffsetDateTime().toString()

internal fun correctedSourceInput(original: CigarInput, candidate: CigarInput): CigarInput {
    if (original.provider == null) return candidate
    val changed = original.copy(source_edited = false) != candidate.copy(source_edited = false)
    return candidate.copy(source_edited = original.source_edited || candidate.source_edited || changed)
}

internal fun variantDescription(variant: ProviderVariant): String =
    listOfNotNull(variant.vitola?.takeIf(String::isNotBlank),
        variant.length?.takeIf(String::isNotBlank),
        variant.ring?.let { "$it ring" }, variant.wrapper?.takeIf(String::isNotBlank))
        .joinToString(" · ").ifBlank { "Details unavailable" }
