package com.doxaiz.netoptimizer.core.net

import org.junit.Assert.*
import org.junit.Test

class PingTestRunnerTest {
    @Test fun budgetUsesAttemptsAndIntervalsWithAnUpperLimit() {
        assertEquals(48_000L, PingTestRunner.budgetMs(6, 0))
        assertEquals(54_000L, PingTestRunner.budgetMs(6, 1_000))
        assertEquals(600_000L, PingTestRunner.budgetMs(Int.MAX_VALUE, 10_000))
        for ((attempts, interval) in listOf(0 to 0L, -1 to 0L, 1 to -1L, 1 to 10_001L)) {
            try { PingTestRunner.budgetMs(attempts, interval); fail("Expected invalid arguments") }
            catch (_: IllegalArgumentException) { }
        }
    }
}
