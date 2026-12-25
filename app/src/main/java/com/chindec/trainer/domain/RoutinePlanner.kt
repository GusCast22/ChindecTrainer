package com.chindec.trainer.domain

data class StepSpec(
    val gripId: Long,
    val gripName: String,
    val setType: SetType,
    val sets: Int,
    val targetPctLow: Double,
    val targetPctHigh: Double,
    /** Optional per-set progression, e.g. [40, 60, 80]. Overrides low/high when not empty. */
    val progressionPct: List<Double> = emptyList(),
    /** Manual max (kg) instead of the latest max test. */
    val manualMaxKg: Double? = null,
    val rampSec: Double,
    val holdSec: Double,
    /** Rest after a hand's set, before the next set. */
    val restSec: Int,
    /** Rest between the two hands' sets. */
    val switchSec: Int,
    val handSequence: HandSequence,
    /** Repetitions per set (intermittent / repeater protocols). */
    val repsPerSet: Int = 1,
    /** Rest between repetitions inside a set ("off" time). */
    val repRestSec: Int = 3,
)

data class PlannedRep(
    val index: Int,
    /** Index of the routine step this rep comes from. */
    val stepIndex: Int,
    val gripId: Long,
    val gripName: String,
    val setType: SetType,
    val setNumber: Int,
    val totalSets: Int,
    val repNumber: Int,
    val repsPerSet: Int,
    val hand: Hand,
    val pctLow: Double,
    val pctHigh: Double,
    /** The max this rep is scaled to (latest max test for this grip/hand, or manual). */
    val maxKg: Double?,
    val targetLowKg: Double?,
    val targetHighKg: Double?,
    val rampSec: Double,
    val holdSec: Double,
    val restAfterSec: Int,
) {
    val targetMidKg: Double? get() = if (targetLowKg != null && targetHighKg != null) (targetLowKg + targetHighKg) / 2 else null
    /** First repetition of a hand's set: preceded by a countdown. Later reps follow a short "off". */
    val firstInSet: Boolean get() = repNumber == 1
    val isMaxEffort: Boolean get() = setType == SetType.TEST
}

object RoutinePlanner {
    const val PROGRESSION_HALF_ZONE_PCT = 2.5

    /** Target zone (% of max) of set [set]: the step's progression (the last value repeats) or its fixed zone. */
    fun zonePct(step: StepSpec, set: Int): Pair<Double, Double> =
        if (step.progressionPct.isNotEmpty()) {
            val p = step.progressionPct[(set - 1).coerceIn(0, step.progressionPct.size - 1)]
            (p - PROGRESSION_HALF_ZONE_PCT) to (p + PROGRESSION_HALF_ZONE_PCT)
        } else {
            step.targetPctLow to step.targetPctHigh
        }

    fun parseProgression(text: String): List<Double> =
        text.split(',', ';', '/', ' ').mapNotNull { it.trim().replace("%", "").toDoubleOrNull() }.filter { it > 0 }

    fun weakerHand(gripId: Long, maxes: Map<Pair<Long, Hand>, Double>): Hand? {
        val l = maxes[gripId to Hand.LEFT] ?: return null
        val r = maxes[gripId to Hand.RIGHT] ?: return null
        return StrengthMath.asymmetry(l, r)?.weaker
    }

    fun handOrder(seq: HandSequence, gripId: Long, maxes: Map<Pair<Long, Hand>, Double>): List<Hand> = when (seq) {
        HandSequence.LEFT_FIRST -> listOf(Hand.LEFT, Hand.RIGHT)
        HandSequence.RIGHT_FIRST -> listOf(Hand.RIGHT, Hand.LEFT)
        HandSequence.LEFT_ONLY -> listOf(Hand.LEFT)
        HandSequence.RIGHT_ONLY -> listOf(Hand.RIGHT)
        HandSequence.WEAKER_FIRST -> {
            val weak = weakerHand(gripId, maxes) ?: Hand.LEFT
            listOf(weak, weak.other())
        }
    }

    /**
     * Expands steps into individual reps. Targets are scaled to each hand's own max for that grip
     * (latest max test) so both hands train at the same relative intensity. Max-effort (TEST)
     * reps carry the previous max for reference but no target zone.
     */
    fun build(
        steps: List<StepSpec>,
        maxes: Map<Pair<Long, Hand>, Double>,
        loadFactor: Double = 1.0,
        extraWeakSet: Boolean = false,
    ): List<PlannedRep> {
        val reps = ArrayList<PlannedRep>()
        fun addSet(stepIndex: Int, step: StepSpec, setType: SetType, setNumber: Int, totalSets: Int, hand: Hand, low: Double, high: Double, restAfterSet: Int) {
            val max = step.manualMaxKg ?: maxes[step.gripId to hand]
            val maxEffort = setType == SetType.TEST
            val reps0 = step.repsPerSet.coerceAtLeast(1)
            for (r in 1..reps0) {
                reps.add(
                    PlannedRep(
                        index = reps.size,
                        stepIndex = stepIndex,
                        gripId = step.gripId,
                        gripName = step.gripName,
                        setType = setType,
                        setNumber = setNumber,
                        totalSets = totalSets,
                        repNumber = r,
                        repsPerSet = reps0,
                        hand = hand,
                        pctLow = if (maxEffort) 100.0 else low,
                        pctHigh = if (maxEffort) 100.0 else high,
                        maxKg = max,
                        targetLowKg = if (maxEffort) null else max?.let { StrengthMath.targetKg(it, low, loadFactor) },
                        targetHighKg = if (maxEffort) null else max?.let { StrengthMath.targetKg(it, high, loadFactor) },
                        rampSec = step.rampSec,
                        holdSec = step.holdSec,
                        restAfterSec = if (r < reps0) step.repRestSec else restAfterSet,
                    ),
                )
            }
        }
        steps.forEachIndexed { stepIndex, step ->
            val hands = handOrder(step.handSequence, step.gripId, maxes)
            val sets = step.sets.coerceAtLeast(1)
            for (set in 1..sets) {
                val (low, high) = zonePct(step, set)
                hands.forEachIndexed { i, hand ->
                    val rest = if (i < hands.lastIndex) step.switchSec else step.restSec
                    addSet(stepIndex, step, step.setType, set, sets, hand, low, high, rest)
                }
            }
            if (extraWeakSet && step.setType == SetType.WORK && step.manualMaxKg == null) {
                val l = maxes[step.gripId to Hand.LEFT]
                val r = maxes[step.gripId to Hand.RIGHT]
                val asym = if (l != null && r != null) StrengthMath.asymmetry(l, r) else null
                if (asym != null && asym.flagged && asym.weaker != null) {
                    // Same zone as the step's last set (a progression keeps its top value).
                    val (low, high) = zonePct(step, sets + 1)
                    addSet(stepIndex, step, SetType.EXTRA, sets + 1, sets + 1, asym.weaker, low, high, step.restSec)
                }
            }
        }
        if (reps.isNotEmpty()) reps[reps.lastIndex] = reps.last().copy(restAfterSec = 0)
        return reps
    }

    /** Estimated wall-clock duration: countdown before each set + ramp + hold + rests. */
    fun estimateDurationSec(reps: List<PlannedRep>, countdownSec: Int): Int =
        reps.sumOf { r -> (if (r.firstInSet) countdownSec else 0) + r.rampSec + r.holdSec + r.restAfterSec }.toInt()
}
