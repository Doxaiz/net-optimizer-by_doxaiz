package com.doxaiz.netoptimizer.core.traffic

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException

class MobileCounterReadTest {
    @Test fun exceptionBecomesUnavailableAndNextGoodSamplesRecover() {
        val tracker = MobileRateContinuity()
        val token = tracker.token()
        fun read(time: Long, counter: Long) = MobileCounterRead.read { MobileCounters(1, time, counter, counter) }
        assertNull(tracker.record(read(1_000, 100), token))
        assertNotNull(tracker.record(read(3_000, 200), token))
        assertNull(tracker.record(MobileCounterRead.read { throw SecurityException("unavailable") }, token))
        assertNull(tracker.record(read(7_000, 300), token))
        assertEquals(MobileRate(50.0, 50.0), tracker.record(read(9_000, 400), token))
    }

    @Test fun cancellationMustPropagate() {
        try {
            MobileCounterRead.read { throw CancellationException("cancelled") }
            fail("cancellation must not turn into unavailable data")
        } catch (_: CancellationException) { }
    }
}
