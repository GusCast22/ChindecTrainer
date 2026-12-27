package com.chindec.trainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StreaksTest {
    private val mon = LocalDate.of(2026, 1, 5) // a Monday
    private fun d(n: Int): LocalDate = mon.plusDays(n.toLong())

    @Test fun noSessionsNoStreak() {
        val s = Streaks.compute(emptyList(), mon)
        assertEquals(Streak(), s)
        assertFalse(s.alive)
    }

    /** Every day counts, rest days too, while there is a session at least every third day. */
    @Test fun restDaysCountUntilTheThirdDay() {
        val days = listOf(d(0))
        val today = Streaks.compute(days, d(0))
        assertEquals(1, today.days)
        assertTrue(today.trainedToday)
        assertEquals(d(0), today.start)
        assertEquals(d(3), today.keepBy)
        assertEquals(2, Streaks.compute(days, d(1)).days)
        assertEquals(3, Streaks.compute(days, d(2)).days)
        // The last day to keep it: still on, but that day only counts once trained.
        val last = Streaks.compute(days, d(3))
        assertTrue(last.alive)
        assertEquals(3, last.days)
        assertEquals(d(3), last.keepBy)
        assertFalse(last.trainedToday)
        // Three days in a row without a session: over, and the best remembers it.
        val over = Streaks.compute(days, d(4))
        assertFalse(over.alive)
        assertEquals(0, over.days)
        assertEquals(3, over.best)
        assertNull(over.keepBy)
        assertNull(over.start)
        assertEquals(d(0), over.lastSession)
    }

    @Test fun trainingOnTheLastDayCarriesOn() {
        val s = Streaks.compute(listOf(d(0), d(3)), d(3))
        assertEquals(4, s.days)
        assertEquals(d(0), s.start)
        assertEquals(d(6), s.keepBy)
        assertTrue(s.trainedToday)
        // Two sessions on a day count once.
        assertEquals(s, Streaks.compute(listOf(d(0), d(0), d(3), d(3)), d(3)))
    }

    @Test fun aLongerGapStartsANewRunAndTheBestKeepsTheOldOne() {
        val days = (0..6).map(::d) + listOf(d(11), d(12))
        assertEquals(listOf(StreakRun(d(0), d(6)), StreakRun(d(11), d(12))), Streaks.runs(days))
        val s = Streaks.compute(days, d(12))
        assertEquals(2, s.days)
        // Days 0–6 trained and the two rest days after them.
        assertEquals(9, s.best)
        assertEquals(d(11), s.start)
    }

    @Test fun theDayARunReachedSoManyDays() {
        val run = StreakRun(d(0), d(6))
        assertEquals(d(6), Streaks.reached(run, 7, d(20)))
        assertEquals(d(8), Streaks.reached(run, 9, d(20)))
        assertNull(Streaks.reached(run, 10, d(20)))
        // Rest days count only once they come.
        assertNull(Streaks.reached(run, 8, d(6)))
        assertEquals(d(7), Streaks.reached(run, 8, d(7)))
    }

    @Test fun laterSessionsAreIgnored() {
        assertEquals(Streaks.compute(listOf(d(0)), d(1)), Streaks.compute(listOf(d(0), d(5)), d(1)))
    }
}
