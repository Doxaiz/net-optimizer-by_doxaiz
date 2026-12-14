package com.doxaiz.netoptimizer.core.session
import android.content.Context
import android.net.FakeNetwork
import com.doxaiz.netoptimizer.core.cellular.SignalMonitor
import com.doxaiz.netoptimizer.core.data.SessionRepository
import kotlinx.coroutines.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
fun main() = runBlocking {
    val ui = newSingleThreadContext("synthetic-ui")
    val scope = CoroutineScope(SupervisorJob() + ui)
    try {
        val draftEntered = CountDownLatch(1); val draftRelease = CountDownLatch(1); val draftFinished = CountDownLatch(1)
        FakeDraftRead.entered = draftEntered; FakeDraftRead.unblock = draftRelease; FakeDraftRead.finished = draftFinished
        FakeDraftRead.value = SessionDraft(-2, 1, "Обычный", SessionProgress())
        val controller = withContext(ui) { SessionController(Context(), scope, SessionRepository(), SignalMonitor()) }
        check(withContext(Dispatchers.IO) { draftEntered.await(5, TimeUnit.SECONDS) })
        withContext(ui) { check(controller.state.phase == SessionPhase.RESTORING) }
        // Retry while an old disk read is stalled; the old value must not reset the new state.
        FakeDraftRead.entered = null; FakeDraftRead.unblock = null; FakeDraftRead.finished = null; FakeDraftRead.value = null
        withContext(ui) { controller.restoreDraft() }
        withTimeout(5_000) { while (withContext(ui) { controller.state.phase != SessionPhase.IDLE }) delay(5) }
        withContext(ui) { controller.startOrResume("Обычный") }
        withTimeout(5_000) { while (withContext(ui) { controller.state.phase != SessionPhase.RUNNING }) delay(5) }
        draftRelease.countDown()
        check(withContext(Dispatchers.IO) { draftFinished.await(5, TimeUnit.SECONDS) })
        withContext(ui) { check(controller.state.phase == SessionPhase.RUNNING); controller.pause(); check(controller.state.phase == SessionPhase.PAUSED) }
        withTimeout(5_000) { while (FakeNetwork.unregistered.get() < 1) delay(5) }
        FakeNetwork.entered = CountDownLatch(1); FakeNetwork.unblock = CountDownLatch(1)
        withContext(ui) { controller.startOrResume("Обычный") }
        check(withContext(Dispatchers.IO) { FakeNetwork.entered!!.await(5, TimeUnit.SECONDS) })
        withContext(ui) { check(controller.state.phase == SessionPhase.STARTING); controller.pause(); check(controller.state.phase == SessionPhase.PAUSED) }
        FakeNetwork.unblock!!.countDown()
        withTimeout(5_000) { while (FakeNetwork.unregistered.get() < 2) delay(5) }
        withContext(ui) { check(controller.state.phase == SessionPhase.PAUSED) }
        // A canceled old startup must not reset a new startup or running session.
        val oldEntered = CountDownLatch(1); val oldRelease = CountDownLatch(1)
        FakeNetwork.entered = oldEntered; FakeNetwork.unblock = oldRelease
        withContext(ui) { controller.startOrResume("Обычный") }
        check(withContext(Dispatchers.IO) { oldEntered.await(5, TimeUnit.SECONDS) })
        withContext(ui) { controller.pause() }
        FakeNetwork.entered = null; FakeNetwork.unblock = null
        withContext(ui) { controller.startOrResume("Обычный") }
        withTimeout(5_000) { while (withContext(ui) { controller.state.phase != SessionPhase.RUNNING }) delay(5) }
        oldRelease.countDown()
        withTimeout(5_000) { while (FakeNetwork.unregistered.get() < 3) delay(5) }
        withContext(ui) { check(controller.state.phase == SessionPhase.RUNNING); controller.pause(); controller.dispose() }
        println("Production SessionController: start, pause, delayed registration, cancellation and late cleanup checked using synthetic Android stubs")
    } finally { FakeNetwork.unblock?.countDown(); FakeDraftRead.unblock?.countDown(); scope.cancel(); ui.close() }
}
