package com.platescan.anpr.ui.history

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun zoned(timestamp: Long): ZonedDateTime =
    Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())

internal fun fullTimestamp(timestamp: Long): String =
    zoned(timestamp).format(DateTimeFormatter.ofPattern("EEE, dd MMM yyyy · HH:mm:ss", Locale.getDefault()))

internal fun minuteOf(timestamp: Long): String =
    zoned(timestamp).format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()))

internal fun dateOf(timestamp: Long): LocalDate = zoned(timestamp).toLocalDate()

internal fun dateHeaderLabel(date: LocalDate, today: LocalDate): String {
    val short = date.format(DateTimeFormatter.ofPattern("dd MMM", Locale.getDefault()))
    return when (date) {
        today -> "Today · $short"
        today.minusDays(1) -> "Yesterday · $short"
        else -> {
            val pattern = if (date.year == today.year) "EEEE, dd MMM" else "dd MMM yyyy"
            date.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
        }
    }
}
