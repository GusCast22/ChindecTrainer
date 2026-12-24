package com.chindec.trainer.domain

/** A max-effort (TEST) pull, reduced to what baselines need. */
data class TestPull(val sessionId: Long, val gripId: Long, val hand: Hand, val peakKg: Double, val timestamp: Long)

data class Baseline(val kg: Double, val testedAt: Long)

data class BaselineSet(
    /** Current max per (grip, hand): best pull of the most recent test of that grip/hand. */
    val latest: Map<Pair<Long, Hand>, Baseline> = emptyMap(),
    /** All-time best per (grip, hand). */
    val best: Map<Pair<Long, Hand>, Double> = emptyMap(),
) {
    val maxes: Map<Pair<Long, Hand>, Double> get() = latest.mapValues { it.value.kg }

    fun hasBothHands(gripId: Long): Boolean =
        latest.containsKey(gripId to Hand.LEFT) && latest.containsKey(gripId to Hand.RIGHT)
}

object Baselines {
    /**
     * Routines scale to the LATEST test (not the all-time best) so targets follow the climber's
     * current form, e.g. after a layoff. Each (grip, hand) uses the best pull of the most recent
     * session that tested it, so testing one grip never resets the others.
     */
    fun compute(pulls: List<TestPull>): BaselineSet {
        val latestSession = HashMap<Pair<Long, Hand>, Pair<Long, Long>>() // key -> (timestamp, sessionId)
        for (p in pulls) {
            val key = p.gripId to p.hand
            val cur = latestSession[key]
            if (cur == null || p.timestamp > cur.first) latestSession[key] = p.timestamp to p.sessionId
        }
        val latest = latestSession.mapValues { (key, v) ->
            val inSession = pulls.filter { it.gripId == key.first && it.hand == key.second && it.sessionId == v.second }
            Baseline(inSession.maxOf { it.peakKg }, inSession.maxOf { it.timestamp })
        }
        val best = pulls.groupBy { it.gripId to it.hand }.mapValues { (_, list) -> list.maxOf { it.peakKg } }
        return BaselineSet(latest, best)
    }
}
