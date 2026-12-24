package com.chindec.trainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForceAnalysisTest {

    /** 10 Hz: 0 kg for 0.5 s, linear 2 s ramp to 50 kg, 5 s hold at 50 with a 60 kg blip, release. */
    private fun pull(): List<ForceSample> {
        val out = ArrayList<ForceSample>()
        var t = 0L
        repeat(5) { out.add(ForceSample(t, 0.0)); t += 100 }
        for (i in 1..20) { out.add(ForceSample(t, 50.0 * i / 20)); t += 100 }
        for (i in 0 until 50) { out.add(ForceSample(t, if (i == 10) 60.0 else 50.0)); t += 100 }
        repeat(5) { out.add(ForceSample(t, 0.0)); t += 100 }
        return out
    }

    @Test fun peakIsMaxOverPull() {
        val m = ForceAnalysis.analyze(pull(), AnalysisParams(startThresholdKg = 2.0, rampIgnoreSec = 2.0, tailIgnoreSec = 0.0))
        assertNotNull(m)
        assertEquals(60.0, m!!.peakKg, 1e-9)
    }

    @Test fun sustainedAverageExcludesRamp() {
        val samples = pull()
        // Pull starts at the first sample ≥ 2 kg (t = 500 ms, 2.5 kg); ignoring 2 s leaves only the hold.
        val m = ForceAnalysis.analyze(samples, AnalysisParams(startThresholdKg = 2.0, rampIgnoreSec = 2.0, tailIgnoreSec = 0.0))!!
        assertEquals(500L, m.pullStartMs)
        assertEquals(2500L, m.windowStartMs)
        val expected = samples.filter { it.tMs in 2500L..m.windowEndMs }.map { it.kg }.average()
        assertEquals(expected, m.avgKg, 1e-9)
        // Hold average is ~50.2 (one 60 kg blip among 50 samples); including the ramp would be far lower.
        assertEquals(50.2, m.avgKg, 1e-9)
        val withRamp = ForceAnalysis.analyze(samples, AnalysisParams(startThresholdKg = 2.0, rampIgnoreSec = 0.0, tailIgnoreSec = 0.0))!!
        assertTrue(withRamp.avgKg < m.avgKg - 3)
    }

    @Test fun holdWindowLimitsAverage() {
        val m = ForceAnalysis.analyze(pull(), AnalysisParams(startThresholdKg = 2.0, rampIgnoreSec = 2.0, holdWindowSec = 0.5, tailIgnoreSec = 0.0))!!
        assertEquals(m.windowStartMs + 500, m.windowEndMs)
        assertEquals(50.0, m.avgKg, 1e-9)
    }

    @Test fun shortPullFallsBackToWholePull() {
        val s = listOf(ForceSample(0, 5.0), ForceSample(100, 10.0), ForceSample(200, 5.0))
        val m = ForceAnalysis.analyze(s, AnalysisParams(rampIgnoreSec = 1.5))!!
        assertEquals(10.0, m.peakKg, 1e-9)
        assertEquals(20.0 / 3, m.avgKg, 1e-9)
    }

    @Test fun noPullReturnsNull() {
        assertNull(ForceAnalysis.analyze(listOf(ForceSample(0, 0.5), ForceSample(100, 1.0)), AnalysisParams(startThresholdKg = 2.0)))
        assertNull(ForceAnalysis.analyze(emptyList()))
    }

    @Test fun guidedWindowAndTimeInZone() {
        val s = (0 until 10).map { ForceSample(it * 100L, if (it < 5) 40.0 else 50.0) }
        val m = ForceAnalysis.analyzeWindow(s, 500, 900)!!
        assertEquals(50.0, m.peakKg, 1e-9)
        assertEquals(50.0, m.avgKg, 1e-9)
        assertEquals(50.0, ForceAnalysis.timeInZonePct(s, 0, 900, 45.0, 55.0)!!, 1e-9)
    }
}
