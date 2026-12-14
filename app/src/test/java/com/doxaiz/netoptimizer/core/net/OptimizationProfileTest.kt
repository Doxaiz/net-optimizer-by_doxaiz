package com.doxaiz.netoptimizer.core.net

import com.doxaiz.netoptimizer.core.dns.DnsServer
import com.doxaiz.netoptimizer.core.traffic.LoadSample
import org.junit.Assert.*
import org.junit.Test

class OptimizationProfileTest {
    @Test fun profilesMapToExpectedKeepAliveIntervals() {
        assertEquals(KeepAliveProfile.MAX, OptimizationProfile.GAMING.keepAliveProfile)
        assertEquals(KeepAliveProfile.BALANCE, OptimizationProfile.SPEED.keepAliveProfile)
    }

    @Test fun fastestIgnoresUnreachableAndSelectsLowestLatency() {
        val servers = listOf(
            DnsServer("A", "208.67.222.222", "", ms = -1),
            DnsServer("Google", "8.8.8.8", "", ms = 48),
            DnsServer("Cloudflare", "1.1.1.1", "", ms = 29),
            DnsServer("Yandex", "77.88.8.8", "", ms = 35)
        )
        val winner = PrivateDnsRecommendation.fastest(servers)
        assertNotNull(winner)
        assertEquals("1.1.1.1", winner!!.ip)
        assertEquals("one.one.one.one", PrivateDnsRecommendation.forServer(winner)?.hostname)
    }

    @Test fun recommendationReturnsNullForUnknownIp() {
        val openDns = DnsServer("OpenDNS", "208.67.222.222", "", ms = 31)
        assertNull(PrivateDnsRecommendation.forServer(openDns))
    }

    @Test fun turboSummaryFormatsImprovementAndDegradation() {
        val before = LoadSample(attempts = 6, successes = 6, averageMs = 70, jitterMs = 12, failedPercent = 0)
        val improved = LoadSample(attempts = 6, successes = 6, averageMs = 48, jitterMs = 5, failedPercent = 0)
        assertEquals("Задержка: 70 → 48 мс (-22 мс) · джиттер: 12 → 5 мс (-7 мс)", TurboSummary.format(before, improved))

        val worse = LoadSample(attempts = 6, successes = 5, averageMs = 82, jitterMs = 16, failedPercent = 16)
        assertEquals("Задержка: 70 → 82 мс (+12 мс) · джиттер: 12 → 16 мс (+4 мс)", TurboSummary.format(before, worse))
    }
}
