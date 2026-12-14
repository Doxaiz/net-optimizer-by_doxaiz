package com.doxaiz.netoptimizer.core.session

import android.content.Context
import android.os.SystemClock
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.doxaiz.netoptimizer.core.cellular.SignalMonitor
import com.doxaiz.netoptimizer.core.cellular.SignalFreshness
import com.doxaiz.netoptimizer.core.cellular.SignalFreshnessStatus
import com.doxaiz.netoptimizer.core.data.SessionEntity
import com.doxaiz.netoptimizer.core.data.SessionRepository
import com.doxaiz.netoptimizer.core.net.CellularNetwork
import com.doxaiz.netoptimizer.core.net.PingTarget
import com.doxaiz.netoptimizer.core.net.PingTester
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

enum class SessionPhase { RESTORING, RECOVERY_ERROR, IDLE, STARTING, RUNNING, PAUSED, SAVING, DELETING }

data class SessionUiState(
    val phase: SessionPhase = SessionPhase.IDLE,
    val progress: SessionProgress = SessionProgress(),
    val seconds: Long = 0,
    val mode: String = "Обычный",
    val sessionId: Long = 0,
    val startedAt: Long = 0,
    val message: String = ""
)

private sealed interface SessionStartResult {
    data class Ready(val guard: SessionNetworkGuard<Network>) : SessionStartResult
    data class Unavailable(val message: String) : SessionStartResult
}

