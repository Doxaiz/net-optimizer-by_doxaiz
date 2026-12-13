package com.doxaiz.netoptimizer.core.traffic

import org.junit.Assert.*
import org.junit.Test

class MobileRateHistoryTest {
    @Test fun reportsIndependentPeaksOverTheLatestThirtyIntervals() {
        val samples = listOf(MobileRate(1000.0, 1000.0)) + List(29) { MobileRate(it.toDouble(), (29 - it).toDouble()) }
        assertEquals(MobileRatePeaks(30, 1000.0, 1000.0), MobileRateHistory.peaks(samples))
        assertEquals(MobileRatePeaks(30, 1000.0, 29.0), MobileRateHistory.peaks(samples + MobileRate(1000.0, 0.0)))
        assertEquals(MobileRatePeaks(2, 10.0, 20.0), MobileRateHistory.peaks(listOf(MobileRate(10.0, 1.0), MobileRate(2.0, 20.0))))
    }

    @Test fun missingOrInvalidPointsAreNotTurnedIntoZeroOrJoinedAcrossGaps() {
        assertNull(MobileRateHistory.peaks(emptyList()))
        assertNull(MobileRateHistory.peaks(listOf(MobileRate(0.0, 0.0))))
        for (invalid in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -1.0)) {
            assertNull(MobileRateHistory.peaks(listOf(MobileRate(1.0, 1.0), MobileRate(invalid, 2.0))))
            assertNull(MobileRateHistory.peaks(listOf(MobileRate(1.0, 1.0), MobileRate(2.0, invalid))))
        }
        assertEquals(MobileRatePeaks(2, 0.0, 0.0), MobileRateHistory.peaks(List(2) { MobileRate(0.0, 0.0) }))
    }
}
