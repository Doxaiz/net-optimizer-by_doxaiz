package com.doxaiz.netoptimizer.core.net

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException

class SpeedTestPlanTest {
    @Test fun speedUsesBytesAndNanosecondsAndRejectsInvalidInputs() {
        assertEquals(80.0, SpeedTestPlan.mbps(10_000_000, 1_000_000_000)!!, 0.00001)
        assertEquals(20.0, SpeedTestPlan.mbps(5_000_000, 2_000_000_000)!!, 0.00001)
        assertNull(SpeedTestPlan.mbps(0, 1))
        assertNull(SpeedTestPlan.mbps(1, 0))
    }

    @Test fun payloadLimitsMatchTheDisplayedMobileDataBudgets() {
        assertEquals(2_000_000, SpeedTestMode.ECONOMY.bytesFor(SpeedDirection.DOWNLOAD))
        assertEquals(1_000_000, SpeedTestMode.ECONOMY.bytesFor(SpeedDirection.UPLOAD))
        assertEquals(3, SpeedTestMode.ECONOMY.payloadMegabytes)
        assertEquals(10_000_000, SpeedTestMode.FULL.bytesFor(SpeedDirection.DOWNLOAD))
        assertEquals(5_000_000, SpeedTestMode.FULL.bytesFor(SpeedDirection.UPLOAD))
        assertEquals(15, SpeedTestMode.FULL.payloadMegabytes)
        assertEquals(500_000, SpeedTestMode.SLOW.bytesFor(SpeedDirection.DOWNLOAD))
        assertEquals(500_000, SpeedTestMode.SLOW.bytesFor(SpeedDirection.UPLOAD))
        assertEquals(1, SpeedTestMode.SLOW.payloadMegabytes)
        assertEquals("500 КБ", SpeedTestMode.SLOW.payloadLabel(SpeedTestMode.SLOW.downloadBytes))
        assertEquals("10 МБ", SpeedTestMode.FULL.payloadLabel(SpeedTestMode.FULL.downloadBytes))
    }

    @Test fun selectedModeSuppliesActualPayloadSizesAndResultMetadata() {
        for (mode in SpeedTestMode.entries) {
            val observed = mutableListOf<Pair<SpeedDirection, Int>>()
            val result = SpeedTestPlan.run(true, { true }, { true }, { false }, mode) { direction, count, check ->
                check()
                observed += direction to count
                10.0
            }
            assertEquals(listOf(SpeedDirection.DOWNLOAD to mode.downloadBytes, SpeedDirection.UPLOAD to mode.uploadBytes), observed)
            assertEquals(mode, result.mode)
            assertEquals(SpeedStatus.COMPLETED, result.status)
        }
    }

    @Test fun networkIsRequiredBeforeAnyTransfer() {
        var calls = 0
        val result = SpeedTestPlan.run(false, { true }, { true }, { false }) { _, _, _ -> calls++; 1.0 }
        assertEquals(SpeedStatus.NO_CELLULAR, result.status)
        assertEquals(0, calls)
        assertNull(result.downloadMbps)
    }

    @Test fun partialFailureIsNotReportedAsZeroOrHiddenByOtherDirection() {
        val result = SpeedTestPlan.run(true, { true }, { true }, { false }) { direction, _, _ ->
            if (direction == SpeedDirection.DOWNLOAD) throw java.io.IOException() else 12.0
        }
        assertEquals(SpeedStatus.COMPLETED, result.status)
        assertNull(result.downloadMbps)
        assertEquals(12.0, result.uploadMbps!!, 0.001)
    }

    @Test fun networkChangeDiscardsAllResults() {
        var same = true
        val result = SpeedTestPlan.run(true, { same }, { true }, { false }) { direction, _, check ->
            if (direction == SpeedDirection.UPLOAD) { same = false; check() }
            50.0
        }
        assertEquals(SpeedStatus.NETWORK_CHANGED, result.status)
        assertNull(result.downloadMbps)
        assertNull(result.uploadMbps)
    }

    @Test fun lowBatteryStopsEvenBetweenTransfers() {
        var ok = true
        val result = SpeedTestPlan.run(true, { true }, { ok }, { false }) { _, _, _ ->
            ok = false
            30.0
        }
        assertEquals(SpeedStatus.LOW_BATTERY, result.status)
        assertNull(result.downloadMbps)
    }

    @Test fun cancellationIsNotSwallowed() {
        try {
            SpeedTestPlan.run(true, { true }, { true }, { true }) { _, _, _ -> 10.0 }
            fail("cancellation must propagate")
        } catch (_: CancellationException) { }
    }

    @Test fun rejectsNonFiniteAndNonPositiveResults() {
        val result = SpeedTestPlan.run(true, { true }, { true }, { false }) { direction, _, _ ->
            if (direction == SpeedDirection.DOWNLOAD) Double.NaN else 0.0
        }
        assertNull(result.downloadMbps)
        assertNull(result.uploadMbps)
    }
}
