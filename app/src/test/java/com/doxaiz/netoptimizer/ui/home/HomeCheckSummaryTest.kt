package com.doxaiz.netoptimizer.ui.home

import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingStatus
import com.doxaiz.netoptimizer.core.net.PingTarget
import org.junit.Assert.*
import org.junit.Test

class HomeCheckSummaryTest {
    private val target = PingTarget("Яндекс", "yandex.ru", 443, "")
    private fun result(status: PingStatus, avg: Int = -1, attempts: Int = 0, successes: Int = 0) =
        PingResult(target, avg, if (successes >= 2) 0 else -1,
            if (attempts > 0 && successes in 0..attempts) ((attempts - successes).toLong() * 100 / attempts).toInt() else -1,
            false, attempts, successes, status)

    @Test fun reportsMeasuredLatencyAndPartialSuccessHonestly() {
        val summary = homeCheckSummary(result(PingStatus.COMPLETED, 73, 6, 3))
        assertTrue(summary.hasMeasurement)
        assertEquals("73 мс", summary.headline)
        assertTrue(summary.explanation.contains("3/6"))
        assertTrue(summary.explanation.contains("Яндекса"))
    }

    @Test fun incompleteAndFailedResultsAreNeverPresentedAsMeasured() {
        for (status in PingStatus.entries.filter { it != PingStatus.COMPLETED }) {
            assertFalse(homeCheckSummary(result(status, 42, 6, 6)).hasMeasurement)
        }
        assertFalse(homeCheckSummary(result(PingStatus.COMPLETED, -1, 6, 0)).hasMeasurement)
        assertFalse(homeCheckSummary(result(PingStatus.COMPLETED, 5, 0, 0)).hasMeasurement)
    }

    @Test fun noResponsesAndInconsistentResultsHaveDifferentExplanations() {
        val noResponses = homeCheckSummary(result(PingStatus.COMPLETED, -1, 6, 0))
        assertEquals("Нет ответа", noResponses.headline)
        assertFalse(noResponses.hasMeasurement)
        val invalid = listOf(
            result(PingStatus.COMPLETED, -1, 0, 0),
            result(PingStatus.COMPLETED, 42, 6, 7),
            result(PingStatus.COMPLETED, 42, 6, -1),
            result(PingStatus.COMPLETED, -1, 6, 2),
            result(PingStatus.COMPLETED, 42, 6, 0)
        )
        invalid.forEach {
            val summary = homeCheckSummary(it)
            assertEquals("Нет данных", summary.headline)
            assertFalse(summary.hasMeasurement)
        }
    }

    @Test fun statusExplainsLikelyCauseRatherThanInventingAnImprovement() {
        val noCellular = homeCheckSummary(result(PingStatus.NO_CELLULAR))
        assertEquals("Мобильная сеть недоступна", noCellular.headline)
        assertTrue(noCellular.explanation.contains("VPN"))
        assertFalse(noCellular.hasMeasurement)
        assertEquals("Проверка не завершилась", homeCheckSummary(result(PingStatus.TIMED_OUT)).headline)
        assertEquals("Проверки ещё завершаются", homeCheckSummary(result(PingStatus.BUSY)).headline)
        assertEquals("Адрес не определён", homeCheckSummary(result(PingStatus.RESOLUTION_FAILED)).headline)
        assertEquals("Сеть изменилась", homeCheckSummary(result(PingStatus.NETWORK_CHANGED)).headline)
        assertEquals("Проверка сети недоступна", homeCheckSummary(result(PingStatus.NETWORK_CHECK_UNAVAILABLE)).headline)
        assertEquals("Проверка приостановлена", homeCheckSummary(result(PingStatus.LOW_BATTERY)).headline)
    }
}
