package com.chindec.trainer.data

import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.PastSession
import com.chindec.trainer.domain.ReportPull
import com.chindec.trainer.domain.SessionAnalysis
import com.chindec.trainer.domain.SetType
import com.chindec.trainer.domain.enumOrNull
import kotlin.math.max

/** The force points of a saved trace ("kg;kg;…"). */
fun parseTrace(summary: String?): List<Double> =
    summary?.split(';')?.mapNotNull { it.trim().toDoubleOrNull() } ?: emptyList()

/** Seconds between two points of a saved trace: about 0.1 s, more when the scale sent fewer readings. */
fun traceStepSec(sampleRateHz: Double): Double =
    if (sampleRateHz > 0) max(SessionAnalysis.TRACE_STEP_SEC, 1.0 / sampleRateHz) else SessionAnalysis.TRACE_STEP_SEC

/**
 * A saved pull for the session report. Its zone and the max it was scaled to come back from the
 * target it saved: the middle of the zone, at [loadFactor] (its session's "today's load"). Without
 * [withTrace] only the trace's load is kept (comparisons need no curves, and they add up).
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
    val step = traceStepSec(sampleRateHz)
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
