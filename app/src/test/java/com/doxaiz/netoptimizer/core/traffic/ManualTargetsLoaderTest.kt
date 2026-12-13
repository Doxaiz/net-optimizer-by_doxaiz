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

class ManualTargetsLoaderTest {
    @Test fun readyEmptyUnavailableAndBusyRemainDistinct() = runBlocking {
        val loader = ManualTargetsLoader(BoundedTrafficQueries(1), 1_000)
        val item = StopTarget(10001, "example.app", "Example")
        assertEquals(ManualTargetsResult.Ready(listOf(item)), loader.load { listOf(item) })
        assertEquals(ManualTargetsResult.Ready(emptyList()), loader.load { emptyList() })
        assertEquals(ManualTargetsResult.Unavailable, loader.load { null })
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val pending = async { loader.load { entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); listOf(item) } }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            assertEquals(ManualTargetsResult.Busy, withTimeout(3_000) { pending.await() })
            repeat(100) { assertEquals(ManualTargetsResult.Busy, loader.load { fail("unexpected lookup"); null }) }
        } finally { release.countDown() }
        withTimeout(5_000) { while (loader.load { null } == ManualTargetsResult.Busy) delay(10) }
        assertEquals(ManualTargetsResult.Ready(listOf(item)), loader.load { listOf(item) })
    }
}
