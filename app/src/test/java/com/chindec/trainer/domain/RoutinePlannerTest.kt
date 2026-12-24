package com.chindec.trainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutinePlannerTest {
    private val maxes = mapOf((1L to Hand.LEFT) to 40.0, (1L to Hand.RIGHT) to 50.0)

    private fun step(
        sets: Int = 2,
        reps: Int = 3,
        type: SetType = SetType.WORK,
        seq: HandSequence = HandSequence.LEFT_FIRST,
    ) = StepSpec(
        gripId = 1, gripName = "HC", setType = type, sets = sets, targetPctLow = 75.0, targetPctHigh = 85.0,
        rampSec = 1.0, holdSec = 9.0, restSec = 120, switchSec = 45, handSequence = seq, repsPerSet = reps, repRestSec = 6,
    )

    @Test fun repeatersExpandRepsWithOffSwitchAndRest() {
        val reps = RoutinePlanner.build(listOf(step()), maxes)
        assertEquals(12, reps.size)
        assertEquals(listOf(6, 6, 45, 6, 6, 120, 6, 6, 45, 6, 6, 0), reps.map { it.restAfterSec })
        assertEquals(listOf(true, false, false, true, false, false), reps.take(6).map { it.firstInSet })
        assertEquals(listOf(Hand.LEFT, Hand.LEFT, Hand.LEFT, Hand.RIGHT, Hand.RIGHT, Hand.RIGHT), reps.take(6).map { it.hand })
        // Each hand is scaled to its own max.
        assertEquals(30.0, reps[0].targetLowKg!!, 1e-9)
        assertEquals(37.5, reps[3].targetLowKg!!, 1e-9)
        assertEquals(40.0, reps[3].targetMidKg!!, 1e-9)
        assertTrue(reps.all { it.stepIndex == 0 })
    }

    @Test fun durationCountsCountdownOnlyBeforeEachSet() {
        val reps = RoutinePlanner.build(listOf(step(sets = 1, reps = 2)), maxes)
        // 2 hand-sets × 5 s countdown + 4 reps × 10 s + rests (6 + 45 + 6 + 0)
        assertEquals(10 + 40 + 57, RoutinePlanner.estimateDurationSec(reps, 5))
    }

    @Test fun maxEffortRepsCarryPreviousMaxButNoZone() {
        val reps = RoutinePlanner.build(listOf(MaxTestProtocol.step(1, "HC")), maxes)
        assertEquals(MaxTestProtocol.ATTEMPTS * 2, reps.size)
        assertTrue(reps.all { it.isMaxEffort && it.targetLowKg == null && it.targetHighKg == null })
        assertEquals(listOf(Hand.LEFT, Hand.RIGHT, Hand.LEFT, Hand.RIGHT), reps.map { it.hand })
        assertEquals(40.0, reps[0].maxKg!!, 1e-9)
        assertEquals(MaxTestProtocol.SWITCH_SEC, reps[0].restAfterSec)
        assertEquals(MaxTestProtocol.REST_SEC, reps[1].restAfterSec)
    }

    @Test fun missingMaxLeavesTargetsEmpty() {
        val reps = RoutinePlanner.build(listOf(step(sets = 1, reps = 1)), emptyMap())
        assertNull(reps[0].maxKg)
        assertNull(reps[0].targetLowKg)
        assertEquals(Hand.LEFT, reps[0].hand)
    }
}
