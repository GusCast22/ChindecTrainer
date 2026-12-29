package com.chindec.trainer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.chindec.trainer.domain.ReportPull
import com.chindec.trainer.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Every pull of one hand on one grip, overlaid from its start: the first ones are drawn lighter,
 * so fatigue shows as the darkest lines sitting lowest. The band is the target zone. [topKg] and
 * [spanSec] are shared with the other hand, so the two plots compare at a glance.
 */
@Composable
fun PullCurves(
    pulls: List<ReportPull>,
    color: Color,
    topKg: Double,
    spanSec: Double,
    modifier: Modifier = Modifier,
    zoneLowKg: Double? = null,
    zoneHighKg: Double? = null,
) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val ink2 = MaterialTheme.colorScheme.onSurfaceVariant
    val band = MaterialTheme.colorScheme.onSurface
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = ink2)
    // The first pull is the faintest line that still reads (2:1 against the panel).
    val minAlpha = if (MaterialTheme.colorScheme.background.luminance() > 0.5f) 0.55f else 0.4f
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val leftPad = 26.dp.toPx()
        val topPad = 6.dp.toPx()
        val bottomPad = 18.dp.toPx()
        val w = size.width - leftPad - 2.dp.toPx()
        val h = size.height - topPad - bottomPad
        if (w <= 0f || h <= 0f) return@Canvas
        val maxKg = max(topKg, 5.0) * 1.08
        val step = niceStep(maxKg / 3.0)
        val top = ceil(maxKg / step) * step
        fun y(kg: Double): Float = topPad + h - (kg / top).toFloat().coerceIn(0f, 1f) * h
        val span = max(spanSec, 1.0)
        fun x(sec: Double): Float = leftPad + (sec / span).toFloat().coerceIn(0f, 1f) * w

        var g = 0.0
        while (g <= top + 1e-9) {
            val yy = y(g)
            drawLine(grid, Offset(leftPad, yy), Offset(leftPad + w, yy), strokeWidth = 1f)
            val layout = measurer.measure(fmt(g, if (step < 1.0) 1 else 0), labelStyle)
            drawText(layout, topLeft = Offset(leftPad - layout.size.width - 4.dp.toPx(), yy - layout.size.height / 2f))
            g += step
        }
        // Seconds along the bottom: the first label starts at the axis, the last ends at the edge.
        val xStep = niceStep(span / 2.5)
        val ticks = ArrayList<Double>()
        var t = 0.0
        while (t <= span + 1e-9) {
            ticks += t
            t += xStep
        }
        ticks.forEachIndexed { i, tick ->
            val digits = if (xStep < 1.0) 1 else 0
            val text = if (i == ticks.lastIndex && i > 0) fmt(tick, digits) + " s" else fmt(tick, digits)
            val layout = measurer.measure(text, labelStyle)
            val lx = when (i) {
                0 -> leftPad
                ticks.lastIndex -> x(tick) - layout.size.width
                else -> x(tick) - layout.size.width / 2f
            }
            drawText(layout, topLeft = Offset(lx.coerceAtLeast(leftPad), size.height - layout.size.height))
        }
        if (zoneLowKg != null && zoneHighKg != null && zoneHighKg > zoneLowKg) {
            drawRect(band.copy(alpha = 0.07f), Offset(leftPad, y(zoneHighKg)), Size(w, y(zoneLowKg) - y(zoneHighKg)))
            val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
            for (edge in listOf(zoneLowKg, zoneHighKg)) {
                drawLine(ink2, Offset(leftPad, y(edge)), Offset(leftPad + w, y(edge)), strokeWidth = 1.5.dp.toPx(), pathEffect = dash)
            }
        }
        val n = pulls.size
        pulls.forEachIndexed { i, p ->
            if (p.trace.size < 2) return@forEachIndexed
            val alpha = if (n <= 1) 1f else minAlpha + (1f - minAlpha) * i / (n - 1)
            val path = Path()
            p.trace.forEachIndexed { k, kg ->
                val px = x(k * p.traceStepSec)
                val py = y(kg)
                if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(path, color.copy(alpha = alpha), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/**
 * A number's recent history without axes: the line in a quiet grey, this session as the dot at
 * the end. [ring] is the color behind it.
 */
@Composable
fun Sparkline(values: List<Double>, modifier: Modifier = Modifier, ring: Color = MaterialTheme.colorScheme.surfaceContainerHigh) {
    val line = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    val accent = AppTheme.colors.brand
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val r = 4.dp.toPx()
        val pad = r + 2.dp.toPx()
        val w = size.width - 2 * pad
        val h = size.height - 2 * pad
        if (w <= 0f || h <= 0f) return@Canvas
        val lo = values.min()
        val hi = values.max()
        fun x(i: Int): Float = pad + w * i / (values.size - 1)
        fun y(v: Double): Float = if (hi - lo < 1e-9) pad + h / 2f else pad + h - ((v - lo) / (hi - lo)).toFloat() * h
        val path = Path()
        values.forEachIndexed { i, v -> if (i == 0) path.moveTo(x(i), y(v)) else path.lineTo(x(i), y(v)) }
        drawPath(path, line, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val c = Offset(x(values.lastIndex), y(values.last()))
        drawCircle(ring, r + 2.dp.toPx(), c)
        drawCircle(accent, r, c)
    }
}

/**
 * One number over a routine's sessions, oldest to newest; the latest is the bigger dot, with its
 * value. The axis fits the values (a line needs no zero baseline); [ceiling] caps it (100 for %).
 * [axisLabel] gets each gridline's value and the decimals its step needs.
 */
@Composable
fun HistoryChart(
    points: List<TrendPoint>,
    modifier: Modifier = Modifier,
    ceiling: Double? = null,
    axisLabel: (value: Double, decimals: Int) -> String = { v, d -> fmt(v, d) },
    valueLabel: (Double) -> String = { fmt(it, 1) },
) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val valueStyle = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.onSurface)
    val lineColor = AppTheme.colors.brand
    val ring = MaterialTheme.colorScheme.surfaceContainer
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val leftPad = 40.dp.toPx()
        val topPad = 24.dp.toPx()
        val bottomPad = 20.dp.toPx()
        val rightPad = 12.dp.toPx()
        val w = size.width - leftPad - rightPad
        val h = size.height - topPad - bottomPad
        if (w <= 0f || h <= 0f || points.isEmpty()) return@Canvas
        val pts = points.sortedBy { it.tMs }
        val lo0 = pts.minOf { it.value }
        val hi0 = pts.maxOf { it.value }
        val pad = max((hi0 - lo0) * 0.15, max(hi0 * 0.03, 0.5))
        var lo = lo0 - pad
        var hi = hi0 + pad
        if (lo < 0) lo = 0.0
        if (ceiling != null && hi > ceiling) hi = ceiling
        val step = niceStep((hi - lo) / 3.0)
        val bottom = floor(lo / step) * step
        val top = (ceil(hi / step) * step).let { if (it <= bottom) bottom + step else it }
        fun y(v: Double): Float = topPad + h - ((v - bottom) / (top - bottom)).toFloat().coerceIn(0f, 1f) * h
        val decimals = if (abs(step - step.roundToLong()) > 1e-9) 1 else 0
        var g = bottom
        while (g <= top + 1e-9) {
            val yy = y(g)
            drawLine(grid, Offset(leftPad, yy), Offset(leftPad + w, yy), strokeWidth = 1f)
            val layout = measurer.measure(axisLabel(g, decimals), labelStyle)
            drawText(layout, topLeft = Offset(leftPad - layout.size.width - 6.dp.toPx(), yy - layout.size.height / 2f))
            g += step
        }
        val t0 = pts.first().tMs
        val t1 = pts.last().tMs
        val span = (t1 - t0).coerceAtLeast(1L).toFloat()
        fun x(t: Long): Float = if (t1 == t0) leftPad + w / 2f else leftPad + (t - t0) / span * w
        if (pts.size >= 2) {
            val path = Path()
            pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.tMs), y(p.value)) else path.lineTo(x(p.tMs), y(p.value)) }
            drawPath(path, lineColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        pts.forEachIndexed { i, p ->
            val c = Offset(x(p.tMs), y(p.value))
            val r = if (i == pts.lastIndex) 6.dp.toPx() else 4.dp.toPx()
            drawCircle(ring, r + 2.dp.toPx(), c)
            drawCircle(lineColor, r, c)
        }
        val last = pts.last()
        val layout = measurer.measure(valueLabel(last.value), valueStyle)
        val c = Offset(x(last.tMs), y(last.value))
        val lx = (c.x - layout.size.width / 2f).coerceIn(leftPad, (leftPad + w + rightPad - layout.size.width).coerceAtLeast(leftPad))
        drawText(layout, topLeft = Offset(lx, (c.y - layout.size.height - 9.dp.toPx()).coerceAtLeast(0f)))
        val first = measurer.measure(fmtShortDate(t0), labelStyle)
        drawText(first, topLeft = Offset(leftPad, size.height - first.size.height))
        if (t1 != t0) {
            val end = measurer.measure(fmtShortDate(t1), labelStyle)
            drawText(end, topLeft = Offset(leftPad + w - end.size.width, size.height - end.size.height))
        }
    }
}

/** A series marker: a ring-cut circle or, as a second cue besides color, a square. */
fun DrawScope.seriesMarker(color: Color, hole: Color, center: Offset, square: Boolean) {
    if (square) {
        val half = 4.dp.toPx()
        val inner = 1.8.dp.toPx()
        drawRect(color, Offset(center.x - half, center.y - half), Size(2 * half, 2 * half))
        drawRect(hole, Offset(center.x - inner, center.y - inner), Size(2 * inner, 2 * inner))
    } else {
        drawCircle(color, 4.5.dp.toPx(), center)
        drawCircle(hole, 2.dp.toPx(), center)
    }
}

/** Legend entry mirroring a [TrendChart] series: a short line with its marker, then the name. */
@Composable
fun SeriesKey(color: Color, label: String, square: Boolean = false) {
    val hole = MaterialTheme.colorScheme.surfaceContainer
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(width = 24.dp, height = 12.dp)) {
            val mid = size.height / 2f
            drawLine(color, Offset(0f, mid), Offset(size.width, mid), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            seriesMarker(color, hole, Offset(size.width / 2f, mid), square)
        }
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
