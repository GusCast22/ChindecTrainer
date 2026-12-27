package com.chindec.trainer.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The training streak counts calendar days, rest days included. A session carries it through the
 * [Streaks.REST_DAYS] days after it, so it lasts while there is a session at least every third day
 * and ends after three days in a row without one. Finger training needs those rest days (a hard
 * session takes 48–72 h to recover from): the streak rewards training regularly, not daily.
 */
data class Streak(
    /** Days in the current streak (0 = none). Today counts once trained, or as one of the rest days. */
    val days: Int = 0,
    /** Longest streak so far, the current one included. */
    val best: Int = 0,
    /** First day of the current streak. */
    val start: LocalDate? = null,
    /** Last day with a session. */
    val lastSession: LocalDate? = null,
    /** Last day to train to keep the current streak. */
    val keepBy: LocalDate? = null,
    val trainedToday: Boolean = false,
) {
    val alive: Boolean get() = days > 0
}

/** Sessions with at most [Streaks.REST_DAYS] rest days between each two. */
data class StreakRun(val start: LocalDate, val lastSession: LocalDate)

object Streaks {
    /** Rest days in a row that keep a streak going. */
    const val REST_DAYS = 2

    fun runs(sessionDays: Collection<LocalDate>): List<StreakRun> {
        val out = ArrayList<StreakRun>()
        var start: LocalDate? = null
        var last: LocalDate? = null
        for (d in sessionDays.toSortedSet()) {
            if (start == null || last == null || ChronoUnit.DAYS.between(last, d) > REST_DAYS + 1) {
                if (start != null && last != null) out += StreakRun(start, last)
                start = d
            }
            last = d
        }
        if (start != null && last != null) out += StreakRun(start, last)
        return out
    }

    /** Last day [run] counts: its last session plus the rest days after it, at most [today]. */
    fun countedEnd(run: StreakRun, today: LocalDate): LocalDate {
        val end = run.lastSession.plusDays(REST_DAYS.toLong())
        return if (end.isAfter(today)) today else end
    }

    fun length(run: StreakRun, today: LocalDate): Int =
        (ChronoUnit.DAYS.between(run.start, countedEnd(run, today)) + 1).toInt()

    /** The day [run] reached [days] days, or null if it has not (by [today]). */
    fun reached(run: StreakRun, days: Int, today: LocalDate): LocalDate? {
        val day = run.start.plusDays(days - 1L)
        return if (day.isAfter(countedEnd(run, today))) null else day
    }

    fun compute(sessionDays: Collection<LocalDate>, today: LocalDate): Streak {
        val runs = runs(sessionDays.filter { !it.isAfter(today) })
        val last = runs.lastOrNull() ?: return Streak()
        val gap = ChronoUnit.DAYS.between(last.lastSession, today)
        // On the last day the streak is still on, but that day only counts once trained.
        val alive = gap <= REST_DAYS + 1
        return Streak(
            days = if (alive) length(last, today) else 0,
            best = runs.maxOf { length(it, today) },
            start = if (alive) last.start else null,
            lastSession = last.lastSession,
            keepBy = if (alive) last.lastSession.plusDays(REST_DAYS + 1L) else null,
            trainedToday = gap == 0L,
        )
    }
}
