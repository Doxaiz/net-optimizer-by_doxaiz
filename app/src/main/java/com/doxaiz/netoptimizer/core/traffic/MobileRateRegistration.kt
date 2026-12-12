package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

/** Retry a failed system callback registration without fabricating live readings. */
internal object MobileRateRegistration {
    suspend fun <T : Any> await(
        retryMs: Long = 5_000,
        register: () -> T?,
        onUnavailable: suspend () -> Unit
    ): T {
        require(retryMs > 0)
        while (true) {
            currentCoroutineContext().ensureActive()
            val registered = register()
            if (registered != null) return registered
            onUnavailable()
            delay(retryMs)
        }
    }
}
