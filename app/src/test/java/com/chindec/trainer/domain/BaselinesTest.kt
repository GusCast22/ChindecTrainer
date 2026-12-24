package com.chindec.trainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BaselinesTest {
    private val hc = 1L
    private val oh = 2L

    @Test fun latestTestPerGripAndHandWithAllTimeBest() {
        val pulls = listOf(
            // Session 1 (older): both hands on half crimp, two attempts each.
            TestPull(1, hc, Hand.LEFT, 43.0, 1_000),
            TestPull(1, hc, Hand.LEFT, 44.0, 1_100),
            TestPull(1, hc, Hand.RIGHT, 45.0, 1_200),
            TestPull(1, oh, Hand.LEFT, 38.0, 1_300),
            // Session 2 (newer): left hand half crimp only, weaker day.
            TestPull(2, hc, Hand.LEFT, 40.0, 5_000),
            TestPull(2, hc, Hand.LEFT, 41.0, 5_100),
        )
        val b = Baselines.compute(pulls)
        assertEquals(41.0, b.latest.getValue(hc to Hand.LEFT).kg, 1e-9) // follows the latest test
        assertEquals(5_100L, b.latest.getValue(hc to Hand.LEFT).testedAt)
        assertEquals(45.0, b.latest.getValue(hc to Hand.RIGHT).kg, 1e-9) // untouched by session 2
        assertEquals(38.0, b.latest.getValue(oh to Hand.LEFT).kg, 1e-9)
        assertEquals(44.0, b.best.getValue(hc to Hand.LEFT), 1e-9)
        assertTrue(b.hasBothHands(hc))
        assertFalse(b.hasBothHands(oh))
        assertEquals(41.0, b.maxes.getValue(hc to Hand.LEFT), 1e-9)
    }

    @Test fun emptyInput() {
        val b = Baselines.compute(emptyList())
        assertTrue(b.latest.isEmpty())
        assertTrue(b.best.isEmpty())
    }
}
