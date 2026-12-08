package com.doxaiz.netoptimizer.core.net

import org.junit.Assert.assertEquals
import org.junit.Test

class PingResultValidityTest {
    private val target = PingTarget("Test", "example.com", 443, "")
    private fun result(status: PingStatus, average: Int, attempts: Int, successes: Int) =
        PingResult(target, average, -1, -1, false, attempts, successes, status)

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
}
