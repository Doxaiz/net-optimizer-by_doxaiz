package com.doxaiz.netoptimizer.core.dns

import org.junit.Assert.*
import org.junit.Test

class DnsRankingTest {
    private fun server(name: String, ms: Int, answered: Int?) = DnsServer(name, "1.1.1.1", "", ms, answered)

    @Test fun allEqualMediansAreMarkedInsteadOfAnArbitraryFirstWinner() {
        val servers = listOf(server("A", 10, 5), server("B", 10, 3), server("C", 11, 5))
        assertEquals(setOf(0, 1), DnsRanking.fastestIndices(servers))
        assertEquals(setOf(0, 1), DnsRanking.fastestIndices(listOf(server("same", 0, 3), server("same", 0, 5))))
    }

    @Test fun missingOrImpossibleResponseCountsNeverCreateAWinner() {
        val servers = listOf(server("A", 1, null), server("B", 0, 2), server("C", 1, 6),
            server("D", -1, 5), server("E", 20, 3))
        assertEquals(setOf(4), DnsRanking.fastestIndices(servers))
        assertNull(DnsRanking.medianOrNull(servers[0]))
        assertNull(DnsRanking.medianOrNull(servers[1]))
        assertNull(DnsRanking.medianOrNull(servers[2]))
        assertNull(DnsRanking.medianOrNull(servers[3]))
        assertEquals(20, DnsRanking.medianOrNull(servers[4]) ?: -1)
        assertNull(DnsRanking.responseCountOrNull(servers[0]))
        assertEquals(2, DnsRanking.responseCountOrNull(servers[1]) ?: -1)
        assertNull(DnsRanking.responseCountOrNull(servers[2]))
        assertTrue(DnsRanking.fastestIndices(servers.take(4)).isEmpty())
        assertTrue(DnsRanking.fastestIndices(emptyList()).isEmpty())
    }
}
