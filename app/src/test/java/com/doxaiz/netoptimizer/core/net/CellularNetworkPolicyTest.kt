package com.doxaiz.netoptimizer.core.net

import com.doxaiz.netoptimizer.core.session.SessionNetworkGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CellularNetworkPolicyTest {
    @Test fun onlyDirectCellularNetworksAreAccepted() {
        for (cellular in listOf(false, true)) for (internet in listOf(false, true)) for (vpn in listOf(false, true)) {
            assertEquals(cellular && internet && !vpn, CellularNetworkPolicy.isDirectCellular(cellular, internet, vpn))
        }
    }

    @Test fun vpnTransitionDiscardsBothSpeedDirectionsEvenIfDirectNetworkReturns() {
        val guard = SessionNetworkGuard("mobile")
        var transfers = 0
        val result = SpeedTestPlan.run(
            hasInitialNetwork = true,
            sameNetwork = { guard.valid("mobile") },
            batteryOk = { true },
            cancelled = { false }
        ) { direction, _, _ ->
            transfers++
            if (direction == SpeedDirection.DOWNLOAD) {
                guard.capabilities("mobile", CellularNetworkPolicy.isDirectCellular(true, true, true))
                guard.capabilities("mobile", CellularNetworkPolicy.isDirectCellular(true, true, false))
            }
            10.0
        }
        assertEquals(SpeedStatus.NETWORK_CHANGED, result.status)
        assertEquals(null, result.downloadMbps)
        assertEquals(null, result.uploadMbps)
        assertEquals(1, transfers)
    }

    @Test fun vpnAppearingDuringMeasurementPermanentlyInvalidatesTheSeries() {
        val guard = SessionNetworkGuard("mobile")
        guard.capabilities("mobile", CellularNetworkPolicy.isDirectCellular(cellular = true, internet = true, vpn = false))
        assertTrue(guard.valid("mobile"))
        guard.capabilities("mobile", CellularNetworkPolicy.isDirectCellular(cellular = true, internet = true, vpn = true))
        assertFalse(guard.valid("mobile"))
        guard.capabilities("mobile", CellularNetworkPolicy.isDirectCellular(cellular = true, internet = true, vpn = false))
        assertFalse(guard.valid("mobile"))
    }
}
