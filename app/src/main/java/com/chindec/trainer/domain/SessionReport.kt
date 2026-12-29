package com.chindec.trainer.domain

import kotlin.math.max

/** One pull as the session report reads it: a pull just done, or a saved one. */
data class ReportPull(
    val gripId: Long,
    val gripName: String,
    val hand: Hand,
    val setType: SetType,
    val setNumber: Int,
    /** Orders the pulls of a session (only the order matters). */
    val timestamp: Long,
    val peakKg: Double,
    val avgKg: Double,
    val durationSec: Double,
    val targetLowKg: Double? = null,
    val targetHighKg: Double? = null,
    /** The max the pull was scaled to; for a max-effort pull, the max it tried to beat. */
    val maxKg: Double? = null,
    val timeInZonePct: Double? = null,
    /** Force about every [traceStepSec] from the start of the pull (ramp included); empty when not needed. */
    val trace: List<Double> = emptyList(),
    val traceStepSec: Double = SessionAnalysis.TRACE_STEP_SEC,
    /** Impulse: force × time over the whole pull, kg·s (kept when the trace itself is dropped). */
    val loadKgS: Double = SessionAnalysis.impulse(trace, traceStepSec, avgKg, durationSec),
    /** The planned hold, s: where the trace's hold starts (it ends with the trace). */
    val holdSec: Double? = null,
    /** How closely the hold matched the target (kept when the trace is dropped). */
    val accuracy: HoldAccuracy? = HoldAccuracy.of(
        trace,
        traceStepSec,
        holdSec,
        if (targetLowKg != null && targetHighKg != null) (targetLowKg + targetHighKg) / 2 else null,
        avgKg,
    ),
) {
    val isMaxEffort: Boolean get() = setType == SetType.TEST
    val targetMidKg: Double? get() = if (targetLowKg != null && targetHighKg != null) (targetLowKg + targetHighKg) / 2 else null

    /** Seconds the trace covers. */
    val traceSec: Double get() = if (trace.size > 1) (trace.size - 1) * traceStepSec else durationSec
}

/** The headline numbers of a session, warm-up left out. */
data class SessionKpis(
    val pulls: Int,
    val tutSec: Double,
    val loadKgS: Double,
    /** Mean time in the target zone, over the pulls that had one. */
    val inZonePct: Double?,
    /** Mean hold force as a % of the max each pull was scaled to. */
    val intensityPct: Double?,
    /** Mean hold force of the work; for a max test, the mean best pull per grip and hand. */
    val forceKg: Double?,
    /** How closely the work's holds matched their targets, on average. */
    val accuracy: AccuracySummary? = null,
) {
    fun value(k: Kpi): Double? = when (k) {
        Kpi.FORCE -> forceKg
        Kpi.ACCURACY -> accuracy?.accuracyPct
        Kpi.LOAD -> loadKgS
        Kpi.IN_ZONE -> inZonePct
        Kpi.TUT -> tutSec
    }
}

/** What the report and the history charts can follow from session to session. */
enum class Kpi { FORCE, ACCURACY, IN_ZONE, TUT, LOAD }

/** One hand on one grip. */
data class HandReport(
    val hand: Hand,
    /** In the order they were pulled. */
    val pulls: List<ReportPull>,
    /** Mean hold force. */
    val avgKg: Double,
    /** Strongest moment (peak). */
    val bestKg: Double,
    val inZonePct: Double?,
    /** The last set against the first, % (negative: it dropped). Null with a single set. */
    val changePct: Double?,
    /** Target zone, when every pull shared it. */
    val zoneLowKg: Double?,
    val zoneHighKg: Double?,
    /** For a max test: the max it tried to beat. */
    val previousMaxKg: Double?,
    /** How closely the holds matched their targets, on average. */
    val accuracy: AccuracySummary? = null,
)

data class GripReport(
    val gripId: Long,
    val gripName: String,
    /** A max test (all-out pulls, no target zone). */
    val maxEffort: Boolean,
    val hands: List<HandReport>,
) {
    /** Longest trace, s: the x-scale both hands share. */
    val longestSec: Double get() = hands.flatMap { it.pulls }.maxOfOrNull { it.traceSec } ?: 0.0

    /** Highest force or zone edge, kg: the y-scale both hands share. */
    val topKg: Double
        get() = hands.flatMap { h -> h.pulls.flatMap { it.trace } + h.pulls.map { it.peakKg } + listOfNotNull(h.zoneHighKg) }
            .maxOrNull() ?: 0.0
}

