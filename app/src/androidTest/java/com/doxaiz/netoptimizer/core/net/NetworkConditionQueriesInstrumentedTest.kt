package com.doxaiz.netoptimizer.core.net

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class NetworkConditionQueriesInstrumentedTest {
    @Test fun blockedQueriesReturnUnknownAndDoNotPublishLateValues() = runBlocking {
        val queries = NetworkConditionQueries(2, 2_000)
        val entered = CountDownLatch(2)
        val release = CountDownLatch(1)
        val cleanup = CountDownLatch(2)
        val finish = CountDownLatch(1)
        try {
            val tasks = List(2) { async { queries.read {
                try { entered.countDown(); check(release.await(20, TimeUnit.SECONDS)); "late" }
                finally { cleanup.countDown(); check(finish.await(20, TimeUnit.SECONDS)) }
            } } }
            assertTrue(withContext(Dispatchers.IO) { entered.await(10, TimeUnit.SECONDS) })
            tasks.forEach { assertNull(it.await()) }
            repeat(50) { assertNull(queries.read<String> { fail("unexpected call"); "bad" }) }
            release.countDown()
            assertTrue(withContext(Dispatchers.IO) { cleanup.await(10, TimeUnit.SECONDS) })
            assertNull(queries.read<String> { fail("cleanup still pending"); "bad" })
        } finally { release.countDown(); finish.countDown() }
        withTimeout(10_000) { while (queries.read { "ready" } != "ready") delay(10) }
    }
}
