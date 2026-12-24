package com.chindec.trainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrengthMathTest {

    @Test fun percentBodyWeight() {
        assertEquals(50.0, StrengthMath.pctBodyWeight(35.0, 70.0)!!, 1e-9)
        assertEquals(100.0, StrengthMath.pctBodyWeight(70.0, 70.0)!!, 1e-9)
        assertNull(StrengthMath.pctBodyWeight(35.0, 0.0))
    }

    @Test fun asymmetryRelativeToStrongerHand() {
        val a = StrengthMath.asymmetry(leftKg = 45.0, rightKg = 50.0)!!
        assertEquals(10.0, a.pct, 1e-9)
        assertEquals(Hand.LEFT, a.weaker)
        assertFalse("exactly 10% is not flagged", a.flagged)
    }

    @Test fun asymmetryAboveTenPercentIsFlagged() {
        val a = StrengthMath.asymmetry(leftKg = 50.0, rightKg = 44.0)!!
        assertEquals(12.0, a.pct, 1e-9)
        assertEquals(Hand.RIGHT, a.weaker)
        assertTrue(a.flagged)
        assertTrue(a.recommendation.contains("right hand"))
    }

    @Test fun symmetricAndDegenerateCases() {
        val a = StrengthMath.asymmetry(40.0, 40.0)!!
        assertEquals(0.0, a.pct, 1e-9)
        assertNull(a.weaker)
        assertNull(StrengthMath.asymmetry(0.0, 0.0))
    }

    @Test fun targetKgWithLoadFactor() {
        assertEquals(40.0, StrengthMath.targetKg(50.0, 80.0), 1e-9)
        assertEquals(30.0, StrengthMath.targetKg(50.0, 80.0, 0.75), 1e-9)
    }

    @Test fun plannerProgressionWeakerFirstAndExtraSet() {
        val maxes = mapOf((1L to Hand.LEFT) to 40.0, (1L to Hand.RIGHT) to 50.0)
        val warm = StepSpec(1, "HC", SetType.WARMUP, 3, 40.0, 80.0, listOf(40.0, 60.0, 80.0), null, 1.5, 5.0, 45, 15, HandSequence.WEAKER_FIRST)
        val work = warm.copy(setType = SetType.WORK, sets = 2, progressionPct = emptyList(), targetPctLow = 80.0, targetPctHigh = 85.0, restSec = 120)
        val reps = RoutinePlanner.build(listOf(warm, work), maxes, extraWeakSet = true)
        // 3 warm-up sets × 2 hands + 2 work sets × 2 hands + 1 extra weak set
        assertEquals(11, reps.size)
        assertEquals(Hand.LEFT, reps[0].hand) // weaker first
        assertEquals(40.0 * 0.375, reps[0].targetLowKg!!, 1e-9) // (40 − 2.5)% of 40 kg
        assertEquals(15, reps[0].restAfterSec) // hand switch
        assertEquals(45, reps[1].restAfterSec) // rest between sets
        assertEquals(SetType.EXTRA, reps.last().setType)
        assertEquals(Hand.LEFT, reps.last().hand)
        assertEquals(0, reps.last().restAfterSec)
        assertEquals(listOf(40.0, 60.0, 80.0), RoutinePlanner.parseProgression("40, 60,80%"))
    }
}
