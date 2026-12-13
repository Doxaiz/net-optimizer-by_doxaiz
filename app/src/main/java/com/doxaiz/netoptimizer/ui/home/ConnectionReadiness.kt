package com.doxaiz.netoptimizer.ui.home

import com.doxaiz.netoptimizer.core.net.NetworkConditionQueries

internal data class ConnectionReadiness(
    val mobileSelected: Boolean,
    val fineLocation: Boolean,
    val locationEnabled: Boolean?
)

/** The slot remains occupied until a timed-out Android settings read actually returns. */
internal class ConnectionReadinessQueries(maxOutstanding: Int, timeoutMs: Long) {
    private val queries = NetworkConditionQueries(maxOutstanding, timeoutMs)
    suspend fun read(block: suspend () -> ConnectionReadiness): ConnectionReadiness? = queries.read(block)
}

internal object BoundedConnectionReadiness {
    val queries = ConnectionReadinessQueries(maxOutstanding = 2, timeoutMs = 3_000)
}
