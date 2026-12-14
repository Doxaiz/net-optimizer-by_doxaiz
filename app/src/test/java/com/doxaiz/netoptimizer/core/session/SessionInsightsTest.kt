package com.doxaiz.netoptimizer.core.session

import org.junit.Assert.*
import org.junit.Test

class SessionInsightsTest {
    @Test fun latencyCategoriesHandleBoundsAndMissingValues() {
        assertEquals(MetricLevel.UNKNOWN, SessionInsights.latencyLevel(-1))
        assertEquals(MetricLevel.GOOD, SessionInsights.latencyLevel(0))
        assertEquals(MetricLevel.GOOD, SessionInsights.latencyLevel(80))
        assertEquals(MetricLevel.CAUTION, SessionInsights.latencyLevel(81))
        assertEquals(MetricLevel.CAUTION, SessionInsights.latencyLevel(150))
        assertEquals(MetricLevel.POOR, SessionInsights.latencyLevel(151))
    }

    @Test fun failedConnectionsAreNotConfusedWithPacketLoss() {
        assertEquals(MetricLevel.UNKNOWN, SessionInsights.failureLevel(-1))
        assertEquals(MetricLevel.GOOD, SessionInsights.failureLevel(0))
        assertEquals(MetricLevel.CAUTION, SessionInsights.failureLevel(10))
        assertEquals(MetricLevel.POOR, SessionInsights.failureLevel(11))
        assertEquals(MetricLevel.POOR, SessionInsights.failureLevel(100))
        assertEquals(MetricLevel.UNKNOWN, SessionInsights.failureLevel(101))
    }

    @Test fun differenceIsDirectionalAndMissingDataNeverBecomesZero() {
        assertEquals(-20L, SessionInsights.latencyDifference(100, 80))
        assertEquals(20L, SessionInsights.latencyDifference(80, 100))
        assertEquals(0L, SessionInsights.latencyDifference(100, 100))
        assertNull(SessionInsights.latencyDifference(-1, 100))
        assertNull(SessionInsights.latencyDifference(100, -1))
        assertEquals(2147483647L, SessionInsights.latencyDifference(0, Int.MAX_VALUE))
    }

    @Test fun graphUsesOnlyValidValuesAndIsBounded() {
        assertEquals(listOf(0, 42, Int.MAX_VALUE), SessionInsights.historyValues("0, -1, abc, 42, 2147483647, 2147483648"))
        assertTrue(SessionInsights.historyValues("").isEmpty())
        val history = SessionInsights.historyValues((0..120).joinToString(","))
        assertEquals(120, history.size)
        assertEquals(1, history.first())
        assertEquals(120, history.last())
    }

    @Test fun longLegacyHistoryKeepsTheLastValidValuesInOrder() {
        val encoded = (0 until 100_000).joinToString(",") + ",invalid,-1, 100000 ,oops"
        val history = SessionInsights.historyValues(encoded)
        assertEquals((99_881..100_000).toList(), history)
        assertEquals(listOf(0, 1, 2), SessionInsights.historyValues(" 0 ,invalid, +1, -0,2" ).distinct())
    }

    @Test fun legacyTailParsingMatchesForwardReferenceIncludingEmptyTokens() {
        val tokens = listOf("", " ", "\t+0", "-0", "-1", "abc", "+", "2147483647", "2147483648", " 42 ", "\u2003+7\u2003")
        val random = java.util.Random(82)
        repeat(1_000) {
            val encoded = List(random.nextInt(400)) { tokens[random.nextInt(tokens.size)] }.joinToString(",")
            val expected = encoded.split(',').mapNotNull { it.trim().toIntOrNull()?.takeIf { value -> value >= 0 } }.takeLast(120)
            assertEquals(expected, SessionInsights.historyValues(encoded))
        }
        assertEquals((1..120).toList(), SessionInsights.historyValues("old,".repeat(100_000) + (1..120).joinToString(",")))
        assertEquals(listOf(7), SessionInsights.historyValues("7," + "bad,".repeat(10_000)))
    }

    @Test fun durationIncludesSecondsAndHours() {
        assertEquals("0 мин 05 с", SessionInsights.formatDuration(5))
        assertEquals("1 мин 00 с", SessionInsights.formatDuration(60))
        assertEquals("1 ч 01 мин 01 с", SessionInsights.formatDuration(3661))
        assertEquals("—", SessionInsights.formatDuration(-1))
    }

    @Test fun historyRangeSummarizesOnlyBoundedValidSeries() {
        assertNull(SessionInsights.historyRange(emptyList()))
        assertNull(SessionInsights.historyRange(listOf(-1, -4)))
        assertEquals(SessionHistoryRange(3, 40, 10, 40), SessionInsights.historyRange(listOf(10, 20, 40)))
        assertEquals(SessionHistoryRange(120, 130, 11, 130), SessionInsights.historyRange((0..130).toList()))
        assertEquals(SessionHistoryRange(2, 0, 0, Int.MAX_VALUE), SessionInsights.historyRange(listOf(Int.MAX_VALUE, -1, 0)))
    }

}
