package com.doxaiz.netoptimizer.core.net

import org.junit.Assert.*
import org.junit.Test

class NativeResultValidationTest {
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
