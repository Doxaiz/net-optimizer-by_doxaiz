package com.doxaiz.netoptimizer.ui.components

/** Times are monotonic and local to this app process; they are not wall-clock dates. */
internal object MeasurementAge {
    fun label(completedAtMs: Long?, nowMs: Long): String {
        if (completedAtMs == null || completedAtMs < 0 || nowMs < completedAtMs)
            return "Время проверки неизвестно. Условия сети могли измениться."
        val minutes = (nowMs - completedAtMs) / 60_000
        val elapsed = when {
            minutes == 0L -> "менее минуты назад"
            minutes < 60 -> "$minutes мин назад"
            else -> "${minutes / 60} ч назад"
        }
        return "Проверка завершена $elapsed. Условия сети могли измениться."
    }
}
