package com.chindec.trainer.data

import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.HoldAccuracy
import com.chindec.trainer.domain.PastSession
import com.chindec.trainer.domain.ReportPull
import com.chindec.trainer.domain.SessionAnalysis
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.enumOrNull

/** The force points of a saved trace ("kg;kg;…"). */
fun parseTrace(summary: String?): List<Double> =
    summary?.split(';')?.mapNotNull { it.trim().toDoubleOrNull() } ?: emptyList()

/**
 * A saved pull for the session report. Its zone and the max it was scaled to come back from the
 * target it saved: the middle of the zone, at [loadFactor] (its session's "today's load"). Without
 * [withTrace] only what the trace adds up to is kept (its load, the hold's accuracy): comparisons
 * need no curves, and they add up. A trace's points spread over the pull's duration, which also
 * holds for those an irregular scale left unevenly spaced.
 */
fun PullEntity.toReportPull(loadFactor: Double = 1.0, name: String = gripName, withTrace: Boolean = true): ReportPull {
    val low = targetPctLow
    val high = targetPctHigh
    val mid = targetKg
    var lowKg: Double? = null
    var highKg: Double? = null
    var maxKg: Double? = null
    if (mid != null && low != null && high != null && low + high > 0) {
        val midPct = (low + high) / 2
        lowKg = mid * low / midPct
        highKg = mid * high / midPct
        if (loadFactor > 0) maxKg = mid * 100 / (midPct * loadFactor)
    }
    val trace = parseTrace(traceSummary)
    val step = SessionAnalysis.traceStep(durationSec, trace.size)
    return ReportPull(
        gripId = gripId,
        gripName = name,
        hand = Hand.fromCode(hand),
        setType = enumOrNull<SetType>(setType) ?: SetType.WORK,
        setNumber = setIndex,
        timestamp = timestamp,
        peakKg = peakKg,
        avgKg = avgKg,
        durationSec = durationSec,
        targetLowKg = lowKg,
        targetHighKg = highKg,
        maxKg = maxKg,
        timeInZonePct = timeInZonePct,
        trace = if (withTrace) trace else emptyList(),
        traceStepSec = step,
        loadKgS = SessionAnalysis.impulse(trace, step, avgKg, durationSec),
        holdSec = holdSec,
        accuracy = HoldAccuracy.of(trace, step, holdSec, mid?.takeIf { lowKg != null }, avgKg),
    )
}

/** Saved sessions with their pulls, for comparisons and history charts (curves left out). */
fun pastSessionsOf(sessions: List<SessionEntity>, pulls: List<PullEntity>): List<PastSession> {
    val bySession = pulls.groupBy { it.sessionId }
    return sessions.map { s ->
        val list = bySession[s.id].orEmpty().sortedBy { it.timestamp }.map { it.toReportPull(s.loadFactor, withTrace = false) }
        PastSession(s.id, s.routineId, s.startedAt, list)
    }
}
