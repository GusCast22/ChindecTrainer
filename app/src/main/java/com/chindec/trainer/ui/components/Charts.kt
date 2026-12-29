package com.chindec.trainer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chindec.trainer.domain.ForceSample
import com.chindec.trainer.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/** 1-2-2.5-5 "nice" axis step for roughly [raw] units. */
fun niceStep(raw: Double): Double {
    if (raw <= 0.0 || raw.isNaN()) return 1.0
    val exp = floor(log10(raw))
    val f = raw / 10.0.pow(exp)
    val nf = when {
        f <= 1.0 -> 1.0
        f <= 2.0 -> 2.0
        f <= 2.5 -> 2.5
        f <= 5.0 -> 5.0
        else -> 10.0
    }
    return nf * 10.0.pow(exp)
}

/**
 * A y-scale from 0 that fits [maxValue] snugly: the nice step (1, 2, 2.5 or 5 × 10ⁿ) whose 2–5
 * intervals reach just past it, nearest to 3 intervals on a tie. Returns (step, top).
 */
fun fitAxis(maxValue: Double): Pair<Double, Double> {
    val m = if (maxValue > 0.0 && !maxValue.isNaN()) maxValue else 1.0
    val exp = floor(log10(m))
    var best: Triple<Double, Double, Int>? = null
    for (e in listOf(exp - 1, exp)) {
        for (base in listOf(1.0, 2.0, 2.5, 5.0, 10.0)) {
            val step = base * 10.0.pow(e)
            val n = ceil(m / step - 1e-9).toInt()
            if (n !in 2..5) continue
            val top = n * step
            val b = best
            if (b == null || top < b.second - 1e-9 || (abs(top - b.second) < 1e-9 && abs(n - 3) < abs(b.third - 3))) {
                best = Triple(step, top, n)
            }
        }
    }
    val b = best ?: return niceStep(m / 3).let { it to ceil(m / it) * it }
    return b.first to b.second
}

/**
 * Force-time curve with gradient fill, optional target zone and peak marker. With [windowMs] the
 * x-axis is a sliding window ending at the newest sample (live view).
 */
@Composable
fun ForceChart(
    samples: List<ForceSample>,
    modifier: Modifier = Modifier,
    color: Color = AppTheme.colors.brand,
    windowMs: Long? = null,
    zoneLow: Double? = null,
    zoneHigh: Double? = null,
    minScaleKg: Double = 10.0,
    markPeak: Boolean = true,
    highlightStartMs: Long? = null,
    highlightEndMs: Long? = null,
) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val peakStyle = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurface)
    val zoneColor = AppTheme.colors.good
    val peakColor = MaterialTheme.colorScheme.onSurface
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val leftPad = 30.dp.toPx()
        val topPad = 14.dp.toPx()
        val bottomPad = 4.dp.toPx()
        val w = size.width - leftPad
        val h = size.height - topPad - bottomPad
        if (w <= 0f || h <= 0f) return@Canvas
        val dataMax = samples.maxOfOrNull { it.kg } ?: 0.0
        val maxKg = max(max(minScaleKg, dataMax), zoneHigh ?: 0.0) * 1.08
        val step = niceStep(maxKg / 4.0)
        val top = ceil(maxKg / step) * step
        fun y(kg: Double): Float = topPad + h - (kg / top).toFloat().coerceIn(-0.03f, 1f) * h

        var g = 0.0
        while (g <= top + 1e-9) {
            val yy = y(g)
            drawLine(grid, Offset(leftPad, yy), Offset(size.width, yy), strokeWidth = 1f)
            val layout = measurer.measure(fmt(g, if (step < 1.0) 1 else 0), labelStyle)
            drawText(layout, topLeft = Offset(leftPad - layout.size.width - 6.dp.toPx(), yy - layout.size.height / 2f))
            g += step
        }
        if (zoneLow != null && zoneHigh != null && zoneHigh > zoneLow) {
            drawRect(zoneColor.copy(alpha = 0.14f), Offset(leftPad, y(zoneHigh)), Size(w, y(zoneLow) - y(zoneHigh)))
            drawLine(zoneColor.copy(alpha = 0.6f), Offset(leftPad, y(zoneHigh)), Offset(size.width, y(zoneHigh)), strokeWidth = 1.5f)
            drawLine(zoneColor.copy(alpha = 0.6f), Offset(leftPad, y(zoneLow)), Offset(size.width, y(zoneLow)), strokeWidth = 1.5f)
        }
        if (samples.size < 2) return@Canvas
        val tEnd = samples.last().tMs
        val tStart = if (windowMs != null) tEnd - windowMs else samples.first().tMs
        val span = (tEnd - tStart).coerceAtLeast(1L).toFloat()
        fun x(t: Long): Float = leftPad + ((t - tStart) / span).coerceIn(0f, 1f) * w
        val visible = samples.filter { it.tMs >= tStart }
        if (visible.size < 2) return@Canvas

        if (highlightStartMs != null && highlightEndMs != null && highlightEndMs > highlightStartMs) {
            drawRect(color.copy(alpha = 0.07f), Offset(x(highlightStartMs), topPad), Size(x(highlightEndMs) - x(highlightStartMs), h))
        }
        val line = Path()
        visible.forEachIndexed { i, s -> if (i == 0) line.moveTo(x(s.tMs), y(s.kg)) else line.lineTo(x(s.tMs), y(s.kg)) }
        val fill = Path().apply {
            addPath(line)
            lineTo(x(visible.last().tMs), y(0.0))
            lineTo(x(visible.first().tMs), y(0.0))
            close()
        }
        drawPath(fill, brush = Brush.verticalGradient(listOf(color.copy(alpha = 0.38f), color.copy(alpha = 0.02f)), startY = topPad, endY = topPad + h))
        drawPath(line, color = color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (markPeak) {
            val p = visible.maxBy { it.kg }
            if (p.kg > 0.5) {
                val c = Offset(x(p.tMs), y(p.kg))
                drawCircle(color, 5.dp.toPx(), c)
                drawCircle(peakColor, 2.dp.toPx(), c)
                val layout = measurer.measure(fmt(p.kg, 1), peakStyle)
                val lx = (c.x - layout.size.width / 2f).coerceIn(leftPad, (size.width - layout.size.width).coerceAtLeast(leftPad))
                drawText(layout, topLeft = Offset(lx, (c.y - layout.size.height - 4.dp.toPx()).coerceAtLeast(0f)))
            }
        }
    }
}

