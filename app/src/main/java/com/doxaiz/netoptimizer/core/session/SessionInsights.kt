package com.doxaiz.netoptimizer.core.session

/** Describes stored TCP observations, not ICMP ping or packet loss. */
enum class MetricLevel { GOOD, CAUTION, POOR, UNKNOWN }

/** Summary of stored successful series, not individual packets or a current speed. */
data class SessionHistoryRange(val count: Int, val latestMs: Int, val minimumMs: Int, val maximumMs: Int)

object SessionInsights {
    fun latencyLevel(ms: Int): MetricLevel = when {
        ms < 0 -> MetricLevel.UNKNOWN
        ms <= 80 -> MetricLevel.GOOD
        ms <= 150 -> MetricLevel.CAUTION
        else -> MetricLevel.POOR
    }

    fun failureLevel(percent: Int): MetricLevel = when (percent) {
        0 -> MetricLevel.GOOD
        in 1..10 -> MetricLevel.CAUTION
        in 11..100 -> MetricLevel.POOR
        else -> MetricLevel.UNKNOWN
    }

    fun latencyExplanation(ms: Int): String = when (latencyLevel(ms)) {
        MetricLevel.GOOD -> "Быстрое TCP-подключение к выбранному сайту."
        MetricLevel.CAUTION -> "Задержка заметна; для игр результат может отличаться."
        MetricLevel.POOR -> "Высокая задержка до сайта; на результат влияет и сам сайт."
        MetricLevel.UNKNOWN -> "Нет данных о задержке."
    }

    /** A and B can have different conditions; returns a numeric difference only. */
    fun latencyDifference(first: Int, second: Int): Long? =
        if (first < 0 || second < 0) null else second.toLong() - first.toLong()

    fun formatDuration(seconds: Long): String {
        if (seconds < 0) return "—"
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hours > 0) "%d ч %02d мин %02d с".format(hours, minutes, secs)
        else "%d мин %02d с".format(minutes, secs)
    }

    /** Uses the same bounded valid tail as the graph; missing values stay unknown. */
    fun historyRange(values: List<Int>): SessionHistoryRange? {
        val valid = values.takeLast(120).filter { it >= 0 }
        if (valid.isEmpty()) return null
        return SessionHistoryRange(valid.size, valid.last(), valid.min(), valid.max())
    }

    /** Stored series consists of successful batch averages; it has no timestamps or failed batches. */
    fun historyValues(encoded: String): List<Int> {
        // Walk backward until the visible tail is complete. Legacy rows can be
        // very large; parsing their older values on the UI thread adds no data.
        val recent = java.util.ArrayDeque<Int>(120)
        var end = encoded.length
        while (end >= 0 && recent.size < 120) {
            val separator = encoded.lastIndexOf(',', end - 1)
            val value = encoded.substring(separator + 1, end).trim().toIntOrNull()
            if (value != null && value >= 0) recent.addFirst(value)
            if (separator < 0) break
            end = separator
        }
        return recent.toList()
    }
}
