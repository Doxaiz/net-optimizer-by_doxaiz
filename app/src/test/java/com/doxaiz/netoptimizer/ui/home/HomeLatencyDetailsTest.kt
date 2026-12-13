package com.doxaiz.netoptimizer.ui.home

import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingStatus
import com.doxaiz.netoptimizer.core.net.PingTarget
import org.junit.Assert.*
import org.junit.Test

class HomeLatencyDetailsTest {
    private val full = PingResult(PingTarget("Тест", "example.com", 443, ""), 30, 8, 0, true, 6, 6,
        PingStatus.COMPLETED, medianMs = 25, maximumMs = 60)

    @Test fun detailsDescribeOnlySuccessfulResponses() {
        val details = homeLatencyDetails(full)!!
        assertEquals("Медиана: 25 мс · максимум: 60 мс.", details.distribution)
        assertEquals("Разница соседних успешных ответов: в среднем 8 мс.", details.spread)
        assertNull(details.partialNotice)
    }

    @Test fun smallAndPartialSamplesDoNotInventMetrics() {
        val one = full.copy(successfulAttempts = 1, lossPercent = 83, jitterMs = -1, medianMs = null, maximumMs = null)
        val details = homeLatencyDetails(one)!!
        assertNull(details.distribution)
        assertNull(details.spread)
        assertTrue(details.partialNotice!!.contains("не потеря пакетов"))
        val two = one.copy(successfulAttempts = 2, lossPercent = 66, jitterMs = 4)
        assertNull(homeLatencyDetails(two)!!.distribution)
        assertTrue(homeLatencyDetails(two)!!.spread!!.contains("4 мс"))
    }

    @Test fun invalidAndUnfinishedTestsHaveNoDetails() {
        assertNull(homeLatencyDetails(full.copy(status = PingStatus.TIMED_OUT)))
        assertNull(homeLatencyDetails(full.copy(maximumMs = 10)))
        assertNull(homeLatencyDetails(full.copy(successfulAttempts = 0, avgMs = -1, jitterMs = -1, lossPercent = 100, medianMs = null, maximumMs = null)))
        assertTrue(homeCheckSummary(full.copy(successfulAttempts = 0, avgMs = -1, jitterMs = -1, lossPercent = 100, medianMs = null, maximumMs = null)).explanation.contains("не доказывает"))
    }
}
