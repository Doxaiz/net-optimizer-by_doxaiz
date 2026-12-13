package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.withTimeoutOrNull

internal sealed interface ManualTargetsResult {
    data class Ready(val apps: List<StopTarget>) : ManualTargetsResult
    data object Unavailable : ManualTargetsResult
    data object Busy : ManualTargetsResult
}

/** A stalled package/role lookup is not an empty list and must not bypass protection checks. */
internal class ManualTargetsLoader(private val workers: BoundedTrafficQueries, private val timeoutMs: Long) {
    init { require(timeoutMs > 0) }

    suspend fun load(read: suspend () -> List<StopTarget>?): ManualTargetsResult = withTimeoutOrNull(timeoutMs) {
        workers.run<ManualTargetsResult>(
            onFull = { ManualTargetsResult.Busy },
            work = { read()?.let(ManualTargetsResult::Ready) ?: ManualTargetsResult.Unavailable }
        )
    } ?: ManualTargetsResult.Busy
}
