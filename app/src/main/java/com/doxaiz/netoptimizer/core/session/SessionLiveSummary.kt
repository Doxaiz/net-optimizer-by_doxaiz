package com.doxaiz.netoptimizer.core.session

/** Successful TCP-series averages only. No timestamps or failed series are inferred. */
internal data class SessionLiveSummary(val latest: String, val change: String?)

internal object SessionLiveSummaries {
    fun from(progress: SessionProgress): SessionLiveSummary? {
        if (progress.sampleCount <= 0 || progress.history.size > progress.sampleCount) return null
        val latest = progress.history.lastOrNull()?.takeIf { it >= 0 } ?: return null
        val previous = progress.history.dropLast(1).lastOrNull()?.takeIf { it >= 0 }
        val delta = if (progress.sampleCount >= 2 && previous != null) latest.toLong() - previous.toLong() else null
        val change = when {
            delta == null -> null
            delta == 0L -> "Две последние успешные серии: одинаковая средняя задержка."
            delta < 0L -> "Последняя успешная серия ниже предыдущей на ${-delta} мс."
            else -> "Последняя успешная серия выше предыдущей на $delta мс."
        }
        return SessionLiveSummary("Последняя успешная серия: $latest мс. Это не текущий пинг игры.", change)
    }
}

/** Aggregated completed TCP connections, not IP packet loss or a live connectivity status. */
internal fun sessionConnectionSummary(progress: SessionProgress): String? {
    val attempts = progress.attempts
    val failures = progress.failures
    if (attempts <= 0 || failures < 0 || failures > attempts) return null
    return "Успешных TCP-подключений за сессию: ${attempts - failures} из $attempts. Это не потеря пакетов."
}
