package com.doxaiz.netoptimizer.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.unit.dp
import com.doxaiz.netoptimizer.core.cellular.SignalMonitor
import com.doxaiz.netoptimizer.core.cellular.SignalProvenance
import com.doxaiz.netoptimizer.core.cellular.SignalFreshness
import com.doxaiz.netoptimizer.core.cellular.SignalFreshnessStatus
import com.doxaiz.netoptimizer.core.cellular.withoutCellData
import com.doxaiz.netoptimizer.core.dns.DnsBenchmark
import com.doxaiz.netoptimizer.core.net.CellularNetwork
import com.doxaiz.netoptimizer.core.net.BoundedNetworkConditions
import com.doxaiz.netoptimizer.core.net.PingTestOutcome
import android.os.SystemClock
import android.net.Network
import android.net.NetworkCapabilities
import android.net.ConnectivityManager
import com.doxaiz.netoptimizer.core.session.SessionNetworkGuard
import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingResultValidity
import com.doxaiz.netoptimizer.core.net.validity
import com.doxaiz.netoptimizer.core.net.PingTester
import com.doxaiz.netoptimizer.core.util.QualityText
import com.doxaiz.netoptimizer.ui.theme.AccentCyan
import com.doxaiz.netoptimizer.ui.theme.AccentGreen
import com.doxaiz.netoptimizer.ui.theme.AccentRed
import com.doxaiz.netoptimizer.ui.theme.AccentViolet
import com.doxaiz.netoptimizer.ui.components.DoxaizCard
import com.doxaiz.netoptimizer.ui.components.MeasurementAge
import com.doxaiz.netoptimizer.ui.components.HeroPanel
import com.doxaiz.netoptimizer.ui.components.MetricTile
import com.doxaiz.netoptimizer.ui.components.SectionHeader
import com.doxaiz.netoptimizer.ui.components.StatusPill
import com.doxaiz.netoptimizer.ui.components.PillTone
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

enum class WorkMode(val label: String, val color: Color) {
    NORMAL("Обычный", AccentCyan), GAME("Игра", AccentViolet), USB("USB-модем", AccentGreen)
}

private enum class CheckPhase { IDLE, CONNECTING, TCP, DNS, DONE, ERROR, CANCELLED }

private sealed interface HomeCheckWork {
    data object NoNetwork : HomeCheckWork
    data object TrackingUnavailable : HomeCheckWork
    data class Result(val network: Network, val outcome: HomeCheckOutcome) : HomeCheckWork
}