data class TrendPoint(val tMs: Long, val value: Double)
/** One line of a [TrendChart]; [square] markers tell it apart without relying on color. */
data class TrendSeries(val color: Color, val points: List<TrendPoint>, val square: Boolean = false)

/** Time series of per-session values (e.g. max per hand), with an optional reference line. */
@Composable
fun TrendChart(
    series: List<TrendSeries>,
    modifier: Modifier = Modifier,
    reference: Double? = null,
    minScale: Double = 5.0,
    decimals: Int = 0,
) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val refColor = AppTheme.colors.warn
    val bg = MaterialTheme.colorScheme.surfaceContainer
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val leftPad = 34.dp.toPx()
        val topPad = 8.dp.toPx()
        val bottomPad = 20.dp.toPx()
        val w = size.width - leftPad - 8.dp.toPx()
        val h = size.height - topPad - bottomPad
        if (w <= 0f || h <= 0f) return@Canvas
        val all = series.flatMap { it.points }
        val dataMax = all.maxOfOrNull { it.value } ?: 0.0
        val maxV = max(max(minScale, dataMax), reference ?: 0.0) * 1.1
        val step = niceStep(maxV / 4.0)
        val top = ceil(maxV / step) * step
        fun y(v: Double): Float = topPad + h - (v / top).toFloat().coerceIn(0f, 1f) * h
        var g = 0.0
        while (g <= top + 1e-9) {
            val yy = y(g)
            drawLine(grid, Offset(leftPad, yy), Offset(leftPad + w, yy), strokeWidth = 1f)
            val layout = measurer.measure(fmt(g, if (step < 1.0) 1 else decimals), labelStyle)
            drawText(layout, topLeft = Offset(leftPad - layout.size.width - 6.dp.toPx(), yy - layout.size.height / 2f))
            g += step
        }
        if (reference != null) {
            drawLine(
                refColor, Offset(leftPad, y(reference)), Offset(leftPad + w, y(reference)), strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
            )
        }
        if (all.isEmpty()) return@Canvas
        val t0 = all.minOf { it.tMs }
        val t1 = all.maxOf { it.tMs }
        val span = (t1 - t0).coerceAtLeast(1L).toFloat()
        fun x(t: Long): Float = if (t1 == t0) leftPad + w / 2f else leftPad + ((t - t0) / span) * w
        series.forEach { s ->
            val pts = s.points.sortedBy { it.tMs }
            if (pts.size >= 2) {
                val path = Path()
                pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.tMs), y(p.value)) else path.lineTo(x(p.tMs), y(p.value)) }
                drawPath(path, color = s.color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            pts.forEach { p -> seriesMarker(s.color, bg, Offset(x(p.tMs), y(p.value)), s.square) }
        }
        val first = measurer.measure(fmtShortDate(t0), labelStyle)
        drawText(first, topLeft = Offset(leftPad, size.height - first.size.height))
        if (t1 != t0) {
            val last = measurer.measure(fmtShortDate(t1), labelStyle)
            drawText(last, topLeft = Offset(leftPad + w - last.size.width, size.height - last.size.height))
        }
    }
}

