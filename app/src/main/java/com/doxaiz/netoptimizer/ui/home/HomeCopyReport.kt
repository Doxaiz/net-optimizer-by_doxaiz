package com.doxaiz.netoptimizer.ui.home

import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingResultValidity
import com.doxaiz.netoptimizer.core.net.validity

/** No SIM, location, operator, network identifiers or DNS results are included. */
internal fun homeCopyReport(result: PingResult, completedAtMs: Long?, nowMs: Long): String? {
    if (result.validity() != PingResultValidity.MEASURED) return null
    val age = if (completedAtMs == null || completedAtMs < 0 || nowMs < completedAtMs) "возраст неизвестен"
        else {
            val minutes = (nowMs - completedAtMs) / 60_000
            if (minutes == 0L) "менее минуты назад" else "$minutes мин назад"
        }
    val details = homeLatencyDetails(result)
    return buildString {
        appendLine("Проверка связи · сайт ${result.target.name}")
        appendLine("Среднее TCP-подключение: ${result.avgMs} мс · ответов ${result.successfulAttempts}/${result.attemptsMade}")
        details?.distribution?.let { appendLine(it) }
        details?.spread?.let { appendLine(it) }
        details?.partialNotice?.let { appendLine(it) }
        appendLine("Замер: $age.")
        append("Это TCP до сайта, не пинг игры. Условия сети могли измениться.")
    }
}
