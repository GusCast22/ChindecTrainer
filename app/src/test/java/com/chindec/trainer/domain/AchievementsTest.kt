package com.chindec.trainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class AchievementsTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private val mon = LocalDate.of(2026, 1, 5) // a Monday
    private val grips = GripSets(main = setOf(HC, FC, TF), twoFinger = setOf(TWO))
    private val sessions = ArrayList<SessionLog>()
    private val pulls = ArrayList<PullLog>()

    private data class P(val grip: Long, val hand: Hand, val type: SetType, val kg: Double, val sec: Double, val zone: Double? = null)

    private fun work(hand: Hand = Hand.LEFT, zone: Double? = null) = P(HC, hand, SetType.WORK, 30.0, 10.0, zone)
    private fun test(grip: Long, hand: Hand, kg: Double) = P(grip, hand, SetType.TEST, kg, 5.0)
    private fun warm() = P(HC, Hand.LEFT, SetType.WARMUP, 20.0, 5.0)

    private fun day(n: Int): LocalDate = mon.plusDays(n.toLong())
    private fun at(n: Int, hour: Int = 18, minute: Int = 0): Long = day(n).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
    private fun startOf(n: Int): Long = day(n).atStartOfDay(zone).toInstant().toEpochMilli()

    /** A session on day [n]; its pulls are 10 s apart. */
    private fun session(n: Int, p: List<P> = listOf(work(), work(Hand.RIGHT)), hour: Int = 18, minute: Int = 0, bw: Double = 70.0) {
        val id = sessions.size + 1L
        val start = at(n, hour, minute)
        sessions += SessionLog(id, start, bw)
        p.forEachIndexed { i, x -> pulls += PullLog(id, x.grip, x.hand, x.type, start + (i + 1) * 10_000L, x.kg, x.sec, x.zone) }
    }

    private fun compute(today: Int): Gamification =
        Achievements.compute(TrainingLog(sessions.toList(), pulls.toList()), day(today), zone, grips)

    @Test fun nothingSavedNothingEarned() {
        val g = compute(0)
        assertEquals(Streak(), g.streak)
        assertEquals(TrainingStats(), g.stats)
        assertTrue(g.records.isEmpty())
        assertTrue(g.unlocked.isEmpty())
        assertEquals(Badge.entries.toList(), g.badges.map { it.badge })
        assertTrue(g.isUnlocked(Look.SLATE))
        assertFalse(g.isUnlocked(Look.GRANITE))
    }

    @Test fun tenDaysInARow() {
        for (n in 0..9) session(n)
        val g = compute(9)
        assertEquals(10, g.streak.days)
        assertEquals(10, g.streak.best)
        assertEquals(10, g.stats.sessions)
        assertEquals(10, g.stats.activeDays)
        assertEquals(20, g.stats.pulls)
        assertEquals(200.0, g.stats.tutSec, 1e-9)
        assertEquals(2, g.stats.days[day(9)])
        assertEquals(null, g.stats.inZonePct)
        // This week started on Monday the 12th.
        assertEquals(3, g.stats.weekSessions)
        assertEquals(6, g.stats.weekPulls)
        assertEquals(60.0, g.stats.weekTutSec, 1e-9)
        assertEquals(at(0), g.state(Badge.FIRST_SESSION).unlockedAt)
        assertEquals(at(9), g.state(Badge.SESSIONS_10).unlockedAt)
        assertEquals(startOf(6), g.state(Badge.STREAK_7).unlockedAt)
        assertFalse(g.state(Badge.STREAK_30).unlocked)
        assertEquals(10f / 30f, g.state(Badge.STREAK_30).fraction, 1e-6f)
        assertEquals(1f, g.state(Badge.STREAK_7).fraction, 0f)
        assertTrue(g.isUnlocked(Look.GRANITE))
        assertTrue(g.isUnlocked(Look.SANDSTONE))
        assertFalse(g.isUnlocked(Look.BASALT))
    }

    /** Every other day: the seventh day of the streak is a rest day, and the badge comes that day. */
    @Test fun restDaysCountTowardsStreakBadges() {
        session(0); session(2); session(4)
        assertFalse(compute(5).state(Badge.STREAK_7).unlocked)
        val g = compute(6)
        assertEquals(7, g.streak.days)
        assertEquals(startOf(6), g.state(Badge.STREAK_7).unlockedAt)
    }

    @Test fun maxTestsMakeRecordsGainsAndStrengthBadges() {
        session(
            0,
            listOf(
                test(HC, Hand.LEFT, 38.0), test(HC, Hand.LEFT, 40.0), test(HC, Hand.RIGHT, 44.0),
                test(FC, Hand.LEFT, 30.0), test(FC, Hand.RIGHT, 31.0),
                test(TF, Hand.LEFT, 35.0), test(TF, Hand.RIGHT, 37.0),
            ),
        )
        var g = compute(0)
        val firstPull = at(0) + 10_000L
        assertEquals(firstPull, g.state(Badge.FIRST_TEST).unlockedAt)
        assertTrue(g.state(Badge.MAIN_GRIPS).unlocked)
        assertEquals(3.0, g.state(Badge.MAIN_GRIPS).progress, 1e-9)
        assertFalse(g.state(Badge.TWO_FINGERS).unlocked)
        // 38 kg is 54 % of 70 kg: the first pull already did it.
        assertEquals(firstPull, g.state(Badge.BW_50).unlockedAt)
        assertFalse(g.state(Badge.BW_75).unlocked)
        assertEquals(44.0 / 70.0 * 100.0, g.state(Badge.BW_75).progress, 1e-9)
        // Full crimp 30 / 31 kg is within 5 %; half crimp 40 / 44 is not.
        assertEquals(at(0) + 50_000L, g.state(Badge.BALANCED).unlockedAt)
        val hcLeft = g.record(HC, Hand.LEFT)!!
        assertEquals(40.0, hcLeft.bestKg, 1e-9)
        assertTrue(hcLeft.testedOnce)
        assertEquals(6, g.records.size)

        session(3, listOf(test(HC, Hand.LEFT, 46.0), test(HC, Hand.RIGHT, 43.0), test(TWO, Hand.LEFT, 20.0)))
        g = compute(3)
        val left = g.record(HC, Hand.LEFT)!!
        assertEquals(46.0, left.bestKg, 1e-9)
        assertEquals(40.0, left.firstKg, 1e-9)
        assertEquals(15.0, left.gainPct, 1e-9)
        assertFalse(left.testedOnce)
        // A weaker day doesn't replace the best.
        val right = g.record(HC, Hand.RIGHT)!!
        assertEquals(44.0, right.bestKg, 1e-9)
        assertTrue(right.testedOnce)
        assertTrue(g.state(Badge.GAIN_5).unlocked)
        assertTrue(g.state(Badge.GAIN_10).unlocked)
        assertFalse(g.state(Badge.GAIN_20).unlocked)
        assertEquals(15.0, g.state(Badge.GAIN_20).progress, 1e-9)
        assertTrue(g.state(Badge.TWO_FINGERS).unlocked)
        assertTrue(g.isUnlocked(Look.QUARTZITE))
        assertEquals(7, g.records.size)
    }

    @Test fun onTargetNeedsSixPullsInTheZone() {
        session(0, List(5) { work(zone = 100.0) })
        assertFalse(compute(0).state(Badge.ON_TARGET).unlocked)
        session(1, List(6) { work(zone = if (it == 0) 70.0 else 95.0) })
        val g = compute(1)
        assertEquals(at(1), g.state(Badge.ON_TARGET).unlockedAt)
        assertEquals(545.0 / 6.0, g.state(Badge.ON_TARGET).progress, 1e-9)
        assertEquals(1045.0 / 11.0, g.stats.inZonePct!!, 1e-9)
    }

    @Test fun warmupsAndEarlyMornings() {
        for (n in 0..8) session(n, listOf(warm(), work()))
        session(9, listOf(work()), hour = 3, minute = 30) // still the night before: not early
        session(10, listOf(warm(), work()), hour = 8) // 8:00 is no longer early
        var g = compute(10)
        assertFalse(g.state(Badge.EARLY_BIRD).unlocked)
        assertEquals(at(10, 8), g.state(Badge.WARMUPS_10).unlockedAt)
        assertEquals(10.0, g.state(Badge.WARMUPS_10).progress, 1e-9)
        session(11, listOf(work()), hour = 6, minute = 30)
        g = compute(11)
        assertEquals(at(11, 6, 30), g.state(Badge.EARLY_BIRD).unlockedAt)
    }

    @Test fun rewardsAreWhatTheSessionAdded() {
        session(0)
        val before = compute(1)
        session(1, listOf(test(HC, Hand.LEFT, 40.0), test(HC, Hand.RIGHT, 44.0)), bw = 100.0)
        val after = compute(1)
        val r = Achievements.rewards(before, after, setOf(Badge.FIRST_SESSION.key), zone)
        assertTrue(r.streakKept)
        assertFalse(r.streakStarted)
        assertEquals(listOf(Badge.FIRST_TEST), r.newBadges)
        assertEquals(setOf(Hand.LEFT, Hand.RIGHT), r.newRecords.map { it.hand }.toSet())
        assertTrue(r.newRecords.all { it.previousKg == null })
        assertTrue(r.newLooks.isEmpty())
        assertTrue(r.worthShowing)

        // Again that day, weaker: nothing new, and the streak already counted today.
        val seen = setOf(Badge.FIRST_SESSION.key, Badge.FIRST_TEST.key)
        session(1, listOf(test(HC, Hand.LEFT, 39.0)), hour = 19, bw = 100.0)
        val third = compute(1)
        val later = Achievements.rewards(after, third, seen, zone)
        assertFalse(later.streakKept)
        assertTrue(later.newRecords.isEmpty())
        assertTrue(later.newBadges.isEmpty())
        assertFalse(later.worthShowing)

        // Stronger: a record over the previous best.
        session(1, listOf(test(HC, Hand.LEFT, 41.5)), hour = 20, bw = 100.0)
        val record = Achievements.rewards(third, compute(1), seen, zone)
        assertEquals(listOf(NewRecord(HC, Hand.LEFT, 41.5, 40.0)), record.newRecords)
        assertTrue(record.worthShowing)
    }

    /** History from before badges existed waits in the badges screen instead of the celebration. */
    @Test fun oldBadgesDoNotShowWithTheNextSession() {
        for (n in 0..6) session(n)
        val before = compute(20)
        session(20)
        val r = Achievements.rewards(before, compute(20), emptySet(), zone)
        assertTrue(r.streakKept)
        assertTrue(r.streakStarted)
        assertTrue(r.newBadges.isEmpty())
        assertTrue(compute(20).state(Badge.STREAK_7).unlocked)
    }

    /** A streak badge reached on a rest day shows with the next session, with the look it opens. */
    @Test fun restDayBadgesShowWithTheNextSession() {
        session(0); session(2); session(4)
        val before = compute(7)
        session(7)
        val r = Achievements.rewards(before, compute(7), emptySet(), zone)
        assertEquals(listOf(Badge.STREAK_7), r.newBadges)
        assertEquals(listOf(Look.GRANITE), r.newLooks)
        assertTrue(r.streakKept)
        assertEquals(8, r.after.streak.days)
        // Seen (in the badges screen): not again.
        assertTrue(Achievements.rewards(before, compute(7), setOf(Badge.STREAK_7.key), zone).newBadges.isEmpty())
    }

    private companion object {
        const val HC = 1L
        const val FC = 2L
        const val TF = 3L
        const val TWO = 4L
    }
}
