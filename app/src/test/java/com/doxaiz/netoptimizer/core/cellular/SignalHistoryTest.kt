package com.doxaiz.netoptimizer.core.cellular

import org.junit.Assert.*
import org.junit.Test

class SignalHistoryTest {
    @Test fun validSamplesAndMissingValuesAreDistinguished() {
        var history = SignalHistory.append(emptyList(), 1_000, -95, "4G")
        history = SignalHistory.append(history, 4_000, 0, "4G")
        history = SignalHistory.append(history, 7_000, -160, "5G")
        history = SignalHistory.append(history, 10_000, -29, "5G")
        history = SignalHistory.append(history, 13_000, -80, "—")
        assertEquals(listOf(-95, null, -160, null, null), history.map { it.rsrp })
        assertNull(history.last().technology)
    }

    @Test fun repeatedOrOutOfOrderPollsDoNotCreateFakeSamples() {
        val history = SignalHistory.append(emptyList(), 3_000, -100, "4G")
        assertEquals(history, SignalHistory.append(history, 3_000, -101, "4G"))
        assertEquals(history, SignalHistory.append(history, 2_999, -101, "4G"))
        assertTrue(SignalHistory.append(emptyList(), -1, -90, "4G").isEmpty())
        val repeatedValue = SignalHistory.append(history, 6_000, -100, "4G")
        assertEquals(2, repeatedValue.size) // Same reported value is still a distinct poll.
    }

    @Test fun boundedByTimeAndCapacity() {
        var history = emptyList<SignalObservation>()
        repeat(70) { history = SignalHistory.append(history, it * 3_000L, -100, "4G") }
        assertTrue(history.size <= SignalHistory.MAX_POINTS)
        assertTrue(history.last().atMs - history.first().atMs <= SignalHistory.WINDOW_MS)
        assertTrue(SignalHistory.trim(history, 1_000_000).isEmpty())
        assertTrue(SignalHistory.trim(history, 0).isEmpty()) // reject future timestamps
    }

    @Test fun latestLabelUsesLatestPollAndNeverReusesAnOlderValue() {
        val valid = SignalObservation(1_000, -95, "4G")
        assertEquals("Последний опрос: 3 с назад · 4G · -95 дБм", SignalHistory.latestLabel(listOf(valid), 4_999))
        assertEquals("Последний опрос: 0 с назад · нет данных", SignalHistory.latestLabel(listOf(valid, SignalObservation(4_000, null, "5G")), 4_000))
        assertEquals("Последний опрос: 0 с назад · нет данных", SignalHistory.latestLabel(listOf(SignalObservation(4_000, -20, "5G")), 4_000))
        assertEquals("Последний опрос: 0 с назад · нет данных", SignalHistory.latestLabel(listOf(SignalObservation(4_000, -95, null)), 4_000))
        assertNull(SignalHistory.latestLabel(emptyList(), 4_000))
        assertNull(SignalHistory.latestLabel(listOf(valid), 999))
        assertNull(SignalHistory.latestLabel(listOf(SignalObservation(-1, -95, "4G")), 1_000))
    }

    @Test fun pollCountsUseVisibleWindowAndNeverTreatMissingAsSignal() {
        val now = 125_000L
        val points = listOf(
            SignalObservation(1_000, -100, "4G"), // expired
            SignalObservation(5_000, -95, "4G"), // inclusive boundary
            SignalObservation(8_000, -96, "4G"),
            SignalObservation(11_000, -120, "5G"),
            SignalObservation(14_000, null, "4G"),
            SignalObservation(17_000, -10, "5G"),
            SignalObservation(20_000, -80, "3G"),
            SignalObservation(125_001, -90, "4G") // future
        )
        assertEquals(SignalPollCounts(6, 2, 1, 3), SignalHistory.pollCounts(points, now))
        assertNull(SignalHistory.pollCounts(points, 1_000_000))
        assertNull(SignalHistory.pollCounts(emptyList(), now))
        val repeated = List(50) { SignalObservation(it.toLong(), -100, "4G") }
        assertEquals(SignalPollCounts(42, 42, 0, 0), SignalHistory.pollCounts(repeated, 50))
    }

    @Test fun rangesKeepTechnologiesSeparateAndIgnoreMissingOrInvalidReadings() {
        val points = listOf(
            SignalObservation(1_000, -100, "4G"),
            SignalObservation(4_000, -90, "4G"),
            SignalObservation(7_000, -120, "5G"),
            SignalObservation(10_000, null, "5G"),
            SignalObservation(13_000, -10, "5G"),
            SignalObservation(16_000, -80, null)
        )
        assertEquals(mapOf("4G" to (-100..-90), "5G" to (-120..-120)), SignalHistory.rangesByTechnology(points))
        assertTrue(SignalHistory.rangesByTechnology(emptyList()).isEmpty())
        assertTrue(SignalHistory.rangesByTechnology(listOf(SignalObservation(1, null, "4G"))).isEmpty())
    }

    @Test fun breaksLinesForUnavailableReadingsTechnologyChangeAndLongGaps() {
        val a = SignalObservation(1_000, -100, "4G")
        assertTrue(SignalHistory.canConnect(a, SignalObservation(4_000, -99, "4G")))
        assertFalse(SignalHistory.canConnect(a, SignalObservation(4_000, null, "4G")))
        assertFalse(SignalHistory.canConnect(a, SignalObservation(4_000, -99, "5G")))
        assertFalse(SignalHistory.canConnect(a, SignalObservation(10_001, -99, "4G")))
        assertFalse(SignalHistory.canConnect(a, SignalObservation(1_000, -99, "4G")))
        assertFalse(SignalHistory.canConnect(a, SignalObservation(4_000, -10, "4G")))
        assertFalse(SignalHistory.canConnect(a.copy(technology = "3G"), SignalObservation(4_000, -99, "3G")))
        assertTrue(SignalHistory.trim(listOf(SignalObservation(-1, -100, "4G")), 0).isEmpty())
    }
    @Test fun latestChangeNeedsAdjacentFreshValidPollsOfSameTechnology() {
        val first = SignalObservation(1_000, -100, "4G")
        val second = SignalObservation(4_000, -96, "4G")
        assertEquals(4, SignalHistory.latestChange(listOf(first, second), 4_000))
        assertEquals(-4, SignalHistory.latestChange(listOf(first.copy(rsrp = -92), second), 19_000))
        assertEquals(0, SignalHistory.latestChange(listOf(first.copy(rsrp = -96), second), 4_000))
        assertNull(SignalHistory.latestChange(listOf(first, second), 19_001))
        assertNull(SignalHistory.latestChange(listOf(first, second), 3_999))
        assertNull(SignalHistory.latestChange(listOf(first, second.copy(technology = "5G")), 4_000))
        assertNull(SignalHistory.latestChange(listOf(first, second.copy(atMs = 10_001)), 10_001))
        assertNull(SignalHistory.latestChange(listOf(first, second.copy(rsrp = null)), 4_000))
        assertNull(SignalHistory.latestChange(listOf(first, second.copy(rsrp = -10)), 4_000))
        assertNull(SignalHistory.latestChange(listOf(first, second.copy(technology = "3G")), 4_000))
        assertNull(SignalHistory.latestChange(listOf(first, SignalObservation(2_000, null, "4G"), second), 4_000))
        assertNull(SignalHistory.latestChange(listOf(second), 4_000))
    }
}
