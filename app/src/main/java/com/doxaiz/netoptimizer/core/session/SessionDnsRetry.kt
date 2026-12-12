package com.doxaiz.netoptimizer.core.session

/** Consecutive address-lookup failures are bounded; a completed TCP series resets them. */
internal class SessionDnsRetry {
    private var failures = 0

    data class Decision(val failures: Int, val retryAfterMs: Long?)

    fun failed(): Decision {
        if (failures < MAX_FAILURES) failures++
        return Decision(failures, when (failures) {
            1 -> 5_000L
            2 -> 10_000L
            else -> null
        })
    }

    fun completedSeries() { failures = 0 }

    companion object { const val MAX_FAILURES = 3 }
}
