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

    @Test fun invalidMeasurementsStayUnavailable() {
        assertNull(SpeedValueFormat.mbps(null, russian))
        assertNull(SpeedValueFormat.mbps(0.0, russian))
        assertNull(SpeedValueFormat.mbps(-1.0, russian))
        assertNull(SpeedValueFormat.mbps(Double.NaN, russian))
        assertNull(SpeedValueFormat.mbps(Double.POSITIVE_INFINITY, russian))
    }
}
