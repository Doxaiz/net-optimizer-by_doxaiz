package com.doxaiz.netoptimizer.ui.home

import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingResultValidity
import com.doxaiz.netoptimizer.core.net.validity

/** Values describe successful TCP handshakes only, never packet loss or game-server ping. */
internal data class HomeLatencyDetails(
    val spread: String?,
    val distribution: String?,
    val partialNotice: String?
)

internal fun homeLatencyDetails(result: PingResult): HomeLatencyDetails? {
    if (result.validity() != PingResultValidity.MEASURED) return null
    val spread = result.jitterMs.takeIf { result.successfulAttempts >= 2 && it >= 0 }
        ?.let { "Разница соседних успешных ответов: в среднем $it мс." }
    val distribution = if (result.successfulAttempts >= 3 && result.medianMs != null && result.maximumMs != null)
        "Медиана: ${result.medianMs} мс · максимум: ${result.maximumMs} мс." else null
    val partial = if (result.successfulAttempts < result.attemptsMade)
        "Ответили не все TCP-попытки; это не потеря пакетов." else null
    return HomeLatencyDetails(spread, distribution, partial)
}
