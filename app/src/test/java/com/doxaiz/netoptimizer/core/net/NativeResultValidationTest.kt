package com.doxaiz.netoptimizer.core.net

import org.junit.Assert.*
import org.junit.Test

class NativeResultValidationTest {
    @Test fun tcpSummaryRejectsImpossibleValuesInsteadOfPublishingThem() {
        val samples = listOf(10, -1, 20, 25)
        val valid = intArrayOf(4, 3, 18, 8, 25)
        assertEquals(TcpProbeSummary(4, 3, 18, 8, 25), NativeMeasurements.checkedTcp(samples, valid))
        assertNull(NativeMeasurements.checkedTcp(samples, intArrayOf(4, 2, 18, 8, 50)))
        assertNull(NativeMeasurements.checkedTcp(samples, intArrayOf(4, 3, 26, 8, 25)))
        assertNull(NativeMeasurements.checkedTcp(samples, intArrayOf(4, 3, 18, 16, 25)))
        assertNull(NativeMeasurements.checkedTcp(samples, intArrayOf(4, 3, 18, 8, 0)))
        assertNull(NativeMeasurements.checkedTcp(samples, intArrayOf(4, 3)))
        assertEquals(TcpProbeSummary(0, 0, -1, -1, -1), NativeMeasurements.checkedTcp(emptyList(), intArrayOf(0, 0, -1, -1, -1)))
        assertNull(NativeMeasurements.checkedTcp(listOf(0), intArrayOf(1, 1, 0, 0, 0)))
        assertEquals(TcpProbeSummary(2, 2, 1_073_741_824, Int.MAX_VALUE, 0),
            NativeMeasurements.checkedTcp(listOf(0, Int.MAX_VALUE), intArrayOf(2, 2, 1_073_741_824, Int.MAX_VALUE, 0)))
    }

    @Test fun acceptsOnlyPlausibleMedianForNumberOfSuccessfulSamples() {
        val samples = listOf(-1, 10, 20, 30)
        assertEquals(20, NativeMeasurements.checkedMedian(samples, 3, 20))
        assertEquals(-1, NativeMeasurements.checkedMedian(samples, 4, -1))
        assertNull(NativeMeasurements.checkedMedian(samples, 3, -1))
        assertNull(NativeMeasurements.checkedMedian(samples, 4, 20))
        assertNull(NativeMeasurements.checkedMedian(samples, 3, 9))
        assertNull(NativeMeasurements.checkedMedian(samples, 3, 31))
        assertNull(NativeMeasurements.checkedMedian(samples, 3, -2))
        assertNull(NativeMeasurements.checkedMedian(samples, 0, 20))
        assertEquals(0, NativeMeasurements.checkedMedian(listOf(-1, 0), 1, 0))
        assertEquals(-1, NativeMeasurements.checkedMedian(emptyList(), 1, -1))
    }
}