data class SessionReport(val kpis: SessionKpis, val grips: List<GripReport>, val maxTest: Boolean)

/** An earlier session, for comparisons. */
data class PastSession(val sessionId: Long, val routineId: Long?, val startedAt: Long, val pulls: List<ReportPull>)

/** This session against the earlier ones of the same routine (for a max test: of the same grips). */
data class SessionHistory(
    /** How many earlier sessions compare. */
    val earlier: Int,
    val firstAt: Long,
    /** The latest of them: when, and its numbers. */
    val lastAt: Long,
    val last: SessionKpis,
    /** Per KPI, up to [SessionAnalysis.TREND_SESSIONS] earlier values then this session's, oldest first. */
    val trend: Map<Kpi, List<Double>>,
    /** Per grip and hand, the latest earlier value: mean hold force, or the best pull of a max test. */
    val lastByHand: Map<Pair<Long, Hand>, Double>,
) {
    fun delta(k: Kpi, now: SessionKpis): Double? {
        val a = now.value(k) ?: return null
        val b = last.value(k) ?: return null
        return a - b
    }
}

/** One point of a routine's history: a saved session and its numbers. */
data class RoutinePoint(val sessionId: Long, val startedAt: Long, val kpis: SessionKpis)

object SessionAnalysis {
    /** What a saved pull keeps of its force: a point about every 0.1 s. */
    const val TRACE_STEP_SEC = 0.1

    /** Earlier sessions a trend shows besides this one. */
    const val TREND_SESSIONS = 11

    /** Two zone edges closer than this (kg) are the same zone. */
    private const val SAME_ZONE_KG = 0.25

    /** Seconds between two points of a trace of [points] that took [durationSec]: about [TRACE_STEP_SEC]. */
    fun traceStep(durationSec: Double, points: Int): Double =
        if (points > 1 && durationSec > 0) durationSec / (points - 1) else TRACE_STEP_SEC

    /** Force × time over a trace (trapezoids, negatives as 0); without one, hold force × duration. */
    fun impulse(trace: List<Double>, stepSec: Double, avgKg: Double, durationSec: Double): Double {
        if (trace.size < 2) return avgKg * durationSec
        var sum = 0.0
        for (i in 1 until trace.size) sum += (max(0.0, trace[i - 1]) + max(0.0, trace[i])) / 2 * stepSec
        return sum
    }

    /** What a report is about: the warm-up is left out, unless it is all there was. */
    fun main(pulls: List<ReportPull>): List<ReportPull> = pulls.filter { it.setType != SetType.WARMUP }.ifEmpty { pulls }

    /** Only all-out pulls (besides the warm-up). */
    fun isMaxTest(pulls: List<ReportPull>): Boolean {
        val m = main(pulls)
        return m.isNotEmpty() && m.all { it.isMaxEffort }
    }

    fun kpis(pulls: List<ReportPull>): SessionKpis {
        val m = main(pulls)
        val work = m.filter { !it.isMaxEffort }
        val force = if (work.isEmpty()) {
            m.groupBy { it.gripId to it.hand }.values.map { list -> list.maxOf { it.peakKg } }.averageOrNull()
        } else {
            work.map { it.avgKg }.averageOrNull()
        }
        return SessionKpis(
            pulls = m.size,
            tutSec = m.sumOf { it.durationSec },
            loadKgS = m.sumOf { it.loadKgS },
            inZonePct = m.mapNotNull { it.timeInZonePct }.averageOrNull(),
            intensityPct = work.mapNotNull { p -> p.maxKg?.takeIf { it > 0 }?.let { p.avgKg / it * 100 } }.averageOrNull(),
            forceKg = force,
            accuracy = AccuracySummary.of(work.mapNotNull { it.accuracy }),
        )
    }

    /** The numbers, then every grip (in the order it was pulled) with each hand's pulls. */
    fun report(pulls: List<ReportPull>): SessionReport {
        val m = main(pulls).sortedBy { it.timestamp }
        val grips = m.groupBy { it.gripId }.map { (gid, list) ->
            val hands = Hand.entries.mapNotNull { h -> list.filter { it.hand == h }.takeIf { it.isNotEmpty() }?.let { hand(h, it) } }
            GripReport(gid, list.first().gripName, list.all { it.isMaxEffort }, hands)
        }
        return SessionReport(kpis(pulls), grips, isMaxTest(pulls))
    }

