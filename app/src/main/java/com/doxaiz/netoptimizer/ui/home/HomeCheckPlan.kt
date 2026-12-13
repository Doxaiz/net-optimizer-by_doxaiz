package com.doxaiz.netoptimizer.ui.home

import com.doxaiz.netoptimizer.core.dns.DnsServer
import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingResultValidity
import com.doxaiz.netoptimizer.core.net.validity
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal sealed interface HomeCheckOutcome {
    data object NetworkChanged : HomeCheckOutcome
    data class Completed(val ping: PingResult, val dns: HomeDnsSummary?, val dnsBusy: Boolean = false) : HomeCheckOutcome
}

/** A single sticky network guard must span both the TCP and optional DNS phases. */
internal object HomeCheckPlan {
    suspend fun run(
        sameNetwork: () -> Boolean,
        includeDns: Boolean,
        ping: suspend () -> PingResult,
        dns: suspend () -> List<DnsServer>,
        onDnsStart: suspend () -> Unit = {}
    ): HomeCheckOutcome {
        val job = currentCoroutineContext()
        fun networkStillValid(): Boolean {
            job.ensureActive()
            val valid = sameNetwork()
            job.ensureActive()
            return valid
        }
        if (!networkStillValid()) return HomeCheckOutcome.NetworkChanged
        val result = ping()
        currentCoroutineContext().ensureActive()
        if (!networkStillValid()) return HomeCheckOutcome.NetworkChanged
        var dnsBusy = false
        val best = if (includeDns && result.validity() == PingResultValidity.MEASURED) {
            onDnsStart()
            currentCoroutineContext().ensureActive()
            if (!networkStillValid()) return HomeCheckOutcome.NetworkChanged
            val answer = dns()
            currentCoroutineContext().ensureActive()
            if (!networkStillValid()) return HomeCheckOutcome.NetworkChanged
            dnsBusy = answer.any { it.busy }
            if (dnsBusy) null else HomeDnsSummary.from(answer)
        } else null
        return HomeCheckOutcome.Completed(result, best, dnsBusy)
    }
}
