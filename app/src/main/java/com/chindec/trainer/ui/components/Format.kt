package com.chindec.trainer.ui.components

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun fmt(value: Double?, decimals: Int = 1): String =
    if (value == null || value.isNaN()) "--" else String.format(Locale.US, "%.${decimals}f", value)

/** Compact number for editable fields: 1.5, 120, 0.25 */
fun fmtEdit(value: Double): String {
    val s = String.format(Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
    return if (s == "-0") "0" else s
}

private val dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
private val dateFormatter = DateTimeFormatter.ofPattern("MM-dd").withZone(ZoneId.systemDefault())

fun fmtDateTime(ms: Long): String = dateTimeFormatter.format(Instant.ofEpochMilli(ms))
fun fmtShortDate(ms: Long): String = dateFormatter.format(Instant.ofEpochMilli(ms))
