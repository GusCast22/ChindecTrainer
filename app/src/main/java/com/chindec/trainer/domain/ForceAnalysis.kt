package com.chindec.trainer.domain

data class AnalysisParams(
    /** Force at which a pull is considered started/ended. */
    val startThresholdKg: Double = 2.0,
    /** Seconds after pull start excluded from the sustained average (loading ramp). */
    val rampIgnoreSec: Double = 1.5,
    /** Length of the sustained-average window after the ramp. 0 = until the end of the pull. */
    val holdWindowSec: Double = 0.0,
    /** Seconds before pull end excluded from the sustained average (unloading). */
    val tailIgnoreSec: Double = 0.5,
)

data class PullMetrics(
    val peakKg: Double,
    val avgKg: Double,
    val pullStartMs: Long,
    val pullEndMs: Long,
    val windowStartMs: Long,
    val windowEndMs: Long,
    val sampleCount: Int,
    val windowSampleCount: Int,
) {
    val durationSec: Double get() = (pullEndMs - pullStartMs) / 1000.0
}

object ForceAnalysis {

    /**
     * Free test pull: the pull spans the first..last sample at/above the threshold. Peak is the max
     * over that span; the sustained average excludes the ramp ([AnalysisParams.rampIgnoreSec]) and
     * the unloading tail. If the window would be empty (very short pull) all pull samples are used.
     */
    fun analyze(samples: List<ForceSample>, params: AnalysisParams = AnalysisParams()): PullMetrics? {
        val above = samples.filter { it.kg >= params.startThresholdKg }
        if (above.isEmpty()) return null
        val start = above.first().tMs
        val end = above.last().tMs
        val pull = samples.filter { it.tMs in start..end }
        val peak = pull.maxOf { it.kg }
        val windowStart = start + (params.rampIgnoreSec * 1000).toLong()
        var windowEnd = end - (params.tailIgnoreSec * 1000).toLong()
        if (params.holdWindowSec > 0) {
            windowEnd = minOf(windowEnd, windowStart + (params.holdWindowSec * 1000).toLong())
        }
        var window = samples.filter { it.tMs in windowStart..windowEnd }
        val (ws, we) = if (window.isEmpty()) {
            window = pull
            start to end
        } else {
            windowStart to windowEnd
        }
        return PullMetrics(
            peakKg = peak,
            avgKg = window.map { it.kg }.average(),
            pullStartMs = start,
            pullEndMs = end,
            windowStartMs = ws,
            windowEndMs = we,
            sampleCount = pull.size,
            windowSampleCount = window.size,
        )
    }

    /** Guided rep: peak over all samples, average over an explicit hold window. */
    fun analyzeWindow(samples: List<ForceSample>, windowStartMs: Long, windowEndMs: Long): PullMetrics? {
        if (samples.isEmpty()) return null
        val window = samples.filter { it.tMs in windowStartMs..windowEndMs }
        val avg = if (window.isEmpty()) 0.0 else window.map { it.kg }.average()
        return PullMetrics(
            peakKg = samples.maxOf { it.kg },
            avgKg = avg,
            pullStartMs = samples.first().tMs,
            pullEndMs = samples.last().tMs,
            windowStartMs = windowStartMs,
            windowEndMs = windowEndMs,
            sampleCount = samples.size,
            windowSampleCount = window.size,
        )
    }

    /** Percentage (0..100) of window samples inside [lowKg, highKg]. */
    fun timeInZonePct(samples: List<ForceSample>, windowStartMs: Long, windowEndMs: Long, lowKg: Double, highKg: Double): Double? {
        val window = samples.filter { it.tMs in windowStartMs..windowEndMs }
        if (window.isEmpty()) return null
        return window.count { it.kg in lowKg..highKg } * 100.0 / window.size
    }
}
