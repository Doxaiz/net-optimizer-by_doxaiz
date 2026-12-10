package com.doxaiz.netoptimizer.core.net

/** Whether a completed TCP series can be displayed. Other statuses are never measurements. */
internal enum class PingResultValidity { MEASURED, NO_RESPONSE, INVALID }

internal fun PingResult.validity(): PingResultValidity {
    if (status != PingStatus.COMPLETED || attemptsMade <= 0 || successfulAttempts !in 0..attemptsMade)
        return PingResultValidity.INVALID
    val failures = attemptsMade - successfulAttempts
    if (lossPercent != (failures.toLong() * 100 / attemptsMade).toInt()) return PingResultValidity.INVALID
    if (successfulAttempts < 2 && jitterMs != -1 || successfulAttempts >= 2 && jitterMs < 0)
        return PingResultValidity.INVALID
    // Optional distribution values must be a coherent pair over successful attempts.
    if ((medianMs == null) != (maximumMs == null)) return PingResultValidity.INVALID
    if (medianMs != null && maximumMs != null &&
        (successfulAttempts < 3 || medianMs < 0 || maximumMs < medianMs || maximumMs < avgMs))
        return PingResultValidity.INVALID
    return when {
        successfulAttempts == 0 && avgMs == -1 -> PingResultValidity.NO_RESPONSE
        successfulAttempts > 0 && avgMs >= 0 -> PingResultValidity.MEASURED
        else -> PingResultValidity.INVALID
    }
}
