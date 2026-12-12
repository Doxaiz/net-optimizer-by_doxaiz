package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class MobileRateRegistrationTest {
    @Test fun emitsUnavailableUntilRegistrationSucceeds() = runBlocking {
        var attempts = 0
        var unavailable = 0
        val registered = withTimeout(3_000) {
            MobileRateRegistration.await(retryMs = 10, register = {
                attempts++
                if (attempts < 3) null else "registered"
            }, onUnavailable = { unavailable++ })
        }
        assertEquals("registered", registered)
        assertEquals(3, attempts)
        assertEquals(2, unavailable)
    }

    @Test fun cancelledWaitDoesNotKeepTryingOrInventARegistration() = runBlocking {
        val attempts = AtomicInteger()
        var published = false
        val job = launch {
            MobileRateRegistration.await<String>(retryMs = 10_000, register = {
                attempts.incrementAndGet(); null
            }, onUnavailable = {})
            published = true
        }
        while (attempts.get() == 0) kotlinx.coroutines.yield()
        withTimeout(2_000) { job.cancelAndJoin() }
        assertEquals(1, attempts.get())
        assertFalse(published)
    }

    @Test fun invalidDelayIsRejected() = runBlocking {
        try {
            MobileRateRegistration.await(retryMs = 0, register = { "ok" }, onUnavailable = {})
            fail("expected exception")
        } catch (_: IllegalArgumentException) { }
    }
}
