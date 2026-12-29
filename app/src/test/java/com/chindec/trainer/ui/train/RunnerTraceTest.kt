package com.chindec.trainer.ui.train

import com.chindec.trainer.domain.ForceSample
import org.junit.Assert.assertEquals
import org.junit.Test

/** What a saved pull keeps of its force: a point every 0.1 s, whatever the scale's timing. */
class RunnerTraceTest {
    private fun samples(vararg points: Pair<Long, Double>) = points.map { (t, kg) -> ForceSample(t, kg) }

    @Test fun unevenReadingsKeepTheirTime() {
        // About 10 a second, unevenly: every reading lands on its own point.
        val trace = RunnerViewModel.downsample(samples(0L to 1.0, 95L to 2.0, 200L to 3.0, 290L to 4.0, 405L to 5.0, 500L to 6.0))
        assertEquals(listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0), trace)
    }

    @Test fun aGapIsFilledWithTheNearestReading() {
        val trace = RunnerViewModel.downsample(samples(0L to 1.0, 100L to 2.0, 500L to 3.0))
        assertEquals(listOf(1.0, 2.0, 2.0, 2.0, 3.0, 3.0), trace)
    }

    @Test fun fastScalesAreThinnedToTenASecond() {
        val trace = RunnerViewModel.downsample(List(21) { ForceSample(it * 25L, it.toDouble()) })
        assertEquals(listOf(0.0, 4.0, 8.0, 12.0, 16.0, 20.0), trace)
    }

    @Test fun oneOrNoReading() {
        assertEquals(listOf(7.0), RunnerViewModel.downsample(samples(40L to 7.0)))
        assertEquals(emptyList<Double>(), RunnerViewModel.downsample(emptyList()))
    }
}
