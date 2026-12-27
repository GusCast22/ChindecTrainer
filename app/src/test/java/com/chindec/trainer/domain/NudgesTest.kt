package com.chindec.trainer.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class NudgesTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private val mon = LocalDate.of(2026, 1, 5) // a Monday
    private fun day(n: Int): LocalDate = mon.plusDays(n.toLong())

    /** Sessions at 18:00 on [days], two 10 s pulls each, looked at on [today]. */
    private fun g(today: Int, vararg days: Int): Gamification {
        val sessions = days.mapIndexed { i, d -> SessionLog(i + 1L, day(d).atTime(18, 0).atZone(zone).toInstant().toEpochMilli(), 70.0) }
        val pulls = sessions.flatMap { s ->
            listOf(Hand.LEFT, Hand.RIGHT).map { h -> PullLog(s.id, 1L, h, SetType.WORK, s.startedAt + 10_000L, 30.0, 10.0, null) }
        }
        return Achievements.compute(TrainingLog(sessions, pulls), day(today), zone)
    }

    private fun daily(g: Gamification, streak: Boolean = true, rewards: Boolean = true, seen: Set<String> = emptySet()) =
        Nudges.daily(g, zone, streak, rewards, seen)

    @Test fun keepTheStreakOnItsLastDayOnly() {
        // Mon, Wed, Fri: the next Monday is the last day to keep it.
        assertEquals(listOf(Nudge.KeepStreak(7)), daily(g(7, 0, 2, 4)))
        assertEquals(emptyList<Nudge>(), daily(g(7, 0, 2, 4), streak = false))
        assertEquals(emptyList<Nudge>(), daily(g(5, 0, 2, 4)))
        // Trained that day, or too late: nothing to keep.
        assertEquals(emptyList<Nudge>(), daily(g(7, 0, 2, 4, 7)))
        assertEquals(emptyList<Nudge>(), daily(g(8, 0, 2, 4)))
    }

    /** Sunday is a rest day: the 7-day badge comes that day, and so does the week's recap. */
    @Test fun badgesOnARestDayAndTheSundayRecap() {
        val sunday = g(6, 0, 2, 4)
        assertEquals(
            listOf(
                Nudge.Unlocked(listOf(Badge.STREAK_7), listOf(Look.GRANITE)),
                Nudge.WeekRecap(sessions = 3, pulls = 6, tutSec = 60.0, streakDays = 7),
            ),
            daily(sunday),
        )
        assertEquals(listOf(Nudge.WeekRecap(3, 6, 60.0, 7)), daily(sunday, seen = setOf(Badge.STREAK_7.key)))
        assertEquals(emptyList<Nudge>(), daily(sunday, rewards = false))
        // No recap for a week without sessions.
        assertEquals(emptyList<Nudge>(), daily(g(13, 0, 2, 4)))
    }

    @Test fun delayToTheNextReminder() {
        val utc = ZoneOffset.UTC
        val at1730 = ZonedDateTime.of(2026, 1, 5, 17, 30, 0, 0, utc)
        assertEquals(30 * 60_000L, Nudges.delayToNextMs(18, at1730))
        // On the hour or later: tomorrow's.
        assertEquals(24 * 3_600_000L, Nudges.delayToNextMs(18, at1730.withMinute(0).withHour(18)))
        assertEquals(23 * 3_600_000L, Nudges.delayToNextMs(18, at1730.withMinute(0).withHour(19)))
        // The night clocks go forward the day is an hour shorter.
        val madrid = ZonedDateTime.of(2026, 3, 28, 20, 0, 0, 0, ZoneId.of("Europe/Madrid"))
        assertEquals(21 * 3_600_000L, Nudges.delayToNextMs(18, madrid))
    }
}
