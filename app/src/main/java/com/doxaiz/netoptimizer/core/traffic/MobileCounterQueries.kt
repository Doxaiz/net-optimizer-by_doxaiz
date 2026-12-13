package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.withTimeoutOrNull

internal sealed interface MobileCounterQueryResult<out T> {
    data class Value<T>(val value: T) : MobileCounterQueryResult<T>
    data object Busy : MobileCounterQueryResult<Nothing>
    data object TimedOut : MobileCounterQueryResult<Nothing>
}

/** A vendor counter/network call can block after cancellation; hold its slot until it returns. */
internal class MobileCounterQueries(maxOutstanding: Int, private val timeoutMs: Long) {
    init { require(timeoutMs > 0) }
    private val workers = BoundedTrafficQueries(maxOutstanding)

    suspend fun <T> read(block: suspend () -> T): MobileCounterQueryResult<T> = withTimeoutOrNull(timeoutMs) {
        workers.run<MobileCounterQueryResult<T>>(onFull = { MobileCounterQueryResult.Busy }) {
            MobileCounterQueryResult.Value(block())
        }
    } ?: MobileCounterQueryResult.TimedOut
}
