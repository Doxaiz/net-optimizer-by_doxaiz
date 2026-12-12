package com.doxaiz.netoptimizer.core.cellular

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class SignalPollGateTest {
    @Test fun stoppedAndReplacedPollCannotWriteOrConsumeNewRefresh() {
        val gate = SignalPollGate()
        val first = gate.start()
        var state = "initial"
        assertEquals("ok", gate.ifCurrent(first) { state = "old"; "ok" })
        gate.stop()
        assertNull(gate.ifCurrent(first) { state = "stopped" })
        val second = gate.start()
        assertNull(gate.ifCurrent(first) { state = "late" })
        var pending = "new refresh"
        assertNull(gate.ifCurrent(first) { pending.also { pending = "" } })
        assertEquals("new refresh", gate.ifCurrent(second) { pending.also { pending = "" } })
        gate.ifCurrent(second) { state = "new" }
        assertEquals("new", state)
    }

    @Test fun blockedOldVendorCallCannotOverwriteNewPoll() {
        val gate = SignalPollGate()
        val old = gate.start()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val state = AtomicReference("initial")
        val worker = Thread {
            entered.countDown()
            check(release.await(5, TimeUnit.SECONDS)) // Simulates an uninterruptible platform call.
            gate.ifCurrent(old) { state.set("old modem result") }
        }.apply { isDaemon = true; start() }
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            gate.stop()
            val current = gate.start()
            gate.ifCurrent(current) { state.set("new modem result") }
        } finally { release.countDown() }
        worker.join(5_000)
        assertFalse(worker.isAlive)
        assertEquals("new modem result", state.get())
    }
}
