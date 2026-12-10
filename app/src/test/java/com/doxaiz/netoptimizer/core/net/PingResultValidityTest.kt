package com.doxaiz.netoptimizer.core.net

import org.junit.Assert.assertEquals
import org.junit.Test

class PingResultValidityTest {
    private val target = PingTarget("Test", "example.com", 443, "")
    private fun result(status: PingStatus, average: Int, attempts: Int, successes: Int) =
        PingResult(target, average, if (successes >= 2) 0 else -1,
            if (attempts > 0 && successes in 0..attempts) ((attempts - successes).toLong() * 100 / attempts).toInt() else -1,
            false, attempts, successes, status)

    @Test fun distinguishesCompletedMeasurementsAndFailures() {
        assertEquals(PingResultValidity.MEASURED, result(PingStatus.COMPLETED, 0, 6, 1).validity())
        assertEquals(PingResultValidity.NO_RESPONSE, result(PingStatus.COMPLETED, -1, 6, 0).validity())
        listOf(
            result(PingStatus.COMPLETED, -1, 0, 0),
            result(PingStatus.COMPLETED, -1, 6, -1),
            result(PingStatus.COMPLETED, 1, 6, 7),
            result(PingStatus.COMPLETED, -1, 6, 1),
            result(PingStatus.COMPLETED, 0, 6, 0),
            result(PingStatus.COMPLETED, -2, 6, 0)
        ).forEach { assertEquals(PingResultValidity.INVALID, it.validity()) }
    }

    @Test fun interruptedStatusesNeverPublishLatency() {
        PingStatus.entries.filter { it != PingStatus.COMPLETED }.forEach {
            assertEquals(PingResultValidity.INVALID, result(it, 10, 6, 6).validity())
        }
    }

    @Test fun inconsistentDetailFieldsNeverReachTheUi() {
        val measured = result(PingStatus.COMPLETED, 50, 6, 4).copy(jitterMs = 5, medianMs = 45, maximumMs = 70)
        assertEquals(PingResultValidity.MEASURED, measured.validity())
        listOf(
            measured.copy(lossPercent = 0), measured.copy(jitterMs = -1),
            measured.copy(medianMs = -1), measured.copy(maximumMs = 40),
            measured.copy(maximumMs = null), measured.copy(maximumMs = 49, medianMs = 45),
            result(PingStatus.COMPLETED, -1, 6, 0).copy(jitterMs = 0),
            result(PingStatus.COMPLETED, 20, 6, 1).copy(jitterMs = 0),
            result(PingStatus.COMPLETED, 20, 6, 1).copy(medianMs = 20, maximumMs = 20)
        ).forEach { assertEquals(PingResultValidity.INVALID, it.validity()) }
    }

}
