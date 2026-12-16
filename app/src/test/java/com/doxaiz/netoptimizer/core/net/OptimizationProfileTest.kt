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

    @Test fun speedAdviceHandlesBufferbloatLowSpeedAndErrors() {
        val bloat = SpeedResult(
            downloadMbps = 25.4,
            uploadMbps = 8.2,
            status = SpeedStatus.COMPLETED,
            downloadLatency = LoadedLatency(idleMedianMs = 35, loadedMedianMs = 95, idleSuccesses = 4, loadedSuccesses = 4)
        )
        val bloatText = SpeedAdvice.summarize(bloat)
        assertTrue(bloatText.contains("25.4 Мбит/с"))
        assertTrue(bloatText.contains("+60 мс"))
        assertTrue(bloatText.contains("Экономию трафика"))

        val noNet = SpeedResult(null, null, SpeedStatus.NO_CELLULAR)
        assertTrue(SpeedAdvice.summarize(noNet).contains("мобильный интернет"))
    }

    @Test fun profileCodecRoundTripsAndFallsBackSafely() {
        assertEquals(OptimizationProfile.SPEED, OptimizationProfileCodec.decode(OptimizationProfileCodec.encode(OptimizationProfile.SPEED)))
        assertEquals(OptimizationProfile.GAMING, OptimizationProfileCodec.decode(OptimizationProfileCodec.encode(OptimizationProfile.GAMING)))
        assertEquals(OptimizationProfile.GAMING, OptimizationProfileCodec.decode(null))
        assertEquals(OptimizationProfile.GAMING, OptimizationProfileCodec.decode("UNKNOWN"))
    }

    @Test fun pingStabilitySummaryCoversGoodHighJitterAndLoss() {
        val target = PingTarget("Cloudflare", "1.1.1.1", 443, "")
        val good = PingResult(target, avgMs = 42, jitterMs = 4, lossPercent = 0, ok = true, attemptsMade = 10, successfulAttempts = 10, status = PingStatus.COMPLETED)
        assertTrue(PingStabilitySummary.format(good).contains("Отличная стабильность"))

        val jittery = PingResult(target, avgMs = 60, jitterMs = 32, lossPercent = 0, ok = true, attemptsMade = 10, successfulAttempts = 10, status = PingStatus.COMPLETED)
        assertTrue(PingStabilitySummary.format(jittery).contains("высокий джиттер"))

        val lossy = PingResult(target, avgMs = 55, jitterMs = 8, lossPercent = 30, ok = true, attemptsMade = 10, successfulAttempts = 7, status = PingStatus.COMPLETED)
        assertTrue(PingStabilitySummary.format(lossy).contains("заметные потери"))
    }
}
