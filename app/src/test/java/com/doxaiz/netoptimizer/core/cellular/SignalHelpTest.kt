package com.doxaiz.netoptimizer.core.cellular

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalHelpTest {
    @Test fun missingPermissionIsNotReportedAsReady() {
        assertEquals(SignalHelp.PERMISSION_NEEDED, SignalHelpPolicy.choose(false, true, true))
        assertEquals(SignalHelp.PERMISSION_NEEDED, SignalHelpPolicy.choose(false, null, false))
    }

    @Test fun validSignalCanBeShownEvenIfLocationSwitchIsOff() {
        assertEquals(SignalHelp.AVAILABLE, SignalHelpPolicy.choose(true, false, true))
    }

    @Test fun missingSignalGuidanceDistinguishesPermissionAndUnavailableData() {
        val denied = SignalHelpPolicy.missingSignalHint(SignalFreshnessStatus.UNKNOWN_MODEM_TIME, false)!!
        assertTrue(denied.contains("точному местоположению"))
        assertTrue(denied.contains("Замеры работают и без него"))
        val unavailable = SignalHelpPolicy.missingSignalHint(SignalFreshnessStatus.UNKNOWN_MODEM_TIME, true)!!
        assertTrue(unavailable.contains("не предоставил данные"))
        assertTrue(unavailable.contains("могут быть недоступны"))
        assertNull(SignalHelpPolicy.missingSignalHint(SignalFreshnessStatus.STALE_POLL, false))
        assertNull(SignalHelpPolicy.missingSignalHint(SignalFreshnessStatus.STALE_MODEM, true))
    }

    @Test fun suggestLocationSwitchOnlyWhenKnownToBeOffAndSignalUnavailable() {
        assertEquals(SignalHelp.LOCATION_OFF, SignalHelpPolicy.choose(true, false, false))
        assertEquals(SignalHelp.WAITING, SignalHelpPolicy.choose(true, null, false))
        assertEquals(SignalHelp.WAITING, SignalHelpPolicy.choose(true, true, false))
    }
}
