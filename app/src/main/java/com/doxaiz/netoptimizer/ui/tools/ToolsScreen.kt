package com.doxaiz.netoptimizer.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.unit.dp
import com.doxaiz.netoptimizer.core.cellular.CarrierProfiles
import com.doxaiz.netoptimizer.core.cellular.SignalMonitor
import com.doxaiz.netoptimizer.core.cellular.SignalProvenance
import com.doxaiz.netoptimizer.core.cellular.SignalHelpPolicy
import com.doxaiz.netoptimizer.core.cellular.SignalStrengthDescription
import com.doxaiz.netoptimizer.core.cellular.SignalStrengthLevel
import com.doxaiz.netoptimizer.core.cellular.SignalFreshness
import com.doxaiz.netoptimizer.core.cellular.SignalFreshnessStatus
import com.doxaiz.netoptimizer.core.cellular.withoutCellData
import com.doxaiz.netoptimizer.core.cellular.SignalHistory
import com.doxaiz.netoptimizer.core.cellular.SignalObservation
import com.doxaiz.netoptimizer.core.cellular.SignalState
import com.doxaiz.netoptimizer.core.cellular.RadioChannels
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import com.doxaiz.netoptimizer.core.dns.DnsBenchmark
import com.doxaiz.netoptimizer.core.dns.PrivateDns
import com.doxaiz.netoptimizer.core.net.KeepAliveEngine
import com.doxaiz.netoptimizer.core.net.KeepAliveProfile
import com.doxaiz.netoptimizer.core.net.KeepAliveStatus
import com.doxaiz.netoptimizer.core.net.BoundedNetworkConditions
import com.doxaiz.netoptimizer.core.net.LoadedLatency
import com.doxaiz.netoptimizer.core.net.description
import com.doxaiz.netoptimizer.core.util.Beeper
import com.doxaiz.netoptimizer.core.dns.DnsCatalog
import com.doxaiz.netoptimizer.core.dns.DnsRanking
import com.doxaiz.netoptimizer.core.dns.DnsServer
import com.doxaiz.netoptimizer.core.net.CustomTarget
import com.doxaiz.netoptimizer.core.net.PingStatus
import com.doxaiz.netoptimizer.core.net.PingCatalog
import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingResultValidity
import com.doxaiz.netoptimizer.core.net.validity
import com.doxaiz.netoptimizer.core.net.PingTarget
import com.doxaiz.netoptimizer.core.net.PingTester
import com.doxaiz.netoptimizer.core.net.SpeedResult
import com.doxaiz.netoptimizer.core.net.SpeedTester
import com.doxaiz.netoptimizer.core.net.SpeedStatus
import com.doxaiz.netoptimizer.core.net.SpeedTestMode
import com.doxaiz.netoptimizer.core.net.SpeedDirection
import com.doxaiz.netoptimizer.core.net.BatteryHealth
import com.doxaiz.netoptimizer.core.net.SpeedDiagnostics
import com.doxaiz.netoptimizer.core.net.speedQuickAdvice
import com.doxaiz.netoptimizer.core.net.SpeedComparisonStatus
import com.doxaiz.netoptimizer.core.net.SpeedResultNetwork
import com.doxaiz.netoptimizer.core.net.SpeedDisplayStatus
import com.doxaiz.netoptimizer.core.net.CellularNetwork
import com.doxaiz.netoptimizer.core.net.SpeedHint
import com.doxaiz.netoptimizer.core.net.NetworkConditionLevel
import com.doxaiz.netoptimizer.core.net.NetworkConditionPolicy
import com.doxaiz.netoptimizer.core.net.NetworkConditionReader
import com.doxaiz.netoptimizer.core.net.NetworkConditions
import com.doxaiz.netoptimizer.core.net.NetworkConditionSnapshot
import com.doxaiz.netoptimizer.core.net.isFresh
import com.doxaiz.netoptimizer.ui.theme.AccentCyan
import com.doxaiz.netoptimizer.ui.theme.AccentGreen
import com.doxaiz.netoptimizer.ui.theme.AccentRed
import com.doxaiz.netoptimizer.ui.components.DoxaizCard
import com.doxaiz.netoptimizer.ui.components.MeasurementAge
import com.doxaiz.netoptimizer.ui.components.StatusPill
import com.doxaiz.netoptimizer.ui.components.PillTone
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.cos
import kotlin.math.sin

private enum class ToolsSection(val label: String) {
    SIGNAL("Сигнал"), DNS("DNS"), TESTS("Замеры"), USB("USB-модем")
}

