package com.chindec.trainer.ui.components

import androidx.annotation.PluralsRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.chindec.trainer.R
import com.chindec.trainer.domain.Badge
import com.chindec.trainer.domain.BadgeState
import com.chindec.trainer.domain.Gamification
import com.chindec.trainer.domain.Glyph
import com.chindec.trainer.domain.Look
import com.chindec.trainer.domain.Streak
import com.chindec.trainer.ui.theme.AppTheme
import com.chindec.trainer.ui.theme.NumeralFamily
import com.chindec.trainer.ui.theme.surfacesOf
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A quantity string; [count] is also the first format argument unless [args] are given. */
@Composable
fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String {
    val res = LocalContext.current.resources
    return if (args.isEmpty()) res.getQuantityString(id, count, count) else res.getQuantityString(id, count, *args)
}

@Composable
private fun locale(): Locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

@Composable
private fun weekday(d: LocalDate): String = d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, locale())

/**
 * A short label that shrinks (down to [minScale]) rather than cut a word in two or run out of
 * room: long rock and badge names, in either language.
 */
@Composable
fun FittedText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    textAlign: TextAlign = TextAlign.Center,
    maxLines: Int = 1,
    minLines: Int = 1,
    minScale: Float = 0.7f,
) {
    var scale by remember(text, style) { mutableFloatStateOf(1f) }
    var fitted by remember(text, style) { mutableStateOf(false) }
    fun TextUnit.scaled(): TextUnit = if (isSpecified) this * scale else this
    Text(
        text,
        // Drawn once it fits, so a too-big first try never shows.
        modifier.drawWithContent { if (fitted) drawContent() },
        color = color,
        style = style.copy(fontSize = style.fontSize.scaled(), lineHeight = style.lineHeight.scaled()),
        textAlign = textAlign,
        maxLines = maxLines,
        minLines = minLines,
        softWrap = maxLines > 1,
        overflow = TextOverflow.Clip,
        onTextLayout = { r ->
            if (scale > minScale && (r.hasVisualOverflow || splitsAWord(r, text))) {
                scale = (scale - 0.05f).coerceAtLeast(minScale)
            } else {
                fitted = true
            }
        },
    )
}

/** A line ends in the middle of a word. */
private fun splitsAWord(r: TextLayoutResult, text: String): Boolean {
    for (line in 0 until r.lineCount - 1) {
        val end = r.getLineEnd(line)
        if (end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()) return true
    }
    return false
}

/** What the streak needs next, in one sentence. */
@Composable
fun streakMessage(s: Streak, today: LocalDate): String {
    val keepBy = s.keepBy
    return when {
        !s.alive && s.best == 0 -> stringResource(R.string.streak_none)
        !s.alive -> plural(R.plurals.streak_over, s.best)
        keepBy == null -> ""
        s.trainedToday -> stringResource(R.string.streak_trained, weekday(keepBy))
        keepBy == today -> stringResource(R.string.streak_last_day)
        keepBy == today.plusDays(1) -> stringResource(R.string.streak_rest_tomorrow)
        else -> stringResource(R.string.streak_rest_by, weekday(keepBy))
    }
}

/** The streak's number, in the display face (sized in dp so large fonts can't break the row). */
@Composable
fun StreakNumber(days: Int, size: Dp, modifier: Modifier = Modifier, color: Color = AppTheme.colors.brand) {
    val textSize = with(LocalDensity.current) { size.toSp() }
    Text(
        days.toString(),
        modifier,
        color = color,
        fontFamily = NumeralFamily,
        fontWeight = FontWeight.Bold,
        fontSize = textSize,
        lineHeight = textSize,
        maxLines = 1,
        softWrap = false,
    )
}

