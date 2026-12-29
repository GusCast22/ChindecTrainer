package com.chindec.trainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HoldAccuracyTest {
    private val step = 0.1

    /** [rampSec] climbing from 0 to [kg], then [holdSec] around [kg] (0.1 s points). */
    private fun trace(kg: Double, holdSec: Double = 10.0, rampSec: Double = 2.0, wobble: (Int) -> Double = { 0.0 }): List<Double> {
        val ramp = (rampSec * 10).toInt()
        val hold = (holdSec * 10).toInt()
        return List(ramp) { kg * it / ramp } + List(hold) { kg + wobble(it) }
    }

    private fun of(trace: List<Double>, target: Double?, avg: Double, holdSec: Double? = 10.0) =
        HoldAccuracy.of(trace, step, holdSec, target, avg)

    @Test fun rightOnTargetIsSpotOn() {
        val a = of(trace(40.0), 40.0, 40.0)!!
        assertEquals(100.0, a.accuracyPct, 1e-9)
        assertEquals(0.0, a.biasKg, 1e-9)
        assertEquals(0.0, a.wobbleKg, 1e-9)
        assertFalse(a.off)
    }

    @Test fun theRampIsLeftOut() {
        // The climb to the target counts only when the hold is said to include it.
        assertEquals(100.0, of(trace(40.0), 40.0, 40.0)!!.accuracyPct, 1e-9)
        assertTrue(of(trace(40.0), 40.0, 40.0, holdSec = 12.0)!!.wobbleKg > 5)
    }

    @Test fun underTargetShowsAsBias() {
        val a = of(trace(39.0), 40.0, 39.0)!!
        assertEquals(-1.0, a.biasKg, 1e-9)
        assertEquals(-2.5, a.biasPct, 1e-9)
        assertEquals(97.5, a.accuracyPct, 1e-9)
        assertTrue(a.off)
    }

    @Test fun aWobbleAroundTheTargetShowsAsUnsteadiness() {
        // ±1 kg every other reading: on target on average, 1 kg of wobble.
        val a = of(trace(40.0) { if (it % 2 == 0) 1.0 else -1.0 }, 40.0, 40.0)!!
        assertEquals(0.0, a.biasKg, 1e-9)
        assertEquals(1.0, a.wobbleKg, 1e-9)
        assertEquals(2.5, a.wobblePct, 1e-9)
        assertEquals(97.5, a.accuracyPct, 1e-9)
        assertFalse(a.off)
    }

    @Test fun errorIsBiasAndWobbleTogether() {
        // 1.5 kg over and 2 kg of wobble: 2.5 kg typical error, 5 % of a 50 kg target.
        val a = of(trace(51.5) { if (it % 2 == 0) 2.0 else -2.0 }, 50.0, 51.5)!!
        assertEquals(1.5, a.biasKg, 1e-9)
        assertEquals(2.0, a.wobbleKg, 1e-9)
        assertEquals(5.0, a.errorPct, 1e-9)
        assertEquals(95.0, a.accuracyPct, 1e-9)
        // Letting go is as far off as it gets, and no further.
        assertEquals(0.0, of(trace(0.0), 40.0, 0.0)!!.accuracyPct, 1e-9)
        assertEquals(0.0, of(trace(90.0), 40.0, 90.0)!!.accuracyPct, 1e-9)
    }

    @Test fun noTargetNoHoldOrNoTraceMeansNoAccuracy() {
        assertNull(of(trace(40.0), null, 40.0))
        assertNull(of(trace(40.0), 40.0, 40.0, holdSec = null))
        assertNull(of(emptyList(), 40.0, 40.0))
        assertNull(of(listOf(40.0, 40.0), 40.0, 40.0))
        assertNull(HoldAccuracy.of(trace(40.0), 0.0, 10.0, 40.0, 40.0))
    }

    @Test fun summariesAverageTheHolds() {
        val s = AccuracySummary.of(listOf(HoldAccuracy(40.0, 39.0, 0.0), HoldAccuracy(40.0, 41.0, 1.0)))!!
        assertEquals(2, s.holds)
        assertEquals(0.0, s.biasKg, 1e-9)
        assertEquals(0.5, s.wobbleKg, 1e-9)
        assertEquals((97.5 + (100 - Math.sqrt(2.0) / 40 * 100)) / 2, s.accuracyPct, 1e-9)
        assertNull(AccuracySummary.of(emptyList()))
    }

    @Test fun clearlyOverOrUnderAllSessionSaysSomethingAboutTheMax() {
        fun summary(avg: Double, n: Int = 3) = AccuracySummary.of(List(n) { HoldAccuracy(40.0, avg, 0.5) })
        assertEquals(TargetHint.OVER, TargetHint.of(summary(42.5)))
        assertEquals(TargetHint.UNDER, TargetHint.of(summary(37.5)))
        assertNull(TargetHint.of(summary(41.0)))
        assertNull("too few holds to tell", TargetHint.of(summary(44.0, n = 2)))
        assertNull(TargetHint.of(null))
    }

    @Test fun pullsCarryTheirAccuracyIntoTheReport() {
        fun pull(type: SetType, avg: Double, low: Double? = 39.0, high: Double? = 41.0, t: Long = 0) = ReportPull(
            gripId = 1, gripName = "g", hand = Hand.LEFT, setType = type, setNumber = 1, timestamp = t, peakKg = avg + 1,
            avgKg = avg, durationSec = 11.9, targetLowKg = low, targetHighKg = high, trace = trace(avg), holdSec = 10.0,
        )
        val work = pull(SetType.WORK, 39.0, t = 1)
        assertEquals(97.5, work.accuracy!!.accuracyPct, 1e-9)
        // A max effort has no target to match.
        assertNull(pull(SetType.TEST, 45.0, low = null, high = null).accuracy)
        // The session's is its work's: the warm-up (on target) and the max effort stay out.
        val k = SessionAnalysis.kpis(listOf(pull(SetType.WARMUP, 40.0), work, pull(SetType.WORK, 40.0, t = 2)))
        assertEquals(2, k.accuracy!!.holds)
        assertEquals((97.5 + 100.0) / 2, k.value(Kpi.ACCURACY)!!, 1e-9)
        assertEquals(-0.5, k.accuracy!!.biasKg, 1e-9)
        val hand = SessionAnalysis.report(listOf(work)).grips.single().hands.single()
        assertEquals(97.5, hand.accuracy!!.accuracyPct, 1e-9)
    }

    @Test fun aTracesPointsSpreadOverThePullsDuration() {
        assertEquals(0.1, SessionAnalysis.traceStep(10.0, 101), 1e-9)
        // Fewer points than 10 a second (an irregular scale): each covers more time.
        assertEquals(0.125, SessionAnalysis.traceStep(10.0, 81), 1e-9)
        assertEquals(SessionAnalysis.TRACE_STEP_SEC, SessionAnalysis.traceStep(0.0, 5), 1e-9)
        assertEquals(SessionAnalysis.TRACE_STEP_SEC, SessionAnalysis.traceStep(5.0, 1), 1e-9)
    }
}
