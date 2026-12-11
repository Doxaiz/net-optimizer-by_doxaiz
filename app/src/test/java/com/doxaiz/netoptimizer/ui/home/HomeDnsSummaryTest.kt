package com.doxaiz.netoptimizer.ui.home

import com.doxaiz.netoptimizer.core.dns.DnsServer
import org.junit.Assert.*
import org.junit.Test

class HomeDnsSummaryTest {
    private fun server(name: String, ms: Int, answered: Int?) = DnsServer(name, "1.1.1.1", "", ms, answered)

    @Test fun tiesAreDescribedAsTiesRatherThanOneArbitraryCandidate() {
        val summary = HomeDnsSummary.from(listOf(server("Первый", 12, 5), server("Второй", 12, 3), server("Третий", 13, 5)))!!
        assertEquals(12, summary.medianMs)
        assertEquals(listOf("Первый", "Второй"), summary.names)
        assertEquals("2 DNS с одинаковой медианой", summary.label)
        assertEquals("DNS: 2 DNS с одинаковой медианой · 12 мс, не подключён.", summary.resultLine)
        assertTrue(summary.tileDetail.contains("не подключён"))
    }

    @Test fun missingInvalidOrIncompleteResponsesAreNotCandidates() {
        assertNull(HomeDnsSummary.from(emptyList()))
        assertNull(HomeDnsSummary.from(listOf(server("A", -1, 5), server("B", 0, 2), server("C", 1, null), server("D", 3, 6))))
        val summary = HomeDnsSummary.from(listOf(server("A", 0, 2), server("B", 42, 3)))!!
        assertEquals("B", summary.label)
        assertEquals(42, summary.medianMs)
    }
}
