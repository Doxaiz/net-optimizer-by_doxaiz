package com.doxaiz.netoptimizer.core.traffic

import org.junit.Assert.*
import org.junit.Test

class MobileRateFreshnessTest {
    private val observation = MobileRateObservation(MobileRate(0.0, 25.0), 10_000)

    @Test fun acceptsOnlyRecentMonotonicObservations() {
        assertFalse(MobileRateFreshness.isFresh(null, 10_000))
        assertFalse(MobileRateFreshness.isFresh(observation, 9_999))
        assertTrue(MobileRateFreshness.isFresh(observation, 10_000))
        assertTrue(MobileRateFreshness.isFresh(observation, 16_000))
        assertFalse(MobileRateFreshness.isFresh(observation, 16_001))
        assertFalse(MobileRateFreshness.isFresh(observation.copy(observedAtElapsedMs = -1), 10_000))
        assertFalse(MobileRateFreshness.isFresh(observation.copy(observedAtElapsedMs = Long.MIN_VALUE), Long.MAX_VALUE))
    }

    @Test fun zeroRateCanBeFreshAndStaleValuesAreNotFresh() {
        val idle = observation.copy(rate = MobileRate(0.0, 0.0))
        assertTrue(MobileRateFreshness.isFresh(idle, 11_000))
        assertFalse(MobileRateFreshness.isFresh(idle, 30_000))
    }
}
