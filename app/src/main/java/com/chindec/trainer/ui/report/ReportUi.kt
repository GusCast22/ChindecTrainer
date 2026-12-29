package com.chindec.trainer.ui.report

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chindec.trainer.R
import com.chindec.trainer.domain.GripReport
import com.chindec.trainer.domain.HandReport
import com.chindec.trainer.domain.HoldAccuracy
import com.chindec.trainer.domain.Kpi
import com.chindec.trainer.domain.SessionHistory
import com.chindec.trainer.domain.SessionKpis
import com.chindec.trainer.domain.SessionReport
import com.chindec.trainer.domain.TargetHint
import com.chindec.trainer.ui.components.Banner
import com.chindec.trainer.ui.components.BannerKind
import com.chindec.trainer.ui.components.HandBadge
import com.chindec.trainer.ui.components.Panel
import com.chindec.trainer.ui.components.PullCurves
import com.chindec.trainer.ui.components.SectionHeader
import com.chindec.trainer.ui.components.Sparkline
import com.chindec.trainer.ui.components.StatTile
import com.chindec.trainer.ui.components.fmt
import com.chindec.trainer.ui.components.fmtClock
import com.chindec.trainer.ui.components.fmtShortDate
import com.chindec.trainer.ui.components.handRes
import com.chindec.trainer.ui.theme.AppTheme
import com.chindec.trainer.ui.theme.NumeralFamily
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** "+1.2", "−0.8" (a real minus sign), "±0.0" when it rounds to nothing. */
fun signed(v: Double, decimals: Int = 1): String {
    val text = fmt(abs(v), decimals)
    return when {
        text == fmt(0.0, decimals) -> "±$text"
        v > 0 -> "+$text"
        else -> "\u2212$text"
    }
}

/** A load in kg·s, grouped: "4,630" / "4.630". */
fun fmtLoad(kgS: Double): String = String.format(Locale.getDefault(), "%,.0f", kgS)

/** Time under tension as a number and its unit: 45 → ("45", "s"), 192 → ("3:12", "min"). */
fun tutParts(sec: Double): Pair<String, String> {
    val s = sec.roundToInt().coerceAtLeast(0)
    return if (s < 60) s.toString() to "s" else fmtClock(s) to "min"
}

/** A change in seconds: "+12 s", "−1:05 min", "±0 s". */
fun signedSec(sec: Double): String {
    val s = sec.roundToInt()
    val sign = when {
        s > 0 -> "+"
        s < 0 -> "\u2212"
        else -> "±"
    }
    val a = abs(s)
    return if (a < 60) "$sign$a s" else "$sign${fmtClock(a)} min"
}

/** A KPI's change in its own unit. */
@Composable
fun kpiDelta(k: Kpi, d: Double): String = when (k) {
    Kpi.FORCE -> signed(d) + " kg"
    Kpi.ACCURACY, Kpi.IN_ZONE -> stringResource(R.string.delta_points, signed(d, 0))
    Kpi.TUT -> signedSec(d)
    Kpi.LOAD -> (if (d >= 0.5) "+" else if (d <= -0.5) "\u2212" else "±") + fmtLoad(abs(d)) + " kg·s"
}

/** An accuracy as it reads (whole percents): its color and word follow the number shown. */
private fun shown(pct: Double): Double = floor(pct + 0.5)

/** Green when a hold was on target, amber close to it, red off. */
@Composable
fun accuracyColor(pct: Double): Color = when {
    shown(pct) >= HoldAccuracy.GOOD_PCT -> AppTheme.colors.good
    shown(pct) >= HoldAccuracy.FAIR_PCT -> AppTheme.colors.warn
    else -> AppTheme.colors.bad
}

/** "laser-guided", "dialled in", "close" or "adrift". */
@Composable
fun accuracyWord(pct: Double): String = stringResource(
    when {
        shown(pct) >= HoldAccuracy.LASER_PCT -> R.string.acc_laser
        shown(pct) >= HoldAccuracy.GOOD_PCT -> R.string.acc_good
        shown(pct) >= HoldAccuracy.FAIR_PCT -> R.string.acc_fair
        else -> R.string.acc_off
    },
)

/** "over", "under" or "centred", for an average [biasPct] off its target. */
@Composable
fun biasWord(biasPct: Double): String = stringResource(
    when {
        abs(biasPct) < HoldAccuracy.OFF_PCT -> R.string.bias_centred
        biasPct > 0 -> R.string.bias_over
        else -> R.string.bias_under
    },
)

