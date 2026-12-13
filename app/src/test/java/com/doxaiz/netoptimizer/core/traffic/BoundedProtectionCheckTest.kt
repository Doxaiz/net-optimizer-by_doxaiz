package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class BoundedProtectionCheckTest {
    @Test fun timeoutAndBusyNeverAuthorizeBatchCommands() = runBlocking {
        val checker = BoundedProtectionCheck(BoundedTrafficQueries(1), 1_000)
        assertTrue(checker.allows { true })
        assertFalse(checker.allows { false })
        assertFalse(checker.allows { throw SecurityException() })
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val pending = async { checker.allows { entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); true } }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            assertFalse(withTimeout(3_000) { pending.await() })
            repeat(100) { assertFalse(checker.allows { fail("unexpected lookup"); true }) }
            val sends = AtomicInteger()
            BatchStop.run(listOf(StopTarget(10001, "example.app", "Example")),
                eligible = { checker.allows { fail("unexpected lookup"); true } },
                send = { sends.incrementAndGet(); true },
                onResult = { assertEquals(StopOutcome.PROTECTED_OR_CHANGED, it.outcome) })
            assertEquals(0, sends.get())
        } finally { release.countDown() }
        withTimeout(5_000) { while (!checker.allows { true }) delay(10) }
    }
}
