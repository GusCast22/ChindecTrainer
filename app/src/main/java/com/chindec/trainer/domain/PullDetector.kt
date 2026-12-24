package com.chindec.trainer.domain

/**
 * Detects free pulls in a live sample stream: a pull starts when force reaches [thresholdKg] and
 * ends after it stays below the threshold for [endBelowMs] (or on a data gap / max duration).
 * Pulls shorter than [minDurationMs] above the threshold are treated as blips and dropped.
 * Returned samples include a short pre-roll so charts show the loading ramp.
 */
class PullDetector(
    var thresholdKg: Double = 2.0,
    private val endBelowMs: Long = 400L,
    private val minDurationMs: Long = 800L,
    private val maxDurationMs: Long = 120_000L,
    private val gapMs: Long = 2_000L,
    private val preRollMs: Long = 500L,
) {
    var isPulling: Boolean = false
        private set
    var peakKg: Double = 0.0
        private set

    private val preRoll = java.util.ArrayDeque<ForceSample>()
    private val buffer = ArrayList<ForceSample>()
    private var startMs = 0L
    private var lastMs: Long? = null
    private var belowSince: Long? = null

    /** Feeds one sample. Returns the finished pull's samples when a pull completes, else null. */
    fun onSample(s: ForceSample): List<ForceSample>? {
        var finished: List<ForceSample>? = null
        val previous = lastMs
        if (isPulling && previous != null && s.tMs - previous > gapMs) finished = finish()
        lastMs = s.tMs

        if (!isPulling) {
            if (s.kg >= thresholdKg) {
                isPulling = true
                startMs = s.tMs
                peakKg = s.kg
                belowSince = null
                buffer.clear()
                buffer.addAll(preRoll)
                buffer.add(s)
                preRoll.clear()
            } else {
                preRoll.addLast(s)
                while (preRoll.isNotEmpty() && s.tMs - preRoll.peekFirst()!!.tMs > preRollMs) preRoll.pollFirst()
            }
            return finished
        }

        buffer.add(s)
        if (s.kg > peakKg) peakKg = s.kg
        if (s.kg < thresholdKg) {
            val since = belowSince ?: s.tMs.also { belowSince = it }
            if (s.tMs - since >= endBelowMs) return finish()
        } else {
            belowSince = null
        }
        if (s.tMs - startMs >= maxDurationMs) return finish()
        return finished
    }

    fun reset() {
        isPulling = false
        peakKg = 0.0
        buffer.clear()
        preRoll.clear()
        belowSince = null
        lastMs = null
    }

    private fun finish(): List<ForceSample>? {
        isPulling = false
        belowSince = null
        val samples = buffer.toList()
        buffer.clear()
        val above = samples.filter { it.kg >= thresholdKg }
        val duration = if (above.isEmpty()) 0L else above.last().tMs - above.first().tMs
        return if (duration >= minDurationMs) samples else null
    }
}
