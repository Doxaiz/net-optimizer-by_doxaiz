package com.doxaiz.netoptimizer.core.traffic

fun main() {
    val apps = listOf(
        AppTraffic(1, "Музыка", listOf("a.music"), 10, 2, false),
        AppTraffic(2, "Общий UID", listOf("b.first", "b.second"), 5, 7, true),
        AppTraffic(-5, "Раздача", emptyList(), 0, 0, true))
    check(TrafficRanking.visibleTotals(apps) == VisibleTrafficTotals(3, 15, 9))
    check(TrafficRanking.visibleTotals(TrafficRanking.search(apps, "second")) == VisibleTrafficTotals(1, 5, 7))
    check(TrafficRanking.visibleTotals(emptyList()) == VisibleTrafficTotals(0, 0, 0))
    check(TrafficRanking.visibleTotals(listOf(apps[0].copy(rxBytes = -1))) == null)
    check(TrafficRanking.visibleTotals(listOf(apps[0].copy(txBytes = Long.MAX_VALUE))) == null)
    check(TrafficRanking.visibleTotals(listOf(apps[0].copy(rxBytes = Long.MAX_VALUE - 1), apps[1])) == null)
    check(TrafficRanking.hiddenSelectionCount(setOf("a.music", "b.first"), listOf(apps[1])) == 1)
    val many = List(100_000) { AppTraffic(it, "App $it", listOf("pkg.$it"), it.toLong(), 1, false) }
    check(TrafficRanking.visibleTotals(many) == VisibleTrafficTotals(100_000, 4_999_950_000, 100_000))
    check(TrafficRanking.search(many, "pkg.99999").single().uid == 99_999)
    println("Traffic: visible UID totals, search, shared UIDs, overflow, hidden selections and 100,000 synthetic rows checked")
    println("Synthetic JVM data only: no Android NetworkStats or mobile counters read")
}
