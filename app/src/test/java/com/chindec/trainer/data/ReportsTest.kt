package com.chindec.trainer.data

import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.SetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Saved pulls come back for the report with the zone and max they were pulled at. */
class ReportsTest {
    private fun saved(
        setType: SetType = SetType.WORK,
        targetKg: Double? = null,
        low: Double? = null,
        high: Double? = null,
        trace: String? = "0.50;20.25;33.50;34.00",
        rate: Double = 10.0,
    ) = PullEntity(
        id = 1, sessionId = 9, gripId = 3, gripName = "Half Crimp", hand = Hand.RIGHT.code, setType = setType.name,
        setIndex = 2, timestamp = 1_000L, peakKg = 36.0, avgKg = 35.1, durationSec = 8.6, targetKg = targetKg,
        targetPctLow = low, targetPctHigh = high, timeInZonePct = 75.0, sampleCount = 87, sampleRateHz = rate,
        traceSummary = trace,
    )

    @Test fun zoneAndMaxComeBackFromTheSavedTarget() {
        // Max 45 kg at 80–85 %, on a 95 % day: the runner saved the middle of the zone.
        val low = 45.0 * 0.80 * 0.95
        val high = 45.0 * 0.85 * 0.95
        val p = saved(targetKg = (low + high) / 2, low = 80.0, high = 85.0).toReportPull(loadFactor = 0.95)
        assertEquals(low, p.targetLowKg!!, 1e-9)
        assertEquals(high, p.targetHighKg!!, 1e-9)
        assertEquals(45.0, p.maxKg!!, 1e-9)
        assertEquals(Hand.RIGHT, p.hand)
        assertEquals(SetType.WORK, p.setType)
        assertEquals(2, p.setNumber)
        assertEquals(listOf(0.5, 20.25, 33.5, 34.0), p.trace)
        assertEquals(0.1, p.traceStepSec, 1e-9)
    }

    @Test fun maxTestsAndPullsWithoutAMaxHaveNoZone() {
        val test = saved(setType = SetType.TEST).toReportPull()
        assertTrue(test.isMaxEffort)
        assertNull(test.targetLowKg)
        assertNull(test.maxKg)
        val noMax = saved(targetKg = null, low = 70.0, high = 80.0).toReportPull()
        assertNull(noMax.targetHighKg)
    }

    @Test fun tracesParseLeniently() {
        assertEquals(emptyList<Double>(), parseTrace(null))
        assertEquals(emptyList<Double>(), parseTrace(""))
        assertEquals(listOf(1.5, 2.0), parseTrace("1.5;x; 2"))
        // A pull saved without a trace still counts its load from the hold average.
        val p = saved(trace = null).toReportPull()
        assertEquals(35.1 * 8.6, p.loadKgS, 1e-9)
    }

    @Test fun slowScalesSpreadTheTrace() {
        assertEquals(0.1, traceStepSec(10.0), 1e-9)
        assertEquals(0.1, traceStepSec(20.0), 1e-9)
        assertEquals(0.2, traceStepSec(5.0), 1e-9)
        assertEquals(0.1, traceStepSec(0.0), 1e-9)
    }

    @Test fun pastSessionsKeepEachSessionsPullsInOrder() {
        val s1 = SessionEntity(id = 9, profileId = 1, profileName = "A", type = "ROUTINE", routineId = 4, startedAt = 500, bodyWeightKg = 70.0, loadFactor = 0.9)
        val s2 = SessionEntity(id = 10, profileId = 1, profileName = "A", type = "TEST", startedAt = 900, bodyWeightKg = 70.0)
        val pulls = listOf(saved().copy(id = 2, timestamp = 2_000L), saved().copy(id = 1, timestamp = 1_000L))
        val past = pastSessionsOf(listOf(s1, s2), pulls)
        assertEquals(listOf(9L, 10L), past.map { it.sessionId })
        assertEquals(4L, past.first().routineId)
        assertEquals(listOf(1_000L, 2_000L), past.first().pulls.map { it.timestamp })
        assertTrue(past.last().pulls.isEmpty())
        // Comparisons drop the curves but keep what they add up to.
        val first = past.first().pulls.first()
        assertTrue(first.trace.isEmpty())
        assertEquals(saved().toReportPull().loadKgS, first.loadKgS, 1e-9)
        assertEquals((0.5 + 20.25) / 2 * 0.1 + (20.25 + 33.5) / 2 * 0.1 + (33.5 + 34.0) / 2 * 0.1, first.loadKgS, 1e-9)
    }
}
