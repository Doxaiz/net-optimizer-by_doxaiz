package com.doxaiz.netoptimizer.core.session

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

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
}