@Composable
fun ToolsScreen(modifier: Modifier = Modifier, monitor: SignalMonitor, foregroundSinceMs: Long?, nowMs: Long, expert: Boolean, onOpenSettings: () -> Unit,
                speedRequested: Boolean = false, onSpeedRequestConsumed: () -> Unit = {}) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val rawSignal by monitor.state.collectAsState()

    var section by rememberSaveable { mutableStateOf(ToolsSection.SIGNAL) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    SpeedShortcutEffect(speedRequested, section, listState, selectTests = { section = ToolsSection.TESTS },
        consumed = onSpeedRequestConsumed)
    val details = expert || expanded
    LaunchedEffect(details) {
        if (!details && section != ToolsSection.SIGNAL && section != ToolsSection.TESTS) section = ToolsSection.SIGNAL
    }
    var soundOn by remember { mutableStateOf(false) }
    var vibOn by remember { mutableStateOf(false) }
    var radioError by remember { mutableStateOf(false) }
    var dialError by remember { mutableStateOf(false) }
    var showTestingGuide by remember { mutableStateOf(false) }
    var dnsList by remember { mutableStateOf(DnsCatalog.servers) }
    var benching by remember { mutableStateOf(false) }
    var benchJob by remember { mutableStateOf<Job?>(null) }
    var dnsError by remember { mutableStateOf(false) }
    var dnsTried by remember { mutableStateOf(false) }
    var dnsCompletedAt by remember { mutableStateOf<Long?>(null) }
    var pingCompletedAt by remember { mutableStateOf<Long?>(null) }
    var customCompletedAt by remember { mutableStateOf<Long?>(null) }
    var pingResults by remember { mutableStateOf<Map<String, PingResult>>(emptyMap()) }
    var pingTesting by remember { mutableStateOf(false) }
    var pingError by remember { mutableStateOf(false) }
    var pingJob by remember { mutableStateOf<Job?>(null) }
    var customHost by rememberSaveable { mutableStateOf("") }
    var customPort by rememberSaveable { mutableStateOf("443") }
    var customError by remember { mutableStateOf<String?>(null) }
    var customResult by remember { mutableStateOf<PingResult?>(null) }
    var customTesting by remember { mutableStateOf(false) }
    var customJob by remember { mutableStateOf<Job?>(null) }
    var speed by remember { mutableStateOf<SpeedResult?>(null) }
    var previousSpeed by remember { mutableStateOf<SpeedResult?>(null) }
    var speedTesting by remember { mutableStateOf(false) }
    var speedError by remember { mutableStateOf(false) }
    var speedCancelled by remember { mutableStateOf(false) }
    var speedJob by remember { mutableStateOf<Job?>(null) }
    var speedMode by rememberSaveable { mutableStateOf(SpeedTestMode.ECONOMY) }
    var speedComparisonClock by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var speedResultClock by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var speedCurrentNetwork by remember { mutableStateOf<Long?>(null) }
    var speedNetworkChecked by remember { mutableStateOf(false) }

    val bench = remember { DnsBenchmark(context) }
    val keepAliveEngine = remember { KeepAliveEngine(context.applicationContext) }
    val keepAliveState by keepAliveEngine.state.collectAsState()
    LaunchedEffect(details) {
        if (!details) {
            soundOn = false
            vibOn = false
            keepAliveEngine.stop()
            benchJob?.cancel()
            pingJob?.cancel()
            customJob?.cancel()
        }
    }
    val pingTester = remember { PingTester(context) }
    val speedTester = remember { SpeedTester(context.applicationContext) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var foreground by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    var resumeGeneration by remember(lifecycle) { mutableIntStateOf(0) }
    var conditionRefresh by remember { mutableIntStateOf(0) }
    var networkSnapshot by rememberNetworkConditionState(foreground && section == ToolsSection.TESTS, resumeGeneration, conditionRefresh) {
        BoundedNetworkConditions.queries.read { NetworkConditionReader.readSnapshot(appContext) }
    }
    var networkConditionClock by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(foreground, section, networkSnapshot) {
        if (foreground && section == ToolsSection.TESTS && networkSnapshot != null) {
            do {
                networkConditionClock = SystemClock.elapsedRealtime()
                if (!networkSnapshot.isFresh(networkConditionClock)) break
                delay(1_000)
            } while (true)
        }
    }
    LaunchedEffect(speed, foreground, section) {
        speedNetworkChecked = false
        speedCurrentNetwork = null
        if (foreground && section == ToolsSection.TESTS && speed?.status == SpeedStatus.COMPLETED) {
            while (isActive) {
                // Do not keep an older identity visible while a new system lookup is pending.
                speedNetworkChecked = false
                speedCurrentNetwork = null
                speedCurrentNetwork = BoundedNetworkConditions.queries.read { CellularNetwork.active(appContext)?.networkHandle }
                speedResultClock = SystemClock.elapsedRealtime()
                speedNetworkChecked = true
                delay(5_000)
            }
        }
    }
    LaunchedEffect(previousSpeed, speed, foreground) {
        speedComparisonClock = SystemClock.elapsedRealtime()
        val firstTime = previousSpeed?.completedAtElapsedMs
        if (foreground && firstTime != null && firstTime >= 0 && speedComparisonClock >= firstTime) {
            val age = speedComparisonClock - firstTime
            if (age < SpeedDiagnostics.COMPARISON_WINDOW_MS) {
                delay(SpeedDiagnostics.COMPARISON_WINDOW_MS - age)
                speedComparisonClock = SystemClock.elapsedRealtime()
            }
        }
    }
    var signalHistory by remember { mutableStateOf<List<SignalObservation>>(emptyList()) }
    var signalClock by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val freshness = SignalFreshness.status(rawSignal.observedAtElapsedMs, rawSignal.modemAtElapsedMs, foregroundSinceMs, maxOf(nowMs, signalClock, SystemClock.elapsedRealtime()))
    val signal = if (SignalFreshness.canDisplay(freshness)) rawSignal else rawSignal.withoutCellData()
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) { foreground = true; resumeGeneration++ }
            if (event == Lifecycle.Event.ON_STOP) {
                foreground = false
                networkSnapshot = null
                signalHistory = emptyList()
                speedJob?.cancel()
                benchJob?.cancel()
                pingJob?.cancel()
                customJob?.cancel()
                keepAliveEngine.stop()
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            speedJob?.cancel()
            benchJob?.cancel()
            pingJob?.cancel()
            customJob?.cancel()
            keepAliveEngine.stop()
        }
    }
    LaunchedEffect(monitor, section, foreground, foregroundSinceMs) {
        signalHistory = emptyList()
        if (foreground && foregroundSinceMs != null && section == ToolsSection.SIGNAL) {
            val openedAt = SystemClock.elapsedRealtime()
            monitor.state.collect { reading ->
                val at = reading.observedAtElapsedMs
                if (at != null && at >= openedAt) {
                    val status = SignalFreshness.status(at, reading.modemAtElapsedMs, foregroundSinceMs, SystemClock.elapsedRealtime())
                    val value = if (SignalFreshness.canDisplay(status)) reading.rsrp else 0
                    signalHistory = SignalHistory.append(signalHistory, at, value, reading.networkType)
                }
            }
        }
    }
    LaunchedEffect(section, foreground) {
        if (foreground && section == ToolsSection.SIGNAL) {
            while (isActive) {
                signalClock = SystemClock.elapsedRealtime()
                signalHistory = SignalHistory.trim(signalHistory, signalClock)
                delay(1_000)
            }
        }
    }
    LaunchedEffect(section) {
        if (section != ToolsSection.TESTS) {
            speedJob?.cancel()
            pingJob?.cancel()
            customJob?.cancel()
        }
        if (section != ToolsSection.DNS) benchJob?.cancel()
        if (section != ToolsSection.SIGNAL) keepAliveEngine.stop()
    }

    if (showTestingGuide) {
        AlertDialog(
            onDismissRequest = { showTestingGuide = false },
            title = { Text("Системное меню сведений") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("На некоторых Android меню «Информация о телефоне» открывается через телефонный набор кода *#*#4636#*#*. На XOS или у оператора оно может отсутствовать. Приложение код не набирает и настройки не меняет.")
                    Text("Перед изменениями запишите исходный режим. Только LTE и NR/LTE могут нарушить звонки, SMS и экстренные вызовы, если VoLTE не работает; NR only может не подключиться в сетях 5G NSA. Мы не можем подтвердить VoLTE. Не меняйте переключатель питания радио и инженерные параметры.", style = MaterialTheme.typography.bodySmall)
                    Text("Меню может показывать IMEI и другие личные данные — не пересылайте их.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { showTestingGuide = false; dialError = !openDialer(context) }) { Text("Открыть телефон") } },
            dismissButton = { TextButton(onClick = { showTestingGuide = false }) { Text("Закрыть") } }
        )
    }

    val compactHeader = LocalDensity.current.fontScale >= 1.5f
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Spacer(Modifier.height(if (compactHeader) 4.dp else 14.dp))
        if (compactHeader) {
            Text("Инструменты", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text("Замеры: мобильная сеть", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text("ИНСТРУМЕНТЫ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text("Диагностика сети", style = MaterialTheme.typography.headlineMedium)
            Text("Замеры выполняются только через мобильное подключение.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            (if (details) ToolsSection.entries else listOf(ToolsSection.SIGNAL, ToolsSection.TESTS)).forEach { item ->
                FilterChip(selected = section == item, onClick = { section = item }, label = { Text(item.label) })
            }
        }
        if (!expert) TextButton(onClick = {
            expanded = !expanded
            if (!expanded && section != ToolsSection.SIGNAL && section != ToolsSection.TESTS) section = ToolsSection.SIGNAL
        }) { Text(if (compactHeader) { if (expanded) "Скрыть" else "Ещё" } else if (expanded) "Скрыть дополнительные инструменты" else "Показать дополнительные инструменты") }
        Spacer(Modifier.height(4.dp))
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Радар
            if (section == ToolsSection.SIGNAL) item {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Живой радар сигнала", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        RadarCanvas(rsrp = signal.rsrp, soundOn = soundOn, vibOn = vibOn)
                        Text(if (signal.rsrp in -160..-30) "${signal.rsrp} dBm" else "Нет данных о сигнале", style = MaterialTheme.typography.headlineSmall)
                        if (signal.rsrp !in -160..-30) {
                            SignalMissingGuidance(freshness, rawSignal.hasPermission, onOpenSettings)
                        }
                        SignalStrengthSummary(signal.rsrp, signal.networkType, freshness)
                        val freshnessText = when (freshness) {
                            SignalFreshnessStatus.STALE_MODEM -> "Сведения от модема старше 30 секунд. Показания скрыты, звук и вибрация отключены до обновления."
                            SignalFreshnessStatus.STALE_POLL -> "Нет свежего опроса Android. Показания скрыты, звук и вибрация отключены до обновления."
                            SignalFreshnessStatus.UNKNOWN_MODEM_TIME -> if (signal.networkType != "—") "Время получения от модема неизвестно: показания могут быть устаревшими." else null
                            SignalFreshnessStatus.FRESH -> "Время данных модема приблизительное; актуальность не гарантирована."
                        }
                        freshnessText?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        if (signal.networkType != "—") SignalProvenanceNote()
                        Spacer(Modifier.height(8.dp))
                        if (details) CurrentCellDetails(signal)
                        if (details && signal.neighbors.isNotEmpty()) {
                            Text(
                                "Соседние соты: " + signal.neighbors.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (details) Text("Кэш Android читается примерно раз в 3 с; обновление у модема запрашивается не чаще 15 с при заряде от 20%. Android может ограничить запрос или вернуть старые данные. Расположение сот не определяется.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        if (details) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = soundOn, onClick = { soundOn = !soundOn }, label = { Text("🔊 Звук") })
                            FilterChip(selected = vibOn, onClick = { vibOn = !vibOn }, label = { Text("📳 Вибрация") })
                        }
                    }
                }
            }
            if (section == ToolsSection.SIGNAL && details) item {
                SignalHistoryCard(signalHistory, signalClock)
            }
            if (section == ToolsSection.SIGNAL) item {
                BatteryStatusCard(signal, maxOf(signalClock, SystemClock.elapsedRealtime()))
            }
            // Стабилизация 4G/5G
            if (section == ToolsSection.SIGNAL && details) item {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Режим сети 4G / 5G", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Тип сети выбирается в настройках телефона. Доступные режимы зависят от устройства и оператора; сравните их замерами.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Приложение не переключает сеть и не проверяет VoLTE. Режимы LTE/5G без резервных сетей могут нарушить звонки, SMS или интернет. Запомните исходный режим перед изменением.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        KeepAliveControl(keepAliveState) {
                            if (it) keepAliveEngine.start(scope, KeepAliveProfile.MAX) else keepAliveEngine.stop()
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { radioError = !openRadioInfo(context) }, modifier = Modifier.weight(1f)) { Text("📡 Открыть настройки сети") }
                        }
                        Text("Найдите раздел «Мобильная сеть» → «Предпочтительный тип сети». Названия на XOS могут отличаться; если откроются настройки роуминга, ничего там не переключайте.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = { showTestingGuide = true }, modifier = Modifier.fillMaxWidth()) { Text("О сервисном меню телефона") }
                        if (radioError) Text("Не удалось открыть настройки; откройте настройки мобильной сети вручную.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        if (dialError) Text("Не удалось открыть приложение «Телефон»; откройте его вручную.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            // DNS
            if (section == ToolsSection.DNS) item {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Бенчмарк DNS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Text("5 запросов example.com по UDP/53 без шифрования. Для медианы нужны 3 корректных ответа. Возможны кэш и перехват: личность сервера не подтверждается. Private DNS (DoT) не проверяется и не включается.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val fastestDns = DnsRanking.fastestIndices(dnsList)
                        DnsResultRows(dnsList, fastestDns)
                        if (dnsCompletedAt != null) MeasurementAgeLabel(dnsCompletedAt, nowMs)
                        if (dnsError) Text("Не удалось выполнить замер DNS.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        if (dnsList.any { it.busy }) {
                            Text("Предыдущие проверки DNS ещё завершаются. Подождите или перезапустите приложение.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        if (dnsTried && !benching && fastestDns.isEmpty() && dnsList.none { it.busy }) {
                            Text("Нет результатов или замер отменён. Возможные причины: нет мобильной сети, заряд ниже 20%, UDP/53 заблокирован, сервер недоступен или ответ некорректен.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                benching = true
                                dnsError = false
                                dnsTried = true
                                dnsCompletedAt = null
                                dnsList = DnsCatalog.servers
                                benchJob = scope.launch {
                                    try {
                                        dnsList = bench.benchmarkAll()
                                        dnsCompletedAt = SystemClock.elapsedRealtime()
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        dnsError = true
                                    } finally {
                                        benching = false
                                    }
                                }
                            },
                            enabled = !benching,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (benching) "⏳ Замеряю…" else "🔎 Сравнить DNS по UDP") }
                    }
                }
            }
            if (section == ToolsSection.TESTS) item {
                NetworkConditionsSnapshotCard(networkSnapshot, foreground, maxOf(networkConditionClock, SystemClock.elapsedRealtime())) {
                    conditionRefresh++
                }
            }
            if (section == ToolsSection.DNS) item { PrivateDnsCard() }
            // Спидтест
            if (section == ToolsSection.TESTS) item {
                val displayStatus = SpeedDiagnostics.displayStatus(speed, speedTesting)
                DoxaizCard(accent = if (displayStatus == SpeedDisplayStatus.COMPLETE || displayStatus == SpeedDisplayStatus.PARTIAL) AccentCyan else null) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Спидтест", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            StatusPill(
                                when (displayStatus) {
                                    SpeedDisplayStatus.TESTING -> "Идёт тест"
                                    SpeedDisplayStatus.COMPLETE -> "Есть результат"
                                    SpeedDisplayStatus.PARTIAL -> "Частичный"
                                    SpeedDisplayStatus.NO_DATA -> "Нет данных"
                                },
                                when (displayStatus) {
                                    SpeedDisplayStatus.TESTING, SpeedDisplayStatus.PARTIAL -> PillTone.WARNING
                                    SpeedDisplayStatus.COMPLETE -> PillTone.GOOD
                                    SpeedDisplayStatus.NO_DATA -> PillTone.NEUTRAL
                                }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        val downloadText = SpeedValueFormat.mbps(speed?.takeIf { it.status == SpeedStatus.COMPLETED }?.downloadMbps)
                        Text(
                            downloadText?.let { "$it Мбит/с" } ?: "Нет данных",
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (downloadText != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text("Скачивание · средняя скорость одного соединения", style = MaterialTheme.typography.bodySmall)
                        speed?.let { result ->
                            val uploadText = SpeedValueFormat.mbps(result.takeIf { it.status == SpeedStatus.COMPLETED }?.uploadMbps)
                            Text("Отдача: ${uploadText?.let { "$it Мбит/с" } ?: "нет данных"}", style = MaterialTheme.typography.bodyMedium, color = if (uploadText != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            val message = when (result.status) {
                                SpeedStatus.NO_CELLULAR -> "Мобильная сеть недоступна для замера. При подключении через VPN тест не запускается."
                                SpeedStatus.NETWORK_CHANGED -> "Мобильная сеть изменилась или пропала; результат сброшен."
                                SpeedStatus.LOW_BATTERY -> "Тест остановлен: заряд ниже 20% или недоступен."
                                SpeedStatus.BUSY -> "Предыдущие замеры ещё завершаются. Подождите; если ошибка не исчезнет, перезапустите приложение."
                                SpeedStatus.COMPLETED -> if (displayStatus != SpeedDisplayStatus.COMPLETE) "Не все замеры удались: сервер недоступен, ответ неполный или истекло время." else "Скорость зависит от сервера, сигнала и загрузки сети."
                            }
                            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            result.mode?.let { Text("Режим замера: ${it.label.lowercase()}.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            if (result.status == SpeedStatus.COMPLETED && listOf(result.downloadMbps, result.uploadMbps).any { it != null && it.isFinite() && it > 0.0 }) {
                                val age = SpeedDiagnostics.resultAgeSeconds(result, maxOf(speedResultClock, SystemClock.elapsedRealtime()))
                                val ageText = when {
                                    age == null -> "Время замера недоступно."
                                    age < 60 -> "Замер завершён менее минуты назад."
                                    else -> "Замер завершён ${age / 60} мин назад."
                                }
                                Text("$ageText Это результат прошлого теста, а не текущая скорость.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (speedNetworkChecked && SpeedDiagnostics.resultNetwork(result, speedCurrentNetwork) == SpeedResultNetwork.DIFFERENT_OR_UNAVAILABLE) {
                                    Text("Сеть замера отличается от текущей или её не удалось проверить. Для актуальной оценки повторите тест.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (speedError) Text("Не удалось выполнить тест. Попробуйте позже.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        SpeedModeSelector(speedMode, enabled = !speedTesting, onSelect = { speedMode = it })
                        Text("До ${speedMode.payloadMegabytes} МБ плюс служебный трафик. При сворачивании тест останавливается.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (speedMode != SpeedTestMode.FULL) Text("Короткий тест может быть менее точным, особенно на быстрой сети.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (details) Text("Cloudflare: ↓ ${speedMode.payloadLabel(speedMode.downloadBytes)} · ↑ ${speedMode.payloadLabel(speedMode.uploadBytes)}. Время соединения и ответа сервера входит в результат.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val chosenMode = speedMode
                                speedTesting = true
                                speed?.takeIf { result ->
                                    result.status == SpeedStatus.COMPLETED &&
                                        listOf(result.downloadMbps, result.uploadMbps).any { it != null && it.isFinite() && it > 0.0 }
                                }?.let { previousSpeed = it }
                                speed = null
                                speedError = false
                                speedCancelled = false
                                speedJob = scope.launch {
                                    try {
                                        speed = speedTester.test(chosenMode)
                                    } catch (e: CancellationException) {
                                        speedCancelled = true
                                        throw e
                                    } catch (_: Exception) {
                                        speedError = true
                                    } finally {
                                        speedTesting = false
                                    }
                                }
                            },
                            enabled = !speedTesting,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (speedTesting) "⏳ Тестирую…" else "▶ Запустить спидтест") }
                        if (speedTesting) {
                            Text("Выполняем замер…", style = MaterialTheme.typography.bodySmall)
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            TextButton(onClick = { speedJob?.cancel() }) { Text("Остановить спидтест") }
                        }
                        if (speedCancelled && !speedTesting) Text("Спидтест остановлен.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (!details) speed?.let { SpeedQuickAdviceCard(it) }
                        if (details) speed?.let { SpeedLatencyDetails(it) }
                        if (details) Text("TCP-соединения к 1.1.1.1:443 до и во время каждого обмена с Cloudflare. При отдаче учитывается запись в поток, не подтверждение доставки. Это не ICMP-пинг; короткий тест может не насытить канал, а другие приложения и маршруты влияют на результат. Это не диагноз буферблата.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (details) speed?.let { result -> SpeedHints(result) }
                        val before = previousSpeed
                        val after = speed
                        if (details && before != null && after != null) {
                            SpeedComparison(before, after, maxOf(speedComparisonClock, SystemClock.elapsedRealtime()), onClear = { previousSpeed = null })
                        }
                }
            }
            if (section == ToolsSection.TESTS && details) item {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Своя цель", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Укажите IP или домен и открытый TCP-порт. Без https:// и пути; IPv4 — без ведущих нулей.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(
                            value = customHost, onValueChange = { customHost = it.take(253); customResult = null; customCompletedAt = null; customError = null },
                            label = { Text("IP или домен") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            isError = customError != null, enabled = !customTesting, modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = customPort, onValueChange = { customPort = it.take(5); customResult = null; customCompletedAt = null; customError = null },
                            label = { Text("TCP-порт") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isError = customError != null, enabled = !customTesting, modifier = Modifier.fillMaxWidth()
                        )
                        if (customError != null) Text(customError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        Button(onClick = {
                            val target = CustomTarget.parse(customHost, customPort)
                            customCompletedAt = null
                            if (target == null) {
                                customResult = null
                                customError = "Проверьте IP или домен и порт от 1 до 65535."
                            } else {
                                customError = null
                                customResult = null
                                customTesting = true
                                customJob = scope.launch {
                                    try {
                                        customResult = pingTester.test(target)
                                        customCompletedAt = SystemClock.elapsedRealtime()
                                    }
                                    catch (e: CancellationException) { throw e }
                                    catch (_: Exception) { customError = "Не удалось выполнить проверку. Попробуйте ещё раз." }
                                    finally { customTesting = false }
                                }
                            }
                        }, enabled = !customTesting && !pingTesting, modifier = Modifier.fillMaxWidth()) {
                            Text(if (customTesting) "⏳ Проверяю…" else "▶ Проверить свою цель")
                        }
                        customResult?.let {
                            PingDetails(it)
                            MeasurementAgeLabel(customCompletedAt, nowMs)
                        }
                    }
                }
            }
            // Пинг игр
            if (section == ToolsSection.TESTS && details) item {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("TCP-задержка сайтов игр и сервисов (не игровых серверов)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        PingCatalog.targets.forEach { t ->
                            val r = pingResults[t.name]
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(t.name)
                                    Text(t.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        r?.takeIf { it.validity() == PingResultValidity.MEASURED }?.let { "${it.avgMs} мс" } ?: "—",
                                        color = when {
                                            r == null || r.validity() != PingResultValidity.MEASURED -> Color.Gray
                                            r.avgMs <= 50 -> AccentGreen
                                            r.avgMs <= 100 -> AccentCyan
                                            else -> AccentRed
                                        }
                                    )
                                    if (r != null) Text(probeShortDescription(r), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (pingResults.isNotEmpty()) MeasurementAgeLabel(pingCompletedAt, nowMs)
                        if (pingError) Text("Не удалось выполнить проверку. Попробуйте ещё раз.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                pingTesting = true
                                pingError = false
                                pingResults = emptyMap()
                                pingCompletedAt = null
                                pingJob = scope.launch {
                                    try {
                                        pingResults = pingTester.testAll(PingCatalog.targets)
                                        pingCompletedAt = SystemClock.elapsedRealtime()
                                    }
                                    catch (e: CancellationException) { throw e }
                                    catch (_: Exception) { pingError = true }
                                    finally { pingTesting = false }
                                }
                            },
                            enabled = !pingTesting && !customTesting,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (pingTesting) "⏳ Тестирую…" else "▶ Проверить сайты") }
                        Text("Неудачные TCP-подключения не равны потере пакетов. Данные относятся к сайтам, а не к игровым серверам.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            // USB-модем
            if (section == ToolsSection.USB) item {
                val profile = CarrierProfiles.find("25002")
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("USB-модем для ПК (Windows 10/11)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Text("Состояние USB-модема не определяется", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Включите USB-модем в настройках Android. Проверьте соединение телефона и ПК.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Text("Пример DNS для ПК: 77.88.8.8 (резерв 1.1.1.1); лучший адрес зависит от сети.")
                        Text("Пример MTU: ${profile?.recommendedMtu ?: 1440}; подходящее значение зависит от сети.")
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Настройка Windows: Параметры → Сеть → Ethernet → Remote NDIS → DNS вручную 77.88.8.8 / 1.1.1.1. MTU: netsh interface ipv4 set subinterface \"Remote NDIS\" mtu=${profile?.recommendedMtu ?: 1440} store=persistent",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Если ПК не получает интернет, проверьте разрешение раздачи в тарифе, USB-подключение и настройки модема телефона. Приложение не изменяет TTL или параметры сети.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SignalStrengthSummary(rsrp: Int, technology: String, freshness: SignalFreshnessStatus) {
    SignalStrengthDescription.text(rsrp, technology, freshness)?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SignalMissingGuidance(freshness: SignalFreshnessStatus, hasPermission: Boolean, onOpenSettings: () -> Unit) {
    val hint = SignalHelpPolicy.missingSignalHint(freshness, hasPermission) ?: return
    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (!hasPermission) {
        TextButton(onClick = onOpenSettings) { Text("Открыть настройки приложения") }
    }
}

@Composable
internal fun SpeedLatencyDetails(result: SpeedResult) {
    SpeedDiagnostics.latencyForDisplay(result, SpeedDirection.DOWNLOAD)?.let { latency ->
        SpeedLoadedLatency("СКАЧИВАНИИ", "скачивании", latency)
    }
    SpeedDiagnostics.latencyForDisplay(result, SpeedDirection.UPLOAD)?.let { latency ->
        SpeedLoadedLatency("ОТДАЧЕ", "отдаче", latency)
    }
}

@Composable
private fun SpeedLoadedLatency(title: String, phase: String, latency: LoadedLatency) {
    Spacer(Modifier.height(8.dp))
    Text("ЗАДЕРЖКА ПРИ $title", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val delta = latency.differenceMs
    if (delta != null) {
        val deltaText = if (delta > 0) "+$delta" else delta.toString()
        val color = when {
            delta > 100 -> MaterialTheme.colorScheme.error
            delta > 30 -> MaterialTheme.colorScheme.primary
            else -> AccentGreen
        }
        Text("${latency.idleMedianMs} → ${latency.loadedMedianMs} мс · $deltaText мс", style = MaterialTheme.typography.titleMedium, color = color)
        Text(if (delta > 100) "Сильный рост задержки в этом замере." else if (delta > 30) "Задержка заметно выросла в этом замере." else "Значительного роста задержки в этом замере не видно.", style = MaterialTheme.typography.bodySmall)
        Text("Успешных замеров: до ${latency.idleSuccesses}, при $phase ${latency.loadedSuccesses}. Пороги условные.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        Text("Недостаточно успешных замеров: до ${latency.idleSuccesses}, при $phase ${latency.loadedSuccesses}; нужно не менее 3 в каждом режиме.", style = MaterialTheme.typography.bodySmall)
    }
}

/** A selection alone must never start a transfer. Wrap rather than hide choices on large fonts. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpeedModeSelector(mode: SpeedTestMode, enabled: Boolean, onSelect: (SpeedTestMode) -> Unit) {
    Text("Режим теста", style = MaterialTheme.typography.labelMedium)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SpeedTestMode.entries.forEach { option ->
            FilterChip(selected = mode == option, onClick = { onSelect(option) }, enabled = enabled,
                label = { Text("${option.label} · до ${option.payloadMegabytes} МБ") })
        }
    }
}

@Composable
internal fun SpeedQuickAdviceCard(result: SpeedResult) {
    speedQuickAdvice(result)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun SpeedHints(result: SpeedResult) {
    val hints = SpeedDiagnostics.hints(result)
    if (hints.isEmpty()) return
    Spacer(Modifier.height(8.dp))
    Text("ПОДСКАЗКИ ПО ЗАМЕРУ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    hints.forEach { hint ->
        val text = when (hint) {
            SpeedHint.INCOMPLETE -> "Не все направления измерены; неизвестное не означает нулевую скорость."
            SpeedHint.SLOW_DOWNLOAD -> "Скачивание ниже условных 2 Мбит/с: большие файлы могут загружаться долго."
            SpeedHint.SLOW_UPLOAD -> "Отдача ниже условного 1 Мбит/с: отправка больших файлов может занять больше времени."
            SpeedHint.HIGH_IDLE_TCP -> "TCP-подключение к 1.1.1.1 до скачивания заняло более 150 мс. Это не пинг игрового сервера."
            SpeedHint.LOADED_TCP_INCREASE -> "При скачивании TCP-задержка выросла более чем на 100 мс. Остановите крупные загрузки и повторите замер."
            SpeedHint.UPLOAD_LOADED_TCP_INCREASE -> "При отдаче TCP-задержка выросла более чем на 100 мс. Приостановите отправку файлов и повторите замер."
            SpeedHint.NO_STRONG_INDICATION -> "Доступные цифры не вышли за условные пороги этих подсказок; качество связи это не гарантирует."
        }
        Text("• $text", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val missingLatency = listOf(
        SpeedDirection.DOWNLOAD to "скачивании",
        SpeedDirection.UPLOAD to "отдаче"
    ).filterNot { (direction, _) -> SpeedDiagnostics.loadedLatencyAvailable(result, direction) }
        .joinToString(" и ") { it.second }
    if (missingLatency.isNotEmpty()) {
        Text("Недостаточно данных для сравнения TCP-задержки при $missingLatency. Это не означает, что задержка не выросла.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Text("Пороги условные. Тест не определяет причину неполадок или качество игры. Повторный замер расходует трафик.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** This switch requests experimental traffic; it does not guarantee modem state. */
@Composable
internal fun KeepAliveControl(state: KeepAliveStatus, onToggle: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Поддержание соединения · эксперимент")
            Text("DNS-запрос example.com на 1.1.1.1 через мобильную сеть, с паузой 3 с между запросами. Низкий заряд или потеря сети — пауза; сворачивание — остановка. Расходует трафик и батарею, улучшение не гарантировано.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(state.description(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        Switch(checked = state != KeepAliveStatus.STOPPED, onCheckedChange = onToggle,
            modifier = Modifier.semantics { contentDescription = "Поддержание соединения, эксперимент" })
    }
}

@Composable
internal fun SpeedComparison(first: SpeedResult, second: SpeedResult, nowElapsedMs: Long, onClear: () -> Unit) {
    val status = SpeedDiagnostics.comparisonStatus(first, second, nowElapsedMs)
    val delta = SpeedDiagnostics.difference(first, second, nowElapsedMs)
    Spacer(Modifier.height(8.dp))
    Text("ДВА ЗАМЕРА", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    val firstMode = first.mode?.label ?: "неизвестен"
    val secondMode = second.mode?.label ?: "неизвестен"
    Text("Режимы: $firstMode → $secondMode", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    fun formatted(value: Double?) = SpeedValueFormat.mbps(value) ?: "—"
    fun change(value: Double?) = SpeedValueFormat.difference(value)
    val firstComplete = first.takeIf { it.status == SpeedStatus.COMPLETED }
    val secondComplete = second.takeIf { it.status == SpeedStatus.COMPLETED }
    Text("Скачивание: ${formatted(firstComplete?.downloadMbps)} → ${formatted(secondComplete?.downloadMbps)} Мбит/с · ${change(delta?.downloadMbps)}", style = MaterialTheme.typography.bodySmall)
    Text("Отдача: ${formatted(firstComplete?.uploadMbps)} → ${formatted(secondComplete?.uploadMbps)} Мбит/с · ${change(delta?.uploadMbps)}", style = MaterialTheme.typography.bodySmall)
    val reason = when (status) {
        SpeedComparisonStatus.READY -> if (delta == null) "Нет общего успешно измеренного направления." else null
        SpeedComparisonStatus.INCOMPLETE -> "Один из тестов прерван; разницу не показываем."
        SpeedComparisonStatus.MISSING_METADATA -> "Нет данных о сети, времени или режиме; разницу не показываем."
        SpeedComparisonStatus.DIFFERENT_NETWORK -> "Замеры выполнены в разных мобильных сетях; разницу не показываем."
        SpeedComparisonStatus.DIFFERENT_MODE -> "Режимы замеров различаются; разницу не показываем."
        SpeedComparisonStatus.EXPIRED -> "Первому замеру не менее 10 минут; разницу не показываем."
        SpeedComparisonStatus.INVALID_TIME -> "Порядок времени замеров недостоверен; разницу не показываем."
    }
    if (reason != null) Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text("Сравнение доступно менее 10 минут после первого замера при совпадении сети и режима. Это не гарантирует непрерывность связи или одинаковые условия между запусками и не доказывает причину изменения.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    TextButton(onClick = onClear) { Text("Скрыть сравнение") }
}

/** Visible results for the current UDP comparison; equal medians remain equal. */
@Composable
internal fun DnsResultRows(servers: List<DnsServer>, fastest: Set<Int> = DnsRanking.fastestIndices(servers)) {
    servers.forEachIndexed { index, server ->
        val median = DnsRanking.medianOrNull(server)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text(if (index in fastest) "★  " else "    ", color = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(server.name)
                Text(server.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(median?.let { "$it мс" } ?: "—", color = if (median != null && median <= 14) AccentGreen else if (median != null) AccentCyan else MaterialTheme.colorScheme.onSurfaceVariant)
                DnsRanking.responseCountOrNull(server)?.let { Text("$it/5 ответов", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
    if (fastest.isNotEmpty()) Text(
        if (fastest.size > 1) "★ Одинаковая наименьшая медиана; DNS не менялся." else "★ Наименьшая медиана в этом замере; DNS не менялся.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
internal fun SignalHistoryCard(points: List<SignalObservation>, nowMs: Long) {
    val visible = SignalHistory.trim(points, nowMs)
    val ranges = SignalHistory.rangesByTechnology(visible)
    val latestLabel = SignalHistory.latestLabel(visible, nowMs)
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ДИНАМИКА СИГНАЛА", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (ranges.isEmpty()) {
                Text(if (latestLabel == null && points.isNotEmpty()) "Данные устарели. Ожидаем опрос." else if (latestLabel == null) "Ожидаем первый опрос." else "Нет свежих данных LTE или 5G.", style = MaterialTheme.typography.bodyMedium)
                if (latestLabel != null) {
                    Text(latestLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Text("За видимый период: " + ranges.entries.joinToString(" · ") { (technology, range) ->
                    "$technology ${range.first}…${range.last} дБм"
                }, style = MaterialTheme.typography.titleSmall, color = lineColor)
                if (latestLabel != null) {
                    Text(latestLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SignalHistory.latestChange(visible, nowMs)?.let { change ->
                    val value = if (change > 0) "+$change" else "$change"
                    Text("Между опросами: $value дБ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Canvas(Modifier.fillMaxWidth().height(96.dp)) {
                    val earliest = visible.firstOrNull()?.atMs ?: nowMs
                    val span = (nowMs - earliest).coerceIn(30_000L, SignalHistory.WINDOW_MS).toFloat()
                    fun x(point: SignalObservation) = (size.width * (1f - (nowMs - point.atMs).toFloat() / span)).coerceIn(0f, size.width)
                    fun y(value: Int) = size.height * ((-30f - value) / 130f)
                    drawLine(gridColor, Offset(0f, 0f), Offset(size.width, 0f), 1f)
                    drawLine(gridColor, Offset(0f, size.height), Offset(size.width, size.height), 1f)
                    visible.zipWithNext().forEach { (first, second) ->
                        if (SignalHistory.canConnect(first, second)) {
                            drawLine(lineColor, Offset(x(first), y(first.rsrp!!)), Offset(x(second), y(second.rsrp!!)), 3f)
                        }
                    }
                    visible.forEach { point ->
                        point.rsrp?.takeIf { it in -160..-30 && point.technology in listOf("4G", "5G") }?.let { drawCircle(lineColor, radius = 3f, center = Offset(x(point), y(it))) }
                    }
                }
                Text("Прошлое ← → сейчас · сверху −30, снизу −160 дБм. Разрывы — нет данных, большой перерыв или смена 4G/5G. Сота или SIM могли меняться.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SignalHistory.pollCounts(visible, nowMs)?.let { counts ->
                Text("Опросов: ${counts.total} · 4G: ${counts.lte} · 5G: ${counts.nr} · без данных: ${counts.unavailable}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("До 2 минут опросов. Один замер модема может повторяться; при неизвестном возрасте свежесть не гарантирована. При выходе история очищается.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Test-only entry point so instrumentation can render fixed capability sets. */
@Composable
internal fun NetworkConditionsCardForTest(conditions: NetworkConditions?, onRefresh: () -> Unit) =
    NetworkConditionsCard(conditions, onRefresh)

/** A stale observation must not be rendered as a current network verdict. */
@Composable
internal fun NetworkConditionsSnapshotCard(snapshot: NetworkConditionSnapshot?, foreground: Boolean, nowElapsedMs: Long, onRefresh: () -> Unit) {
    val stale = foreground && snapshot != null && !snapshot.isFresh(nowElapsedMs)
    val conditions = snapshot?.takeIf { foreground && it.isFresh(nowElapsedMs) }?.conditions
    NetworkConditionsCard(conditions, onRefresh, stale)
}

@Composable
private fun NetworkConditionsCard(conditions: NetworkConditions?, onRefresh: () -> Unit, stale: Boolean = false) {
    val verdict = conditions?.let { NetworkConditionPolicy.verdict(it) }
    DoxaizCard(accent = when (verdict?.level) {
        NetworkConditionLevel.GOOD -> AccentGreen
        NetworkConditionLevel.CAUTION -> MaterialTheme.colorScheme.primary
        NetworkConditionLevel.UNUSABLE -> MaterialTheme.colorScheme.error
        null -> null
    }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("УСЛОВИЯ СЕТИ ПО ДАННЫМ ANDROID", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                StatusPill(
                    when (verdict?.level) {
                        NetworkConditionLevel.GOOD -> "Без отметок"
                        NetworkConditionLevel.CAUTION -> "Осторожно"
                        NetworkConditionLevel.UNUSABLE -> "Проверить"
                        null -> "Нет данных"
                    },
                    when (verdict?.level) {
                        NetworkConditionLevel.GOOD -> PillTone.GOOD
                        NetworkConditionLevel.CAUTION -> PillTone.WARNING
                        NetworkConditionLevel.UNUSABLE -> PillTone.BAD
                        null -> PillTone.NEUTRAL
                    }
                )
            }
            if (verdict == null) {
                Text(if (stale) "Условия сети устарели. Обновите данные." else "Условия мобильной сети недоступны: активная сеть может отсутствовать или Android не предоставил её данные.", style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(verdict.headline, style = MaterialTheme.typography.bodyMedium,
                    color = when (verdict.level) {
                        NetworkConditionLevel.GOOD -> MaterialTheme.colorScheme.onSurface
                        NetworkConditionLevel.CAUTION -> MaterialTheme.colorScheme.onSurface
                        NetworkConditionLevel.UNUSABLE -> MaterialTheme.colorScheme.error
                    })
                verdict.details.forEach { Text("• " + it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Text("Состояние на момент обновления, не замер скорости или задержки. Условия могут измениться.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) { Text("Обновить условия сети") }
    }
}

@Composable
private fun BatteryStatusCard(signal: SignalState, nowMs: Long) {
    val fresh = BatteryHealth.isFresh(signal.batteryObservedAtMs, 0L, nowMs)
    val battery = signal.battery.takeIf { fresh }
    val percent = battery?.percent
    val temperature = battery?.temperatureTenths
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("БАТАРЕЯ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Заряд: ${percent?.let { "$it%" } ?: "нет свежих данных"}",
                color = when { percent == null -> MaterialTheme.colorScheme.onSurfaceVariant; percent < 20 -> MaterialTheme.colorScheme.error; else -> MaterialTheme.colorScheme.primary },
                style = MaterialTheme.typography.bodyMedium)
            Text("При заряде ниже 20% или недоступном уровне сетевые проверки приостанавливаются или не запускаются.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Температура: ${temperature?.let { "%.1f °C".format(it / 10.0) } ?: "нет свежих данных"}",
                color = when { temperature == null -> MaterialTheme.colorScheme.onSurfaceVariant; temperature > 420 -> MaterialTheme.colorScheme.error; else -> MaterialTheme.colorScheme.primary },
                style = MaterialTheme.typography.bodyMedium)
            Text("Предупреждение появляется при температуре батареи выше 42 °C. Это показание Android, а не температура модема.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun SignalProvenanceNote() {
    Text(SignalProvenance.NOTICE, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun CurrentCellDetails(signal: SignalState) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("Данные соты", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!signal.hasPermission) {
            Text("Разрешите доступ к местоположению, чтобы увидеть данные соты.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (signal.networkType == "—") {
            Text("Нет доступных свежих данных 4G или 5G.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text("Сота: ${signal.networkType} · оператор телефона: ${signal.operator}", style = MaterialTheme.typography.bodyMedium)
            val source = when (signal.bandSource) {
                RadioChannels.BandSource.DEVICE -> "данные телефона"
                RadioChannels.BandSource.CHANNEL -> "расчёт по LTE-каналу"
                null -> "нет данных"
            }
            Text("Диапазон: ${signal.band} · $source", style = MaterialTheme.typography.bodySmall)
            val frequency = signal.frequencyKhz?.let { "%.3f МГц".format(java.util.Locale.getDefault(), it / 1000.0) } ?: "нет данных"
            Text("Опорная частота: $frequency${if (signal.frequencyKhz != null) " · расчёт по каналу" else ""}", style = MaterialTheme.typography.bodySmall)
            val channelName = if (signal.is5g) "NR-ARFCN" else "EARFCN"
            Text("$channelName: ${signal.channel?.toString() ?: "—"} · PCI: ${signal.pci?.toString() ?: "—"}", style = MaterialTheme.typography.bodySmall)
            Text("RSRQ: ${signal.rsrq?.let { "$it dB" } ?: "—"} · качество опорного сигнала", style = MaterialTheme.typography.bodySmall)
            Text("SINR: ${signal.sinr?.let { "$it dB" } ?: "—"} · отношение сигнала к помехам", style = MaterialTheme.typography.bodySmall)
            if (signal.rsrq == null || signal.sinr == null || signal.pci == null) {
                Text("Прочерк: телефон не сообщил данные или вернул значение вне диапазона Android.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (signal.bandHint.isNotEmpty()) Text(signal.bandHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PrivateDnsCard() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var host by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }
    var settingsError by remember { mutableStateOf(false) }
    val selected = PrivateDns.providers.firstOrNull { it.hostname == PrivateDns.hostname(host) }
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("ПЕРСОНАЛЬНЫЙ DNS ANDROID", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Без VPN: выберите провайдера или введите своё имя сервера DNS-over-TLS. Изменение выполняется вами в настройках Android, приложение DNS не подключает и не проверяет.", style = MaterialTheme.typography.bodySmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrivateDns.providers.forEach { provider ->
                    FilterChip(
                        selected = selected == provider,
                        onClick = { host = provider.hostname; error = ""; copied = false },
                        label = { Text(provider.name) }
                    )
                }
            }
            if (selected != null) Text(selected.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = host,
                onValueChange = { host = it.take(253); error = ""; copied = false },
                label = { Text("Имя сервера DoT") },
                placeholder = { Text("Например, dns.google") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                singleLine = true, isError = error.isNotEmpty(), modifier = Modifier.fillMaxWidth()
            )
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = {
                val normalized = PrivateDns.hostname(host)
                if (normalized == null) {
                    error = "Нужно имя хоста DoT без IP-адреса, порта, tls:// или https://."
                    copied = false
                } else {
                    clipboard.setText(AnnotatedString(normalized))
                    host = normalized
                    error = ""
                    copied = true
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Скопировать имя") }
            if (copied) Text("Имя скопировано. Вставьте его в системных настройках и сохраните.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            OutlinedButton(onClick = { settingsError = !openNetworkSettings(context) }, modifier = Modifier.fillMaxWidth()) {
                Text("Открыть настройки сети")
            }
            if (settingsError) Text("Не удалось открыть настройки. Откройте их вручную.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Text("В настройках найдите «Персональный/Частный DNS» → имя хоста провайдера → вставьте имя → Сохранить. Пункты в XOS могут называться иначе; используйте поиск настроек.", style = MaterialTheme.typography.bodySmall)
            Text("Важно: системная настройка действует на всех сетях, не только мобильной. Запомните прежний режим и имя. Если интернет перестал работать, верните прежнюю настройку или выберите «Автоматически». Выбранный провайдер видит DNS-запросы. Некоторые приложения и VPN могут использовать собственный DNS; фильтрация не блокирует всю рекламу или трекеры.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun openNetworkSettings(context: android.content.Context): Boolean {
    for (action in listOf(android.provider.Settings.ACTION_WIRELESS_SETTINGS, android.provider.Settings.ACTION_SETTINGS)) {
        try {
            context.startActivity(android.content.Intent(action).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        } catch (_: android.content.ActivityNotFoundException) {
        } catch (_: SecurityException) { }
    }
    return false
}

private fun probeShortDescription(result: PingResult): String = when (result.status) {
    PingStatus.TIMED_OUT -> "Время ожидания истекло"
    PingStatus.BUSY -> "Предыдущие проверки ещё завершаются"
    PingStatus.LOW_BATTERY -> "Пауза: заряд ниже 20% или неизвестен"
    PingStatus.NO_CELLULAR -> "Мобильная сеть недоступна для замера"
    PingStatus.NETWORK_CHANGED -> "Сеть изменилась"
    PingStatus.NETWORK_CHECK_UNAVAILABLE -> "Проверка сети недоступна"
    PingStatus.RESOLUTION_FAILED -> "Адрес не определён"
    PingStatus.COMPLETED -> {
        if (result.validity() == PingResultValidity.INVALID) "Нет достоверных данных" else {
            val failed = result.attemptsMade - result.successfulAttempts
            val jitter = if (result.jitterMs >= 0) "разброс ${result.jitterMs} мс · " else ""
            "$jitter$failed/${result.attemptsMade} неудач"
        }
    }
}

@Composable
internal fun MeasurementAgeLabel(completedAtMs: Long?, nowMs: Long) {
    Text(MeasurementAge.label(completedAtMs, maxOf(nowMs, SystemClock.elapsedRealtime())),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun PingDetails(result: PingResult) {
    when (result.status) {
        PingStatus.TIMED_OUT -> Text("Проверка не завершилась вовремя. Попробуйте позже.", color = MaterialTheme.colorScheme.error)
        PingStatus.BUSY -> Text("Предыдущие проверки ещё завершаются. Подождите или перезапустите приложение.", color = MaterialTheme.colorScheme.error)
        PingStatus.LOW_BATTERY -> Text("Заряд ниже 20% или данные батареи недоступны. Замер остановлен.", color = MaterialTheme.colorScheme.error)
        PingStatus.NO_CELLULAR -> Text("Мобильная сеть недоступна для замера. При подключении через VPN тест не запускается.", color = MaterialTheme.colorScheme.error)
        PingStatus.NETWORK_CHANGED -> Text("Сеть изменилась во время замера. Повторите проверку.", color = MaterialTheme.colorScheme.error)
        PingStatus.NETWORK_CHECK_UNAVAILABLE -> Text("Не удалось отследить мобильную сеть. Повторите проверку.", color = MaterialTheme.colorScheme.error)
        PingStatus.RESOLUTION_FAILED -> Text("Не удалось определить IP-адрес цели через мобильную сеть. Проверьте адрес и повторите попытку.", color = MaterialTheme.colorScheme.error)
        PingStatus.COMPLETED -> {
            if (result.validity() == PingResultValidity.INVALID) {
                Text("Результат недостоверен. Повторите замер.", color = MaterialTheme.colorScheme.error)
                return
            }
            val failed = result.attemptsMade - result.successfulAttempts
            val latencyColor = when {
                result.avgMs < 0 -> MaterialTheme.colorScheme.error
                result.avgMs <= 50 -> AccentGreen
                result.avgMs <= 100 -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.error
            }
            Text(if (result.avgMs >= 0) "Средняя TCP-задержка: ${result.avgMs} мс" else "Подключиться не удалось", style = MaterialTheme.typography.titleMedium, color = latencyColor)
            if (result.medianMs != null && result.maximumMs != null) {
                Text("Медиана: ${result.medianMs} мс · максимум успешных: ${result.maximumMs} мс", style = MaterialTheme.typography.bodySmall)
                Text("Только успешные TCP-подключения в короткой серии; максимум не учитывает неудачи и не является пингом игры.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("Медиана и максимум: нужно не менее 3 успешных подключений.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(if (result.jitterMs >= 0) "Средняя разница соседних успешных подключений: ${result.jitterMs} мс" else "Разница подключений: недостаточно успешных попыток", style = MaterialTheme.typography.bodySmall)
            Text("Неудачные подключения: $failed из ${result.attemptsMade} (${result.lossPercent}%). Это не потери пакетов.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (failed > 0) Text("Проверьте адрес и открытый TCP-порт: отказ может быть связан с сервером, а не качеством сети.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RadarCanvas(rsrp: Int, soundOn: Boolean = true, vibOn: Boolean = false) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Плавная развёртка луча через infiniteTransition (60 fps, без ручных delay-циклов)
    val transition = rememberInfiniteTransition(label = "radar")
    val sweep by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep"
    )
    // Расходящиеся пульс-кольца (3 волны со сдвигом фазы)
    val pulse by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse"
    )
    // Звуковой писк: чем лучше сигнал — тем выше тон и чаще бип
    LaunchedEffect(rsrp, soundOn, vibOn) {
        while (true) {
            val strength = ((rsrp + 120f) / 50f).coerceIn(0f, 1f)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                if (soundOn && rsrp in -160..-30) Beeper.beep(strength)
                if (vibOn && rsrp in -75..-30) Beeper.vibrate(context) // вибрация на максимуме
            }
            kotlinx.coroutines.delay(500)
        }
    }
    // Цвет центрального маркера зависит от силы сигнала (RSRP)
    val centerColor = when (SignalStrengthDescription.level(rsrp)) {
        null -> Color.Gray
        SignalStrengthLevel.HIGH -> AccentGreen
        SignalStrengthLevel.MODERATE -> AccentCyan
        SignalStrengthLevel.LOW -> Color(0xFFFFB020)
        SignalStrengthLevel.VERY_LOW -> Color(0xFFFF4D6D)
    }
    Canvas(Modifier.size(200.dp)) {
        val c = center
        val maxR = size.minDimension / 2
        for (i in 1..4) {
            drawCircle(Color(0xFF00E5FF).copy(alpha = 0.25f), radius = maxR * i / 4, style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
        }
        for (a in 0 until 360 step 45) {
            val rad = Math.toRadians(a.toDouble())
            drawLine(Color(0xFF00E5FF).copy(alpha = 0.12f), c, Offset(c.x + maxR * cos(rad).toFloat(), c.y + maxR * sin(rad).toFloat()))
        }
        // Пульс-кольца: расширяются от центра и затухают
        for (k in 0..2) {
            val phase = ((pulse + k / 3f) % 1f)
            drawCircle(
                centerColor.copy(alpha = (1f - phase) * 0.35f),
                radius = maxR * phase,
                center = c,
                style = androidx.compose.ui.graphics.drawscope.Stroke(2f)
            )
        }
        drawArc(
            brush = androidx.compose.ui.graphics.Brush.sweepGradient(
                listOf(Color.Transparent, Color(0xFF00E5FF).copy(alpha = 0.35f), Color.Transparent)
            ),
            startAngle = sweep - 60f, sweepAngle = 60f, useCenter = true,
            topLeft = Offset(c.x - maxR, c.y - maxR), size = Size(maxR * 2, maxR * 2)
        )
        // Свечение центрального маркера
        drawCircle(centerColor.copy(alpha = 0.25f), radius = 14f, center = c)
        drawCircle(centerColor, radius = 5f, center = c)
    }
}

private fun openRadioInfo(context: android.content.Context): Boolean {
    val actions = listOf(android.provider.Settings.ACTION_DATA_ROAMING_SETTINGS, android.provider.Settings.ACTION_WIRELESS_SETTINGS, android.provider.Settings.ACTION_SETTINGS)
    for (action in actions) {
        try {
            context.startActivity(android.content.Intent(action).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        } catch (_: android.content.ActivityNotFoundException) {
        } catch (_: SecurityException) { }
    }
    return false
}

/** Opens the dialer without pre-filling or executing a service code. */
private fun openDialer(context: android.content.Context): Boolean = try {
    context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: android.content.ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}
