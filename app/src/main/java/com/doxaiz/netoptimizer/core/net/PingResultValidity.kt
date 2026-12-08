package com.doxaiz.netoptimizer.core.net

/** Whether a completed TCP series can be displayed. Other statuses are never measurements. */
internal enum class PingResultValidity { MEASURED, NO_RESPONSE, INVALID }

internal fun PingResult.validity(): PingResultValidity {
    if (status != PingStatus.COMPLETED || attemptsMade <= 0 || successfulAttempts !in 0..attemptsMade)
        return PingResultValidity.INVALID
    return when {
        successfulAttempts == 0 && avgMs == -1 -> PingResultValidity.NO_RESPONSE
        successfulAttempts > 0 && avgMs >= 0 -> PingResultValidity.MEASURED
        else -> PingResultValidity.INVALID
    }
}
