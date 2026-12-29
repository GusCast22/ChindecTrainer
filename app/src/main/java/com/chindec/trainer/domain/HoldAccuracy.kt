package com.chindec.trainer.domain

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * How closely a hold matched its target (the middle of the zone), over the hold itself, the ramp
 * up left out. The typical distance from the target (root mean square) splits into how far off
 * the average was (bias: over or under) and how much the force wandered around it (wobble):
 * error² = bias² + wobble², the constant and variable error of motor-learning studies.
 */
data class HoldAccuracy(
    val targetKg: Double,
    /** Hold force (the average the pull saved, so the bias matches the average shown with it). */
    val avgKg: Double,
    /** Standard deviation of the force over the hold. */
    val wobbleKg: Double,
) {
    /** Over (+) or under (−) the target, on average. */
    val biasKg: Double get() = avgKg - targetKg
    val biasPct: Double get() = biasKg / targetKg * 100

    /** Wobble against the target, %: lower is steadier. */
    val wobblePct: Double get() = wobbleKg / targetKg * 100

    /** Typical distance from the target, % of it. */
    val errorPct: Double get() = sqrt(biasKg * biasKg + wobbleKg * wobbleKg) / targetKg * 100

    /** 100 holds the target exactly all the way; 0 is a whole target away (or not pulling). */
    val accuracyPct: Double get() = (100 - errorPct).coerceIn(0.0, 100.0)

    /** Off by enough to mention: over or under, not "on target". */
    val off: Boolean get() = abs(biasPct) >= OFF_PCT

    companion object {
        /** Readings a hold needs for its wobble to mean anything. */
        private const val MIN_POINTS = 3

        /** Bias (%) worth a word: the average sat closer to the zone's edge than to its middle. */
        const val OFF_PCT = 2.0

        /**
         * At or above this the hold was on target: typically within 3 %, about the half-width of
         * a usual zone (80–85 % of max is ±3 % around its middle).
         */
        const val GOOD_PCT = 97.0

        /** Below this (typically twice the half-width off) it missed. */
        const val FAIR_PCT = 94.0

        /** Within 1 %: as close as hands and a scale get. */
        const val LASER_PCT = 99.0

        /** Wobble (% of target) up to which a hold is rock steady, and steady. */
        const val ROCK_STEADY_PCT = 1.5
        const val STEADY_PCT = 3.0

        /**
         * A guided pull's hold: the last [holdSec] of its [trace] (points [stepSec] apart, the
         * trace ends when the hold does). Null without a target, a planned hold or enough points.
         */
        fun of(trace: List<Double>, stepSec: Double, holdSec: Double?, targetKg: Double?, avgKg: Double): HoldAccuracy? {
            if (targetKg == null || targetKg <= 0 || holdSec == null || holdSec <= 0 || stepSec <= 0) return null
            val hold = trace.takeLast((holdSec / stepSec).roundToInt().coerceAtMost(trace.size))
            if (hold.size < MIN_POINTS) return null
            val mean = hold.average()
            val sd = sqrt(hold.sumOf { (it - mean) * (it - mean) } / hold.size)
            return HoldAccuracy(targetKg, avgKg, sd)
        }
    }
}

/** Several holds together (a hand's pulls, a session): their means. */
data class AccuracySummary(
    val holds: Int,
    val accuracyPct: Double,
    val biasKg: Double,
    val biasPct: Double,
    val wobbleKg: Double,
    val wobblePct: Double,
) {
    companion object {
        fun of(holds: List<HoldAccuracy>): AccuracySummary? {
            if (holds.isEmpty()) return null
            return AccuracySummary(
                holds = holds.size,
                accuracyPct = holds.map { it.accuracyPct }.average(),
                biasKg = holds.map { it.biasKg }.average(),
                biasPct = holds.map { it.biasPct }.average(),
                wobbleKg = holds.map { it.wobbleKg }.average(),
                wobblePct = holds.map { it.wobblePct }.average(),
            )
        }
    }
}

/** What a session's holds say about the max they were scaled to. */
enum class TargetHint {
    /** Clearly over target all session: the max has probably gone up. */
    OVER,

    /** Clearly under: a tired day, or a max set too high. */
    UNDER,
    ;

    companion object {
        /** Mean bias (% of target) that says something: past the edge of a usual zone, and then some. */
        const val BIAS_PCT = 5.0

        /** Holds it takes to say it. */
        const val MIN_HOLDS = 3

        fun of(a: AccuracySummary?): TargetHint? = when {
            a == null || a.holds < MIN_HOLDS -> null
            a.biasPct >= BIAS_PCT -> OVER
            a.biasPct <= -BIAS_PCT -> UNDER
            else -> null
        }
    }
}
