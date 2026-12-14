package com.doxaiz.netoptimizer.core.cellular

fun main() {
    var cases = 0
    for (before in -160..-30) for (after in -160..-30) {
        val readings = listOf(SignalObservation(1_000, before, "4G"), SignalObservation(4_000, after, "4G"))
        check(SignalHistory.latestChange(readings, 4_000) == after - before)
        check(SignalHistory.latestChange(readings, 19_001) == null)
        cases++
    }
    for (value in -160..-30) {
        for (tech in listOf("4G", "5G")) {
            val label = SignalStrengthDescription.text(value, tech, SignalFreshnessStatus.FRESH)!!
            val expected = when { value >= -80 -> "высокий"; value >= -95 -> "умеренный"; value >= -105 -> "низкий"; else -> "очень низкий" }
            check(label == "Условный уровень RSRP: $expected. Скорость и пинг по нему не определить.")
            check(SignalStrengthDescription.text(value, tech, SignalFreshnessStatus.STALE_POLL) == null)
            check(SignalStrengthDescription.text(value, tech, SignalFreshnessStatus.STALE_MODEM) == null)
        }
    }
    check(SignalStrengthDescription.text(-29, "4G", SignalFreshnessStatus.FRESH) == null)
    check(SignalStrengthDescription.text(-80, "3G", SignalFreshnessStatus.FRESH) == null)
    val first = SignalObservation(1_000, -100, "4G")
    val next = SignalObservation(4_000, -95, "4G")
    check(SignalHistory.latestChange(listOf(first, next), 19_000) == 5)
    check(SignalHistory.latestChange(listOf(first, next.copy(technology = "5G")), 4_000) == null)
    check(SignalHistory.latestChange(listOf(first, next.copy(atMs = 10_001)), 10_001) == null)
    check(SignalHistory.latestChange(listOf(first, SignalObservation(2_000, null, "4G"), next), 4_000) == null)
    check(SignalHistory.latestChange(listOf(first, next.copy(rsrp = -20)), 4_000) == null)
    check(SignalHistory.latestChange(listOf(first, next), 3_999) == null)
    val mixed = listOf(SignalObservation(1_000, -100, "4G"), SignalObservation(4_000, -95, "5G"),
        SignalObservation(7_000, null, "4G"), SignalObservation(8_000, -10, "5G"), SignalObservation(20_000, -90, "4G"))
    check(SignalHistory.pollCounts(mixed, 10_000) == SignalPollCounts(4, 1, 1, 2))
    check(SignalHistory.pollCounts(mixed, 200_000) == null)
    val repeated = List(50) { SignalObservation(it.toLong(), -100, "4G") }
    check(SignalHistory.pollCounts(repeated, 50) == SignalPollCounts(42, 42, 0, 0))
    println("$cases pairs: signed signal change and expiration checked; gaps, missing data and technology changes hidden")
    println("Synthetic polls only: does not establish cell identity, signal freshness at the modem or effect on speed")
}
