package com.doxaiz.netoptimizer.ui.home

import com.doxaiz.netoptimizer.core.dns.DnsServer
import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingStatus
import com.doxaiz.netoptimizer.core.net.PingTarget
import com.doxaiz.netoptimizer.core.session.SessionNetworkGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class HomeCheckPlanTest {
    private val target = PingTarget("Яндекс", "yandex.ru", 443, "")
    private val ping = PingResult(target, 20, 2, 0, true, 6, 6, PingStatus.COMPLETED)
    private val dns = DnsServer("DNS", "1.1.1.1", "", 30, 5)

    @Test fun validSequenceReturnsTcpAndDns() = runBlocking {
        var dnsStarts = 0
        val outcome = HomeCheckPlan.run({ true }, true, { ping }, { listOf(dns) }, { dnsStarts++ })
        assertEquals(HomeCheckOutcome.Completed(ping, HomeDnsSummary(30, listOf("DNS"))), outcome)
        assertEquals(1, dnsStarts)
    }

    @Test fun missingOrFailedTcpNeverStartsDns() = runBlocking {
        val failed = ping.copy(avgMs = -1, successfulAttempts = 0, lossPercent = 100)
        var calls = 0
        val result = HomeCheckPlan.run({ true }, true, { failed }, { calls++; listOf(dns) })
        assertEquals(HomeCheckOutcome.Completed(failed, null), result)
        assertEquals(0, calls)
        assertEquals(HomeCheckOutcome.Completed(ping, null), HomeCheckPlan.run({ true }, false, { ping }, { calls++; listOf(dns) }))
        assertEquals(0, calls)
    }

    @Test fun ignoresInvalidDnsResultsAndRetainsTies() = runBlocking {
        val tied = dns.copy(name = "Другой")
        val invalid = dns.copy(name = "Неполный", ms = 1, answered = 2)
        assertEquals(HomeCheckOutcome.Completed(ping, HomeDnsSummary(30, listOf("DNS", "Другой"))),
            HomeCheckPlan.run({ true }, true, { ping }, { listOf(invalid, dns, tied) }))
        assertEquals(HomeCheckOutcome.Completed(ping, null),
            HomeCheckPlan.run({ true }, true, { ping }, { listOf(invalid) }))
    }

    @Test fun busyDnsDiscardsPartialRankingButKeepsTcp() = runBlocking {
        val busy = dns.copy(name = "Busy", ms = -1, answered = null, busy = true)
        assertEquals(HomeCheckOutcome.Completed(ping, null, dnsBusy = true),
            HomeCheckPlan.run({ true }, true, { ping }, { listOf(dns, busy) }))
    }

    @Test fun networkChangeAndReturnDuringTcpPreventsDnsAndResult() = runBlocking {
        val guard = SessionNetworkGuard("mobile")
        var dnsCalls = 0
        val outcome = HomeCheckPlan.run({ guard.valid("mobile") }, true, {
            guard.available("other"); guard.available("mobile"); ping
        }, { dnsCalls++; listOf(dns) })
        assertEquals(HomeCheckOutcome.NetworkChanged, outcome)
        assertEquals(0, dnsCalls)
    }

    @Test fun networkChangeBetweenPhasesPreventsDnsTraffic() = runBlocking {
        val guard = SessionNetworkGuard("mobile")
        var dnsCalls = 0
        val outcome = HomeCheckPlan.run({ guard.valid("mobile") }, true, { ping }, { dnsCalls++; listOf(dns) }, {
            guard.available("wifi"); guard.available("mobile")
        })
        assertEquals(HomeCheckOutcome.NetworkChanged, outcome)
        assertEquals(0, dnsCalls)
    }

    @Test fun networkChangeAndReturnDuringDnsDiscardsBothResults() = runBlocking {
        val guard = SessionNetworkGuard("mobile")
        val outcome = HomeCheckPlan.run({ guard.valid("mobile") }, true, { ping }, {
            guard.lost("mobile"); guard.available("mobile"); listOf(dns)
        })
        assertEquals(HomeCheckOutcome.NetworkChanged, outcome)
    }

    @Test fun guardIsCheckedBeforeAnyProbeAndCancellationPropagates() = runBlocking {
        var called = false
        assertEquals(HomeCheckOutcome.NetworkChanged, HomeCheckPlan.run({ false }, true, { called = true; ping }, { listOf(dns) }))
        assertFalse(called)
        try {
            HomeCheckPlan.run({ true }, true, { ping }, { throw CancellationException("cancelled") })
            fail("Expected cancellation")
        } catch (_: CancellationException) { }
    }
}
