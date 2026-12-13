package com.doxaiz.netoptimizer.core.session

import com.doxaiz.netoptimizer.core.traffic.BoundedTrafficQueries
import kotlinx.coroutines.withTimeoutOrNull

internal sealed interface SessionExportResult {
    data class Saved(val count: Int) : SessionExportResult
    data object Busy : SessionExportResult
    data object TimedOut : SessionExportResult
}

/** A cancelled document provider can remain blocked. Its slot is retained through cleanup. */
internal class SessionExportLimiter(private val timeoutMs: Long) {
    init { require(timeoutMs > 0) }
    private val workers = BoundedTrafficQueries(1)

    suspend fun export(write: suspend () -> Int): SessionExportResult = withTimeoutOrNull(timeoutMs) {
        workers.run<SessionExportResult>(onFull = { SessionExportResult.Busy }) {
            SessionExportResult.Saved(write())
        }
    } ?: SessionExportResult.TimedOut
}

/** Shared across screen recreation; do not allow another write while an old provider is stuck. */
internal object SessionExports {
    val limiter = SessionExportLimiter(timeoutMs = 60_000)
}
