package com.doxaiz.netoptimizer.core.traffic

import org.junit.Assert.*
import org.junit.Test

class MobileRateContinuityTest {
    private fun sample(time: Long, rx: Long, tx: Long, network: Long = 1) = MobileCounters(network, time, rx, tx)

    @Test fun changeAndReturnToTheSameNetworkStillResetsBaseline() {
        val tracker = MobileRateContinuity()
        val old = tracker.token()
        assertNull(tracker.record(sample(1_000, 100, 200), old))
        assertNotNull(tracker.record(sample(3_000, 200, 300), old))
        tracker.networkChanged()
        tracker.networkChanged()
        assertFalse(tracker.current(old))
        val fresh = tracker.token()
        assertNull(tracker.record(sample(5_000, 300, 400), fresh))
        assertNotNull(tracker.record(sample(7_000, 400, 500), fresh))
    }

    @Test fun networkEventDuringReadAndMissingCountersDiscardBaseline() {
        val tracker = MobileRateContinuity()
        val old = tracker.token()
        assertNull(tracker.record(sample(1_000, 1, 1), old))
        tracker.networkChanged()
        assertNull(tracker.record(sample(3_000, 10, 10), old))
        val fresh = tracker.token()
        assertNull(tracker.record(sample(5_000, 20, 20), fresh))
        assertNull(tracker.record(null, fresh))
        assertNull(tracker.record(sample(7_000, 30, 30), fresh))
        assertEquals(MobileRate(5.0, 5.0), tracker.record(sample(9_000, 40, 40), fresh))
    }

    @Test fun counterResetOrNetworkMismatchDoesNotInventRate() {
        val tracker = MobileRateContinuity()
        val token = tracker.token()
        tracker.record(sample(1_000, 100, 100), token)
        assertNull(tracker.record(sample(3_000, 1, 1), token))
        assertNotNull(tracker.record(sample(5_000, 10, 10), token))
        assertNull(tracker.record(sample(7_000, 20, 20, 2), token))
        assertNotNull(tracker.record(sample(9_000, 30, 30, 2), token))
    }
}
