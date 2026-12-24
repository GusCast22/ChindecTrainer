package com.chindec.trainer.domain

/**
 * Parameters of the guided max strength test, shared by the "Max strength test" preset and the
 * single-grip quick test. One hand at a time, best of 2 attempts per hand (Devise et al. 2022:
 * 6 s one-hand max pulls, best of two), ≥2 min between attempts with the same hand
 * (Gilmore et al. 2024 used 2 min between max attempts).
 */
object MaxTestProtocol {
    const val ATTEMPTS = 2
    const val RAMP_SEC = 1.5
    const val HOLD_SEC = 5.0
    const val SWITCH_SEC = 60
    const val REST_SEC = 60

    fun step(gripId: Long, gripName: String): StepSpec = StepSpec(
        gripId = gripId,
        gripName = gripName,
        setType = SetType.TEST,
        sets = ATTEMPTS,
        targetPctLow = 100.0,
        targetPctHigh = 100.0,
        rampSec = RAMP_SEC,
        holdSec = HOLD_SEC,
        restSec = REST_SEC,
        switchSec = SWITCH_SEC,
        handSequence = HandSequence.LEFT_FIRST,
    )
}
