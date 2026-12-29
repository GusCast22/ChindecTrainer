package com.chindec.trainer.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chindec.trainer.R
import com.chindec.trainer.data.GripEntity
import com.chindec.trainer.domain.BadgeState
import com.chindec.trainer.domain.Gamification
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.ui.components.BadgeTile
import com.chindec.trainer.ui.components.CALENDAR_WEEKS
import com.chindec.trainer.ui.components.ChalkCalendar
import com.chindec.trainer.ui.components.HandBadge
import com.chindec.trainer.ui.components.Panel
import com.chindec.trainer.ui.components.Pill
import com.chindec.trainer.ui.components.StatTile
import com.chindec.trainer.ui.components.StreakNumber
import com.chindec.trainer.ui.components.calendarDays
import com.chindec.trainer.ui.components.fmt
import com.chindec.trainer.ui.components.fmtTut
import com.chindec.trainer.ui.components.gripName
import com.chindec.trainer.ui.components.plural
import com.chindec.trainer.ui.theme.AppTheme
import com.chindec.trainer.ui.theme.NumeralFamily

/** Streak, best streak and the totals of everything saved. */
@Composable
fun TrainingLogPanel(g: Gamification, onOpenRewards: () -> Unit) {
    val s = g.streak
    val st = g.stats
    Panel(title = stringResource(R.string.training_log), onClick = onOpenRewards) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StreakNumber(s.days, 44.dp, color = if (s.alive) AppTheme.colors.brand else MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(plural(R.plurals.streak_label, s.days), style = MaterialTheme.typography.titleSmall)
                if (s.best > 0) {
                    Text(
                        plural(R.plurals.streak_best_days, s.best),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(stringResource(R.string.sessions), st.sessions.toString(), Modifier.weight(1f), sub = plural(R.plurals.n_days, st.activeDays))
            StatTile(stringResource(R.string.pulls), st.pulls.toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tut = st.tutSec
            if (tut >= 3600.0) {
                StatTile(stringResource(R.string.under_tension), fmt(tut / 3600.0, 1), Modifier.weight(1f), unit = "h")
            } else {
                StatTile(stringResource(R.string.under_tension), (tut / 60.0).toInt().toString(), Modifier.weight(1f), unit = "min")
            }
            StatTile(
                stringResource(R.string.in_zone),
                fmt(st.inZonePct, 0),
                Modifier.weight(1f),
                unit = if (st.inZonePct != null) "%" else null,
            )
        }
        if (st.weekSessions > 0) {
            Text(
                stringResource(
                    R.string.week_summary,
                    plural(R.plurals.n_sessions, st.weekSessions),
                    plural(R.plurals.n_pulls, st.weekPulls),
                    fmtTut(st.weekTutSec),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (st.pulls > 0) {
            Text(hangFact(st.tutSec), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private const val SONG_SEC = 210.0
private const val FILM_SEC = 7_200.0

/** All the time under tension, in songs or films: a sense of scale, with a wink. */
@Composable
private fun hangFact(tutSec: Double): String {
    val films = (tutSec / FILM_SEC).toInt()
    val songs = (tutSec / SONG_SEC).toInt()
    return when {
        films >= 1 -> plural(R.plurals.hang_fact_films, films)
        songs >= 1 -> plural(R.plurals.hang_fact_songs, songs)
        else -> stringResource(R.string.hang_fact_first)
    }
}

@Composable
fun CalendarPanel(g: Gamification) {
    Panel(title = stringResource(R.string.training_calendar)) {
        ChalkCalendar(g.stats.days, g.today)
        Text(
            plural(R.plurals.calendar_caption, calendarDays(g.stats.days, g.today), calendarDays(g.stats.days, g.today), CALENDAR_WEEKS),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The latest badges earned and the closest ones, with the way to all of them. */
@Composable
fun BadgesSummaryPanel(g: Gamification, newBadges: Int, onOpenRewards: () -> Unit) {
    Panel(
        title = stringResource(R.string.badges),
        onClick = onOpenRewards,
        trailing = {
            if (newBadges > 0) Pill(plural(R.plurals.new_badges, newBadges), AppTheme.colors.good)
            TextButton(onClick = onOpenRewards) { Text(stringResource(R.string.action_see_all)) }
        },
    ) {
        Text(
            stringResource(R.string.badges_count, g.unlocked.size, g.badges.size),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val shown = highlights(g)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            shown.forEach { BadgeTile(it, Modifier.weight(1f)) }
            repeat(4 - shown.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Two latest earned and the locked ones closest to done, four in all. */
fun highlights(g: Gamification): List<BadgeState> {
    val earned = g.badges.filter { it.unlocked }.sortedByDescending { it.unlockedAt ?: 0L }
    val next = g.badges.filter { !it.unlocked && !it.badge.binary }.sortedByDescending { it.fraction }
    val pick = earned.take(2) + next.take(4 - minOf(2, earned.size))
    return (pick + earned.drop(2) + g.badges.filter { !it.unlocked && it.badge.binary }).distinct().take(4)
}

/** Best max test of each grip and hand, and how much it grew since the first one. */
@Composable
fun RecordsPanel(g: Gamification, grips: List<GripEntity>) {
    val withRecords = grips.filter { gr -> g.records.any { it.gripId == gr.id } }
    if (withRecords.isEmpty()) return
    Panel(title = stringResource(R.string.records)) {
        Text(
            stringResource(R.string.records_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        withRecords.forEach { grip ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(gripName(grip), style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth()) {
                    Hand.entries.forEach { hand ->
                        val r = g.record(grip.id, hand)
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            HandBadge(hand, size = 20.dp)
                            Spacer(Modifier.width(8.dp))
                            if (r == null) {
                                Text("–", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                Text(fmt(r.bestKg, 1), fontFamily = NumeralFamily, fontSize = 22.sp)
                                Text(
                                    "kg",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 3.dp, end = 6.dp),
                                )
                                if (!r.testedOnce && r.gainPct >= 0.5) Pill("+" + fmt(r.gainPct, 0) + " %", AppTheme.colors.good)
                            }
                        }
                    }
                }
            }
        }
    }
}
