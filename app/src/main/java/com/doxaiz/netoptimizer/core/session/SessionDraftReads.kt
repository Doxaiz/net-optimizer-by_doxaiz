package com.doxaiz.netoptimizer.core.session

import com.doxaiz.netoptimizer.core.traffic.BoundedTrafficQueries
import kotlinx.coroutines.withTimeoutOrNull

internal sealed interface SessionDraftReadResult<out T> {
    data class Value<T>(val value: T) : SessionDraftReadResult<T>
    data object Busy : SessionDraftReadResult<Nothing>
    data object TimedOut : SessionDraftReadResult<Nothing>
}

/** Reads can outlive cancellation; slots are released only when the work really returns. */
internal class SessionDraftReads(maxOutstanding: Int, private val timeoutMs: Long) {
    init { require(timeoutMs > 0) }
    private val queries = BoundedTrafficQueries(maxOutstanding)
    suspend fun <T> read(block: suspend () -> T): SessionDraftReadResult<T> =
        withTimeoutOrNull(timeoutMs) {
            queries.run<SessionDraftReadResult<T>>(onFull = { SessionDraftReadResult.Busy }) {
                SessionDraftReadResult.Value(block())
            }
        } ?: SessionDraftReadResult.TimedOut
}

internal object BoundedSessionDraftReads {
    val reads = SessionDraftReads(maxOutstanding = 2, timeoutMs = 5_000)
}
