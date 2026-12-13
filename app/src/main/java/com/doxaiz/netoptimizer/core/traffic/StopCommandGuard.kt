package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal enum class StopCommandResult { SENT, FAILED, BACKGROUND, NETWORK_UNKNOWN_OR_CHANGED, PROTECTED_OR_CHANGED, SHIZUKU_UNAVAILABLE }

/** Fail closed before an explicitly confirmed stop command. Network reads may time out. */
internal object StopCommandGuard {
    suspend fun <T : Any> run(
        expectedNetwork: T,
        foreground: () -> Boolean,
        currentNetwork: suspend () -> T?,
        revalidate: suspend () -> Boolean,
        shizukuReady: () -> Boolean,
        send: suspend () -> Boolean
    ): StopCommandResult {
        currentCoroutineContext().ensureActive()
        if (!foreground()) return StopCommandResult.BACKGROUND
        val actual = currentNetwork()
        currentCoroutineContext().ensureActive()
        if (!foreground()) return StopCommandResult.BACKGROUND
        if (actual == null || actual != expectedNetwork) return StopCommandResult.NETWORK_UNKNOWN_OR_CHANGED
        val stillAllowed = revalidate()
        currentCoroutineContext().ensureActive()
        if (!stillAllowed) return StopCommandResult.PROTECTED_OR_CHANGED
        if (!foreground()) return StopCommandResult.BACKGROUND
        val finalNetwork = currentNetwork()
        currentCoroutineContext().ensureActive()
        if (!foreground()) return StopCommandResult.BACKGROUND
        if (finalNetwork == null || finalNetwork != expectedNetwork) return StopCommandResult.NETWORK_UNKNOWN_OR_CHANGED
        if (!shizukuReady()) return StopCommandResult.SHIZUKU_UNAVAILABLE
        val sent = send()
        currentCoroutineContext().ensureActive()
        return if (sent) StopCommandResult.SENT else StopCommandResult.FAILED
    }
}
