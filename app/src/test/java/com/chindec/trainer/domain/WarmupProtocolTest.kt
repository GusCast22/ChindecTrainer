package com.chindec.trainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WarmupProtocolTest {
    private fun spec(
        grip: Long,
        seq: HandSequence = HandSequence.WEAKER_FIRST,
        type: SetType = SetType.WORK,
        high: Double = 85.0,
        manualMax: Double? = null,
    ) = StepSpec(
        gripId = grip, gripName = "g$grip", setType = type, sets = 3, targetPctLow = 80.0, targetPctHigh = high,
        manualMaxKg = manualMax, rampSec = 1.5, holdSec = 7.0, restSec = 75, switchSec = 45, handSequence = seq,
    )

    @Test fun oneStepPerGripInSessionOrder() {
        val w = WarmupProtocol.steps(listOf(spec(2), spec(1), spec(2))) { 4 }
        assertEquals(listOf(2L, 1L), w.map { it.gripId })
        assertTrue(w.all { it.setType == SetType.WARMUP && it.progressionPct == WarmupProtocol.PROGRESSION && it.sets == 3 })
        assertTrue(w.all { it.holdSec == WarmupProtocol.HOLD_SEC && it.restSec == WarmupProtocol.REST_SEC })
    }

    @Test fun twoFingerGripsGetFewerLighterPulls() {
        val w = WarmupProtocol.steps(listOf(spec(1), spec(2))) { if (it == 2L) 2 else 3 }
        assertEquals(WarmupProtocol.PROGRESSION, w[0].progressionPct)
        assertEquals(WarmupProtocol.PROGRESSION_TWO_FINGERS, w[1].progressionPct)
        assertEquals(2, w[1].sets)
    }

    @Test fun unknownGripsWarmUpLikeFourFingers() {
        assertEquals(WarmupProtocol.PROGRESSION, WarmupProtocol.steps(listOf(spec(9))) { null }.single().progressionPct)
    }

    @Test fun warmsUpOnlyTheHandsTheSessionUses() {
        fun seq(vararg s: StepSpec) = WarmupProtocol.steps(s.toList()) { 4 }.single().handSequence
        assertEquals(HandSequence.LEFT_ONLY, seq(spec(1, HandSequence.LEFT_ONLY)))
        assertEquals(HandSequence.RIGHT_ONLY, seq(spec(1, HandSequence.RIGHT_ONLY)))
        assertEquals(HandSequence.WEAKER_FIRST, seq(spec(1, HandSequence.LEFT_ONLY), spec(1, HandSequence.RIGHT_ONLY)))
        assertEquals(HandSequence.LEFT_FIRST, seq(spec(1, HandSequence.LEFT_FIRST, SetType.TEST, 100.0)))
    }

    @Test fun keepsTheManualMax() {
        assertEquals(50.0, WarmupProtocol.steps(listOf(spec(1, manualMax = 50.0))) { 4 }.single().manualMaxKg!!, 1e-9)
    }

    @Test fun recommendedUnlessLightOrAlreadyWarmedUp() {
        assertTrue(WarmupProtocol.recommended(listOf(spec(1))))
        assertTrue(WarmupProtocol.recommended(listOf(spec(1, type = SetType.TEST, high = 100.0))))
        assertFalse(WarmupProtocol.recommended(listOf(spec(1, high = 45.0))))
        assertFalse(WarmupProtocol.recommended(listOf(spec(1, type = SetType.WARMUP), spec(1))))
        assertFalse(WarmupProtocol.recommended(emptyList()))
    }

    @Test fun transitionRestOnlyBeforeTheSession() {
        val specs = WarmupProtocol.steps(listOf(spec(1))) { 4 } + spec(1)
        val reps = WarmupProtocol.withTransition(RoutinePlanner.build(specs, emptyMap()))
        val lastWarm = reps.indexOfLast { it.setType == SetType.WARMUP }
        assertEquals(5, lastWarm)
        assertEquals(WarmupProtocol.TRANSITION_SEC, reps[lastWarm].restAfterSec)
        assertTrue(reps.take(lastWarm).all { it.restAfterSec < WarmupProtocol.TRANSITION_SEC })
        assertEquals(SetType.WORK, reps[lastWarm + 1].setType)
        assertTrue(reps[lastWarm + 1].firstInSet)

        val onlyWarm = RoutinePlanner.build(WarmupProtocol.steps(listOf(spec(1))) { 4 }, emptyMap())
        assertEquals(onlyWarm, WarmupProtocol.withTransition(onlyWarm))
        assertEquals(emptyList<PlannedRep>(), WarmupProtocol.withTransition(emptyList()))
    }
}