/** "rock steady", "steady" or "wobbly", for a wobble of [wobblePct] of the target. */
@Composable
fun steadyWord(wobblePct: Double): String = stringResource(
    when {
        wobblePct <= HoldAccuracy.ROCK_STEADY_PCT -> R.string.steady_rock
        wobblePct <= HoldAccuracy.STEADY_PCT -> R.string.steady_ok
        else -> R.string.steady_wobbly
    },
)

/** A big number with what it was last time and, below, how it has gone lately (this one is the dot). */
@Composable
fun KpiTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    delta: String? = null,
    trend: List<Double> = emptyList(),
) {
    val bg = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(modifier.clip(MaterialTheme.shapes.small).background(bg).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontFamily = NumeralFamily, fontSize = 28.sp, maxLines = 1)
            if (unit != null) {
                Spacer(Modifier.width(3.dp))
                Text(unit, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
            }
        }
        if (delta != null) {
            Text(delta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (trend.size >= 2) {
            Spacer(Modifier.weight(1f))
            Sparkline(trend, Modifier.padding(top = 6.dp).fillMaxWidth().height(26.dp), ring = bg)
        }
    }
}

/** One line for the session: on target, close, or a miss (with a wink). */
@Composable
private fun verdict(report: SessionReport): String {
    val accuracy = report.kpis.accuracy?.accuracyPct
    val zone = report.kpis.inZonePct
    return stringResource(
        when {
            report.maxTest && report.grips.any { g -> g.hands.any { h -> h.previousMaxKg != null && h.bestKg > h.previousMaxKg } } ->
                R.string.verdict_new_max
            report.maxTest -> R.string.verdict_test
            accuracy != null -> when {
                shown(accuracy) >= HoldAccuracy.GOOD_PCT -> R.string.verdict_on_target
                shown(accuracy) >= HoldAccuracy.FAIR_PCT -> R.string.verdict_solid
                else -> R.string.verdict_missed
            }
            zone == null -> R.string.verdict_logged
            zone >= 85 -> R.string.verdict_on_target
            zone >= 60 -> R.string.verdict_solid
            else -> R.string.verdict_missed
        },
    )
}

/**
 * The session in numbers: how long, how many pulls, how hard; for training, the key numbers
 * against the time before on the same routine, each with its recent trend. [history] is null
 * when there is nothing earlier, and [compared] false while that is still being looked up.
 */
@Composable
fun SessionSummary(
    report: SessionReport,
    history: SessionHistory?,
    title: String,
    durationSec: Int?,
    pullsText: String,
    modifier: Modifier = Modifier,
    compared: Boolean = true,
) {
    val k = report.kpis
    Panel(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(verdict(report), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (durationSec != null) StatTile(stringResource(R.string.duration), fmtClock(durationSec), Modifier.weight(1f))
            StatTile(stringResource(R.string.pulls), pullsText, Modifier.weight(1f))
            when {
                report.maxTest -> {
                    val (v, u) = tutParts(k.tutSec)
                    StatTile(stringResource(R.string.hang_time), v, Modifier.weight(1f), unit = u)
                }
                k.intensityPct != null -> StatTile(
                    stringResource(R.string.intensity),
                    fmt(k.intensityPct, 0),
                    Modifier.weight(1f),
                    unit = "%",
                    sub = stringResource(R.string.intensity_sub),
                )
            }
        }
        if (!report.maxTest) {
            val (tut, tutUnit) = tutParts(k.tutSec)
            val tiles = buildList {
                add(TileSpec(Kpi.FORCE, stringResource(R.string.kpi_force), fmt(k.forceKg, 1), "kg"))
                // How close to the target says more than how long inside the zone (each hand still shows both).
                when {
                    k.accuracy != null -> add(TileSpec(Kpi.ACCURACY, stringResource(R.string.accuracy), fmt(k.accuracy.accuracyPct, 0), "%"))
                    k.inZonePct != null -> add(TileSpec(Kpi.IN_ZONE, stringResource(R.string.in_zone), fmt(k.inZonePct, 0), "%"))
                }
                add(TileSpec(Kpi.TUT, stringResource(R.string.under_tension), tut, tutUnit))
                add(TileSpec(Kpi.LOAD, stringResource(R.string.kpi_load), fmtLoad(k.loadKgS), "kg·s"))
            }
            tiles.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { t -> KpiCell(t, k, history, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
            if (compared) {
                val caption = if (history != null) {
                    stringResource(R.string.report_vs_previous, fmtShortDate(history.lastAt))
                } else {
                    stringResource(R.string.report_first_time)
                }
                val hints = listOfNotNull(
                    stringResource(R.string.report_load_hint),
                    if (k.accuracy != null) stringResource(R.string.report_accuracy_hint) else null,
                )
                Text(
                    (listOf(caption) + hints).joinToString(" "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private data class TileSpec(val kpi: Kpi, val label: String, val value: String, val unit: String)

@Composable
private fun KpiCell(t: TileSpec, now: SessionKpis, history: SessionHistory?, modifier: Modifier) {
    val d = history?.delta(t.kpi, now)
    KpiTile(
        label = t.label,
        value = t.value,
        modifier = modifier,
        unit = t.unit,
        delta = d?.let { stringResource(R.string.vs_previous, kpiDelta(t.kpi, it)) },
        trend = history?.trend?.get(t.kpi).orEmpty(),
    )
}

/** "Pull by pull": what the curves show, before the grips. */
@Composable
fun PullByPullHeader(maxTest: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionHeader(stringResource(R.string.pull_by_pull))
        Text(
            stringResource(if (maxTest) R.string.pull_by_pull_hint_max else R.string.pull_by_pull_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * One grip: each hand's pulls overlaid (same scales side by side, so the hands compare at a
 * glance), then its numbers against the time before.
 */
@Composable
fun GripPanel(grip: GripReport, name: String, history: SessionHistory?, modifier: Modifier = Modifier) {
    val curves = grip.hands.any { h -> h.pulls.any { it.trace.size >= 2 } }
    Panel(modifier, title = name) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            grip.hands.forEach { h -> HandColumn(grip, h, history, curves, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun HandColumn(grip: GripReport, h: HandReport, history: SessionHistory?, curves: Boolean, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The hand is named, not just colored: the two hand colors are hard to tell apart for some.
        Row(verticalAlignment = Alignment.CenterVertically) {
            HandBadge(h.hand, size = 20.dp)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(handRes(h.hand)), style = MaterialTheme.typography.titleSmall)
        }
        if (curves) {
            PullCurves(
                pulls = h.pulls,
                color = AppTheme.colors.hand(h.hand),
                topKg = grip.topKg,
                spanSec = grip.longestSec,
                modifier = Modifier.fillMaxWidth().height(132.dp),
                zoneLowKg = h.zoneLowKg,
                zoneHighKg = h.zoneHighKg,
            )
        }
        val last = history?.lastByHand?.get(grip.gripId to h.hand)
        if (grip.maxEffort) {
            val before = h.previousMaxKg ?: last
            StatLine(
                stringResource(R.string.best),
                fmt(h.bestKg, 1) + " kg",
                if (before == null) stringResource(R.string.first_max) else stringResource(R.string.vs_previous, signed(h.bestKg - before) + " kg"),
            )
            StatLine(stringResource(R.string.attempts), h.pulls.joinToString(" · ") { fmt(it.peakKg, 1) })
        } else {
            StatLine(stringResource(R.string.avg), fmt(h.avgKg, 1) + " kg", last?.let { stringResource(R.string.vs_previous, signed(h.avgKg - it) + " kg") })
            h.accuracy?.let { a ->
                StatLine(stringResource(R.string.accuracy), fmt(a.accuracyPct, 0) + " %", accuracyWord(a.accuracyPct))
                StatLine(stringResource(R.string.vs_target), signed(a.biasKg) + " kg", biasWord(a.biasPct))
                StatLine(stringResource(R.string.steadiness), "±" + fmt(a.wobbleKg, 1) + " kg", steadyWord(a.wobblePct))
            }
            h.inZonePct?.let { StatLine(stringResource(R.string.in_zone), fmt(it, 0) + " %") }
            h.changePct?.let { StatLine(stringResource(R.string.last_vs_first_set), signed(it, 0) + " %") }
        }
    }
}

@Composable
private fun StatLine(label: String, value: String, note: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(end = 6.dp, top = 1.dp),
        )
        Column(horizontalAlignment = Alignment.End) {
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontFamily = NumeralFamily))
            if (note != null) Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A session clearly over or under target: what that says about the max behind it. */
@Composable
fun TargetHintBanner(hint: TargetHint, modifier: Modifier = Modifier) {
    when (hint) {
        TargetHint.OVER -> Banner(stringResource(R.string.hint_over_text), modifier, kind = BannerKind.INFO, title = stringResource(R.string.hint_over_title))
        TargetHint.UNDER -> Banner(stringResource(R.string.hint_under_text), modifier, kind = BannerKind.WARN, title = stringResource(R.string.hint_under_title))
    }
}
