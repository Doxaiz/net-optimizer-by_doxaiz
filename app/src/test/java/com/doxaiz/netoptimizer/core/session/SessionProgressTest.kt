package com.doxaiz.netoptimizer.core.session

import org.junit.Assert.*
import org.junit.Test

class SessionProgressTest {
    @Test fun pausedTimeIsNotCountedAndResumeDoesNotResetSamples() {
        val started = SessionProgress().resume(1_000).addCompleted(40, 6, 5)
        val paused = started.pause(4_500)
        assertEquals(3_500L, paused.elapsedAt(20_000))
        assertEquals(40, paused.averageLatency())
        val resumed = paused.resume(20_000).addCompleted(60, 6, 6).pause(22_000)
        assertEquals(5_500L, resumed.elapsedMs)
        assertEquals(listOf(40, 60), resumed.history)
        assertEquals(50, resumed.averageLatency())
        assertEquals(8, resumed.failedPercent())
    }

    @Test fun historyIsBoundedButStatisticsIncludeEarlierMeasurements() {
        var progress = SessionProgress()
        repeat(121) { progress = progress.addCompleted(it, 6, 6) }
        assertEquals(121, progress.sampleCount)
        assertEquals(120, progress.history.size)
        assertEquals(1, progress.history.first())
        assertEquals(60, progress.averageLatency())
        assertEquals(120, progress.maxLatency)
    }

    @Test fun failedTestsDoNotInventLatency() {
        val progress = SessionProgress().addCompleted(-1, 6, 0)
        assertEquals(-1, progress.averageLatency())
        assertEquals(-1, progress.maxLatency)
        assertEquals(100, progress.failedPercent())
        assertTrue(progress.history.isEmpty())
    }

    @Test fun invalidNegativeLatencyCannotBeRecordedAsMissing() {
        assertThrows(IllegalArgumentException::class.java) { SessionProgress().addCompleted(-2, 6, 0) }
        assertThrows(IllegalArgumentException::class.java) { SessionProgress().addCompleted(-1, 6, 1) }
        assertThrows(IllegalArgumentException::class.java) { SessionProgress().addCompleted(0, 6, 0) }
        assertEquals(0, SessionProgress().addCompleted(0, 6, 1).averageLatency())
    }

    @Test fun repeatedPauseAndResumeDoNotDoubleCountTime() {
        val running = SessionProgress().resume(1_000).resume(2_000)
        val paused = running.pause(3_000).pause(9_000)
        assertEquals(2_000L, paused.elapsedMs)
        assertEquals(2_000L, paused.elapsedAt(12_000))
    }

    @Test fun elapsedTimeDoesNotOverflowOrAdvanceForInvalidClockValues() {
        val running = SessionProgress(elapsedMs = Long.MAX_VALUE - 10).resume(100)
        assertEquals(Long.MAX_VALUE - 10, running.elapsedAt(99))
        assertEquals(Long.MAX_VALUE - 10, running.elapsedAt(-1))
        assertEquals(Long.MAX_VALUE, running.elapsedAt(111))
        assertEquals(Long.MAX_VALUE, running.pause(111).elapsedMs)
        assertEquals(10L, SessionProgress(elapsedMs = 10, segmentStartMs = -1).elapsedAt(Long.MAX_VALUE))
    }

    @Test fun countersRefuseOverflowBeforeMutatingTheSession() {
        val nearLimit = SessionProgress(attempts = Long.MAX_VALUE / 100, failures = 0)
        assertThrows(IllegalArgumentException::class.java) { nearLimit.addCompleted(20, 1, 1) }
        assertEquals(Long.MAX_VALUE / 100, nearLimit.attempts)
        val fullSamples = SessionProgress(sampleCount = Int.MAX_VALUE, latencySum = 0)
        assertThrows(IllegalArgumentException::class.java) { fullSamples.addCompleted(20, 1, 1) }
        val fullSum = SessionProgress(sampleCount = 1, latencySum = Long.MAX_VALUE)
        assertThrows(IllegalArgumentException::class.java) { fullSum.addCompleted(20, 1, 1) }
        assertThrows(IllegalArgumentException::class.java) { SessionProgress(attempts = 0, failures = 1).addCompleted(20, 1, 1) }
    }

    @Test(expected = IllegalArgumentException::class)
    fun incompleteStatisticsCannotBeAdded() {
        SessionProgress().addCompleted(50, 6, 0)
    }
}
