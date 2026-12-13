package com.doxaiz.netoptimizer.core.session

import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingResultValidity
import com.doxaiz.netoptimizer.core.net.PingStatus
import com.doxaiz.netoptimizer.core.net.validity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal enum class SessionProbeAction {
    RECORD, RETRY_DNS, PAUSE_BATTERY, PAUSE_NETWORK, PAUSE_NETWORK_CHECK, PAUSE_BUSY, PAUSE_TIMEOUT, PAUSE_INVALID, PAUSE_ERROR
}

internal data class SessionProbeOutcome(val action: SessionProbeAction, val result: PingResult? = null)

/** An interrupted, malformed or failed probe must never silently keep a session running. */
internal object SessionProbePolicy {
    suspend fun run(probe: suspend () -> PingResult): SessionProbeOutcome {
        val result = try {
            probe()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            return SessionProbeOutcome(SessionProbeAction.PAUSE_ERROR)
        }
        currentCoroutineContext().ensureActive()
        val action = when (result.status) {
            PingStatus.BUSY -> SessionProbeAction.PAUSE_BUSY
            PingStatus.TIMED_OUT -> SessionProbeAction.PAUSE_TIMEOUT
            PingStatus.LOW_BATTERY -> SessionProbeAction.PAUSE_BATTERY
            PingStatus.NO_CELLULAR, PingStatus.NETWORK_CHANGED -> SessionProbeAction.PAUSE_NETWORK
            PingStatus.NETWORK_CHECK_UNAVAILABLE -> SessionProbeAction.PAUSE_NETWORK_CHECK
            PingStatus.RESOLUTION_FAILED -> SessionProbeAction.RETRY_DNS
            PingStatus.COMPLETED -> if (result.validity() == PingResultValidity.INVALID)
                SessionProbeAction.PAUSE_INVALID else SessionProbeAction.RECORD
        }
        return SessionProbeOutcome(action, result)
    }
}