/**
 * Horizontal force gauge: fill = live force, green band = target zone with notches at its middle
 * (the exact target), white tick = peak, amber tick = reference (e.g. previous max to beat).
 */
@Composable
fun ForceGauge(
    valueKg: Double?,
    scaleMaxKg: Double,
    modifier: Modifier = Modifier,
    zoneLow: Double? = null,
    zoneHigh: Double? = null,
    peakKg: Double? = null,
    referenceKg: Double? = null,
    targetKg: Double? = null,
    color: Color = AppTheme.colors.brand,
    height: Dp = 30.dp,
) {
    // Translucent, so the gauge also reads over the runner's phase fill.
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val zoneColor = AppTheme.colors.good
    val refColor = AppTheme.colors.warn
    val tick = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50))) {
        drawRect(track)
        val maxKg = scaleMaxKg.coerceAtLeast(1.0)
        fun x(kg: Double): Float = (kg / maxKg).toFloat().coerceIn(0f, 1f) * size.width
        if (zoneLow != null && zoneHigh != null) {
            drawRect(zoneColor.copy(alpha = 0.3f), Offset(x(zoneLow), 0f), Size(x(zoneHigh) - x(zoneLow), size.height))
            drawLine(zoneColor, Offset(x(zoneLow), 0f), Offset(x(zoneLow), size.height), strokeWidth = 2.dp.toPx())
            drawLine(zoneColor, Offset(x(zoneHigh), 0f), Offset(x(zoneHigh), size.height), strokeWidth = 2.dp.toPx())
        }
        val v = valueKg
        val inset = size.height * 0.2f
        if (v != null && v > 0.0) {
            val barH = size.height - 2 * inset
            drawRoundRect(
                color,
                topLeft = Offset(inset, inset),
                size = Size((x(v) - inset).coerceAtLeast(barH), barH),
                cornerRadius = CornerRadius(barH / 2f, barH / 2f),
            )
        }
        if (targetKg != null && targetKg > 0.0) {
            // Above and below the fill, so the target stays in sight while reaching it.
            val w = 3.dp.toPx()
            drawLine(zoneColor, Offset(x(targetKg), 0f), Offset(x(targetKg), inset), strokeWidth = w)
            drawLine(zoneColor, Offset(x(targetKg), size.height - inset), Offset(x(targetKg), size.height), strokeWidth = w)
        }
        if (referenceKg != null && referenceKg > 0.0) {
            drawLine(refColor, Offset(x(referenceKg), 0f), Offset(x(referenceKg), size.height), strokeWidth = 3.dp.toPx())
        }
        if (peakKg != null && peakKg > 0.0) {
            drawLine(tick, Offset(x(peakKg), 0f), Offset(x(peakKg), size.height), strokeWidth = 2.dp.toPx())
        }
    }
}

/**
 * The screen as the phase timer: the bottom [fraction] of the element is filled with [color] and
 * drains as the phase runs out, with a firmer line at the level. Readable from across the room.
 */
fun Modifier.phaseFill(fraction: Float, color: Color, alpha: Float): Modifier = drawBehind {
    val f = fraction.coerceIn(0f, 1f)
    if (f <= 0f) return@drawBehind
    val top = size.height * (1f - f)
    drawRect(color.copy(alpha = alpha), Offset(0f, top), Size(size.width, size.height - top))
    drawLine(color.copy(alpha = (alpha * 2.5f).coerceAtMost(1f)), Offset(0f, top), Offset(size.width, top), strokeWidth = 3.dp.toPx())
}
