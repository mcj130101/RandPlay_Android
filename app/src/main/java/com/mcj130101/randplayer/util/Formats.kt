package com.mcj130101.randplayer.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

fun formatFileSize(bytes: Long): String {
    if (bytes < 1024) return "${bytes.coerceAtLeast(0)} B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes / 1024.0
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) { value /= 1024; unit++ }
    val pattern = if (unit == 0) "%.0f %s" else "%.1f %s"
    return String.format(Locale.getDefault(), pattern, value, units[unit])
}

/** "12 Dec", with the year once it isn't this one. */
fun formatShortDate(timestamp: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val date = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
    return date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "d MMM" else "d MMM yyyy", Locale.getDefault()))
}

fun formatClock(timestamp: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(timestamp).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()))

/** Heading for a day in the history: Today, Yesterday, a weekday within the last week, then the date. */
fun formatDayHeading(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (ChronoUnit.DAYS.between(date, today)) {
    0L -> "Today"
    1L -> "Yesterday"
    in 2L..6L -> date.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault()))
    else -> date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "d MMMM" else "d MMMM yyyy", Locale.getDefault()))
}

/** "3 h 20 min" for totals, where seconds are noise. */
fun formatTotalTime(ms: Long): String {
    val minutes = ms / 60_000
    return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
}
