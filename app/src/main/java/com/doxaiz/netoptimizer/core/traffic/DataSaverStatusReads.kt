package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/** A stalled vendor Binder call may outlive the caller; it retains its worker slot. */
internal class DataSaverStatusReads(maxOutstanding: Int, private val timeoutMs: Long) {
    init { require(timeoutMs > 0) }
    private val workers = BoundedTrafficQueries(maxOutstanding)

    suspend fun read(block: () -> DataSaverStatus): DataSaverStatus {
        currentCoroutineContext().ensureActive()
        return try {
            withTimeoutOrNull(timeoutMs) { workers.run(onFull = { DataSaverStatus.UNKNOWN }) { block() } }
                ?: DataSaverStatus.UNKNOWN
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            DataSaverStatus.UNKNOWN
        }
    }
}

internal object BoundedDataSaverStatusReads {
    val reads = DataSaverStatusReads(maxOutstanding = 2, timeoutMs = 3_000)
}
