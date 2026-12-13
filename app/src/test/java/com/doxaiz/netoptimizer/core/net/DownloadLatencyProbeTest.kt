package com.doxaiz.netoptimizer.core.net

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class DownloadLatencyProbeTest {
    @Test fun connectsDuringDataReadsAndStopsSamplingAfterDownload() {
        val entered = Semaphore(0)
        val release = Semaphore(0)
        val calls = AtomicInteger()
        val probe = DownloadLatencyProbe(AtomicBoolean(false), {}, {
            if (calls.incrementAndGet() <= 4) 20 else {
                entered.release()
                check(release.tryAcquire(15, TimeUnit.SECONDS))
                60
            }
        }, sampleIntervalMs = 0)
        try {
            probe.measureIdle()
            probe.onBytes(100)
            // Release every one of the eight bounded probes only after bytes advance.
            repeat(8) {
                assertTrue("sampler did not start the next probe", entered.tryAcquire(15, TimeUnit.SECONDS))
                probe.onBytes(100)
                release.release()
            }
            // Let the bounded sampler finish before finish() sets active=false. Otherwise a
            // heavily loaded runner can hit finish's 2s safety timeout and discard all samples.
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15)
            while (probe.samplerRunning() && System.nanoTime() < deadline) Thread.sleep(10)
            assertFalse("sampler did not finish", probe.samplerRunning())
            val result = probe.finish()
            assertEquals(4, result.idleSuccesses)
            assertEquals(8, result.loadedSuccesses)
            assertEquals(20, result.idleMedianMs)
            assertEquals(60, result.loadedMedianMs)
            assertEquals(40, result.differenceMs)
            assertEquals(12, calls.get())
        } finally {
            release.release(8)
            probe.finish()
        }
    }

    @Test fun uploadStreamProgressCanOverlapProbeWithoutClaimingDelivery() {
        val entered = Semaphore(0)
        val release = Semaphore(0)
        val calls = AtomicInteger()
        val probe = DownloadLatencyProbe(AtomicBoolean(false), {}, {
            if (calls.incrementAndGet() <= 4) 20 else {
                entered.release()
                check(release.tryAcquire(3, TimeUnit.SECONDS))
                80
            }
        }, sampleIntervalMs = 0)
        probe.measureIdle()
        var chunks = 0
        try {
            UploadProgress.write(ByteArrayOutputStream(), ByteArray(4), 20, {}, {
                probe.onBytes(it)
                chunks++
                if (chunks > 1) release.release()
                assertTrue(entered.tryAcquire(3, TimeUnit.SECONDS))
            })
        } finally {
            release.release()
        }
        val latency = probe.finish()
        assertEquals(20, latency.idleMedianMs)
        assertEquals(80, latency.loadedMedianMs)
        assertTrue(latency.loadedSuccesses >= 3)
        assertFalse(probe.samplerRunning())
    }

    @Test fun timedOutSamplerDoesNotExposeIncompleteResults() {
        val entered = Semaphore(0)
        val release = Semaphore(0)
        val calls = AtomicInteger()
        val probe = DownloadLatencyProbe(AtomicBoolean(false), {}, {
            if (calls.incrementAndGet() <= 4) 20 else {
                entered.release()
                check(release.tryAcquire(15, TimeUnit.SECONDS))
                60
            }
        }, sampleIntervalMs = 0)
        try {
            probe.measureIdle()
            probe.onBytes(100)
            assertTrue(entered.tryAcquire(15, TimeUnit.SECONDS))
            probe.onBytes(100)
            val result = probe.finish() // sampler remains blocked beyond the 2-second safety join
            assertTrue(probe.samplerRunning())
            assertEquals(4, result.idleSuccesses)
            assertEquals(0, result.loadedSuccesses)
            assertNull(result.loadedMedianMs)
            assertNull(result.differenceMs)
        } finally {
            release.release()
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15)
            while (probe.samplerRunning() && System.nanoTime() < deadline) Thread.sleep(10)
            assertFalse("sampler did not release after timeout", probe.samplerRunning())
        }
    }

    @Test fun noLoadedSamplingWhenIdleProbesFail() {
        val calls = AtomicInteger()
        val probe = DownloadLatencyProbe(AtomicBoolean(false), {}, { calls.incrementAndGet(); -1 }, 0)
        probe.measureIdle()
        probe.onBytes(100)
        val result = probe.finish()
        assertEquals(4, calls.get())
        assertEquals(0, result.loadedSuccesses)
        assertNull(result.differenceMs)
    }

    @Test fun blockedSamplerHoldsSharedCapacityUntilItReturns() {
        val slots = LatencySamplerSlots(1)
        val entered = Semaphore(0)
        val release = Semaphore(0)
        val calls = AtomicInteger()
        val probe = DownloadLatencyProbe(AtomicBoolean(false), {}, {
            if (calls.incrementAndGet() <= 4) 20 else {
                entered.release()
                check(release.tryAcquire(15, TimeUnit.SECONDS))
                60
            }
        }, sampleIntervalMs = 0, samplerSlots = slots)
        try {
            probe.measureIdle()
            probe.onBytes(100)
            assertTrue(entered.tryAcquire(5, TimeUnit.SECONDS))
            probe.onBytes(100)
            assertNull(probe.finish().differenceMs)
            assertTrue(probe.samplerRunning())
            repeat(100) {
                val otherCalls = AtomicInteger()
                val other = DownloadLatencyProbe(AtomicBoolean(false), {}, { otherCalls.incrementAndGet(); 20 }, 0, slots)
                other.measureIdle()
                other.onBytes(1)
                assertFalse(other.samplerRunning())
                assertEquals(4, otherCalls.get())
                assertNull(other.finish().differenceMs)
            }
        } finally { release.release() }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (probe.samplerRunning() && System.nanoTime() < deadline) Thread.sleep(10)
        assertFalse(probe.samplerRunning())
        val recovered = slots.start { }
        assertNotNull(recovered)
        recovered!!.join(5_000)
    }

}
