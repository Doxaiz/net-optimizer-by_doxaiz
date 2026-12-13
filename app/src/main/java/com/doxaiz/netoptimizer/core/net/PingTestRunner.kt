package com.doxaiz.netoptimizer.core.net

import com.doxaiz.netoptimizer.core.traffic.BoundedTrafficQueries
import kotlinx.coroutines.withTimeoutOrNull

internal sealed interface PingTestOutcome<out T> {
    data class Value<T>(val value: T) : PingTestOutcome<T>
    data object Busy : PingTestOutcome<Nothing>
    data object TimedOut : PingTestOutcome<Nothing>
}

/** Holds a slot until the entire probe and its callback cleanup actually return. */
internal class PingTestRunner(maxOutstanding: Int) {
    private val workers = BoundedTrafficQueries(maxOutstanding)

    suspend fun <T> run(timeoutMs: Long, work: suspend () -> T): PingTestOutcome<T> {
        require(timeoutMs > 0)
        return withTimeoutOrNull(timeoutMs) {
            workers.run<PingTestOutcome<T>>(onFull = { PingTestOutcome.Busy }) { PingTestOutcome.Value(work()) }
        } ?: PingTestOutcome.TimedOut
    }

    companion object {
        /** Includes lookup and network checks, per-attempt time, intervals and scheduling margin. */
        fun budgetMs(attempts: Int, intervalMs: Long): Long {
            require(attempts > 0 && intervalMs in 0..10_000)
            return (30_000L + attempts.toLong() * (intervalMs + 3_000L)).coerceAtMost(600_000L)
        }
    }
}
