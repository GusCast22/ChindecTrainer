package com.chindec.trainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PullDetectorTest {
    /** Feeds kg values at 10 Hz starting at [t0]; returns finished pulls. */
    private fun feed(d: PullDetector, values: List<Double>, t0: Long = 0L): List<List<ForceSample>> =
        values.mapIndexedNotNull { i, kg -> d.onSample(ForceSample(t0 + i * 100L, kg)) }

    @Test fun detectsAPullWithPreRollAndPeak() {
        val d = PullDetector(thresholdKg = 2.0)
        val values = List(10) { 0.2 } + listOf(5.0, 15.0, 25.0) + List(30) { 30.0 } + List(10) { 0.1 }
        val pulls = feed(d, values)
        assertEquals(1, pulls.size)
        val p = pulls.single()
        assertEquals(30.0, p.maxOf { it.kg }, 1e-9)
        assertTrue("pre-roll included", p.first().kg < 2.0)
        assertEquals(400L, p.first().tMs) // 500 ms of pre-roll before the 1 s start
        assertFalse(d.isPulling)
    }

    @Test fun shortBlipsAreIgnored() {
        val d = PullDetector(thresholdKg = 2.0)
        val pulls = feed(d, List(5) { 0.0 } + List(3) { 10.0 } + List(10) { 0.0 })
        assertTrue(pulls.isEmpty())
    }

    @Test fun briefDipsDoNotEndThePull() {
        val d = PullDetector(thresholdKg = 2.0)
        // 1 s pull, 200 ms dip below threshold, 1 s pull, then release.
        val pulls = feed(d, List(10) { 20.0 } + List(2) { 1.0 } + List(10) { 22.0 } + List(10) { 0.0 })
        assertEquals(1, pulls.size)
        assertEquals(22.0, pulls.single().maxOf { it.kg }, 1e-9)
    }

    @Test fun dataGapEndsThePull() {
        val d = PullDetector(thresholdKg = 2.0)
        assertTrue(feed(d, List(15) { 20.0 }).isEmpty())
        assertTrue(d.isPulling)
        val finished = d.onSample(ForceSample(15 * 100L + 5_000L, 0.0))
        assertNotNull(finished)
        assertFalse(d.isPulling)
    }

    @Test fun resetClearsState() {
        val d = PullDetector(thresholdKg = 2.0)
        feed(d, List(15) { 20.0 })
        d.reset()
        assertFalse(d.isPulling)
        assertNull(d.onSample(ForceSample(10_000L, 0.0)))
    }
}
