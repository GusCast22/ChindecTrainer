package com.chindec.trainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionAnalysisTest {
    private val hc = 1L
    private val fc = 2L

    /** A flat hold at [kg] for [sec] (0.1 s points). */
    private fun pull(
        grip: Long,
        hand: Hand,
        set: Int,
        kg: Double,
        t: Long,
        type: SetType = SetType.WORK,
        low: Double? = 38.0,
        high: Double? = 40.0,
        max: Double? = 45.0,
        zone: Double? = 90.0,
        sec: Double = 10.0,
    ) = ReportPull(
        gripId = grip, gripName = "g$grip", hand = hand, setType = type, setNumber = set, timestamp = t,
        peakKg = kg + 1, avgKg = kg, durationSec = sec, targetLowKg = low, targetHighKg = high, maxKg = max,
        timeInZonePct = zone, trace = List((sec * 10).toInt() + 1) { kg },
    )

    @Test fun loadIsForceTimesTime() {
        val p = pull(hc, Hand.LEFT, 1, 40.0, 0)
        assertEquals(400.0, p.loadKgS, 1e-6)
        assertEquals(10.0, p.traceSec, 1e-6)
        // Without a trace: the hold average over the whole pull.
        assertEquals(400.0, SessionAnalysis.impulse(emptyList(), 0.1, 40.0, 10.0), 1e-6)
        // A slower scale: points 0.2 s apart cover twice the time.
        assertEquals(800.0, SessionAnalysis.impulse(p.trace, 0.2, 40.0, 10.0), 1e-6)
        // Readings below zero (a bump on the tare) take nothing off.
        assertEquals(0.05, SessionAnalysis.impulse(listOf(-1.0, 0.0, 1.0), 0.1, 0.0, 0.0), 1e-9)
    }

    @Test fun kpisLeaveTheWarmupOut() {
        val pulls = listOf(
            pull(hc, Hand.LEFT, 1, 20.0, 0, type = SetType.WARMUP, zone = null, sec = 5.0),
            pull(hc, Hand.LEFT, 1, 39.0, 10, zone = 80.0),
            pull(hc, Hand.RIGHT, 1, 41.0, 20, max = 48.0, zone = 100.0),
        )
        val k = SessionAnalysis.kpis(pulls)
        assertEquals(2, k.pulls)
        assertEquals(20.0, k.tutSec, 1e-6)
        assertEquals(800.0, k.loadKgS, 1e-6)
        assertEquals(90.0, k.inZonePct!!, 1e-6)
        assertEquals(40.0, k.forceKg!!, 1e-6)
        assertEquals((39.0 / 45 + 41.0 / 48) / 2 * 100, k.intensityPct!!, 1e-6)
        // A warm-up on its own is still a session.
        assertEquals(1, SessionAnalysis.kpis(pulls.take(1)).pulls)
    }

    @Test fun maxTestForceIsTheBestPullPerHand() {
        val pulls = listOf(
            pull(hc, Hand.LEFT, 1, 44.0, 0, type = SetType.TEST, low = null, high = null, zone = null),
            pull(hc, Hand.RIGHT, 1, 47.0, 10, type = SetType.TEST, low = null, high = null, zone = null),
            pull(hc, Hand.LEFT, 2, 45.0, 20, type = SetType.TEST, low = null, high = null, zone = null),
            pull(hc, Hand.RIGHT, 2, 46.0, 30, type = SetType.TEST, low = null, high = null, zone = null),
        )
        assertTrue(SessionAnalysis.isMaxTest(pulls))
        val k = SessionAnalysis.kpis(pulls)
        // Peaks are avg + 1: best left 46, best right 48.
        assertEquals(47.0, k.forceKg!!, 1e-6)
        assertNull(k.inZonePct)
        assertNull(k.intensityPct)
        val report = SessionAnalysis.report(pulls)
        assertTrue(report.maxTest)
        assertTrue(report.grips.single().maxEffort)
        assertEquals(listOf(Hand.LEFT, Hand.RIGHT), report.grips.single().hands.map { it.hand })
        assertNull(report.grips.single().hands.first().zoneLowKg)
    }

    @Test fun reportGroupsByGripInPullOrder() {
        val pulls = listOf(
            pull(fc, Hand.RIGHT, 1, 40.0, 30),
            pull(hc, Hand.LEFT, 1, 39.0, 0),
            pull(hc, Hand.RIGHT, 1, 41.0, 10),
            pull(hc, Hand.LEFT, 2, 37.0, 20),
        )
        val r = SessionAnalysis.report(pulls)
        assertEquals(listOf(hc, fc), r.grips.map { it.gripId })
        val left = r.grips.first().hands.first()
        assertEquals(Hand.LEFT, left.hand)
        assertEquals(listOf(39.0, 37.0), left.pulls.map { it.avgKg })
        assertEquals(38.0, left.avgKg, 1e-6)
        assertEquals(38.0, left.zoneLowKg!!, 1e-6)
        assertEquals(40.0, left.zoneHighKg!!, 1e-6)
        assertEquals(10.0, r.grips.first().longestSec, 1e-6)
        assertEquals(42.0, r.grips.first().topKg, 1e-6)
    }

    @Test fun changeComparesTheLastSetWithTheFirst() {
        // 39 → 37 kg on the same target: about −5 %.
        val drop = listOf(pull(hc, Hand.LEFT, 1, 39.0, 0), pull(hc, Hand.LEFT, 2, 38.0, 10), pull(hc, Hand.LEFT, 3, 37.0, 20))
        assertEquals(-5.128, SessionAnalysis.changePct(drop)!!, 0.01)
        // A planned progression (targets 20 → 30 kg, hit exactly) is no change.
        val ramp = listOf(
            pull(hc, Hand.LEFT, 1, 20.0, 0, low = 19.0, high = 21.0),
            pull(hc, Hand.LEFT, 2, 30.0, 10, low = 29.0, high = 31.0),
        )
        assertEquals(0.0, SessionAnalysis.changePct(ramp)!!, 1e-6)
        // Repeaters: each set is the mean of its reps.
        val reps = listOf(
            pull(hc, Hand.LEFT, 1, 40.0, 0), pull(hc, Hand.LEFT, 1, 38.0, 1),
            pull(hc, Hand.LEFT, 2, 36.0, 2), pull(hc, Hand.LEFT, 2, 34.0, 3),
        )
        // Set 1 averages 39 kg, set 2 35 kg, on a 39 kg target.
        assertEquals(-4.0 / 39.0 * 100, SessionAnalysis.changePct(reps)!!, 1e-6)
        // One set: nothing to compare.
        assertNull(SessionAnalysis.changePct(drop.take(1)))
        // Different zones per set: no shared band.
        assertNull(SessionAnalysis.report(ramp).grips.single().hands.single().zoneLowKg)
    }

    private fun session(id: Long, routine: Long?, at: Long, pulls: List<ReportPull>) = PastSession(id, routine, at, pulls)

    @Test fun historyComparesTheSameRoutineOnly() {
        val today = listOf(pull(hc, Hand.LEFT, 1, 40.0, 1000), pull(hc, Hand.RIGHT, 1, 42.0, 1001))
        val others = listOf(
            session(1, 7, 100, listOf(pull(hc, Hand.LEFT, 1, 38.0, 100), pull(hc, Hand.RIGHT, 1, 41.0, 101))),
            session(2, 8, 200, listOf(pull(hc, Hand.LEFT, 1, 10.0, 200))),
            session(3, 7, 300, listOf(pull(hc, Hand.LEFT, 1, 39.0, 300, zone = 70.0), pull(hc, Hand.RIGHT, 1, 41.5, 301))),
            // Later than this session (a session screen looking back): left out.
            session(4, 7, 5000, listOf(pull(hc, Hand.LEFT, 1, 50.0, 5000))),
        )
        val h = SessionAnalysis.history(today, routineId = 7, startedAt = 1000, others = others)!!
        assertEquals(2, h.earlier)
        assertEquals(100L, h.firstAt)
        assertEquals(300L, h.lastAt)
        assertEquals(39.0, h.lastByHand[hc to Hand.LEFT]!!, 1e-6)
        assertEquals(41.5, h.lastByHand[hc to Hand.RIGHT]!!, 1e-6)
        assertEquals(listOf(39.5, 40.25, 41.0), h.trend[Kpi.FORCE])
        assertEquals(41.0 - 40.25, h.delta(Kpi.FORCE, SessionAnalysis.kpis(today))!!, 1e-6)
        assertEquals(90.0 - 80.0, h.delta(Kpi.IN_ZONE, SessionAnalysis.kpis(today))!!, 1e-6)
        // Nothing earlier, or no routine: no history.
        assertNull(SessionAnalysis.history(today, 7, 50, others))
        assertNull(SessionAnalysis.history(today, null, 1000, others))
    }

    @Test fun maxTestHistoryLooksAtTheSameGripsAnywhere() {
        fun test(grip: Long, hand: Hand, kg: Double, t: Long) =
            pull(grip, hand, 1, kg, t, type = SetType.TEST, low = null, high = null, zone = null)
        val today = listOf(test(hc, Hand.LEFT, 45.0, 1000), test(hc, Hand.RIGHT, 48.0, 1001))
        val others = listOf(
            // The main-grips test (a routine) counts for half crimp only.
            session(1, 9, 100, listOf(test(hc, Hand.LEFT, 43.0, 100), test(fc, Hand.LEFT, 44.0, 101), test(hc, Hand.RIGHT, 46.0, 102))),
            // Training on half crimp is not a max test.
            session(2, 7, 200, listOf(pull(hc, Hand.LEFT, 1, 39.0, 200))),
            session(3, null, 300, listOf(test(hc, Hand.LEFT, 44.0, 300))),
        )
        val h = SessionAnalysis.history(today, routineId = null, startedAt = 1000, others = others)!!
        assertEquals(2, h.earlier)
        // Peaks are avg + 1.
        assertEquals(45.0, h.lastByHand[hc to Hand.LEFT]!!, 1e-6)
        assertEquals(47.0, h.lastByHand[hc to Hand.RIGHT]!!, 1e-6)
        assertFalse(h.lastByHand.containsKey(fc to Hand.LEFT))
    }

    @Test fun trendsKeepTheLastSessionsAndEndWithThisOne() {
        val today = listOf(pull(hc, Hand.LEFT, 1, 40.0, 10_000))
        val others = (1..20).map { i -> session(i.toLong(), 7, i * 10L, listOf(pull(hc, Hand.LEFT, 1, 20.0 + i, i * 10L))) }
        val h = SessionAnalysis.history(today, 7, 10_000, others)!!
        assertEquals(20, h.earlier)
        val force = h.trend.getValue(Kpi.FORCE)
        assertEquals(SessionAnalysis.TREND_SESSIONS + 1, force.size)
        assertEquals(30.0, force.first(), 1e-6)
        assertEquals(40.0, force.last(), 1e-6)
        // No zone today: that trend is left out rather than ending on another session.
        val noZone = listOf(pull(hc, Hand.LEFT, 1, 40.0, 10_000, zone = null))
        assertTrue(SessionAnalysis.history(noZone, 7, 10_000, others)!!.trend.getValue(Kpi.IN_ZONE).isEmpty())
    }

    @Test fun routineHistoryListsTrainingOldestFirst() {
        fun test(t: Long) = pull(hc, Hand.LEFT, 1, 45.0, t, type = SetType.TEST, low = null, high = null, zone = null)
        val sessions = listOf(
            session(3, 7, 300, listOf(pull(hc, Hand.LEFT, 1, 39.0, 300))),
            session(1, 7, 100, listOf(pull(hc, Hand.LEFT, 1, 38.0, 100))),
            session(2, 8, 200, listOf(pull(hc, Hand.LEFT, 1, 30.0, 200))),
            session(4, 9, 400, listOf(test(400))),
            session(5, 7, 500, emptyList()),
        )
        assertEquals(listOf(7L, 8L), SessionAnalysis.routinesDone(sessions))
        val points = SessionAnalysis.routineHistory(7, sessions)
        assertEquals(listOf(1L, 3L), points.map { it.sessionId })
        assertEquals(39.0, points.last().kpis.forceKg!!, 1e-6)
        assertNotNull(points.first().kpis.inZonePct)
    }
}
