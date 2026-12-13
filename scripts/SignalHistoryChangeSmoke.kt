package com.doxaiz.netoptimizer.core.cellular

fun main() {
    var cases = 0
    for (before in -160..-30) for (after in -160..-30) {
        val readings = listOf(SignalObservation(1_000, before, "4G"), SignalObservation(4_000, after, "4G"))
        check(SignalHistory.latestChange(readings, 4_000) == after - before)
        check(SignalHistory.latestChange(readings, 19_001) == null)
        cases++
    }
    val first = SignalObservation(1_000, -100, "4G")
    val next = SignalObservation(4_000, -95, "4G")
    check(SignalHistory.latestChange(listOf(first, next), 19_000) == 5)
    check(SignalHistory.latestChange(listOf(first, next.copy(technology = "5G")), 4_000) == null)
    check(SignalHistory.latestChange(listOf(first, next.copy(atMs = 10_001)), 10_001) == null)
    check(SignalHistory.latestChange(listOf(first, SignalObservation(2_000, null, "4G"), next), 4_000) == null)
    check(SignalHistory.latestChange(listOf(first, next.copy(rsrp = -20)), 4_000) == null)
    check(SignalHistory.latestChange(listOf(first, next), 3_999) == null)
    println("$cases pairs: signed signal change and expiration checked; gaps, missing data and technology changes hidden")
    println("Synthetic polls only: does not establish cell identity, signal freshness at the modem or effect on speed")
}
