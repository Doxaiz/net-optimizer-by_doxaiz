package com.doxaiz.netoptimizer.core.session

import org.junit.Assert.*
import org.junit.Test

class SessionLiveSummaryTest {
    @Test fun missingAndInvalidSamplesAreNotPresentedAsMeasurements() {
        assertNull(SessionLiveSummaries.from(SessionProgress()))
        assertNull(SessionLiveSummaries.from(SessionProgress(history = listOf(-1), sampleCount = 1)))
        assertNull(SessionLiveSummaries.from(SessionProgress(history = listOf(1, 2), sampleCount = 1)))
        val noResponses = SessionProgress().addCompleted(-1, 6, 0)
        assertNull(SessionLiveSummaries.from(noResponses))
    }

    @Test fun latestIsHistoricalAndChangeRequiresTwoSuccessfulSeries() {
        val first = SessionProgress().addCompleted(40, 6, 6)
        assertEquals("Последняя успешная серия: 40 мс. Это не текущий пинг игры.", SessionLiveSummaries.from(first)!!.latest)
        assertNull(SessionLiveSummaries.from(first)!!.change)
        assertTrue(SessionLiveSummaries.from(first.addCompleted(60, 6, 4))!!.change!!.contains("выше предыдущей на 20 мс"))
        assertTrue(SessionLiveSummaries.from(first.addCompleted(30, 6, 4))!!.change!!.contains("ниже предыдущей на 10 мс"))
        assertTrue(SessionLiveSummaries.from(first.addCompleted(40, 6, 4))!!.change!!.contains("одинаковая"))
    }

    @Test fun failedSeriesDoNotBecomeZeroOrEraseLastSuccess() {
        val p = SessionProgress().addCompleted(40, 6, 6).addCompleted(-1, 6, 0)
        assertEquals("Последняя успешная серия: 40 мс. Это не текущий пинг игры.", SessionLiveSummaries.from(p)!!.latest)
        assertNull(SessionLiveSummaries.from(p)!!.change)
    }
    @Test fun completedConnectionsIncludeFailedSeriesAndRejectInvalidCounts() {
        assertNull(sessionConnectionSummary(SessionProgress()))
        assertNull(sessionConnectionSummary(SessionProgress(attempts = -1, failures = 0)))
        assertNull(sessionConnectionSummary(SessionProgress(attempts = 2, failures = -1)))
        assertNull(sessionConnectionSummary(SessionProgress(attempts = 2, failures = 3)))
        val failed = SessionProgress().addCompleted(-1, 6, 0)
        assertEquals("Успешных TCP-подключений за сессию: 0 из 6. Это не потеря пакетов.", sessionConnectionSummary(failed))
        val mixed = failed.addCompleted(25, 6, 4)
        assertEquals("Успешных TCP-подключений за сессию: 4 из 12. Это не потеря пакетов.", sessionConnectionSummary(mixed))
        assertEquals("Успешных TCP-подключений за сессию: ${Long.MAX_VALUE} из ${Long.MAX_VALUE}. Это не потеря пакетов.",
            sessionConnectionSummary(SessionProgress(attempts = Long.MAX_VALUE)))
    }

}
