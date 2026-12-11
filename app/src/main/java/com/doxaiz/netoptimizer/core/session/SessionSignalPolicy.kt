package com.doxaiz.netoptimizer.core.session

/** Persist an operator only when it was polled during this foreground visit, not from an old cache. */
internal object SessionSignalPolicy {
    private const val MAX_OPERATOR_AGE_MS = 15_000L

    fun operatorAtSave(name: String, observedAtMs: Long?, foregroundSinceMs: Long?, nowMs: Long): String {
        if (foregroundSinceMs == null || observedAtMs == null || foregroundSinceMs < 0 ||
            observedAtMs < foregroundSinceMs || nowMs < observedAtMs ||
            nowMs - observedAtMs > MAX_OPERATOR_AGE_MS) return "—"
        return name.takeIf { it.isNotBlank() } ?: "—"
    }
}
