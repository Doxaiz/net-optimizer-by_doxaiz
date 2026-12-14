package com.doxaiz.netoptimizer.core.session

import com.doxaiz.netoptimizer.core.net.NetworkConditionQueries

/** Shared process-wide limit: cancellation does not free a slot until the system call returns. */
internal class SessionRuntimeChecks(maxOutstanding: Int, timeoutMs: Long) {
    private val queries = NetworkConditionQueries(maxOutstanding, timeoutMs)

    suspend fun <T : Any> sameNetwork(guard: SessionNetworkGuard<T>, current: suspend () -> T?): Boolean {
        val network = queries.read(current)
        // The callback may invalidate the guard while the system read is in progress.
        return guard.valid(network)
    }

    suspend fun batteryOk(read: suspend () -> Boolean?): Boolean? = queries.read(read)
}

internal object BoundedSessionRuntimeChecks {
    val checks = SessionRuntimeChecks(maxOutstanding = 2, timeoutMs = 3_000)
}
