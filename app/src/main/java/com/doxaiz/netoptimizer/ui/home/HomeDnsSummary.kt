package com.doxaiz.netoptimizer.ui.home

import com.doxaiz.netoptimizer.core.dns.DnsRanking
import com.doxaiz.netoptimizer.core.dns.DnsServer

/** Summarizes one short UDP comparison, not the best DNS provider in general. */
internal data class HomeDnsSummary(val medianMs: Int, val names: List<String>) {
    val label: String get() = if (names.size == 1) names.single() else "${names.size} DNS с одинаковой медианой"
    val resultLine: String get() = "DNS: $label · $medianMs мс, не подключён."
    val tileDetail: String get() = "$label · не подключён"

    companion object {
        fun from(servers: List<DnsServer>): HomeDnsSummary? {
            val best = DnsRanking.fastestIndices(servers)
            if (best.isEmpty()) return null
            val winners = servers.filterIndexed { index, _ -> index in best }
            val median = DnsRanking.medianOrNull(winners.first()) ?: return null
            return HomeDnsSummary(median, winners.map { it.name })
        }
    }
}
