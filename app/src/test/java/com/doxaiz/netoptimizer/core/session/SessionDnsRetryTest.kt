package com.doxaiz.netoptimizer.core.session

import org.junit.Assert.*
import org.junit.Test

class SessionDnsRetryTest {
    @Test fun pausesAfterThreeConsecutiveFailuresWithIncreasingDelay() {
        val retry = SessionDnsRetry()
        assertEquals(SessionDnsRetry.Decision(1, 5_000L), retry.failed())
        assertEquals(SessionDnsRetry.Decision(2, 10_000L), retry.failed())
        assertEquals(SessionDnsRetry.Decision(3, null), retry.failed())
        assertEquals(SessionDnsRetry.Decision(3, null), retry.failed())
    }

    @Test fun completedSeriesResetsFailureCount() {
        val retry = SessionDnsRetry()
        retry.failed(); retry.failed()
        retry.completedSeries()
        assertEquals(SessionDnsRetry.Decision(1, 5_000L), retry.failed())
    }
}
