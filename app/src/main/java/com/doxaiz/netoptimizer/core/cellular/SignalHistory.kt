package com.doxaiz.netoptimizer.core.cellular

/** Poll snapshots, not guaranteed to be fresh modem measurements. Null marks an unavailable reading. */
data class SignalObservation(val atMs: Long, val rsrp: Int?, val technology: String?)

/** Counts UI poll observations, not distinct modem measurements, cells or SIMs. */
data class SignalPollCounts(val total: Int, val lte: Int, val nr: Int, val unavailable: Int)

object SignalHistory {
    const val WINDOW_MS = 120_000L
    const val MAX_POINTS = 42
    private const val MAX_JOIN_GAP_MS = 9_000L

    fun append(previous: List<SignalObservation>, atMs: Long, rsrp: Int, technology: String): List<SignalObservation> {
        if (atMs < 0 || (previous.isNotEmpty() && atMs <= previous.last().atMs)) return previous
        val validTechnology = technology.takeIf { it == "4G" || it == "5G" }
        val value = rsrp.takeIf { it in -160..-30 && validTechnology != null }
        return trim(previous + SignalObservation(atMs, value, validTechnology), atMs).takeLast(MAX_POINTS)
    }

    fun trim(previous: List<SignalObservation>, nowMs: Long): List<SignalObservation> =
        previous.filter { it.atMs >= 0 && it.atMs <= nowMs && nowMs - it.atMs <= WINDOW_MS }.takeLast(MAX_POINTS)

    /** Uses the exact visible, bounded time window; invalid values count as unavailable. */
    fun pollCounts(points: List<SignalObservation>, nowMs: Long): SignalPollCounts? {
        val visible = trim(points, nowMs)
        if (visible.isEmpty()) return null
        val lte = visible.count { it.technology == "4G" && it.rsrp?.let { value -> value in -160..-30 } == true }
        val nr = visible.count { it.technology == "5G" && it.rsrp?.let { value -> value in -160..-30 } == true }
        return SignalPollCounts(visible.size, lte, nr, visible.size - lte - nr)
    }

    /** Describe the latest poll, not the last successful value from an earlier poll. */
    fun latestLabel(points: List<SignalObservation>, nowMs: Long): String? {
        val newest = points.lastOrNull() ?: return null
        if (newest.atMs < 0 || newest.atMs > nowMs) return null
        val ageSeconds = (nowMs - newest.atMs) / 1_000
        val value = newest.rsrp?.takeIf { it in -160..-30 }
        val technology = newest.technology?.takeIf { it == "4G" || it == "5G" }
        val reading = if (value != null && technology != null) "$technology · $value дБм" else "нет данных"
        return "Последний опрос: $ageSeconds с назад · $reading"
    }

    /** Adjacent poll values only; this does not establish a common cell or data SIM. */
    fun latestChange(points: List<SignalObservation>, nowMs: Long): Int? {
        if (points.size < 2) return null
        val first = points[points.lastIndex - 1]
        val second = points.last()
        if (first.atMs < 0 || second.atMs > nowMs || nowMs - second.atMs > SignalFreshness.MAX_POLL_AGE_MS ||
            !canConnect(first, second) || second.technology !in listOf("4G", "5G")) return null
        val before = first.rsrp?.takeIf { it in -160..-30 } ?: return null
        val after = second.rsrp?.takeIf { it in -160..-30 } ?: return null
        return after - before
    }

    /** Ranges are kept separate: LTE and 5G observations are not a single continuous series. */
    fun rangesByTechnology(points: List<SignalObservation>): Map<String, IntRange> =
        listOf("4G", "5G").mapNotNull { technology ->
            val values = points.filter { it.technology == technology }.mapNotNull { it.rsrp?.takeIf { value -> value in -160..-30 } }
            if (values.isEmpty()) null else technology to (values.minOrNull()!!..values.maxOrNull()!!)
        }.toMap()

    fun canConnect(first: SignalObservation, second: SignalObservation): Boolean =
        first.rsrp != null && first.rsrp in -160..-30 && second.rsrp != null && second.rsrp in -160..-30 &&
            first.technology in listOf("4G", "5G") && first.technology == second.technology && second.atMs > first.atMs &&
            second.atMs - first.atMs <= MAX_JOIN_GAP_MS
}
