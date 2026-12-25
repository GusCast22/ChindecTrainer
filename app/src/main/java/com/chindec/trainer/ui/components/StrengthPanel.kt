package com.chindec.trainer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chindec.trainer.R
import com.chindec.trainer.data.GripEntity
import com.chindec.trainer.data.StrengthRow
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.ui.theme.AppTheme
import com.chindec.trainer.ui.theme.NumeralFamily

/** Retest suggestion after this many days. */
const val RETEST_AFTER_DAYS = 28L

/**
 * "Your max strength" card: current max per grip and hand (kg + % body weight), asymmetry and
 * one-tap tests. Every routine scales to these numbers.
 */
@Composable
fun StrengthPanel(
    rows: List<StrengthRow>,
    modifier: Modifier = Modifier,
    profileName: String? = null,
    nowMs: Long = System.currentTimeMillis(),
    onTestGrip: ((GripEntity) -> Unit)? = null,
    onTestAll: (() -> Unit)? = null,
    onTestTwoFingers: (() -> Unit)? = null,
) {
    val anyTested = rows.any { it.left.kg != null || it.right.kg != null }
    val scaleMax = rows.flatMap { listOfNotNull(it.left.kg, it.right.kg) }.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
    Panel(
        modifier = modifier,
        title = if (profileName != null) stringResource(R.string.strength_title_for, profileName) else stringResource(R.string.strength_title),
    ) {
        if (!anyTested) {
            Text(stringResource(R.string.strength_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Two-finger grips sit in their own group, folded until one of them has been tested.
        val (main, two) = rows.partition { it.grip.fingers > 2 }
        main.forEachIndexed { i, row ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            GripStrength(row, scaleMax, nowMs, onTestGrip)
        }
        if (two.isNotEmpty()) {
            val testedTwo = two.count { it.left.kg != null || it.right.kg != null }
            var open by rememberSaveable { mutableStateOf(testedTwo > 0) }
            if (main.isNotEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { open = !open }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.two_fingers_group), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.two_fingers_summary, testedTwo, two.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(if (open) R.string.action_collapse else R.string.action_expand),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (open) {
                two.forEachIndexed { i, row ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    GripStrength(row, scaleMax, nowMs, onTestGrip)
                }
            }
        }
        rows.forEach { row ->
            val a = row.asymmetry
            if (a == null || !a.flagged || a.weaker == null) return@forEach
            Banner(
                text = stringResource(R.string.asym_advice),
                title = stringResource(
                    R.string.asym_title,
                    stringResource(handRes(a.weaker!!)),
                    fmt(a.pct, 0),
                    gripName(row.grip),
                ),
                kind = BannerKind.WARN,
            )
        }
        val oldest = rows.mapNotNull { it.lastTestedAt }.minOrNull()
        if (oldest != null && daysAgo(oldest, nowMs) >= RETEST_AFTER_DAYS) {
            Banner(stringResource(R.string.retest_hint, daysAgo(oldest, nowMs).toInt()), kind = BannerKind.INFO)
        }
        if (onTestAll != null || onTestTwoFingers != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (onTestTwoFingers != null) {
                    OutlinedButton(onClick = onTestTwoFingers, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.action_test_two), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (onTestAll != null) {
                    Button(onClick = onTestAll, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.action_test_main), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun GripStrength(row: StrengthRow, scaleMax: Double, nowMs: Long, onTestGrip: ((GripEntity) -> Unit)?) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(gripName(row.grip), style = MaterialTheme.typography.titleSmall)
                val tested = row.lastTestedAt
                Text(
                    if (tested == null) stringResource(R.string.not_tested) else testedAgo(tested, nowMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            row.asymmetry?.let { a ->
                Pill(
                    stringResource(R.string.asym_pill, fmt(a.pct, 0)),
                    if (a.flagged) AppTheme.colors.warn else AppTheme.colors.good,
                )
                Spacer(Modifier.width(4.dp))
            }
            if (onTestGrip != null) {
                TextButton(onClick = { onTestGrip(row.grip) }) { Text(stringResource(R.string.action_test)) }
            }
        }
        BalanceRow(row, scaleMax)
    }
}

/**
 * Left and right on one line, growing out from a shared center: which hand is stronger, and by
 * how much, shows at a glance. The flagged weaker hand's number turns amber.
 */
@Composable
private fun BalanceRow(row: StrengthRow, scaleMax: Double) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        HandBadge(Hand.LEFT, size = 24.dp)
        HandValue(Hand.LEFT, row, Modifier.padding(start = 8.dp, end = 10.dp), Alignment.Start)
        BalanceBar(row.left.kg, row.right.kg, scaleMax, Modifier.weight(1f).height(12.dp))
        HandValue(Hand.RIGHT, row, Modifier.padding(start = 10.dp, end = 8.dp), Alignment.End)
        HandBadge(Hand.RIGHT, size = 24.dp)
    }
}

@Composable
private fun HandValue(hand: Hand, row: StrengthRow, modifier: Modifier, align: Alignment.Horizontal) {
    val hs = row.hand(hand)
    val weaker = row.asymmetry?.let { it.flagged && it.weaker == hand } == true
    Column(modifier.widthIn(min = 64.dp), horizontalAlignment = align) {
        Row {
            Text(
                fmt(hs.kg, 1),
                Modifier.alignByBaseline(),
                fontFamily = NumeralFamily,
                fontSize = 22.sp,
                color = if (weaker) AppTheme.colors.warn else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(" kg", Modifier.alignByBaseline(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (hs.pctBw != null) {
            Text(
                stringResource(R.string.pct_bw_value, fmt(hs.pctBw, 0)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BalanceBar(leftKg: Double?, rightKg: Double?, scaleMax: Double, modifier: Modifier) {
    val leftColor = AppTheme.colors.left
    val rightColor = AppTheme.colors.right
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val center = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier) {
        val h = size.height
        val mid = size.width / 2f
        val gap = 2.dp.toPx()
        val half = (mid - gap).coerceAtLeast(0f)
        val round = CornerRadius(h / 2f, h / 2f)
        drawRoundRect(track, cornerRadius = round)
        val l = ((leftKg ?: 0.0) / scaleMax).toFloat().coerceIn(0f, 1f) * half
        val r = ((rightKg ?: 0.0) / scaleMax).toFloat().coerceIn(0f, 1f) * half
        if (l > 0f) drawRoundRect(leftColor, topLeft = Offset(mid - gap - l, 0f), size = Size(l, h), cornerRadius = round)
        if (r > 0f) drawRoundRect(rightColor, topLeft = Offset(mid + gap, 0f), size = Size(r, h), cornerRadius = round)
        drawLine(center, Offset(mid, -3.dp.toPx()), Offset(mid, h + 3.dp.toPx()), strokeWidth = 1.5.dp.toPx())
    }
}

@Composable
fun testedAgo(ms: Long, nowMs: Long = System.currentTimeMillis()): String {
    val d = daysAgo(ms, nowMs)
    return when (d) {
        0L -> stringResource(R.string.tested_today)
        1L -> stringResource(R.string.tested_yesterday)
        else -> stringResource(R.string.tested_days_ago, d.toInt())
    }
}

@Composable
fun SmallGap() = Spacer(Modifier.height(4.dp))
