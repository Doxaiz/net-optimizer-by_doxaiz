package com.doxaiz.netoptimizer.core.traffic

import org.junit.Assert.assertEquals
import org.junit.Test

class TrafficRankingTest {
    private fun app(uid: Int, total: Long, outside: Long?) = AppTraffic(uid, "App $uid", listOf("org.example.app$uid"), total, 0, false, outside)

    @Test fun totalsUseAllBytesAndDeterministicTies() {
        val apps = listOf(app(3, 10, null), app(2, 20, 1), app(1, 20, 0))
        assertEquals(listOf(1, 2, 3), TrafficRanking.sort(apps, TrafficSort.TOTAL).map { it.uid })
    }

    @Test fun directionsAreIndependentOfTotalAndRemainDeterministic() {
        val apps = listOf(
            AppTraffic(10, "Upload", listOf("a"), 5, 100, false),
            AppTraffic(3, "Download", listOf("b"), 200, 10, false),
            AppTraffic(2, "Shared", listOf("c", "d"), 200, 10, true),
            AppTraffic(-5, "Tethering", emptyList(), 0, 0, true)
        )
        assertEquals(listOf(2, 3, 10, -5), TrafficRanking.sort(apps, TrafficSort.RECEIVED).map { it.uid })
        assertEquals(listOf(10, 2, 3, -5), TrafficRanking.sort(apps, TrafficSort.SENT).map { it.uid })
        assertEquals(listOf("c", "d"), TrafficRanking.sort(apps, TrafficSort.SENT)[1].packageNames)
        assertEquals(emptyList<Int>(), TrafficRanking.sort(emptyList(), TrafficSort.SENT).map { it.uid })
    }

    @Test fun historySearchUsesNamesAndAllSharedPackagesWithoutChangingOrder() {
        val apps = listOf(
            AppTraffic(1, "Музыка", listOf("example.player"), 10, 0, false),
            AppTraffic(2, "Общий UID", listOf("example.first", "example.SECOND"), 5, 0, true),
            AppTraffic(-5, "Раздача", emptyList(), 1, 0, true)
        )
        assertEquals(apps, TrafficRanking.search(apps, "  "))
        assertEquals(listOf(1), TrafficRanking.search(apps, " МУЗЫ ").map { it.uid })
        assertEquals(listOf(2), TrafficRanking.search(apps, "second").map { it.uid })
        assertEquals(listOf(1, 2), TrafficRanking.search(apps, "EXAMPLE").map { it.uid })
        assertEquals(listOf(-5), TrafficRanking.search(apps, "раздача").map { it.uid })
        assertEquals(emptyList<Int>(), TrafficRanking.search(apps, "missing").map { it.uid })
        assertEquals(emptyList<Int>(), TrafficRanking.search(emptyList(), "app").map { it.uid })
    }

    @Test fun hiddenSelectionsAreCountedAfterSearchOrProtectionFilter() {
        val apps = listOf(
            AppTraffic(1, "One", listOf("example.one"), 10, 0, false),
            AppTraffic(2, "Shared", listOf("example.two", "example.three"), 5, 0, true)
        )
        val selected = setOf("example.one", "example.two")
        assertEquals(0, TrafficRanking.hiddenSelectionCount(selected, apps))
        assertEquals(1, TrafficRanking.hiddenSelectionCount(selected, TrafficRanking.search(apps, "shared")))
        assertEquals(2, TrafficRanking.hiddenSelectionCount(selected, emptyList()))
        assertEquals(0, TrafficRanking.hiddenSelectionCount(emptySet(), emptyList()))
    }

    @Test fun hiddenSelectionsMatchReferenceForSharedAndDuplicatePackages() {
        val random = java.util.Random(91)
        repeat(1_000) {
            val rows = List(random.nextInt(50)) { index ->
                AppTraffic(index, "App", List(random.nextInt(5)) { "pkg.${random.nextInt(30)}" }, 0, 0, false)
            }
            val selected = List(random.nextInt(20)) { "pkg.${random.nextInt(40)}" }.toSet()
            val visible = rows.flatMap { it.packageNames }.toSet()
            assertEquals(selected.count { it !in visible }, TrafficRanking.hiddenSelectionCount(selected, rows))
        }
    }

    @Test fun visibleTotalsCountUidRowsAndRejectInvalidOrOverflowedValues() {
        val rows = listOf(AppTraffic(1, "One", listOf("a"), 10, 2, false),
            AppTraffic(2, "Shared", listOf("b", "c"), 5, 7, true))
        assertEquals(VisibleTrafficTotals(2, 15, 9), TrafficRanking.visibleTotals(rows))
        assertEquals(VisibleTrafficTotals(0, 0, 0), TrafficRanking.visibleTotals(emptyList()))
        assertEquals(null, TrafficRanking.visibleTotals(listOf(rows[0].copy(rxBytes = -1))))
        assertEquals(null, TrafficRanking.visibleTotals(listOf(rows[0].copy(txBytes = Long.MAX_VALUE))))
        assertEquals(null, TrafficRanking.visibleTotals(listOf(rows[0].copy(rxBytes = Long.MAX_VALUE - 1), rows[1])))
        assertEquals(VisibleTrafficTotals(1, 5, 7), TrafficRanking.visibleTotals(TrafficRanking.search(rows, "shared")))
    }

    @Test fun unavailableStateComesAfterKnownZeroAndKnownNonzero() {
        val apps = listOf(app(4, 1000, null), app(3, 100, 0), app(2, 40, 20), app(1, 50, 20))
        assertEquals(listOf(1, 2, 3, 4), TrafficRanking.sort(apps, TrafficSort.OUTSIDE_FOREGROUND).map { it.uid })
        assertEquals(emptyList<Int>(), TrafficRanking.sort(emptyList(), TrafficSort.OUTSIDE_FOREGROUND).map { it.uid })
    }
}
