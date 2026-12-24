package com.chindec.trainer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chindec.trainer.domain.ForceSample
import com.chindec.trainer.ui.theme.ForceColors
import kotlin.math.ceil
import kotlin.math.max

private fun niceStep(range: Double): Double {
    val raw = range / 4.0
    val candidates = listOf(1.0, 2.0, 5.0, 10.0, 20.0, 25.0, 50.0, 100.0)
    return candidates.firstOrNull { it >= raw } ?: 100.0
}

@Composable
private fun rememberLabelPaint(color: Color): android.graphics.Paint = remember(color) {
    android.graphics.Paint().apply {
        this.color = color.toArgb()
        textSize = 30f
        isAntiAlias = true
    }
}

private fun DrawScope.yGrid(yMin: Double, yMax: Double, gridColor: Color, paint: android.graphics.Paint, unit: String, y: (Double) -> Float) {
    val step = niceStep(yMax - yMin)
    var v = ceil(yMin / step) * step
    while (v <= yMax) {
        val yy = y(v)
        drawLine(gridColor, Offset(0f, yy), Offset(size.width, yy), strokeWidth = 1f)
        drawContext.canvas.nativeCanvas.drawText("${v.toInt()}$unit", 6f, yy - 6f, paint)
        v += step
    }
}

/** Live force-vs-time line, optionally with a shaded target load zone. */
@Composable
fun ForceChart(
    samples: List<ForceSample>,
    modifier: Modifier = Modifier,
    windowMs: Long = 10_000L,
    zoneLowKg: Double? = null,
    zoneHighKg: Double? = null,
    height: Dp = 200.dp,
    lineColor: Color = MaterialTheme.colorScheme.primary,
) {
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    val paint = rememberLabelPaint(MaterialTheme.colorScheme.onSurfaceVariant)
    val bg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    Canvas(modifier.fillMaxWidth().height(height).background(bg)) {
        val end = samples.lastOrNull()?.tMs ?: 0L
        val start = end - windowMs
        val visible = samples.filter { it.tMs >= start }
        val dataMax = visible.maxOfOrNull { it.kg } ?: 0.0
        val yMax = maxOf(10.0, dataMax * 1.15, (zoneHighKg ?: 0.0) * 1.2)
        val yMin = minOf(0.0, visible.minOfOrNull { it.kg } ?: 0.0)
        fun y(kg: Double): Float = (size.height * (1.0 - (kg - yMin) / (yMax - yMin))).toFloat()
        fun x(t: Long): Float = size.width * ((t - start).toFloat() / windowMs.toFloat())

        yGrid(yMin, yMax, gridColor, paint, " kg") { y(it) }

        if (zoneLowKg != null && zoneHighKg != null && zoneHighKg > 0) {
            val top = y(zoneHighKg)
            val bottom = y(zoneLowKg)
            drawRect(ForceColors.zone.copy(alpha = 0.22f), topLeft = Offset(0f, top), size = Size(size.width, max(2f, bottom - top)))
            drawLine(ForceColors.zone, Offset(0f, top), Offset(size.width, top), strokeWidth = 2f)
            drawLine(ForceColors.zone, Offset(0f, bottom), Offset(size.width, bottom), strokeWidth = 2f)
        }
        if (visible.size >= 2) {
            val path = Path()
            visible.forEachIndexed { i, s ->
                if (i == 0) path.moveTo(x(s.tMs), y(s.kg)) else path.lineTo(x(s.tMs), y(s.kg))
            }
            drawPath(path, lineColor, style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

data class TrendSeries(val label: String, val color: Color, val points: List<Pair<Long, Double>>, val dashed: Boolean = false)

/** Simple multi-series trend chart (x = time). */
@Composable
fun TrendChart(series: List<TrendSeries>, unit: String, modifier: Modifier = Modifier, height: Dp = 180.dp) {
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    val paint = rememberLabelPaint(MaterialTheme.colorScheme.onSurfaceVariant)
    val all = series.flatMap { it.points }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (all.isEmpty()) {
            Text("No data yet", style = MaterialTheme.typography.bodySmall)
            return@Column
        }
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val tMin = all.minOf { it.first }
            val tMax = all.maxOf { it.first }
            val yMax = maxOf(1.0, all.maxOf { it.second } * 1.15)
            val yMin = 0.0
            val padL = 70f
            fun x(t: Long): Float =
                if (tMax == tMin) padL + (size.width - padL) / 2f
                else padL + (size.width - padL - 12f) * ((t - tMin).toFloat() / (tMax - tMin).toFloat())
            fun y(v: Double): Float = (size.height * (1.0 - (v - yMin) / (yMax - yMin))).toFloat()
            yGrid(yMin, yMax, gridColor, paint, unit) { y(it) }
            series.forEach { s ->
                val pts = s.points.sortedBy { it.first }
                if (pts.size >= 2) {
                    val path = Path()
                    pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.first), y(p.second)) else path.lineTo(x(p.first), y(p.second)) }
                    val effect = if (s.dashed) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null
                    drawPath(path, s.color, style = Stroke(width = 4f, pathEffect = effect))
                }
                pts.forEach { p -> drawCircle(s.color, radius = 7f, center = Offset(x(p.first), y(p.second))) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            series.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(s.color))
                    Spacer(Modifier.width(4.dp))
                    Text(s.label, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
