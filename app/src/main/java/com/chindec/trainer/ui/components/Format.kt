package com.chindec.trainer.ui.components

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Number in the user's locale ("12.5" / "12,5"); "–" for null. */
fun fmt(value: Double?, decimals: Int = 1): String =
    if (value == null || value.isNaN() || value.isInfinite()) "–" else String.format(Locale.getDefault(), "%.${decimals}f", value)

/** Compact number for editable fields: 1.5, 120, 0.25 (locale decimal separator). */
fun fmtEdit(value: Double): String {
    val s = String.format(Locale.getDefault(), "%.3f", value).trimEnd('0').trimEnd('.', ',')
    return if (s == "-0") "0" else s
}

/** Accepts both "12.5" and "12,5". */
fun parseNum(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()

fun fmtDateTime(ms: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(Locale.getDefault()).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(ms))

fun fmtShortDate(ms: Long): String =
    DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(ms))

/** Whole days between [ms] and [nowMs] in the local calendar. */
fun daysAgo(ms: Long, nowMs: Long = System.currentTimeMillis()): Long {
    val zone = ZoneId.systemDefault()
    val then = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    val now = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    return ChronoUnit.DAYS.between(then, now).coerceAtLeast(0)
}

fun localDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

/** 75 → "1:15", 9 → "9". */
fun fmtClock(totalSec: Int): String {
    val s = totalSec.coerceAtLeast(0)
    return if (s >= 60) String.format(Locale.US, "%d:%02d", s / 60, s % 60) else s.toString()
}
