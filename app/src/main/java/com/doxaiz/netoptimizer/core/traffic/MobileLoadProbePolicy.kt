package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Never crash the screen or publish a late result when a vendor call fails or ignores cancellation. */
internal object MobileLoadProbePolicy {
    suspend fun run(probe: suspend () -> MobileLoadResult): MobileLoadResult {
        val result = try {
            probe()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            return MobileLoadResult.Failure(MobileLoadFailure.COUNTERS_UNAVAILABLE)
        }
        currentCoroutineContext().ensureActive()
        return result
    }
}
