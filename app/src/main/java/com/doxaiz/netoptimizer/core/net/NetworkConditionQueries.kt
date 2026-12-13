package com.doxaiz.netoptimizer.core.net

import com.doxaiz.netoptimizer.core.traffic.BoundedTrafficQueries
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/** Limits potentially blocking Android capability reads across the tools and traffic screens. */
internal class NetworkConditionQueries(maxOutstanding: Int, private val timeoutMs: Long) {
    init { require(timeoutMs > 0) }
    private val workers = BoundedTrafficQueries(maxOutstanding)

    suspend fun <T : Any> read(block: suspend () -> T?): T? = try {
        withTimeoutOrNull(timeoutMs) {
            workers.run<T?>(onFull = { null }, work = block)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        currentCoroutineContext().ensureActive()
        null
    }
}

/** A timed-out system call still occupies a slot until the worker and cleanup return. */
internal object BoundedNetworkConditions {
    val queries = NetworkConditionQueries(maxOutstanding = 2, timeoutMs = 3_000)
}
