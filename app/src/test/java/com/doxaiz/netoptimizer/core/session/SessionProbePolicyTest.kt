package com.doxaiz.netoptimizer.core.session

import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingStatus
import com.doxaiz.netoptimizer.core.net.PingTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SessionProbePolicyTest {
    private val target = PingTarget("Test", "example.com", 443, "")
    private val valid = PingResult(target, 42, 3, 0, true, 6, 6, PingStatus.COMPLETED)

    @Test fun recordsRealSuccessesAndFailedSeriesWithoutInventingLatency() = runBlocking {
        assertEquals(SessionProbeAction.RECORD, SessionProbePolicy.run { valid }.action)
        val noResponse = valid.copy(avgMs = -1, jitterMs = -1, lossPercent = 100, successfulAttempts = 0)
        assertEquals(SessionProbeAction.RECORD, SessionProbePolicy.run { noResponse }.action)
        val progress = SessionProgress().addCompleted(noResponse.avgMs, noResponse.attemptsMade, noResponse.successfulAttempts)
        assertEquals(-1, progress.averageLatency())
        assertEquals(100, progress.failedPercent())
    }

    @Test fun impossibleResultsPauseInsteadOfCrashingOrRecording() = runBlocking {
        listOf(
            valid.copy(attemptsMade = 0, successfulAttempts = 0, avgMs = -1),
            valid.copy(successfulAttempts = 7),
            valid.copy(successfulAttempts = -1),
            valid.copy(successfulAttempts = 0),
            valid.copy(avgMs = -1),
            valid.copy(successfulAttempts = 0, avgMs = -2)
        ).forEach {
            assertEquals(SessionProbeAction.PAUSE_INVALID, SessionProbePolicy.run { it }.action)
        }
    }

    @Test fun existingSafetyStatusesArePreserved() = runBlocking {
        val cases = mapOf(
            PingStatus.BUSY to SessionProbeAction.PAUSE_BUSY,
            PingStatus.TIMED_OUT to SessionProbeAction.PAUSE_TIMEOUT,
            PingStatus.LOW_BATTERY to SessionProbeAction.PAUSE_BATTERY,
            PingStatus.NO_CELLULAR to SessionProbeAction.PAUSE_NETWORK,
            PingStatus.NETWORK_CHANGED to SessionProbeAction.PAUSE_NETWORK,
            PingStatus.NETWORK_CHECK_UNAVAILABLE to SessionProbeAction.PAUSE_NETWORK_CHECK,
            PingStatus.RESOLUTION_FAILED to SessionProbeAction.RETRY_DNS
        )
        cases.forEach { (status, expected) ->
            assertEquals(expected, SessionProbePolicy.run { valid.copy(status = status) }.action)
        }
    }

    @Test fun unexpectedErrorsPauseButCancellationStillPropagates() = runBlocking {
        val failed = SessionProbePolicy.run { throw IllegalStateException("probe failed") }
        assertEquals(SessionProbeAction.PAUSE_ERROR, failed.action)
        assertNull(failed.result)
        try {
            SessionProbePolicy.run { throw CancellationException("cancelled") }
            fail("Expected cancellation")
        } catch (_: CancellationException) { }
    }
}
