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
    /** Manual max (kg) instead of the latest baseline test. */
    val manualMaxKg: Double? = null,
    val rampSec: Double,
    val holdSec: Double,
    val restSec: Int,
    val switchSec: Int,
    val handSequence: HandSequence,
)

data class PlannedRep(
    val index: Int,
    val gripId: Long,
    val gripName: String,
    val setType: SetType,
    val setNumber: Int,
    val totalSets: Int,
    val hand: Hand,
    val pctLow: Double,
    val pctHigh: Double,
    val maxKg: Double?,
    val targetLowKg: Double?,
    val targetHighKg: Double?,
    val rampSec: Double,
    val holdSec: Double,
    val restAfterSec: Int,
) {
    val targetMidKg: Double? get() = if (targetLowKg != null && targetHighKg != null) (targetLowKg + targetHighKg) / 2 else null
}

object RoutinePlanner {
    const val PROGRESSION_HALF_ZONE_PCT = 2.5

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

    fun build(
        steps: List<StepSpec>,
        maxes: Map<Pair<Long, Hand>, Double>,
        loadFactor: Double = 1.0,
        extraWeakSet: Boolean = false,
    ): List<PlannedRep> {
        val reps = ArrayList<PlannedRep>()
        fun add(step: StepSpec, setType: SetType, setNumber: Int, totalSets: Int, hand: Hand, low: Double, high: Double, rest: Int) {
            val max = step.manualMaxKg ?: maxes[step.gripId to hand]
            reps.add(
                PlannedRep(
                    index = reps.size,
                    gripId = step.gripId,
                    gripName = step.gripName,
                    setType = setType,
                    setNumber = setNumber,
                    totalSets = totalSets,
                    hand = hand,
                    pctLow = low,
                    pctHigh = high,
                    maxKg = max,
                    targetLowKg = max?.let { StrengthMath.targetKg(it, low, loadFactor) },
                    targetHighKg = max?.let { StrengthMath.targetKg(it, high, loadFactor) },
                    rampSec = step.rampSec,
                    holdSec = step.holdSec,
                    restAfterSec = rest,
                ),
            )
        }
        for (step in steps) {
            val hands = handOrder(step.handSequence, step.gripId, maxes)
            val sets = step.sets.coerceAtLeast(1)
            for (set in 1..sets) {
                val (low, high) = if (step.progressionPct.isNotEmpty()) {
                    val p = step.progressionPct[minOf(set - 1, step.progressionPct.size - 1)]
                    (p - PROGRESSION_HALF_ZONE_PCT) to (p + PROGRESSION_HALF_ZONE_PCT)
                } else {
                    step.targetPctLow to step.targetPctHigh
                }
                hands.forEachIndexed { i, hand ->
                    val rest = if (i < hands.lastIndex) step.switchSec else step.restSec
                    add(step, step.setType, set, sets, hand, low, high, rest)
                }
            }
            if (extraWeakSet && step.setType == SetType.WORK && step.manualMaxKg == null) {
                val l = maxes[step.gripId to Hand.LEFT]
                val r = maxes[step.gripId to Hand.RIGHT]
                val asym = if (l != null && r != null) StrengthMath.asymmetry(l, r) else null
                if (asym != null && asym.flagged && asym.weaker != null) {
                    add(step, SetType.EXTRA, sets + 1, sets + 1, asym.weaker, step.targetPctLow, step.targetPctHigh, step.restSec)
                }
            }
        }
        if (reps.isNotEmpty()) reps[reps.lastIndex] = reps.last().copy(restAfterSec = 0)
        return reps
    }
}
