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
    val inaccessible = object : AbstractList<AppTraffic>() {
        override val size: Int get() = error("empty selection must not inspect history")
        override fun get(index: Int): AppTraffic = error("empty selection must not read history")
    }
    check(TrafficRanking.hiddenSelectionCount(emptySet(), inaccessible) == 0)
    val random = java.util.Random(81)
    repeat(5_000) {
        val visible = List(random.nextInt(60)) { index ->
            AppTraffic(index, "A", List(random.nextInt(5)) { "pkg.${random.nextInt(40)}" }, 0, 0, false)
        }
        val selected = List(random.nextInt(30)) { "pkg.${random.nextInt(50)}" }.toSet()
        val reference = visible.flatMap { it.packageNames }.toSet()
        check(TrafficRanking.hiddenSelectionCount(selected, visible) == selected.count { it !in reference })
    }
    val many = List(100_000) { AppTraffic(it, "App $it", listOf("pkg.$it"), it.toLong(), 1, false) }
    check(TrafficRanking.visibleTotals(many) == VisibleTrafficTotals(100_000, 4_999_950_000, 100_000))
    check(TrafficRanking.search(many, "pkg.99999").single().uid == 99_999)
    println("Traffic: visible UID totals, search, shared UIDs, overflow, 5,000 randomized hidden selections and 100,000 synthetic rows checked")
    println("Synthetic JVM data only: no Android NetworkStats or mobile counters read")
}