    private fun hand(h: Hand, pulls: List<ReportPull>): HandReport {
        val lows = pulls.mapNotNull { it.targetLowKg }
        val highs = pulls.mapNotNull { it.targetHighKg }
        val shared = lows.size == pulls.size && highs.size == pulls.size &&
            lows.max() - lows.min() < SAME_ZONE_KG && highs.max() - highs.min() < SAME_ZONE_KG
        return HandReport(
            hand = h,
            pulls = pulls,
            avgKg = pulls.map { it.avgKg }.average(),
            bestKg = pulls.maxOf { it.peakKg },
            inZonePct = pulls.mapNotNull { it.timeInZonePct }.averageOrNull(),
            changePct = changePct(pulls),
            zoneLowKg = if (shared) lows.average() else null,
            zoneHighKg = if (shared) highs.average() else null,
            previousMaxKg = pulls.firstOrNull { it.isMaxEffort }?.maxKg,
            accuracy = AccuracySummary.of(pulls.mapNotNull { it.accuracy }),
        )
    }

    /**
     * The last set against the first, in % (negative: it dropped). Each set's hold force is taken
     * against its target when it had one, so a planned progression is not a change; all-out pulls
     * compare their peaks. Null with a single set.
     */
    fun changePct(pulls: List<ReportPull>): Double? {
        val sets = pulls.groupBy { it.setNumber }.toSortedMap()
        if (sets.size < 2) return null
        fun level(set: List<ReportPull>): Double? = set.map { p ->
            val target = p.targetMidKg
            when {
                p.isMaxEffort -> p.peakKg
                target != null && target > 0 -> p.avgKg / target
                else -> p.avgKg
            }
        }.averageOrNull()
        val first = level(sets.getValue(sets.firstKey())) ?: return null
        val last = level(sets.getValue(sets.lastKey())) ?: return null
        if (first <= 0) return null
        return (last - first) / first * 100
    }

    /**
     * This session ([current], started at [startedAt]) against [others]: the earlier sessions of
     * routine [routineId], or for a max test, the earlier all-out pulls on the same grips.
     * Null when there is nothing earlier to compare with.
     */
    fun history(current: List<ReportPull>, routineId: Long?, startedAt: Long, others: List<PastSession>): SessionHistory? {
        val maxTest = isMaxTest(current)
        val grips = main(current).mapTo(HashSet()) { it.gripId }
        val earlier = others.filter { it.startedAt < startedAt }.mapNotNull { s ->
            val pulls = when {
                maxTest -> s.pulls.filter { it.isMaxEffort && it.gripId in grips }
                routineId != null && s.routineId == routineId && !isMaxTest(s.pulls) -> main(s.pulls)
                else -> emptyList()
            }
            if (pulls.isEmpty()) null else s.copy(pulls = pulls)
        }.sortedBy { it.startedAt }
        if (earlier.isEmpty()) return null
        val past = earlier.map { kpis(it.pulls) }
        val now = kpis(current)
        val trend = Kpi.entries.associateWith { k ->
            val v = now.value(k)
            if (v == null) emptyList() else past.takeLast(TREND_SESSIONS).mapNotNull { it.value(k) } + v
        }
        val lastByHand = HashMap<Pair<Long, Hand>, Double>()
        for (s in earlier) {
            // Oldest first: a later session overwrites what an earlier one left.
            for ((key, list) in s.pulls.groupBy { it.gripId to it.hand }) {
                lastByHand[key] = if (maxTest) list.maxOf { it.peakKg } else list.map { it.avgKg }.average()
            }
        }
        return SessionHistory(
            earlier = earlier.size,
            firstAt = earlier.first().startedAt,
            lastAt = earlier.last().startedAt,
            last = past.last(),
            trend = trend,
            lastByHand = lastByHand,
        )
    }

    /** Routines with saved training (max tests aside), the most recently done first. */
    fun routinesDone(sessions: List<PastSession>): List<Long> =
        sessions.filter { it.routineId != null && it.pulls.isNotEmpty() && !isMaxTest(it.pulls) }
            .sortedByDescending { it.startedAt }
            .mapNotNull { it.routineId }
            .distinct()

    /** Every saved training session of routine [routineId], oldest first. */
    fun routineHistory(routineId: Long, sessions: List<PastSession>): List<RoutinePoint> =
        sessions.filter { it.routineId == routineId && it.pulls.isNotEmpty() && !isMaxTest(it.pulls) }
            .sortedBy { it.startedAt }
            .map { RoutinePoint(it.sessionId, it.startedAt, kpis(it.pulls)) }

    private fun List<Double>.averageOrNull(): Double? = if (isEmpty()) null else average()
}
