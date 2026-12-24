package com.chindec.trainer.domain

import kotlin.math.abs

data class AsymmetryResult(
    val leftKg: Double,
    val rightKg: Double,
    /** |L − R| relative to the stronger hand, in %. */
    val pct: Double,
    val weaker: Hand?,
    val flagged: Boolean,
) {
    val recommendation: String
        get() = if (flagged && weaker != null) {
            "Asymmetry ${"%.0f".format(java.util.Locale.US, pct)}% > ${StrengthMath.ASYMMETRY_THRESHOLD_PCT.toInt()}%: " +
                "start every set with your ${weaker.label.lowercase()} hand and match reps/load on the other side " +
                "(optionally add 1 gentle extra set on the ${weaker.label.lowercase()} hand)."
        } else {
            "Balanced (≤ ${StrengthMath.ASYMMETRY_THRESHOLD_PCT.toInt()}% difference)."
        }
}

object StrengthMath {
    const val ASYMMETRY_THRESHOLD_PCT = 10.0

    fun pctBodyWeight(kg: Double, bodyWeightKg: Double): Double? =
        if (bodyWeightKg > 0.0) kg / bodyWeightKg * 100.0 else null

    fun asymmetryPct(leftKg: Double, rightKg: Double): Double? {
        val stronger = maxOf(leftKg, rightKg)
        if (stronger <= 0.0) return null
        return abs(leftKg - rightKg) / stronger * 100.0
    }

    fun asymmetry(leftKg: Double, rightKg: Double): AsymmetryResult? {
        val pct = asymmetryPct(leftKg, rightKg) ?: return null
        val weaker = when {
            leftKg < rightKg -> Hand.LEFT
            rightKg < leftKg -> Hand.RIGHT
            else -> null
        }
        return AsymmetryResult(leftKg, rightKg, pct, weaker, pct > ASYMMETRY_THRESHOLD_PCT)
    }

    fun targetKg(maxKg: Double, pct: Double, loadFactor: Double = 1.0): Double = maxKg * pct / 100.0 * loadFactor
}
