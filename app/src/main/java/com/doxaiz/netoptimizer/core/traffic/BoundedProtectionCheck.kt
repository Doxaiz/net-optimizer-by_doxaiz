package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/** Fail closed if role checks stall, fail or cannot acquire a worker. */
internal class BoundedProtectionCheck(private val workers: BoundedTrafficQueries, private val timeoutMs: Long) {
    init { require(timeoutMs > 0) }

    suspend fun allows(check: suspend () -> Boolean): Boolean {
        currentCoroutineContext().ensureActive()
        return try {
            withTimeoutOrNull(timeoutMs) { workers.run(onFull = { false }, work = check) } ?: false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            false
        }
    }
}
