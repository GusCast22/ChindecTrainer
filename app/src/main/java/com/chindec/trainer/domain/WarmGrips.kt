package com.chindec.trainer.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Grips each user has pulled hard on lately ([WarmupProtocol.warms]), kept in memory: a warm-up is
 * for today, not for the history. A session leaves warm grips out of its specific warm-up.
 * Times are [android.os.SystemClock.elapsedRealtime] milliseconds.
 */
class WarmGrips(private val staysWarmMs: Long = WarmupProtocol.STAYS_WARM_MIN * 60_000L) {
    private val _lastHardPull = MutableStateFlow<Map<Pair<Long, Long>, Long>>(emptyMap())

    /** (profile id, grip id) → when the last hard pull on that grip ended. */
    val lastHardPull: StateFlow<Map<Pair<Long, Long>, Long>> = _lastHardPull.asStateFlow()

    fun mark(profileId: Long, gripId: Long, now: Long) {
        _lastHardPull.update { it + ((profileId to gripId) to now) }
    }

    /** Grips of [profileId] still warm at [now]. */
    fun warm(profileId: Long?, now: Long): Set<Long> {
        if (profileId == null) return emptySet()
        return _lastHardPull.value.entries
            .filter { (key, at) -> key.first == profileId && now - at in 0..staysWarmMs }
            .mapTo(HashSet()) { it.key.second }
    }

    fun clear() {
        _lastHardPull.value = emptyMap()
    }
}
