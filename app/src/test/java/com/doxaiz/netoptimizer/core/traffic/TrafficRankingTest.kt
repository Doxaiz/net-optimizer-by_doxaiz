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

    @Test fun unavailableStateComesAfterKnownZeroAndKnownNonzero() {
        val apps = listOf(app(4, 1000, null), app(3, 100, 0), app(2, 40, 20), app(1, 50, 20))
        assertEquals(listOf(1, 2, 3, 4), TrafficRanking.sort(apps, TrafficSort.OUTSIDE_FOREGROUND).map { it.uid })
        assertEquals(emptyList<Int>(), TrafficRanking.sort(emptyList(), TrafficSort.OUTSIDE_FOREGROUND).map { it.uid })
    }
}
