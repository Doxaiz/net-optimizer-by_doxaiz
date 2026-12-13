package com.doxaiz.netoptimizer.core.shizuku

import com.doxaiz.netoptimizer.core.traffic.BoundedTrafficQueries
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/** Read-only status commands can block in Binder or while closing a remote process. */
internal class BoundedShizukuRead(maxOutstanding: Int, private val timeoutMs: Long) {
    init { require(timeoutMs > 0) }
    private val workers = BoundedTrafficQueries(maxOutstanding)

    suspend fun <T : Any> read(work: suspend () -> T?): T? = try {
        withTimeoutOrNull(timeoutMs) { workers.run<T?>(onFull = { null }, work = work) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        currentCoroutineContext().ensureActive()
        null
    }
}
