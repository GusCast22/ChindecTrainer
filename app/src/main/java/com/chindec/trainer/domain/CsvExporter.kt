package com.chindec.trainer.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

data class ExportRow(
    val timestampMs: Long,
    val profile: String,
    val sessionType: String,
    val routine: String?,
    val grip: String,
    val hand: String,
    val setType: String,
    val setIndex: Int,
    val bodyWeightKg: Double,
    val peakKg: Double,
    val avgKg: Double,
    val peakPctBw: Double?,
    val avgPctBw: Double?,
    val targetKg: Double?,
    val asymmetryPct: Double?,
    val rampSec: Double?,
    val holdSec: Double?,
    val freshness: String?,
    val pain: String?,
    val notes: String?,
)

object CsvExporter {
    val HEADER = listOf(
        "timestamp", "profile", "session_type", "routine", "grip", "hand", "set_type", "set_index",
        "body_weight_kg", "peak_kg", "avg_kg", "peak_pct_bw", "avg_pct_bw", "target_kg", "asymmetry_pct",
        "ramp_s", "hold_s", "freshness", "pain_status", "notes",
    )

    private const val LINE_END = "\r\n" // RFC 4180

    /** Escapes a text field: neutralizes spreadsheet formulas, then quotes when needed. */
    fun escape(value: String?): String {
        if (value.isNullOrEmpty()) return ""
        var v = value
        if (v[0] in "=+-@\t\r") v = "'$v"
        val needsQuotes = v.any { it == ',' || it == '"' || it == '\n' || it == '\r' } ||
            v.first().isWhitespace() || v.last().isWhitespace()
        return if (needsQuotes) "\"" + v.replace("\"", "\"\"") + "\"" else v
    }

    fun num(value: Double?, decimals: Int = 2): String =
        if (value == null || value.isNaN() || value.isInfinite()) "" else String.format(Locale.US, "%.${decimals}f", value)

    fun timestamp(ms: Long, zone: ZoneId): String =
        DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(
            Instant.ofEpochMilli(ms).truncatedTo(ChronoUnit.SECONDS).atZone(zone).toOffsetDateTime(),
        )

    fun toCsv(rows: List<ExportRow>, zone: ZoneId = ZoneId.systemDefault()): String {
        val sb = StringBuilder()
        sb.append(HEADER.joinToString(",")).append(LINE_END)
        for (r in rows) {
            val fields = listOf(
                timestamp(r.timestampMs, zone),
                escape(r.profile),
                escape(r.sessionType),
                escape(r.routine),
                escape(r.grip),
                escape(r.hand),
                escape(r.setType),
                r.setIndex.toString(),
                num(r.bodyWeightKg, 1),
                num(r.peakKg),
                num(r.avgKg),
                num(r.peakPctBw, 1),
                num(r.avgPctBw, 1),
                num(r.targetKg),
                num(r.asymmetryPct, 1),
                num(r.rampSec, 1),
                num(r.holdSec, 1),
                escape(r.freshness),
                escape(r.pain),
                escape(r.notes),
            )
            sb.append(fields.joinToString(",")).append(LINE_END)
        }
        return sb.toString()
    }
}
