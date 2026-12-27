package com.chindec.trainer.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The scan used to keep "running" after Android silently stopped delivering results, so readings
 * froze until the app was restarted. The policy now replaces a scan that has gone quiet.
 */
class ScanPolicyTest {
    private val policy = ScanPolicy()

    /**
     * Ticks like the scanner's supervisor (every 500 ms from [from] to [to]): when the policy says
     * so, the scan is replaced and starts again at once. Returns when it was replaced.
     */
    private fun supervise(from: Long, to: Long, heard: (Long) -> Boolean = { false }): List<Long> {
        val restarts = ArrayList<Long>()
        var t = from
        while (t <= to) {
            if (heard(t)) policy.onHeard(t)
            if (policy.shouldRestart(t)) {
                restarts += t
                policy.onStarted(t)
            }
            t += 500
        }
        return restarts
    }

    @Test fun aScanThatDeliversIsKept() {
        policy.onStarted(0)
        assertTrue(supervise(500, 10 * 60_000L) { true }.isEmpty())
    }

    @Test fun aQuietScanIsReplacedSoonThenLessOften() {
        policy.onStarted(0)
        policy.onHeard(1_000)
        // Nothing from the scale after 1 s: replaced 4 s later, then after 8 s, then every 16 s.
        assertEquals(listOf(5_000L, 13_000L, 29_000L, 45_000L, 61_000L, 77_000L), supervise(1_500, 80_000))
    }

    @Test fun hearingTheScaleBringsBackTheShortWait() {
        policy.onStarted(0)
        supervise(500, 30_000)
        assertEquals(16_000L, policy.quietLimitMs)
        policy.onHeard(30_000)
        assertEquals(4_000L, policy.quietLimitMs)
        assertFalse(policy.shouldRestart(33_500))
        assertTrue(policy.shouldRestart(34_000))
    }

    @Test fun comingBackToTheAppBringsBackTheShortWait() {
        policy.onStarted(0)
        supervise(500, 30_000)
        assertEquals(16_000L, policy.quietLimitMs)
        policy.onUserReturned()
        assertEquals(4_000L, policy.quietLimitMs)
    }

    @Test fun packetsFromBeforeTheRestartDoNotCount() {
        policy.onStarted(10_000)
        policy.onHeard(9_000)
        assertFalse(policy.shouldRestart(13_500))
        assertTrue(policy.shouldRestart(14_000))
    }

    @Test fun atMostFourStartsPer30sAndNoStopWithoutARestart() {
        for (t in listOf(0L, 1_000L, 2_000L, 3_000L)) {
            assertTrue(policy.canStart(t))
            policy.onStarted(t)
        }
        assertFalse(policy.canStart(3_500))
        // Quiet, but a fifth start would be throttled: keep the scan until the first start is 30 s old.
        assertFalse(policy.shouldRestart(20_000))
        assertFalse(policy.shouldRestart(29_500))
        assertTrue(policy.shouldRestart(30_000))
    }

    @Test fun aFailedStartWaitsBeforeTheNextTry() {
        policy.onFailed(10_000)
        assertFalse(policy.canStart(15_999))
        assertTrue(policy.canStart(16_000))
    }

    @Test fun aLongScanIsRefreshedEvenWhileDelivering() {
        policy.onStarted(0)
        assertEquals(listOf(25 * 60_000L), supervise(500, 26 * 60_000L) { true })
    }
}
