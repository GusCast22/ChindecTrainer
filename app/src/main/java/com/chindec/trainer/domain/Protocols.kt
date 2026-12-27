package com.chindec.trainer.domain

/**
 * Parameters of the guided max strength test, shared by the max test presets and the
 * single-grip quick test. One hand at a time, best of 2 attempts per hand (Devise et al. 2022:
 * 6 s one-hand max pulls, best of two), ≥2 min between attempts with the same hand
 * (Gilmore et al. 2024 used 2 min between max attempts). The second hand pulls right after the
 * first (only the countdown between), then both rest.
 */
object MaxTestProtocol {
    const val ATTEMPTS = 2
    const val RAMP_SEC = 1.5
    const val HOLD_SEC = 5.0
    const val SWITCH_SEC = 0
    const val REST_SEC = 120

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

/**
 * Specific warm-up the runner puts in front of a session (on by default): progressive pulls per
 * hand on every grip the session uses, scaled to that grip's max ("% effort" without one), with
 * short rests and a longer pause before the session proper. It assumes 5–10 min of general
 * warm-up first. Two-finger grips get fewer, lighter pulls: two fingers carry the whole load.
 * Grips pulled hard on in the last [STAYS_WARM_MIN] min ([WarmGrips]) are left out: after the
 * standalone warm-up routine, or another session on the same grips, the fingers are warm.
 */
object WarmupProtocol {
    const val RAMP_SEC = 1.5
    const val HOLD_SEC = 5.0
    const val SWITCH_SEC = 0
    const val REST_SEC = 25
    /** Rest after the last warm-up pull, before the first pull of the session. */
    const val TRANSITION_SEC = 60
    val PROGRESSION = listOf(40.0, 60.0, 80.0)
    val PROGRESSION_TWO_FINGERS = listOf(50.0, 70.0)
    /** Sessions that never go above this (e.g. 40 % holds) work as their own warm-up. */
    const val LIGHT_SESSION_PCT = 50.0
    /** A pull at this % of max or more leaves its grip warm (the top warm-up pull: 80 %, 70 % on two fingers). */
    const val WARM_PCT = 70.0
    /** How long a grip stays warm after its last hard pull. */
    const val STAYS_WARM_MIN = 30

    /** Whether a finished pull of [rep] leaves its grip warm: a max effort or ≥ [WARM_PCT] of max. */
    fun warms(rep: PlannedRep): Boolean = rep.isMaxEffort || rep.pctHigh >= WARM_PCT

    /** Whether [specs] gets the warm-up by default: anything with max efforts or above light intensity. */
    fun recommended(specs: List<StepSpec>): Boolean =
        specs.none { it.setType == SetType.WARMUP } &&
            specs.any { it.setType == SetType.TEST || (it.progressionPct + it.targetPctHigh).max() > LIGHT_SESSION_PCT }

    /** Warm-up steps for the grips of [specs], in the order the session uses them. */
    fun steps(specs: List<StepSpec>, fingers: (Long) -> Int?): List<StepSpec> {
        val work = specs.filter { it.setType != SetType.WARMUP }
        return work.map { it.gripId }.distinct().map { gripId ->
            val forGrip = work.filter { it.gripId == gripId }
            val first = forGrip.first()
            val prog = if ((fingers(gripId) ?: 4) <= 2) PROGRESSION_TWO_FINGERS else PROGRESSION
            StepSpec(
                gripId = gripId,
                gripName = first.gripName,
                setType = SetType.WARMUP,
                sets = prog.size,
                targetPctLow = prog.first(),
                targetPctHigh = prog.last(),
                progressionPct = prog,
                manualMaxKg = first.manualMaxKg,
                rampSec = RAMP_SEC,
                holdSec = HOLD_SEC,
                restSec = REST_SEC,
                switchSec = SWITCH_SEC,
                handSequence = handsFor(forGrip),
            )
        }
    }

    /** Lengthens the rest after the last warm-up pull when the session continues after it. */
    fun withTransition(reps: List<PlannedRep>): List<PlannedRep> {
        val i = reps.indexOfLast { it.setType == SetType.WARMUP }
        if (i < 0 || i == reps.lastIndex) return reps
        return reps.toMutableList().also { it[i] = it[i].copy(restAfterSec = maxOf(it[i].restAfterSec, TRANSITION_SEC)) }
    }

    /** Warm up exactly the hands the session uses for a grip. */
    private fun handsFor(steps: List<StepSpec>): HandSequence {
        val seqs = steps.map { it.handSequence }.toSet()
        val left = seqs.any { it != HandSequence.RIGHT_ONLY }
        val right = seqs.any { it != HandSequence.LEFT_ONLY }
        return when {
            left && right -> seqs.firstOrNull {
                it == HandSequence.WEAKER_FIRST || it == HandSequence.LEFT_FIRST || it == HandSequence.RIGHT_FIRST
            } ?: HandSequence.WEAKER_FIRST
            left -> HandSequence.LEFT_ONLY
            else -> HandSequence.RIGHT_ONLY
        }
    }
}
