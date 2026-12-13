package com.doxaiz.netoptimizer.core.net

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** Simulated blocked connect; makes no external network requests. */
@RunWith(AndroidJUnit4::class)
class LatencySamplerLimitInstrumentedTest {
    @Test fun samplerThatOutlivesTransferRetainsItsSlot() {
        val slots = LatencySamplerSlots(1)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val calls = AtomicInteger()
        val probe = DownloadLatencyProbe(AtomicBoolean(false), {}, {
            if (calls.incrementAndGet() <= 4) 20 else {
                entered.countDown()
                check(release.await(15, TimeUnit.SECONDS))
                60
            }
        }, sampleIntervalMs = 0, samplerSlots = slots)
        try {
            probe.measureIdle()
            probe.onBytes(100)
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            probe.onBytes(100)
            assertNull(probe.finish().differenceMs)
            assertTrue(probe.samplerRunning())
            repeat(100) { assertNull(slots.start { error("must not start") }) }
        } finally { release.countDown() }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (probe.samplerRunning() && System.nanoTime() < deadline) Thread.sleep(10)
        assertFalse(probe.samplerRunning())
        val recovered = slots.start { }
        assertNotNull(recovered)
        recovered!!.join(5_000)
    }
}
