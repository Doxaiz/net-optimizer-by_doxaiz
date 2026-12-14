package com.doxaiz.netoptimizer.ui.home

import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingStatus
import com.doxaiz.netoptimizer.core.net.PingTarget
import org.junit.Assert.*
import org.junit.Test

class HomeCopyReportTest {
    private val result = PingResult(PingTarget("Telegram", "telegram.org", 443, ""), 40, 5, 50, true, 6, 3,
        PingStatus.COMPLETED, medianMs = 35, maximumMs = 80)

    @Test fun reportIsExplicitAndIncludesOnlyMeasurement() {
        val report = homeCopyReport(result, 1_000, 61_000)!!
        assertTrue(report.contains("Telegram"))
        assertTrue(report.contains("3/6"))
        assertTrue(report.contains("1 мин назад"))
        assertTrue(report.contains("не потеря пакетов"))
        assertTrue(report.contains("не пинг игры"))
        assertFalse(report.contains("telegram.org"))
        assertFalse(report.contains("оператор", ignoreCase = true))
    }

    @Test fun incompleteAndInvalidResultsNeverProduceReports() {
        assertNull(homeCopyReport(result.copy(status = PingStatus.TIMED_OUT), 1, 2))
        assertNull(homeCopyReport(result.copy(lossPercent = -1), 1, 2))
        assertNull(homeCopyReport(result.copy(avgMs = -1), 1, 2))
    }

    @Test fun missingAndInvalidTimeStaysUnknown() {
        assertTrue(homeCopyReport(result, null, 3)!!.contains("возраст неизвестен"))
        assertTrue(homeCopyReport(result, -1, 3)!!.contains("возраст неизвестен"))
        assertTrue(homeCopyReport(result, 4, 3)!!.contains("возраст неизвестен"))
        assertTrue(homeCopyReport(result, 0, 59_999)!!.contains("менее минуты назад"))
        assertTrue(homeCopyReport(result, 0, 60_000)!!.contains("1 мин назад"))
    }
}
