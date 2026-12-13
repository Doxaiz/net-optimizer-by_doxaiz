package com.doxaiz.netoptimizer.core.traffic

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

/** Synthetic commands only. This test never communicates with Shizuku or stops an app. */
@RunWith(AndroidJUnit4::class)
class StopCommandGuardInstrumentedTest {
    @Test fun changedNetworkOrProtectionPreventsCommand() = runBlocking {
        val sent = AtomicInteger()
        assertEquals(StopCommandResult.PROTECTED_OR_CHANGED,
            StopCommandGuard.run("mobile", { true }, { "mobile" }, { false }, { true }) { sent.incrementAndGet(); true })
        var calls = 0
        assertEquals(StopCommandResult.NETWORK_UNKNOWN_OR_CHANGED,
            StopCommandGuard.run("mobile", { true }, { if (++calls == 1) "mobile" else "other" }, { true }, { true }) { sent.incrementAndGet(); true })
        assertEquals(2, calls)
        assertEquals(0, sent.get())
        assertEquals(StopCommandResult.SENT,
            StopCommandGuard.run("mobile", { true }, { "mobile" }, { true }, { true }) { sent.incrementAndGet(); true })
        assertEquals(1, sent.get())
    }

    @Test fun cancelledUncooperativeNetworkCheckCannotSend() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val sent = AtomicInteger()
        val task = async {
            StopCommandGuard.run("mobile", { true }, {
                withContext(NonCancellable) { entered.complete(Unit); release.await() }; "mobile"
            }, { true }, { true }) { sent.incrementAndGet(); true }
        }
        entered.await(); task.cancel(); release.complete(Unit)
        withTimeout(5_000) { task.join() }
        assertEquals(0, sent.get())
    }
}
