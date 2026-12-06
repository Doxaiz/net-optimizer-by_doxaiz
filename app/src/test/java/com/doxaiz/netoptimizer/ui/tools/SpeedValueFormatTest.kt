package com.doxaiz.netoptimizer.ui.tools

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeedValueFormatTest {
    private val russian = Locale("ru", "RU")

    @Test fun tinyPositiveSpeedsDoNotAppearAsZero() {
        assertEquals("<0,1", SpeedValueFormat.mbps(0.001, russian))
        assertEquals("<0,1", SpeedValueFormat.mbps(0.099, russian))
        assertEquals("0,1", SpeedValueFormat.mbps(0.1, russian))
        assertEquals("1,2", SpeedValueFormat.mbps(1.23, russian))
        assertEquals("<0.1", SpeedValueFormat.mbps(0.001, Locale.US))
    }

    @Test fun signedDifferencesUseLocaleAndRejectInvalidValues() {
        assertEquals("разница ≈0,0 Мбит/с", SpeedValueFormat.difference(-0.001, russian))
        assertEquals("разница ≈0.0 Мбит/с", SpeedValueFormat.difference(0.0, Locale.US))
        assertEquals("разница +1,2 Мбит/с", SpeedValueFormat.difference(1.2, russian))
        assertEquals("разница -1.2 Мбит/с", SpeedValueFormat.difference(-1.2, Locale.US))
        assertEquals("разница +0.1 Мбит/с", SpeedValueFormat.difference(0.05, Locale.US))
        assertEquals("разница недоступна", SpeedValueFormat.difference(null, russian))
        assertEquals("разница недоступна", SpeedValueFormat.difference(Double.NaN, russian))
        assertEquals("разница недоступна", SpeedValueFormat.difference(Double.POSITIVE_INFINITY, russian))
    }

    @Test fun invalidMeasurementsStayUnavailable() {
        assertNull(SpeedValueFormat.mbps(null, russian))
        assertNull(SpeedValueFormat.mbps(0.0, russian))
        assertNull(SpeedValueFormat.mbps(-1.0, russian))
        assertNull(SpeedValueFormat.mbps(Double.NaN, russian))
        assertNull(SpeedValueFormat.mbps(Double.POSITIVE_INFINITY, russian))
    }
}
