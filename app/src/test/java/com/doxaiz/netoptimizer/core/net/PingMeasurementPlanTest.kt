package com.doxaiz.netoptimizer.core.net

import com.doxaiz.netoptimizer.core.session.SessionNetworkGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PingMeasurementPlanTest {
    private val target = PingTarget("Test", "example.com", 443, "")

    @Test fun roundedFailurePercentageDoesNotMarkSeriesAsPerfect() {
        val samples = List(200) { if (it == 0) -1 else 20 }
        val result = PingMeasurementPlan.result(target, samples, PingStatus.COMPLETED)
        assertEquals(0, result.lossPercent) // integer percentage is rounded down
        assertEquals(199, result.successfulAttempts)
        assertFalse(result.ok)
        assertFalse(PingMeasurementPlan.result(target, emptyList(), PingStatus.COMPLETED).ok)
        assertTrue(PingMeasurementPlan.result(target, listOf(20, 30), PingStatus.COMPLETED).ok)
    }

    @Test fun reportsOnlyCompletedTcpAttempts() = runBlocking {
        val progress = mutableListOf<Int>()
        val answers = listOf(20, -1, 40).iterator()
        val result = PingMeasurementPlan.run(target, 3, { true }, { true }, { "address" },
            { answers.next() }, onProgress = { done, _ -> progress += done })
        assertEquals(PingStatus.COMPLETED, result.status)
        assertEquals(30, result.avgMs)
        assertEquals(3, result.attemptsMade)
        assertEquals(2, result.successfulAttempts)
        assertNull(result.medianMs)
        assertNull(result.maximumMs)
        assertEquals(listOf(1, 2, 3), progress)
    }

    @Test fun rejectsNetworkThatChangesAndReturnsDuringDns() = runBlocking {
        val guard = SessionNetworkGuard("mobile")
        var connects = 0
        val result = PingMeasurementPlan.run(target, 3, { guard.valid("mobile") }, { true }, {
            guard.available("wifi")
            guard.available("mobile")
            "address"
        }, { connects++; 20 })
        assertEquals(PingStatus.NETWORK_CHANGED, result.status)
        assertEquals(0, connects)
        assertEquals(-1, result.avgMs)
        assertEquals(-1, result.lossPercent)
    }

    @Test fun rejectsChangeDuringFinalConnectionEvenIfOriginalReturns() = runBlocking {
        val guard = SessionNetworkGuard("mobile")
        var connects = 0
        val result = PingMeasurementPlan.run(target, 2, { guard.valid("mobile") }, { true }, { "address" }, {
            connects++
            if (connects == 2) { guard.lost("mobile"); guard.available("mobile") }
            15
        })
        assertEquals(2, result.attemptsMade)
        assertEquals(PingStatus.NETWORK_CHANGED, result.status)
        assertEquals(-1, result.avgMs)
        assertEquals(-1, result.jitterMs)
        assertEquals(-1, result.lossPercent)
        assertFalse(result.ok)
    }

    @Test fun networkChangeAfterSeveralSuccessesSuppressesDistribution() = runBlocking {
        val guard = SessionNetworkGuard("mobile")
        var connects = 0
        val result = PingMeasurementPlan.run(target, 4, { guard.valid("mobile") }, { true }, { "address" }, {
            connects++
            if (connects == 4) { guard.lost("mobile"); guard.available("mobile") }
            10 * connects
        })
        assertEquals(PingStatus.NETWORK_CHANGED, result.status)
        assertEquals(4, result.successfulAttempts)
        assertNull(result.medianMs)
        assertNull(result.maximumMs)
    }

    @Test fun networkChangeDuringPauseSuppressesIncompleteSeriesEvenIfNetworkReturns() = runBlocking {
        val guard = SessionNetworkGuard("mobile")
        var connections = 0
        val progress = mutableListOf<Int>()
        val result = PingMeasurementPlan.run(target, 6, { guard.valid("mobile") }, { true },
            { "address" }, { connections++; 10 },
            betweenAttempts = { guard.available("wifi"); guard.available("mobile") },
            onProgress = { completed, _ -> progress += completed })
        assertEquals(PingStatus.NETWORK_CHANGED, result.status)
        assertEquals(1, connections)
        assertEquals(listOf(1), progress)
        assertEquals(-1, result.avgMs)
        assertNull(result.medianMs)
    }

    @Test fun lowBatteryDuringPauseStopsBeforeNextAttempt() = runBlocking {
        var battery = true
        var connections = 0
        val result = PingMeasurementPlan.run(target, 6, { true }, { battery },
            { "address" }, { connections++; 10 }, betweenAttempts = { battery = false })
        assertEquals(PingStatus.LOW_BATTERY, result.status)
        assertEquals(1, connections)
        assertEquals(-1, result.avgMs)
    }

    @Test fun batteryFailureAfterResolutionIsNotReportedAsDnsFailure() = runBlocking {
        var battery = true
        val result = PingMeasurementPlan.run<String>(target, 3, { true }, { battery }, {
            battery = false
            null
        }, { 10 })
        assertEquals(PingStatus.LOW_BATTERY, result.status)
        assertEquals(0, result.attemptsMade)
    }

    @Test fun busyResolverNeverLooksLikeAnInvalidAddressOrFailedTcp() = runBlocking {
        var connects = 0
        val result = PingMeasurementPlan.run<String>(target, 3, { true }, { true },
            { throw NameResolutionCapacityException() }, { connects++; 10 })
        assertEquals(PingStatus.BUSY, result.status)
        assertEquals(0, connects)
        assertEquals(0, result.attemptsMade)
        assertEquals(-1, result.lossPercent)
        var network = true
        val changed = PingMeasurementPlan.run<String>(target, 3, { network }, { true }, {
            network = false
            throw NameResolutionCapacityException()
        }, { 10 })
        assertEquals(PingStatus.NETWORK_CHANGED, changed.status)
    }

    @Test fun cancellationDuringResolutionNeverStartsAConnection() = runBlocking {
        var connects = 0
        try {
            PingMeasurementPlan.run<String>(target, 3, { true }, { true },
                { throw CancellationException("resolution cancelled") }, { connects++; 10 })
            fail("Expected cancellation")
        } catch (_: CancellationException) {
            assertEquals(0, connects)
        }
    }

    @Test fun neverStartsResolutionWhenSafetyFailsAndPreservesCancellation() = runBlocking {
        var resolved = false
        val stopped = PingMeasurementPlan.run(target, 3, { false }, { true }, { resolved = true; "address" }, { 10 })
        assertFalse(resolved)
        assertEquals(PingStatus.NETWORK_CHANGED, stopped.status)
        try {
            PingMeasurementPlan.run(target, 3, { true }, { true }, { "address" }, { 10 }) { _, _ ->
                throw CancellationException("cancelled")
            }
            fail("Expected cancellation")
        } catch (_: CancellationException) { }
    }
    @Test fun capacityExhaustionDoesNotBecomeFailedConnectionsOrPartialResults() = kotlinx.coroutines.runBlocking {
        var calls = 0
        var progress = 0
        val result = PingMeasurementPlan.run(target, 6, { true }, { true }, { "address" }, {
            if (++calls == 2) throw TcpCapacityException()
            20
        }, onProgress = { _, _ -> progress++ })
        assertEquals(2, calls)
        assertEquals(1, progress)
        assertEquals(PingStatus.BUSY, result.status)
        assertEquals(0, result.attemptsMade)
        assertEquals(-1, result.avgMs)
        assertEquals(-1, result.lossPercent)
        assertNull(result.medianMs)
    }
}
