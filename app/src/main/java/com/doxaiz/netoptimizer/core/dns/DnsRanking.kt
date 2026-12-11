package com.doxaiz.netoptimizer.core.dns

/** A short unencrypted UDP test is descriptive, not a ranking of providers overall. */
internal object DnsRanking {
    fun responseCountOrNull(server: DnsServer): Int? = server.answered?.takeIf { it in 0..DnsSamples.ATTEMPTS }

    /** Do not display a median when its response count is missing or impossible. */
    fun medianOrNull(server: DnsServer): Int? = server.ms.takeIf {
        it >= 0 && responseCountOrNull(server)?.let { count -> count >= DnsSamples.MIN_ANSWERS } == true
    }

    /** Return every tied minimum, preserving rows even when names are identical. */
    fun fastestIndices(servers: List<DnsServer>): Set<Int> {
        val valid = servers.mapIndexedNotNull { index, server -> medianOrNull(server)?.let { index to it } }
        val best = valid.minOfOrNull { it.second } ?: return emptySet()
        return valid.filter { it.second == best }.mapTo(mutableSetOf()) { it.first }
    }
}
