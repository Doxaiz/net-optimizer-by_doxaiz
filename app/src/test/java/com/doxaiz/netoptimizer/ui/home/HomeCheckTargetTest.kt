package com.doxaiz.netoptimizer.ui.home

import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingStatus
import org.junit.Assert.*
import org.junit.Test

class HomeCheckTargetTest {
    @Test fun defaultsSafelyAndRestoresOnlyKnownWebsites() {
        assertEquals(HomeCheckTarget.YANDEX, HomeCheckTarget.restore(null))
        assertEquals(HomeCheckTarget.YANDEX, HomeCheckTarget.restore("other"))
        assertEquals(HomeCheckTarget.TELEGRAM, HomeCheckTarget.restore("TELEGRAM"))
        assertEquals(3, HomeCheckTarget.entries.map { it.host }.distinct().size)
        HomeCheckTarget.entries.forEach { assertEquals(443, it.pingTarget().port) }
    }

    @Test fun summaryUsesTheMeasuredTargetNotTheDefault() {
        HomeCheckTarget.entries.forEach { item ->
            val result = PingResult(item.pingTarget(), 50, 0, 0, true, 6, 6, PingStatus.COMPLETED)
            val summary = homeCheckSummary(result)
            assertTrue(summary.hasMeasurement)
            assertTrue(summary.explanation.contains(item.label))
            assertTrue(summary.explanation.contains("TCP"))
            assertTrue(summary.explanation.contains("играх может отличаться"))
            assertTrue(homeCheckSummary(result.copy(status = PingStatus.RESOLUTION_FAILED)).explanation.contains(item.label))
        }
    }
}
