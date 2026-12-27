package com.chindec.trainer.ble

/**
 * When to start, keep or replace the BLE scan. Pure (no Android), so it is unit-tested; the
 * [BleScanner] supervisor asks it twice a second.
 *
 *  - Android allows 5 scan starts per 30 s and ignores the rest, often without any error: at most
 *    [maxStarts] per [windowMs] here, and a running scan is never stopped unless it can be started
 *    again straight away.
 *  - After a failed start, wait [errorCooldownMs] before the next try.
 *  - Android downgrades a scan that has run for 30 min: replace it after [refreshAfterMs].
 *  - A scan can stay registered but stop delivering results without the app being told: the
 *    Bluetooth stack restarted, a scan paused while the screen was off was never resumed, a start
 *    was throttled. Readings then stopped until the app was restarted. Now, when the scale has not
 *    been heard for [quietMs], the scan is replaced. While the silence lasts the wait doubles up to
 *    [maxQuietMs], so a scale that is simply off or asleep costs one restart every [maxQuietMs].
 */
class ScanPolicy(
    private val maxStarts: Int = 4,
    private val windowMs: Long = 30_000L,
    private val errorCooldownMs: Long = 6_000L,
    private val refreshAfterMs: Long = 25 * 60_000L,
    private val quietMs: Long = 4_000L,
    private val maxQuietMs: Long = 16_000L,
) {
    private val starts = java.util.ArrayDeque<Long>()
    private var failedAt: Long? = null
    private var startedAt = 0L
    /** The later of the current scan's start and the last packet from the scale. */
    private var quietSince = 0L

    /** How long the current scan may go without hearing the scale before it is replaced. */
    var quietLimitMs: Long = quietMs
        private set

    /** Whether a scan may be started at [now] without Android throttling it. */
    fun canStart(now: Long): Boolean {
        val failed = failedAt
        if (failed != null && now - failed < errorCooldownMs) return false
        while (starts.isNotEmpty() && now - starts.peekFirst()!! >= windowMs) starts.pollFirst()
        return starts.size < maxStarts
    }

    /** A scan was started at [now]. */
    fun onStarted(now: Long) {
        starts.addLast(now)
        startedAt = now
        quietSince = now
        failedAt = null
    }

    /** Starting a scan failed at [now]. */
    fun onFailed(now: Long) {
        failedAt = now
    }

    /** The scale was heard at [at]: the scan works. Packets from before the current scan don't count. */
    fun onHeard(at: Long) {
        if (at > quietSince) {
            quietSince = at
            quietLimitMs = quietMs
        }
    }

    /** The user is back in the app: if the scan has gone quiet, replace it soon. */
    fun onUserReturned() {
        quietLimitMs = quietMs
    }

    /**
     * Whether the running scan should be replaced now: it is due a refresh, or the scale has gone
     * quiet, and a new scan can start straight away. A restart for quiet doubles the next wait.
     */
    fun shouldRestart(now: Long): Boolean {
        val due = now - startedAt >= refreshAfterMs
        val quiet = now - quietSince >= quietLimitMs
        if (!due && !quiet) return false
        if (!canStart(now)) return false
        if (quiet) quietLimitMs = (quietLimitMs * 2).coerceAtMost(maxQuietMs)
        return true
    }
}