@Composable
fun HomeScreen(modifier: Modifier = Modifier, monitor: SignalMonitor, foregroundSinceMs: Long?, nowMs: Long, onOptimize: () -> Unit, onOpenSpeed: () -> Unit, expert: Boolean) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val rawSignal by monitor.state.collectAsState()
    val freshness = SignalFreshness.status(rawSignal.observedAtElapsedMs, rawSignal.modemAtElapsedMs, foregroundSinceMs, maxOf(nowMs, SystemClock.elapsedRealtime()))
    val signal = if (SignalFreshness.canDisplay(freshness)) rawSignal else rawSignal.withoutCellData()
    var expanded by rememberSaveable { mutableStateOf(false) }
    var targetKey by rememberSaveable { mutableStateOf(HomeCheckTarget.YANDEX.name) }
    val selectedTarget = HomeCheckTarget.restore(targetKey)
    var compareDns by rememberSaveable { mutableStateOf(false) }
    val details = expert || expanded
    var ping by remember { mutableStateOf<Int?>(null) }
    var jitter by remember { mutableStateOf<Int?>(null) }
    var dns by remember { mutableStateOf<HomeDnsSummary?>(null) }
    var dnsBusy by remember { mutableStateOf(false) }
    var dnsWasRequested by remember { mutableStateOf(false) }
    var checkPhase by remember { mutableStateOf(CheckPhase.IDLE) }
    var attemptsDone by remember { mutableIntStateOf(0) }
    var attemptsTotal by remember { mutableIntStateOf(6) }
    var checkResult by remember { mutableStateOf<PingResult?>(null) }
    var checkCompletedAt by remember { mutableStateOf<Long?>(null) }
    var measuredNetwork by remember { mutableStateOf<Network?>(null) }
    var errorText by remember { mutableStateOf("") }
    val busy = checkPhase == CheckPhase.CONNECTING || checkPhase == CheckPhase.TCP || checkPhase == CheckPhase.DNS
    var boostJob by remember { mutableStateOf<Job?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                boostJob?.cancel()
                if (checkPhase == CheckPhase.DONE) {
                    ping = null; jitter = null; dns = null; checkResult = null; checkCompletedAt = null; measuredNetwork = null
                    errorText = "Результат сброшен после сворачивания. Повторите проверку."
                    checkPhase = CheckPhase.ERROR
                }
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            boostJob?.cancel()
        }
    }
    LaunchedEffect(foregroundSinceMs, measuredNetwork, checkPhase) {
        val checkedNetwork = measuredNetwork
        if (foregroundSinceMs != null && checkedNetwork != null && checkPhase == CheckPhase.DONE) {
            while (isActive) {
                val current = BoundedNetworkConditions.queries.read { CellularNetwork.active(appContext) }
                if (current != checkedNetwork) {
                    ping = null; jitter = null; dns = null; checkResult = null; checkCompletedAt = null; measuredNetwork = null
                    errorText = "Сеть изменилась или её не удалось проверить. Повторите проверку."
                    checkPhase = CheckPhase.ERROR
                    break
                }
                delay(2_000)
            }
        }
    }
    // Keep progress and the result visible after a user-triggered check on smaller screens.
    LaunchedEffect(checkPhase) {
        if (checkPhase == CheckPhase.CONNECTING || checkPhase == CheckPhase.DONE ||
            checkPhase == CheckPhase.ERROR || checkPhase == CheckPhase.CANCELLED) {
            listState.animateScrollToItem(2)
        }
    }
    val validSignal = signal.rsrp in -160..-30

    fun measure() {
        if (busy) return
        ping = null; jitter = null; dns = null; checkResult = null; checkCompletedAt = null; measuredNetwork = null; errorText = ""
        dnsBusy = false; dnsWasRequested = false
        attemptsDone = 0; attemptsTotal = 6
        checkPhase = CheckPhase.CONNECTING
        val includeDns = details && compareDns
        val target = selectedTarget.pingTarget()
        boostJob = scope.launch {
            try {
                val execution = HomeCheckTasks.runner.run(HomeCheckTasks.TIMEOUT_MS) {
                    val network = CellularNetwork.active(appContext) ?: return@run HomeCheckWork.NoNetwork
                    currentCoroutineContext().ensureActive()
                    val manager = appContext.getSystemService(ConnectivityManager::class.java)
                        ?: return@run HomeCheckWork.TrackingUnavailable
                    currentCoroutineContext().ensureActive()
                    val guard = SessionNetworkGuard(network)
                    val callback = object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(available: Network) { guard.available(available) }
                        override fun onLost(lost: Network) { guard.lost(lost) }
                        override fun onCapabilitiesChanged(current: Network, caps: NetworkCapabilities) {
                            guard.capabilities(current, CellularNetwork.isDirectCellular(caps))
                        }
                    }
                    try {
                        manager.registerDefaultNetworkCallback(callback)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        return@run HomeCheckWork.TrackingUnavailable
                    }
                    try {
                        currentCoroutineContext().ensureActive()
                        val outcome = HomeCheckPlan.run(
                            sameNetwork = { guard.valid(CellularNetwork.active(appContext)) },
                            includeDns = includeDns,
                            ping = {
                                PingTester(appContext).test(target) { completed, total ->
                                    withContext(Dispatchers.Main) {
                                        attemptsDone = completed
                                        attemptsTotal = total
                                        checkPhase = CheckPhase.TCP
                                    }
                                }
                            },
                            dns = { DnsBenchmark(appContext).benchmarkAll() },
                            onDnsStart = { withContext(Dispatchers.Main) { checkPhase = CheckPhase.DNS } }
                        )
                        currentCoroutineContext().ensureActive()
                        val current = CellularNetwork.active(appContext)
                        currentCoroutineContext().ensureActive()
                        val effective = if (guard.valid(current)) outcome else HomeCheckOutcome.NetworkChanged
                        HomeCheckWork.Result(network, effective)
                    } finally {
                        try { manager.unregisterNetworkCallback(callback) } catch (_: Exception) { }
                    }
                }
                when (execution) {
                    PingTestOutcome.Busy -> {
                        errorText = "Предыдущая проверка ещё завершается. Подождите или перезапустите приложение."
                        checkPhase = CheckPhase.ERROR
                    }
                    PingTestOutcome.TimedOut -> {
                        errorText = "Проверка не завершилась вовремя. Попробуйте позже."
                        checkPhase = CheckPhase.ERROR
                    }
                    is PingTestOutcome.Value -> when (val work = execution.value) {
                        HomeCheckWork.NoNetwork -> {
                            errorText = "Мобильная сеть недоступна для замера. При VPN проверка не запускается."
                            checkPhase = CheckPhase.ERROR
                        }
                        HomeCheckWork.TrackingUnavailable -> {
                            errorText = "Не удалось отследить сеть. Попробуйте ещё раз."
                            checkPhase = CheckPhase.ERROR
                        }
                        is HomeCheckWork.Result -> when (val outcome = work.outcome) {
                            HomeCheckOutcome.NetworkChanged -> {
                                errorText = "Сеть изменилась. Повторите проверку."
                                checkPhase = CheckPhase.ERROR
                            }
                            is HomeCheckOutcome.Completed -> {
                                measuredNetwork = work.network
                                checkResult = outcome.ping
                                ping = outcome.ping.avgMs.takeIf { outcome.ping.validity() == PingResultValidity.MEASURED }
                                jitter = outcome.ping.jitterMs.takeIf { ping != null && it >= 0 }
                                dns = outcome.dns
                                dnsBusy = outcome.dnsBusy
                                dnsWasRequested = includeDns
                                checkCompletedAt = SystemClock.elapsedRealtime()
                                checkPhase = CheckPhase.DONE
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                ping = null; jitter = null; dns = null; checkResult = null; checkCompletedAt = null; measuredNetwork = null
                checkPhase = CheckPhase.CANCELLED
                throw e
            } catch (_: Exception) {
                ping = null; jitter = null; dns = null; checkResult = null; checkCompletedAt = null; measuredNetwork = null
                errorText = "Не удалось выполнить замер. Попробуйте ещё раз."
                checkPhase = CheckPhase.ERROR
            } finally {
                boostJob = null
            }
        }
    }

    LazyColumn(state = listState, modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            SectionHeader("ГЛАВНАЯ", "Состояние мобильного подключения и быстрая проверка")
        }
        item {
            HeroPanel(
                title = "МОБИЛЬНАЯ СЕТЬ",
                value = if (validSignal) QualityText.signal(signal.rsrp) else "Сигнал недоступен",
                caption = when {
                    validSignal && freshness == SignalFreshnessStatus.UNKNOWN_MODEM_TIME -> "${signal.rsrp} дБм · возраст данных неизвестен"
                    validSignal -> "${signal.rsrp} дБм · уровень сигнала, не скорость"
                    else -> "Замеры работают и без данных о сигнале"
                },
                valueColor = if (validSignal) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                accent = if (validSignal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(
                        if (validSignal) "Сигнал получен" else "Нет данных о соте",
                        if (validSignal) PillTone.GOOD else PillTone.NEUTRAL
                    )
                    if (signal.networkType != "—" && signal.networkType.isNotBlank()) {
                        StatusPill(signal.networkType, PillTone.NEUTRAL)
                    }
                }
                if (validSignal) Text(SignalProvenance.NOTICE, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onOptimize, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(18.dp)) { Text("Оптимизировать сеть", style = MaterialTheme.typography.titleMedium) }
                if (details) HomeTargetSelector(selectedTarget, enabled = !busy) { choice ->
                    targetKey = choice.name
                    // A previous result belongs to its original destination, not the new choice.
                    ping = null; jitter = null; dns = null; dnsBusy = false; checkResult = null
                    checkCompletedAt = null; measuredNetwork = null; errorText = ""; checkPhase = CheckPhase.IDLE
                    dnsWasRequested = false
                }
                if (details) HomeDnsOption(compareDns, enabled = !busy) { compareDns = it }
                OutlinedButton(onClick = { measure() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(18.dp)) {
                    Text(if (busy) "Проверяем…" else if (details && compareDns) "Проверить связь и DNS" else if (selectedTarget != HomeCheckTarget.YANDEX) "Проверить связь · ${selectedTarget.label}" else "Проверить связь")
                }
                OutlinedButton(onClick = onOpenSpeed, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(18.dp)) {
                    Text("Измерить скорость")
                }
                if (busy) {
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(when (checkPhase) {
                                CheckPhase.CONNECTING -> "Подключаемся к сайту…"
                                CheckPhase.TCP -> "Проверка связи: $attemptsDone из $attemptsTotal"
                                CheckPhase.DNS -> "Сравниваем DNS…"
                                else -> "Проверяем…"
                            }, style = MaterialTheme.typography.titleSmall)
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            TextButton(onClick = { boostJob?.cancel() }) { Text("Остановить проверку") }
                        }
                    }
                }
                if (checkPhase == CheckPhase.DONE) checkResult?.let { result ->
                    val summary = homeCheckSummary(result)
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("РЕЗУЛЬТАТ ПРОВЕРКИ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(summary.headline, style = MaterialTheme.typography.headlineSmall,
                                color = when {
                                    !summary.hasMeasurement -> MaterialTheme.colorScheme.error
                                    result.avgMs > 120 -> AccentRed
                                    result.avgMs > 70 || result.successfulAttempts < result.attemptsMade -> AccentCyan
                                    else -> AccentGreen
                                })
                            Text(summary.explanation, style = MaterialTheme.typography.bodySmall)
                            HomeLatencyDetailsContent(result, expanded = details)
                            Text(MeasurementAge.label(checkCompletedAt, maxOf(nowMs, SystemClock.elapsedRealtime())),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (details) HomeDnsResult(dns, dnsBusy, dnsWasRequested)
                            HomeCopyButton(result, checkCompletedAt, onCopy = { clipboard.setText(AnnotatedString(it)) })
                        }
                    }
                }
                if (checkPhase == CheckPhase.ERROR || checkPhase == CheckPhase.CANCELLED) {
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Text(if (checkPhase == CheckPhase.CANCELLED) "Проверка остановлена." else errorText,
                            modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (!expert) TextButton(onClick = { expanded = !expanded }, enabled = !busy) { Text(if (expanded) "Скрыть подробности" else "Показать подробности") }
            }
        }
        if (details) item { ConnectionGuide(hasDisplayableSignal = validSignal) }
        if (details) item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("ПИНГ · TCP", ping?.let { "$it мс" } ?: "—", ping?.let { QualityText.ping(it) + (jitter?.let { value -> " · джиттер $value мс" } ?: " · джиттер недоступен") } ?: "Нет замера", Modifier.weight(1f), ping?.let { if (it <= 70) AccentGreen else MaterialTheme.colorScheme.error } ?: MaterialTheme.colorScheme.onSurfaceVariant)
                MetricCard("СИГНАЛ · RSRP", if (validSignal) "${signal.rsrp} dBm" else "—", if (validSignal) QualityText.signal(signal.rsrp) + (if (freshness == SignalFreshnessStatus.UNKNOWN_MODEM_TIME) " · возраст неизвестен" else "") else if (freshness == SignalFreshnessStatus.STALE_MODEM) "Данные модема устарели" else "Нет свежих данных о соте", Modifier.weight(1f), if (validSignal && signal.rsrp >= -100) AccentGreen else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (details) item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HomeDnsMetric(dns, Modifier.weight(1f))
                MetricCard("СЕТЬ", signal.networkType, "${signal.operator} · ${signal.band}", Modifier.weight(1f), MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** These two views share the same validated summary, including ties and missing data. */
@Composable
internal fun HomeDnsResult(dns: HomeDnsSummary?, busy: Boolean = false, requested: Boolean = true) {
    Text(if (!requested) "DNS: не проверяли." else if (busy) "DNS: предыдущие проверки ещё завершаются." else dns?.resultLine ?: "DNS: результата нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun HomeDnsMetric(dns: HomeDnsSummary?, modifier: Modifier = Modifier) {
    MetricCard("DNS · МИНИМУМ", dns?.let { "${it.medianMs} мс" } ?: "—", dns?.tileDetail ?: "Нет замера", modifier, MaterialTheme.colorScheme.primary)
}

@Composable
private fun MetricCard(title: String, value: String, desc: String, modifier: Modifier, valueColor: Color) =
    MetricTile(label = title, value = value, detail = desc, modifier = modifier, valueColor = valueColor)