/** Train's streak card: today's streak, the last seven days and the badges, opening the badges screen. */
@Composable
fun StreakCard(g: Gamification, newBadges: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val s = g.streak
    Panel(modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StreakNumber(s.days, 52.dp, color = if (s.alive) AppTheme.colors.brand else MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.padding(start = 14.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(plural(R.plurals.streak_label, s.days), style = MaterialTheme.typography.titleMedium)
                Text(
                    streakMessage(s, g.today),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.rewards_title),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        WeekDots(g, Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (s.best > 0) {
                Text(
                    plural(R.plurals.streak_best_days, s.best),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                stringResource(R.string.badges_count, g.unlocked.size, Badge.entries.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (newBadges > 0) Pill(plural(R.plurals.new_badges, newBadges), AppTheme.colors.good)
        }
    }
}

/**
 * The last seven days: a full disc for a day trained, a small dot for a rest day the streak
 * counted, a ring for today until trained.
 */
@Composable
fun WeekDots(g: Gamification, modifier: Modifier = Modifier) {
    val brand = AppTheme.colors.brand
    val faint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val loc = locale()
    val s = g.streak
    val start = s.start
    Row(modifier, horizontalArrangement = Arrangement.SpaceBetween) {
        for (i in 6 downTo 0) {
            val d = g.today.minusDays(i.toLong())
            val trained = g.stats.days.containsKey(d)
            val isToday = i == 0
            val restInStreak = s.alive && start != null && !d.isBefore(start) && d.isBefore(g.today)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                    when {
                        trained -> Box(Modifier.size(18.dp).background(brand, CircleShape))
                        isToday -> Box(Modifier.size(18.dp).border(2.dp, brand, CircleShape))
                        restInStreak -> Box(Modifier.size(8.dp).background(brand.copy(alpha = 0.55f), CircleShape))
                        else -> Box(Modifier.size(8.dp).background(faint, CircleShape))
                    }
                }
                Text(
                    d.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, loc),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Days trained over the last [weeks] weeks, one column per week (Monday on top), chalkier with
 * more pulls that day.
 */
@Composable
fun ChalkCalendar(days: Map<LocalDate, Int>, today: LocalDate, modifier: Modifier = Modifier, weeks: Int = CALENDAR_WEEKS) {
    val brand = AppTheme.colors.brand
    val empty = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val loc = locale()
    val firstMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((weeks - 1).toLong())
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gap = 3.dp
        val cell = (maxWidth - gap * (weeks - 1)) / weeks
        val labelHeight = 18.dp
        Canvas(Modifier.fillMaxWidth().height(labelHeight + cell * 7 + gap * 6)) {
            val cellPx = cell.toPx()
            val gapPx = gap.toPx()
            val top = labelHeight.toPx()
            for (w in 0 until weeks) {
                val monday = firstMonday.plusWeeks(w.toLong())
                val x = w * (cellPx + gapPx)
                // A month's name over its first week (the first, partial column has none).
                if (w > 0 && monday.month != monday.minusWeeks(1).month) {
                    val layout = measurer.measure(monday.month.getDisplayName(java.time.format.TextStyle.SHORT, loc), labelStyle)
                    if (x + layout.size.width <= size.width) drawText(layout, topLeft = Offset(x, 0f))
                }
                for (dow in 0 until 7) {
                    val d = monday.plusDays(dow.toLong())
                    if (d.isAfter(today)) continue
                    val pulls = days[d]
                    val color = when {
                        pulls == null -> empty
                        pulls < 16 -> brand.copy(alpha = 0.38f)
                        pulls < 36 -> brand.copy(alpha = 0.66f)
                        else -> brand
                    }
                    drawRoundRect(
                        color,
                        topLeft = Offset(x, top + dow * (cellPx + gapPx)),
                        size = Size(cellPx, cellPx),
                        cornerRadius = CornerRadius(cellPx * 0.28f),
                    )
                }
            }
        }
    }
}

const val CALENDAR_WEEKS = 18

/** Days trained in the calendar's range. */
fun calendarDays(days: Map<LocalDate, Int>, today: LocalDate, weeks: Int = CALENDAR_WEEKS): Int {
    val first = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((weeks - 1).toLong())
    return days.keys.count { !it.isBefore(first) && !it.isAfter(today) }
}

/**
 * A badge: a solid chalk disc with its mark once earned; a faint disc with a progress ring until
 * then.
 */
@Composable
fun BadgeMedal(state: BadgeState, modifier: Modifier = Modifier, diameter: Dp = 56.dp, forceUnlocked: Boolean = false) {
    val unlocked = forceUnlocked || state.unlocked
    val brand = AppTheme.colors.brand
    val cut = MaterialTheme.colorScheme.surfaceContainer
    val faint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
    val fraction = if (unlocked) 1f else state.fraction
    val glyph = state.badge.glyph
    val mark = state.badge.mark
    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.07f
            val r = size.minDimension / 2f
            if (unlocked) {
                drawCircle(brand, radius = r)
            } else {
                drawCircle(faint, radius = r - stroke)
                val inset = Offset(stroke / 2f, stroke / 2f)
                val ring = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 0f, 360f, false, topLeft = inset, size = ring, style = Stroke(stroke))
                if (fraction > 0f) {
                    drawArc(brand, -90f, 360f * fraction, false, topLeft = inset, size = ring, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
            if (glyph != null) drawGlyph(glyph, if (unlocked) cut else muted)
        }
        if (glyph == null && mark.isNotEmpty()) {
            val scale = when {
                mark.length <= 2 -> 0.40f
                mark.length == 3 -> 0.32f
                else -> 0.26f
            }
            val textSize = with(LocalDensity.current) { (diameter * scale).toSp() }
            Text(
                mark,
                color = if (unlocked) cut else muted,
                fontFamily = NumeralFamily,
                fontWeight = FontWeight.Bold,
                fontSize = textSize,
                lineHeight = textSize,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** Marks for the badges that are no number. */
private fun DrawScope.drawGlyph(g: Glyph, color: Color) {
    val w = size.minDimension
    val sw = w * 0.06f
    fun p(x: Float, y: Float) = Offset(x * w, y * w)
    when (g) {
        Glyph.BALANCE -> {
            // A beam with two level pans.
            drawLine(color, p(0.24f, 0.40f), p(0.76f, 0.40f), sw, StrokeCap.Round)
            drawLine(color, p(0.5f, 0.30f), p(0.5f, 0.70f), sw, StrokeCap.Round)
            drawLine(color, p(0.38f, 0.70f), p(0.62f, 0.70f), sw, StrokeCap.Round)
            drawArc(color, 0f, 180f, true, topLeft = p(0.16f, 0.32f), size = Size(w * 0.18f, w * 0.18f))
            drawArc(color, 0f, 180f, true, topLeft = p(0.66f, 0.32f), size = Size(w * 0.18f, w * 0.18f))
        }
        Glyph.TARGET -> {
            drawCircle(color, w * 0.25f, p(0.5f, 0.5f), style = Stroke(sw))
            drawCircle(color, w * 0.14f, p(0.5f, 0.5f), style = Stroke(sw))
            drawCircle(color, w * 0.05f, p(0.5f, 0.5f))
        }
        Glyph.RAMP -> {
            // Three bars rising: easing into the hard pulls.
            val base = 0.70f
            for ((x, h) in listOf(0.27f to 0.16f, 0.445f to 0.27f, 0.62f to 0.38f)) {
                drawRoundRect(color, topLeft = p(x, base - h), size = Size(w * 0.11f, w * h), cornerRadius = CornerRadius(w * 0.02f))
            }
        }
        Glyph.SUNRISE -> {
            val c = p(0.5f, 0.64f)
            drawLine(color, p(0.20f, 0.64f), p(0.80f, 0.64f), sw, StrokeCap.Round)
            drawArc(color, 180f, 180f, true, topLeft = p(0.34f, 0.48f), size = Size(w * 0.32f, w * 0.32f))
            for (deg in listOf(-150.0, -115.0, -90.0, -65.0, -30.0)) {
                val a = Math.toRadians(deg)
                val dx = cos(a).toFloat()
                val dy = sin(a).toFloat()
                drawLine(color, c + Offset(dx * w * 0.23f, dy * w * 0.23f), c + Offset(dx * w * 0.31f, dy * w * 0.31f), sw, StrokeCap.Round)
            }
        }
    }
}

/** "12 / 30 days" towards a badge. */
@Composable
fun badgeProgress(state: BadgeState): String {
    val b = state.badge
    val p = state.progress
    val target = b.target.toInt()
    return when (b) {
        Badge.STREAK_7, Badge.STREAK_30, Badge.STREAK_100, Badge.STREAK_365 ->
            stringResource(R.string.badge_progress_days, p.toInt(), target)
        Badge.TUT_10M, Badge.TUT_1H -> "${(p / 60.0).toInt()} / ${target / 60} min"
        Badge.TUT_5H -> "${fmt(p / 3600.0, 1)} / ${target / 3600} h"
        Badge.GAIN_5, Badge.GAIN_10, Badge.GAIN_20 -> "+${fmt(p, 1)} / +$target %"
        Badge.BW_50, Badge.BW_75, Badge.BW_100 -> "${fmt(p, 0)} / $target ${stringResource(R.string.unit_pct_bw)}"
        Badge.ON_TARGET -> "${fmt(p, 0)} / $target %"
        else -> "${p.toInt()} / $target"
    }
}

/** Under a badge: when it was earned, or how far along it is. */
@Composable
fun badgeStatus(state: BadgeState): String {
    val at = state.unlockedAt
    return when {
        at != null -> fmtShortDate(at)
        state.badge.binary -> ""
        else -> badgeProgress(state)
    }
}

@Composable
fun BadgeTile(
    state: BadgeState,
    modifier: Modifier = Modifier,
    isNew: Boolean = false,
    forceUnlocked: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier.clip(MaterialTheme.shapes.small)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box {
            BadgeMedal(state, diameter = 56.dp, forceUnlocked = forceUnlocked)
            if (isNew) Box(Modifier.align(Alignment.TopEnd).size(12.dp).background(AppTheme.colors.good, CircleShape))
        }
        FittedText(
            stringResource(badgeNameRes(state.badge)),
            MaterialTheme.typography.labelLarge,
            maxLines = 2,
            minLines = 2,
        )
        if (!forceUnlocked) {
            Text(
                badgeStatus(state),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

/** Badges in rows of four, or of three when that fills every row. */
@Composable
fun BadgeGrid(
    states: List<BadgeState>,
    modifier: Modifier = Modifier,
    isNew: (Badge) -> Boolean = { false },
    forceUnlocked: Boolean = false,
    onClick: ((Badge) -> Unit)? = null,
) {
    val columns = if (states.size % 4 != 0 && states.size % 3 == 0) 3 else 4
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        states.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { st ->
                    BadgeTile(
                        st,
                        Modifier.weight(1f),
                        isNew = isNew(st.badge),
                        forceUnlocked = forceUnlocked,
                        onClick = onClick?.let { f -> { f(st.badge) } },
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The looks, four to a row: the chosen one outlined, locked ones with the badge that opens them. */
@Composable
fun LooksPicker(g: Gamification?, selected: Look, onSelect: (Look) -> Unit, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Look.entries.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { look ->
                    val unlocked = g?.isUnlocked(look) ?: (look.unlockedBy == null)
                    LookSwatch(look, dark, selected = look == selected, unlocked = unlocked, onClick = { onSelect(look) }, modifier = Modifier.weight(1f))
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** A tiny screen in [look]'s colors. */
@Composable
fun LookSwatch(
    look: Look,
    dark: Boolean,
    selected: Boolean,
    unlocked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showName: Boolean = true,
) {
    val s = surfacesOf(look, dark)
    val brand = AppTheme.colors.brand
    val shape = MaterialTheme.shapes.small
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.8f).clip(shape)
                .then(if (selected) Modifier.border(2.dp, brand, shape) else Modifier)
                .background(s.bg)
                .clickable(enabled = unlocked, onClick = onClick)
                .padding(7.dp),
        ) {
            Column(
                Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(s.container).padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.fillMaxWidth(0.7f).height(5.dp).background(s.ink, RoundedCornerShape(50)))
                Box(Modifier.fillMaxWidth(0.45f).height(4.dp).background(s.onVariant, RoundedCornerShape(50)))
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(14.dp).background(s.ink, CircleShape))
            }
            if (!unlocked) {
                Box(Modifier.matchParentSize().background(s.bg.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = s.ink)
                }
            }
        }
        if (showName) {
            FittedText(
                stringResource(lookNameRes(look)),
                MaterialTheme.typography.labelMedium,
                color = if (unlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val by = look.unlockedBy
        if (showName && !unlocked && by != null) {
            FittedText(
                stringResource(badgeNameRes(by)),
                MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
        }
    }
}

private class Speck(val angle: Float, val reach: Float, val radiusDp: Float, val green: Boolean)

/** A puff of chalk dust thrown out once from the middle. */
@Composable
fun ChalkBurst(modifier: Modifier = Modifier, seed: Int = 7) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(durationMillis = 1400, easing = LinearOutSlowInEasing)) }
    val brand = AppTheme.colors.brand
    val good = AppTheme.colors.good
    val specks = remember(seed) {
        val r = Random(seed)
        List(30) { i ->
            Speck(
                angle = (r.nextFloat() * 2.0 * Math.PI).toFloat(),
                reach = 0.45f + r.nextFloat() * 0.55f,
                radiusDp = 2f + r.nextFloat() * 4f,
                green = i % 5 == 0,
            )
        }
    }
    Canvas(modifier) {
        val t = progress.value
        if (t >= 1f) return@Canvas
        val maxR = size.minDimension / 2f
        for (sp in specks) {
            val d = maxR * sp.reach * t
            val pos = center + Offset(cos(sp.angle) * d, sin(sp.angle) * d)
            drawCircle(
                if (sp.green) good else brand,
                radius = sp.radiusDp * density * (1f - 0.5f * t),
                center = pos,
                alpha = (1f - t) * 0.9f,
            )
        }
    }
}
