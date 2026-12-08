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
    private val dns = DnsServer("DNS", "1.1.1.1", "", 30)

    @Test fun validSequenceReturnsTcpAndDns() = runBlocking {
        var dnsStarts = 0
        val outcome = HomeCheckPlan.run({ true }, true, { ping }, { dns }, { dnsStarts++ })
        assertEquals(HomeCheckOutcome.Completed(ping, dns), outcome)
        assertEquals(1, dnsStarts)
    }

    @Test fun missingOrFailedTcpNeverStartsDns() = runBlocking {
        val failed = ping.copy(avgMs = -1, successfulAttempts = 0, lossPercent = 100)
        var calls = 0
        val result = HomeCheckPlan.run({ true }, true, { failed }, { calls++; dns })
        assertEquals(HomeCheckOutcome.Completed(failed, null), result)
        assertEquals(0, calls)
        assertEquals(HomeCheckOutcome.Completed(ping, null), HomeCheckPlan.run({ true }, false, { ping }, { calls++; dns }))
        assertEquals(0, calls)
    }

    @Test fun networkChangeAndReturnDuringTcpPreventsDnsAndResult() = runBlocking {
        val guard = SessionNetworkGuard("mobile")
        var dnsCalls = 0
        val outcome = HomeCheckPlan.run({ guard.valid("mobile") }, true, {
            guard.available("other"); guard.available("mobile"); ping
        }, { dnsCalls++; dns })
        assertEquals(HomeCheckOutcome.NetworkChanged, outcome)
        assertEquals(0, dnsCalls)
    }

    @Test fun networkChangeBetweenPhasesPreventsDnsTraffic() = runBlocking {
        val guard = SessionNetworkGuard("mobile")
        var dnsCalls = 0
        val outcome = HomeCheckPlan.run({ guard.valid("mobile") }, true, { ping }, { dnsCalls++; dns }, {
            guard.available("wifi"); guard.available("mobile")
        })
        assertEquals(HomeCheckOutcome.NetworkChanged, outcome)
        assertEquals(0, dnsCalls)
    }

    @Test fun networkChangeAndReturnDuringDnsDiscardsBothResults() = runBlocking {
        val guard = SessionNetworkGuard("mobile")
        val outcome = HomeCheckPlan.run({ guard.valid("mobile") }, true, { ping }, {
            guard.lost("mobile"); guard.available("mobile"); dns
        })
        assertEquals(HomeCheckOutcome.NetworkChanged, outcome)
    }

    @Test fun guardIsCheckedBeforeAnyProbeAndCancellationPropagates() = runBlocking {
        var called = false
        assertEquals(HomeCheckOutcome.NetworkChanged, HomeCheckPlan.run({ false }, true, { called = true; ping }, { dns }))
        assertFalse(called)
        try {
            HomeCheckPlan.run({ true }, true, { ping }, { throw CancellationException("cancelled") })
            fail("Expected cancellation")
        } catch (_: CancellationException) { }
    }
}
