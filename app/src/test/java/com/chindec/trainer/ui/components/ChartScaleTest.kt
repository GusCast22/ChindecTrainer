package com.chindec.trainer.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/** Chart scales fit their numbers snugly, in round steps. */
class ChartScaleTest {
    private fun assertAxis(max: Double, step: Double, top: Double) {
        val (s, t) = fitAxis(max)
        assertEquals("step for $max", step, s, 1e-9)
        assertEquals("top for $max", top, t, 1e-9)
    }

    @Test fun aFortyKiloHoldTopsOutAtFifty() {
        assertAxis(43.2, 25.0, 50.0)
        assertAxis(38.9, 10.0, 40.0)
        assertAxis(53.2, 20.0, 60.0)
    }

    @Test fun smallAndLargeNumbersToo() {
        assertAxis(5.4, 2.0, 6.0)
        assertAxis(108.0, 25.0, 125.0)
        assertAxis(50.0, 25.0, 50.0)
    }
}
