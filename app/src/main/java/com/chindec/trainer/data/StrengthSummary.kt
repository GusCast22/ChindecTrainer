package com.chindec.trainer.data

import com.chindec.trainer.domain.AsymmetryResult
import com.chindec.trainer.domain.BaselineSet
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.StrengthMath

data class HandStrength(
    /** Current max (latest test), kg. */
    val kg: Double?,
    val pctBw: Double?,
    val testedAt: Long?,
    /** All-time best, kg. */
    val bestKg: Double?,
)

data class StrengthRow(
    val grip: GripEntity,
    val left: HandStrength,
    val right: HandStrength,
    val asymmetry: AsymmetryResult?,
) {
    fun hand(h: Hand): HandStrength = if (h == Hand.LEFT) left else right
    val tested: Boolean get() = left.kg != null && right.kg != null
    val lastTestedAt: Long? get() = listOfNotNull(left.testedAt, right.testedAt).maxOrNull()
}

object StrengthSummary {
    fun rows(grips: List<GripEntity>, baselines: BaselineSet, bodyWeightKg: Double): List<StrengthRow> =
        grips.map { g ->
            fun hand(h: Hand): HandStrength {
                val b = baselines.latest[g.id to h]
                return HandStrength(
                    kg = b?.kg,
                    pctBw = b?.let { StrengthMath.pctBodyWeight(it.kg, bodyWeightKg) },
                    testedAt = b?.testedAt,
                    bestKg = baselines.best[g.id to h],
                )
            }
            val l = hand(Hand.LEFT)
            val r = hand(Hand.RIGHT)
            val asym = if (l.kg != null && r.kg != null) StrengthMath.asymmetry(l.kg, r.kg) else null
            StrengthRow(g, l, r, asym)
        }
}
