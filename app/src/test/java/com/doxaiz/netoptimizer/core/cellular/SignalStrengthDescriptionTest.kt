package com.doxaiz.netoptimizer.core.cellular

import org.junit.Assert.*
import org.junit.Test

class SignalStrengthDescriptionTest {
    @Test fun categoryBoundariesMatchRadarAndNeverImplySpeed() {
        fun label(value: Int) = SignalStrengthDescription.text(value, "4G", SignalFreshnessStatus.FRESH)
        assertEquals("Условный уровень RSRP: высокий. Скорость и пинг по нему не определить.", label(-80))
        assertEquals("Условный уровень RSRP: умеренный. Скорость и пинг по нему не определить.", label(-81))
        assertTrue(label(-95)!!.contains("умеренный"))
        assertTrue(label(-96)!!.contains("низкий"))
        assertTrue(label(-105)!!.contains("низкий"))
        assertTrue(label(-106)!!.contains("очень низкий"))
        assertTrue(SignalStrengthDescription.text(-90, "5G", SignalFreshnessStatus.UNKNOWN_MODEM_TIME)!!.contains("умеренный"))
    }

    @Test fun staleUnknownAndInvalidValuesNeverGetALevel() {
        for (status in listOf(SignalFreshnessStatus.STALE_POLL, SignalFreshnessStatus.STALE_MODEM))
            assertNull(SignalStrengthDescription.text(-80, "4G", status))
        for (value in listOf(-161, -29, 0, Int.MAX_VALUE))
            assertNull(SignalStrengthDescription.text(value, "4G", SignalFreshnessStatus.FRESH))
        assertNull(SignalStrengthDescription.text(-80, "—", SignalFreshnessStatus.FRESH))
        assertNull(SignalStrengthDescription.text(-80, "3G", SignalFreshnessStatus.FRESH))
    }
}
