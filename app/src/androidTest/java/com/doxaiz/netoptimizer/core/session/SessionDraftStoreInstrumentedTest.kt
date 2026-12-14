package com.doxaiz.netoptimizer.core.session

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class SessionDraftStoreInstrumentedTest {
    @Test fun queuedCheckpointThenConfirmedRemovalLeavesNoDraft() = runBlocking {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val name = "draft_test_${UUID.randomUUID()}"
        val context = object : ContextWrapper(base) {
            override fun getSharedPreferences(ignored: String, mode: Int): SharedPreferences =
                base.getSharedPreferences(name, mode)
        }
        val store = SessionDraftStore(context)
        try {
            val draft = SessionDraft(-2, 1, "Обычный", SessionProgress().addCompleted(25, 1, 1))
            store.save(draft)
            assertEquals(draft, store.load().getOrThrow())
            store.clear()
            assertNull(store.load().getOrThrow())
            assertNull(SessionDraftStore(context).load().getOrThrow())
        } finally {
            base.deleteSharedPreferences(name)
        }
    }
    @Test fun delayedPreferencesInitializationIsBoundedAndOffMain() = runBlocking {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val name = "draft_test_${UUID.randomUUID()}"
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val calls = AtomicInteger()
        val mainReads = AtomicInteger()
        val context = object : ContextWrapper(base) {
            override fun getSharedPreferences(ignored: String, mode: Int): SharedPreferences {
                calls.incrementAndGet()
                if (Thread.currentThread() === Looper.getMainLooper().thread) mainReads.incrementAndGet()
                entered.countDown()
                check(release.await(20, TimeUnit.SECONDS))
                return base.getSharedPreferences(name, mode)
            }
        }
        val store = SessionDraftStore(context)
        val reads = SessionDraftReads(1, 2_000)
        assertEquals(0, calls.get()) // construction does not initialize preferences on the caller
        try {
            val old = async { reads.read { store.load().getOrThrow() } }
            assertTrue(withContext(Dispatchers.IO) { entered.await(10, TimeUnit.SECONDS) })
            assertEquals(SessionDraftReadResult.TimedOut, old.await())
            assertEquals(SessionDraftReadResult.Busy, reads.read { store.load().getOrThrow() })
            release.countDown()
            withTimeout(10_000) {
                while (reads.read { store.load().getOrThrow() } != SessionDraftReadResult.Value(null)) delay(10)
            }
            assertEquals(1, calls.get())
            assertEquals(0, mainReads.get())
        } finally {
            release.countDown()
            base.deleteSharedPreferences(name)
        }
    }

}