/** Lives above tab screens. Work is suspended when its host activity stops. */
class SessionController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val repository: SessionRepository,
    private val monitor: SignalMonitor
) {
    private val drafts = SessionDraftStore(context)
    var state by mutableStateOf(SessionUiState(phase = SessionPhase.RESTORING))
        private set
    private var probeJob: Job? = null
    private var tickerJob: Job? = null
    private var recoveryJob: Job? = null
    private var networkGuard: SessionNetworkGuard<Network>? = null
    private var registration: SessionRegistrationRunner.Handle<SessionStartResult>? = null
    private var startJob: Job? = null
    private var startPrevious: SessionUiState? = null

    init { restoreDraft() }

    fun restoreDraft() {
        if (state.phase != SessionPhase.RESTORING && state.phase != SessionPhase.RECOVERY_ERROR) return
        recoveryJob?.cancel()
        state = state.copy(phase = SessionPhase.RESTORING, message = "Проверяем черновик…")
        recoveryJob = scope.launch {
            val result = BoundedSessionDraftReads.reads.read { drafts.load() }
            val loaded = when (result) {
                SessionDraftReadResult.Busy -> {
                    state = state.copy(phase = SessionPhase.RECOVERY_ERROR, message = "Чтение черновика ещё завершается. Подождите и попробуйте ещё раз.")
                    return@launch
                }
                SessionDraftReadResult.TimedOut -> {
                    state = state.copy(phase = SessionPhase.RECOVERY_ERROR, message = "Не удалось вовремя прочитать черновик. Попробуйте позже.")
                    return@launch
                }
                is SessionDraftReadResult.Value -> result.value
            }
            if (loaded.isFailure) {
                state = state.copy(phase = SessionPhase.RECOVERY_ERROR, message = "Не удалось прочитать черновик. Попробуйте ещё раз или удалите его.")
                return@launch
            }
            val draft = loaded.getOrNull()
            if (draft == null) {
                state = SessionUiState()
                return@launch
            }
            try {
                val saved = repository.find(draft.id)
                if (saved == null) {
                    state = SessionUiState(phase = SessionPhase.PAUSED, progress = draft.progress,
                        seconds = draft.progress.elapsedMs / 1000, mode = draft.mode,
                        sessionId = draft.id, startedAt = draft.startedAt,
                        message = "Черновик восстановлен. Продолжите замер или сохраните сессию.")
                } else if (saved.timestamp == draft.startedAt && saved.mode == draft.mode) {
                    drafts.clear()
                    state = SessionUiState(message = "Предыдущая сессия уже сохранена в истории.")
                } else {
                    state = state.copy(phase = SessionPhase.RECOVERY_ERROR, message = "Черновик конфликтует с записью в истории. Он не удалён.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                state = state.copy(phase = SessionPhase.RECOVERY_ERROR, message = "Не удалось проверить черновик. Попробуйте ещё раз.")
            }
        }
    }

    fun startOrResume(mode: String) {
        if (state.phase != SessionPhase.IDLE && state.phase != SessionPhase.PAUSED) return
        val previous = state
        startPrevious = previous
        state = previous.copy(phase = SessionPhase.STARTING, message = "Подготавливаем замер…")
        val appContext = context.applicationContext
        val task = scope.launch(start = CoroutineStart.LAZY) {
            var handle: SessionRegistrationRunner.Handle<SessionStartResult>? = null
            var transferred = false
            try {
                handle = SessionRegistrations.runner.start { publish ->
                    val network = CellularNetwork.active(appContext)
                    currentCoroutineContext().ensureActive()
                    if (network == null) {
                        publish(SessionStartResult.Unavailable("Подключите мобильный интернет."))
                        return@start
                    }
                    val battery = CellularNetwork.batteryOk(appContext)
                    currentCoroutineContext().ensureActive()
                    if (!battery) {
                        publish(SessionStartResult.Unavailable("Для замера нужен заряд не ниже 20% и доступные данные батареи."))
                        return@start
                    }
                    val manager = appContext.getSystemService(ConnectivityManager::class.java)
                    currentCoroutineContext().ensureActive()
                    if (manager == null) {
                        publish(SessionStartResult.Unavailable("Не удалось отслеживать мобильную сеть."))
                        return@start
                    }
                    val guard = SessionNetworkGuard(network)
                    fun changed() {
                        scope.launch {
                            if (networkGuard === guard && state.phase == SessionPhase.RUNNING && guard.wasChanged()) {
                                pause("Сессия приостановлена: мобильная сеть недоступна или изменилась.")
                            }
                        }
                    }
                    val callback = object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(available: Network) { guard.available(available); changed() }
                        override fun onLost(lost: Network) { guard.lost(lost); changed() }
                        override fun onCapabilitiesChanged(current: Network, caps: NetworkCapabilities) {
                            guard.capabilities(current, CellularNetwork.isDirectCellular(caps))
                            changed()
                        }
                    }
                    try {
                        manager.registerDefaultNetworkCallback(callback)
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) {
                        publish(SessionStartResult.Unavailable("Не удалось отслеживать мобильную сеть. Попробуйте ещё раз."))
                        return@start
                    }
                    try {
                        currentCoroutineContext().ensureActive()
                        val current = CellularNetwork.active(appContext)
                        currentCoroutineContext().ensureActive()
                        if (!guard.valid(current)) {
                            publish(SessionStartResult.Unavailable("Мобильная сеть изменилась. Попробуйте ещё раз."))
                            return@start
                        }
                        publish(SessionStartResult.Ready(guard))
                        awaitCancellation()
                    } finally {
                        try { manager.unregisterNetworkCallback(callback) } catch (_: Exception) { }
                    }
                }
                if (handle == null) {
                    state = previous.copy(message = "Предыдущая сессия ещё завершается. Подождите или перезапустите приложение.")
                    return@launch
                }
                when (val result = handle.awaitReady(SessionRegistrations.START_TIMEOUT_MS)) {
                    SessionRegistrationResult.Failed -> state = previous.copy(message = "Не удалось подготовить сессию. Попробуйте ещё раз.")
                    SessionRegistrationResult.TimedOut -> state = previous.copy(message = "Подготовка сессии не завершилась вовремя. Попробуйте позже.")
                    is SessionRegistrationResult.Ready -> when (val prepared = result.value) {
                        is SessionStartResult.Unavailable -> state = previous.copy(message = prepared.message)
                        is SessionStartResult.Ready -> {
                            if (prepared.guard.wasChanged()) {
                                state = previous.copy(message = "Мобильная сеть изменилась. Попробуйте ещё раз.")
                            } else {
                                registration = handle
                                networkGuard = prepared.guard
                                transferred = true
                                try {
                                    beginRunning(mode, previous.phase == SessionPhase.IDLE, prepared.guard)
                                    startPrevious = null
                                } catch (_: Exception) {
                                    transferred = false
                                    probeJob?.cancel(); probeJob = null
                                    tickerJob?.cancel(); tickerJob = null
                                    registration = null; networkGuard = null
                                    state = previous.copy(message = "Не удалось начать сессию. Попробуйте ещё раз.")
                                }
                            }
                        }
                    }
                }
            } finally {
                if (!transferred) handle?.close()
                // A cancelled older attempt must never reset a newer attempt's state.
                if (startJob === currentCoroutineContext()[Job]) {
                    if (state.phase == SessionPhase.STARTING) state = previous.copy(message = "Запуск сессии отменён.")
                    startJob = null
                    startPrevious = null
                }
            }
        }
        startJob = task
        task.start()
    }

    private fun beginRunning(mode: String, isNew: Boolean, guard: SessionNetworkGuard<Network>) {
        val newProgress = (if (isNew) SessionProgress() else state.progress).resume(SystemClock.elapsedRealtime())
        val randomId = UUID.randomUUID().mostSignificantBits or Long.MIN_VALUE
        state = state.copy(phase = SessionPhase.RUNNING, progress = newProgress,
            seconds = newProgress.elapsedAt(SystemClock.elapsedRealtime()) / 1000,
            mode = if (isNew) mode else state.mode,
            sessionId = if (isNew) (if (randomId == -1L) -2L else randomId) else state.sessionId,
            startedAt = if (isNew) System.currentTimeMillis() else state.startedAt, message = "")
        checkpoint()
        val tester = PingTester(context)
        val appContext = context.applicationContext
        val checks = BoundedSessionRuntimeChecks.checks
        probeJob = scope.launch(start = CoroutineStart.LAZY) {
            val dnsRetry = SessionDnsRetry()
            while (true) {
                if (!checks.sameNetwork(guard) { CellularNetwork.active(appContext) }) {
                    pause("Сессия приостановлена: сеть изменилась или её не удалось проверить.")
                    return@launch
                }
                val outcome = SessionProbePolicy.run {
                    tester.test(PingTarget("Яндекс", "yandex.ru", 443, ""))
                }
                if (!checks.sameNetwork(guard) { CellularNetwork.active(appContext) }) {
                    pause("Сессия приостановлена: сеть изменилась или её не удалось проверить.")
                    return@launch
                }
                var waitMs = 5_000L
                when (outcome.action) {
                    SessionProbeAction.PAUSE_BATTERY -> {
                        pause("Сессия приостановлена: заряд ниже 20% или данные батареи недоступны.")
                        return@launch
                    }
                    SessionProbeAction.PAUSE_NETWORK -> {
                        pause("Сессия приостановлена: сеть изменилась или её не удалось проверить.")
                        return@launch
                    }
                    SessionProbeAction.PAUSE_NETWORK_CHECK -> {
                        pause("Сессия приостановлена: не удалось отследить мобильную сеть.")
                        return@launch
                    }
                    SessionProbeAction.PAUSE_BUSY -> {
                        pause("Сессия на паузе: предыдущие проверки ещё завершаются. Подождите или перезапустите приложение.")
                        return@launch
                    }
                    SessionProbeAction.PAUSE_TIMEOUT -> {
                        pause("Сессия на паузе: проверка не завершилась вовремя. Попробуйте продолжить позже.")
                        return@launch
                    }
                    SessionProbeAction.PAUSE_INVALID -> {
                        pause("Сессия приостановлена: результат замера недостоверен. Попробуйте снова.")
                        return@launch
                    }
                    SessionProbeAction.PAUSE_ERROR -> {
                        pause("Сессия приостановлена: не удалось выполнить замер. Попробуйте снова.")
                        return@launch
                    }
                    SessionProbeAction.RETRY_DNS -> {
                        val decision = dnsRetry.failed()
                        val retryAfter = decision.retryAfterMs
                        if (retryAfter == null) {
                            pause("Сессия на паузе: не удалось определить адрес после ${decision.failures} попыток. Проверьте сеть и продолжите вручную.")
                            return@launch
                        }
                        waitMs = retryAfter
                        state = state.copy(message = "Не удалось определить адрес (${decision.failures}/${SessionDnsRetry.MAX_FAILURES}). Повторяем.")
                    }
                    SessionProbeAction.RECORD -> {
                        dnsRetry.completedSeries()
                        val result = requireNotNull(outcome.result)
                        val progress = try {
                            state.progress.addCompleted(result.avgMs, result.attemptsMade, result.successfulAttempts)
                        } catch (_: IllegalArgumentException) {
                            pause("Сессия приостановлена: не удалось добавить замер. Сохраните сессию или начните новую.")
                            return@launch
                        }
                        state = state.copy(progress = progress, message = "")
                        checkpoint()
                    }
                }
                delay(waitMs)
            }
        }
        tickerJob = scope.launch(start = CoroutineStart.LAZY) {
            var ticks = 0
            while (true) {
                if (!checks.sameNetwork(guard) { CellularNetwork.active(appContext) }) {
                    pause("Сессия приостановлена: сеть изменилась или её не удалось проверить.")
                    return@launch
                }
                state = state.copy(seconds = state.progress.elapsedAt(SystemClock.elapsedRealtime()) / 1000)
                if (ticks++ % 5 == 0) {
                    if (checks.batteryOk { CellularNetwork.batteryOk(appContext) } != true) {
                        pause("Сессия приостановлена: заряд ниже 20% или данные батареи недоступны.")
                        return@launch
                    }
                    checkpoint()
                }
                delay(1000)
            }
        }
        // Both references must exist before a synchronous busy result can pause the session.
        probeJob?.start()
        tickerJob?.start()
    }

    private fun checkpoint() {
        if (state.phase != SessionPhase.RUNNING && state.phase != SessionPhase.PAUSED) return
        try {
            val progress = state.progress.pause(SystemClock.elapsedRealtime())
            drafts.save(SessionDraft(state.sessionId, state.startedAt, state.mode, progress))
        } catch (_: Exception) {
            state = state.copy(message = "Не удалось записать черновик. Сохранение после выгрузки не гарантируется.")
        }
    }

    fun pause(reason: String = "Сессия на паузе.") {
        if (state.phase == SessionPhase.STARTING) {
            val previous = startPrevious ?: SessionUiState()
            startPrevious = null
            startJob?.cancel(); startJob = null
            state = previous.copy(message = "Запуск сессии отменён.")
            return
        }
        if (state.phase != SessionPhase.RUNNING) return
        probeJob?.cancel(); probeJob = null
        tickerJob?.cancel(); tickerJob = null
        networkGuard = null
        registration?.close(); registration = null
        val progress = state.progress.pause(SystemClock.elapsedRealtime())
        state = state.copy(phase = SessionPhase.PAUSED, progress = progress, seconds = progress.elapsedMs / 1000, message = reason)
        checkpoint()
    }

    fun discardDraft() {
        if (state.phase != SessionPhase.PAUSED && state.phase != SessionPhase.RECOVERY_ERROR) return
        val previous = state
        state = state.copy(phase = SessionPhase.DELETING, message = "Удаляем черновик…")
        scope.launch {
            try {
                drafts.clear()
                state = SessionUiState(message = "Черновик удалён.")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                state = previous.copy(message = "Не удалось подтвердить удаление черновика. Попробуйте ещё раз.")
            }
        }
    }

    fun stopAndSave(foregroundSinceMs: Long?) {
        if (state.phase == SessionPhase.RUNNING) pause()
        if (state.phase != SessionPhase.PAUSED) return
        val snapshot = state
        if (snapshot.progress.sampleCount == 0) {
            state = snapshot.copy(message = "Нет успешных замеров. Продолжите сессию или удалите черновик.")
            return
        }
        state = state.copy(phase = SessionPhase.SAVING, message = "Сохраняем…")
        val signal = monitor.state.value
        // Stored rows have no timestamp/quality flag: do not turn uncertain cell data into facts.
        val savedAtElapsedMs = SystemClock.elapsedRealtime()
        val cellFresh = SignalFreshness.status(signal.observedAtElapsedMs, signal.modemAtElapsedMs, foregroundSinceMs, savedAtElapsedMs) == SignalFreshnessStatus.FRESH
        val operator = SessionSignalPolicy.operatorAtSave(signal.operator, signal.operatorObservedAtElapsedMs, foregroundSinceMs, savedAtElapsedMs)
        scope.launch {
            var saved = false
            try {
                repository.save(SessionEntity(
                    id = snapshot.sessionId,
                    name = "Сессия · ${snapshot.mode}", timestamp = snapshot.startedAt,
                    mode = snapshot.mode, durationSec = snapshot.seconds,
                    avgPingMs = snapshot.progress.averageLatency(), maxPingMs = snapshot.progress.maxLatency,
                    lossPercent = snapshot.progress.failedPercent(), avgSpeedMbps = -1.0,
                    dropsCount = -1, avgRsrp = if (cellFresh) signal.rsrp else 0, band = if (cellFresh) signal.band else "—",
                    dnsName = "Не определён", operator = operator,
                    pingHistory = snapshot.progress.history.joinToString(",")
                ))
                saved = true
                drafts.clear()
                state = SessionUiState(message = "Сессия сохранена.")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                state = if (saved) snapshot.copy(phase = SessionPhase.RECOVERY_ERROR, message = "Сессия сохранена, но черновик не удалён. Повторите восстановление.")
                    else snapshot.copy(phase = SessionPhase.PAUSED, message = "Не удалось завершить сохранение. Попробуйте ещё раз.")
            }
        }
    }

    fun dispose() {
        pause("Сессия на паузе: экран закрыт.")
        probeJob?.cancel(); tickerJob?.cancel(); recoveryJob?.cancel(); startJob?.cancel(); registration?.close()
    }
}
