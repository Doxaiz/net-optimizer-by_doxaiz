package com.doxaiz.netoptimizer.ui.traffic

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import android.os.SystemClock
import com.doxaiz.netoptimizer.core.shizuku.ShizukuManager
import com.doxaiz.netoptimizer.core.net.CellularNetwork
import com.doxaiz.netoptimizer.core.traffic.AppTraffic
import com.doxaiz.netoptimizer.core.traffic.BatchStop
import com.doxaiz.netoptimizer.core.traffic.StopOutcome
import com.doxaiz.netoptimizer.core.traffic.StopCommandGuard
import com.doxaiz.netoptimizer.core.traffic.StopCommandResult
import com.doxaiz.netoptimizer.core.traffic.StopPolicy
import com.doxaiz.netoptimizer.core.traffic.StopResult
import com.doxaiz.netoptimizer.core.traffic.StopTarget
import com.doxaiz.netoptimizer.core.traffic.MobileRate
import com.doxaiz.netoptimizer.core.traffic.MobileRateObservation
import com.doxaiz.netoptimizer.core.traffic.MobileRateFreshness
import com.doxaiz.netoptimizer.core.traffic.MobileRateHistory
import com.doxaiz.netoptimizer.core.traffic.MobileLoadResult
import com.doxaiz.netoptimizer.core.traffic.MobileLoadProbePolicy
import com.doxaiz.netoptimizer.core.traffic.MobileLoadSample
import com.doxaiz.netoptimizer.core.traffic.MobileLoadComparisonReportBuilder
import com.doxaiz.netoptimizer.core.net.NetworkConditionLevel
import com.doxaiz.netoptimizer.core.net.NetworkConditionPolicy
import com.doxaiz.netoptimizer.core.net.NetworkConditionReader
import com.doxaiz.netoptimizer.core.net.BoundedNetworkConditions
import com.doxaiz.netoptimizer.ui.components.DoxaizCard
import com.doxaiz.netoptimizer.ui.components.SectionHeader
import com.doxaiz.netoptimizer.ui.components.StatusPill
import com.doxaiz.netoptimizer.ui.components.PillTone
import com.doxaiz.netoptimizer.core.net.NetworkConditionSnapshot
import com.doxaiz.netoptimizer.core.net.reliableFor
import com.doxaiz.netoptimizer.core.net.isFresh
import com.doxaiz.netoptimizer.core.traffic.MobileLoadComparison
import com.doxaiz.netoptimizer.core.traffic.MobileLoadFailure
import com.doxaiz.netoptimizer.core.traffic.TrafficMonitor
import com.doxaiz.netoptimizer.core.traffic.ManualTargetsResult
import com.doxaiz.netoptimizer.core.traffic.TrafficSummary
import com.doxaiz.netoptimizer.core.traffic.TrafficSummaryStatus
import com.doxaiz.netoptimizer.core.traffic.TrafficPeriod
import com.doxaiz.netoptimizer.core.traffic.TrafficRanking
import com.doxaiz.netoptimizer.core.traffic.VisibleTrafficTotals
import com.doxaiz.netoptimizer.core.traffic.TrafficSort
import com.doxaiz.netoptimizer.core.traffic.TrafficWindow
import com.doxaiz.netoptimizer.core.traffic.LoadComparison
import com.doxaiz.netoptimizer.core.traffic.ComparisonEndpoint
import com.doxaiz.netoptimizer.core.traffic.LoadOptimizationController
import com.doxaiz.netoptimizer.core.traffic.LoadPhase
import com.doxaiz.netoptimizer.core.traffic.LoadSample
import com.doxaiz.netoptimizer.core.traffic.ManualAppPins
import com.doxaiz.netoptimizer.core.traffic.ManualAppList
import com.doxaiz.netoptimizer.core.traffic.ManualSettingsDestination
import com.doxaiz.netoptimizer.core.traffic.OneTapOptimization
import com.doxaiz.netoptimizer.core.traffic.OneTapOperations
import com.doxaiz.netoptimizer.core.traffic.OneTapResult
import com.doxaiz.netoptimizer.core.traffic.DataSaver
import com.doxaiz.netoptimizer.core.traffic.BoundedDataSaverStatusReads
import com.doxaiz.netoptimizer.core.traffic.DataSaverStatus
import com.doxaiz.netoptimizer.core.traffic.saturatedAdd
import com.doxaiz.netoptimizer.ui.theme.AccentCyan
import com.doxaiz.netoptimizer.ui.theme.AccentGreen
import com.doxaiz.netoptimizer.ui.theme.AccentViolet
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// The history card follows the title, optimization card and current-traffic card.
private const val TRAFFIC_HISTORY_CARD_INDEX = 3

private class StopHalted(message: String) : Exception(message)

@Composable
internal fun ManualBackgroundDataAdvice() {
    Text("Отключение «Фоновых данных» ограничивает фон. «Неограниченный трафик» — исключение из экономии. Уведомления могут задержаться. «Остановить» завершает приложение.")
}

@Composable
internal fun TrafficHistorySearch(query: String, resultCount: Int, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        label = { Text("Найти приложение") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    if (query.isNotBlank()) {
        Text("Совпадений в истории: $resultCount", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = { onQueryChange("") }) { Text("Очистить поиск") }
    }
}

/** These are historical UID rows currently displayed, not the device total or current traffic. */
@Composable
internal fun TrafficVisibleSummary(totals: VisibleTrafficTotals?) {
    val text = if (totals == null) "Сумма видимых записей недоступна."
        else "Видимых записей: ${totals.count} · ↓ ${formatBytes(totals.received)} · ↑ ${formatBytes(totals.sent)}"
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun TrafficNetworkConditions(snapshot: NetworkConditionSnapshot?, foreground: Boolean, nowElapsedMs: Long, details: Boolean) {
    if (!foreground || snapshot == null) return
    if (!snapshot.isFresh(nowElapsedMs)) {
        Text("Условия сети устарели. Ожидаем обновление.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val verdict = NetworkConditionPolicy.verdict(snapshot.conditions)
    Text(verdict.headline, style = MaterialTheme.typography.bodySmall,
        color = if (verdict.level == NetworkConditionLevel.GOOD) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
    if (details) verdict.details.forEach { line ->
        Text("• " + line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun ManualAppsBusyMessage() {
    Text("Предыдущие запросы списка ещё завершаются. Закройте и попробуйте позже или перезапустите приложение.")
}

@Composable
internal fun TrafficSummaryBusyMessage() {
    Text("Предыдущие запросы статистики ещё завершаются. Подождите или перезапустите приложение.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun MobileLoadGuidance(details: Boolean) {
    Text("Пики — средние за интервалы, которые могут различаться, не мгновенная скорость. Это общий мобильный трафик, не скорость тарифа или отдельного приложения.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (details) Text("Раздача может учитываться по-разному. Причина изменений неизвестна; при всплеске приостановите ненужные загрузки и повторите замер.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun MobileRateValue(rate: MobileRate?, stale: Boolean) {
    Text(if (rate != null) "↓ ${formatRate(rate.rxBytesPerSecond)}  ·  ↑ ${formatRate(rate.txBytesPerSecond)}" else "Нет данных",
        style = MaterialTheme.typography.headlineSmall,
        color = if (rate != null) AccentCyan else MaterialTheme.colorScheme.onSurfaceVariant)
    if (rate == null && stale) Text("Последний опрос устарел. Ждём обновления.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun TrafficScreen(modifier: Modifier = Modifier, expert: Boolean, optimizationRequested: Boolean = false, onRequestConsumed: () -> Unit = {}) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val details = expert || expanded
    val context = LocalContext.current
    val appContext = context.applicationContext
    val monitor = remember { TrafficMonitor(context.applicationContext) }
    val appPins = remember { ManualAppPins(context.applicationContext) }
    var pinnedApps by remember(appPins) { mutableStateOf(appPins.packages()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val optimizer = remember(monitor, scope) { LoadOptimizationController(context.applicationContext, scope) }
    val dataSaver = remember(context) { DataSaver(context.applicationContext) }
    var dataSaverStatus by remember(dataSaver) { mutableStateOf(DataSaverStatus.UNKNOWN) }
    var dataSaverLoading by remember(dataSaver) { mutableStateOf(false) }
    var dataSaverRefresh by remember(dataSaver) { mutableLongStateOf(0L) }
    var shizukuReady by remember { mutableStateOf(ShizukuManager.isReady()) }
    var globalDataSaver by remember { mutableStateOf<Boolean?>(null) }
    var pendingDataSaver by remember { mutableStateOf<Boolean?>(null) }
    var dataSaverBusy by remember { mutableStateOf(false) }
    var dataSaverMessage by remember { mutableStateOf<String?>(null) }
    var pendingOptimization by remember { mutableStateOf(false) }
    var compareManual by remember { mutableStateOf(false) }
    var compareAutomatic by remember { mutableStateOf(true) }
    val endpointPreferences = remember(context) { context.applicationContext.getSharedPreferences("comparison_endpoint", android.content.Context.MODE_PRIVATE) }
    var comparisonHost by rememberSaveable { mutableStateOf(if (endpointPreferences.contains("host")) endpointPreferences.getString("host", "") ?: "" else ComparisonEndpoint.DEFAULT_HOST) }
    var comparisonPort by rememberSaveable { mutableStateOf(if (endpointPreferences.contains("port")) endpointPreferences.getString("port", "") ?: "" else ComparisonEndpoint.DEFAULT_PORT) }
    var endpointEditorOpen by remember { mutableStateOf(false) }
    var endpointDraftHost by remember { mutableStateOf("") }
    var endpointDraftPort by remember { mutableStateOf("") }
    var manualComparisonRequested by rememberSaveable { mutableStateOf(false) }
    var manualPickerOpen by remember { mutableStateOf(false) }
    var manualAppQuery by remember { mutableStateOf("") }
    var manualApps by remember { mutableStateOf<List<StopTarget>?>(null) }
    var manualAppsLoading by remember { mutableStateOf(false) }
    var manualAppsBusy by remember { mutableStateOf(false) }
    var manualRequestId by remember { mutableLongStateOf(0L) }
    var pendingManualApp by remember { mutableStateOf<StopTarget?>(null) }
    var manualAppCompare by remember { mutableStateOf(false) }
    var awaitingAppSettings by rememberSaveable { mutableStateOf(false) }
    var appSettingsLabel by rememberSaveable { mutableStateOf("") }
    var appSettingsReturned by remember { mutableStateOf(false) }
    var manualAppNotice by remember { mutableStateOf<String?>(null) }
    var manualAppBusy by remember { mutableStateOf(false) }
    var manualAppJob by remember { mutableStateOf<Job?>(null) }
    var optimizationMessage by remember { mutableStateOf<String?>(null) }
    var optimizationJob by remember { mutableStateOf<Job?>(null) }
    var awaitingManualSettings by rememberSaveable { mutableStateOf(false) }
    var manualSettingsReturned by remember { mutableStateOf(false) }
    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (awaitingManualSettings) {
            awaitingManualSettings = false
            manualSettingsReturned = true
            dataSaverRefresh++
            optimizer.onStart()
            optimizationMessage = "Вернулись из настроек. Проверьте, включили ли вы экономию трафика."
        }
    }
    val appSettingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (awaitingAppSettings) {
            awaitingAppSettings = false
            optimizer.onStart()
            appSettingsReturned = true
            manualAppNotice = "Настройку фоновых данных проверьте в Android: изменение не подтверждено."
        }
    }
    var foreground by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    LaunchedEffect(dataSaver, foreground, dataSaverRefresh) {
        dataSaverStatus = DataSaverStatus.UNKNOWN
        dataSaverLoading = foreground
        if (foreground) {
            val request = dataSaverRefresh
            val result = BoundedDataSaverStatusReads.reads.read { dataSaver.status() }
            // A newer refresh can be requested before this effect is cancelled by recomposition.
            if (foreground && request == dataSaverRefresh) {
                dataSaverStatus = result
                dataSaverLoading = false
            }
        }
    }
    var rateObservation by remember { mutableStateOf<MobileRateObservation?>(null) }
    var rateClock by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var history by remember { mutableStateOf<List<MobileRate>>(emptyList()) }
    LaunchedEffect(foreground, rateObservation) {
        if (foreground && rateObservation != null) {
            do {
                rateClock = SystemClock.elapsedRealtime()
                if (!MobileRateFreshness.isFresh(rateObservation, rateClock)) break
                delay(1_000)
            } while (true)
        }
    }
    val rate = rateObservation?.takeIf {
        foreground && MobileRateFreshness.isFresh(it, maxOf(rateClock, SystemClock.elapsedRealtime()))
    }?.rate
    var loadResult by remember { mutableStateOf<MobileLoadResult?>(null) }
    var networkSnapshot by remember { mutableStateOf<NetworkConditionSnapshot?>(null) }
    var networkSnapshotClock by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(foreground, networkSnapshot) {
        if (foreground && networkSnapshot != null) {
            do {
                networkSnapshotClock = SystemClock.elapsedRealtime()
                if (!networkSnapshot.isFresh(networkSnapshotClock)) break
                delay(1_000)
            } while (true)
        }
    }
    val freshNetworkSnapshot = networkSnapshot?.takeIf {
        foreground && it.isFresh(maxOf(networkSnapshotClock, SystemClock.elapsedRealtime()))
    }
    val trafficListState = rememberLazyListState()
    LaunchedEffect(loadResult, foreground) {
        // Refresh while visible: network capabilities can change after the result is shown.
        networkSnapshot = null
        if (foreground) {
            while (true) {
                networkSnapshot = BoundedNetworkConditions.queries.read { NetworkConditionReader.readSnapshot(appContext) }
                delay(5_000)
            }
        }
    }
    LaunchedEffect(loadResult) {
        // Bring the result into view only while the user is still looking at its card.
        if (loadResult != null && trafficListState.layoutInfo.visibleItemsInfo.any { it.index == 2 }) {
            trafficListState.animateScrollToItem(2)
        }
    }
    var previousLoad by remember { mutableStateOf<MobileLoadSample?>(null) }
    var loadComparisonClock by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(previousLoad, loadResult, foreground) {
        loadComparisonClock = SystemClock.elapsedRealtime()
        val firstTime = previousLoad?.last?.elapsedMs
        if (foreground && firstTime != null && firstTime >= 0 && loadComparisonClock >= firstTime) {
            val age = loadComparisonClock - firstTime
            if (age < MobileLoadComparison.WINDOW_MS) {
                delay(MobileLoadComparison.WINDOW_MS - age)
                loadComparisonClock = SystemClock.elapsedRealtime()
            }
        }
    }
    var loadMeasuring by remember { mutableStateOf(false) }
    var loadJob by remember { mutableStateOf<Job?>(null) }
    var loadSequence by remember { mutableIntStateOf(0) }
    var summary by remember { mutableStateOf<TrafficSummary?>(null) }
    var loading by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var period by rememberSaveable { mutableStateOf(TrafficPeriod.TODAY) }
    var trafficSort by rememberSaveable { mutableStateOf(TrafficSort.TOTAL) }
    var historyQuery by rememberSaveable { mutableStateOf("") }
    var protectedApps by remember { mutableStateOf(monitor.protectedByUser()) }
    var filter by remember { mutableStateOf("all") }
    var notice by remember { mutableStateOf<String?>(null) }
    var usageAccessError by remember { mutableStateOf(false) }
    var pendingStop by remember { mutableStateOf<AppTraffic?>(null) }
    var pendingBatch by remember { mutableStateOf(false) }
    var selectedApps by remember { mutableStateOf<Map<String, AppTraffic>>(emptyMap()) }
    var stopResults by remember { mutableStateOf<List<StopResult>>(emptyList()) }
    var stopJob by remember { mutableStateOf<Job?>(null) }
    var stopping by remember { mutableStateOf(false) }

    DisposableEffect(lifecycle, optimizer, dataSaver) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> { foreground = true; dataSaverRefresh++; shizukuReady = ShizukuManager.isReady(); optimizer.onStart() }
                Lifecycle.Event.ON_STOP -> {
                    foreground = false
                    if (loadMeasuring) {
                        loadSequence++
                        loadJob?.cancel(); loadJob = null
                        loadMeasuring = false; loadResult = null
                    }
                    optimizer.onStop()
                    pendingStop = null; pendingBatch = false; pendingDataSaver = null; pendingOptimization = false
                    pendingManualApp = null; manualPickerOpen = false; endpointEditorOpen = false
                    if (manualAppJob?.isActive == true && !awaitingAppSettings) {
                        manualAppJob?.cancel()
                        manualAppNotice = "Действие прервано; настройки приложения не открыты."
                    }
                    if (optimizationJob?.isActive == true && !awaitingManualSettings) {
                        optimizationJob?.cancel()
                        optimizationMessage = "Оптимизация прервана. Настройка могла измениться — проверьте её ниже."
                    } else if (!awaitingManualSettings && !manualSettingsReturned) optimizationMessage = null
                    if (stopping) {
                        stopJob?.cancel()
                        notice = "Оставшиеся команды отменены. Уже запущенная команда могла выполниться."
                    }
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); loadJob?.cancel(); manualAppJob?.cancel(); optimizationJob?.cancel(); stopJob?.cancel(); optimizer.clear() }
    }
    LaunchedEffect(optimizationRequested) {
        if (optimizationRequested) {
            compareManual = false
            pendingOptimization = true
            onRequestConsumed()
        }
    }
    LaunchedEffect(manualPickerOpen) {
        val requestId = ++manualRequestId
        if (manualPickerOpen) {
            manualApps = null
            manualAppsBusy = false
            manualAppsLoading = true
            try {
                val result = monitor.manualStopTargets()
                if (manualRequestId == requestId) {
                    manualApps = (result as? ManualTargetsResult.Ready)?.apps
                    manualAppsBusy = result == ManualTargetsResult.Busy
                }
            } finally {
                if (manualRequestId == requestId) manualAppsLoading = false
            }
        } else manualAppsLoading = false
    }
    LaunchedEffect(foreground, shizukuReady) {
        globalDataSaver = if (foreground && shizukuReady) ShizukuManager.globalDataSaverEnabled() else null
    }
    LaunchedEffect(monitor, foreground) {
        rateObservation = null
        history = emptyList()
        if (foreground) monitor.observeMobileRate().collect { current ->
            val now = SystemClock.elapsedRealtime()
            val preceding = rateObservation
            history = if (!MobileRateFreshness.isFresh(current, now)) emptyList() else {
                val recent = if (MobileRateFreshness.isFresh(preceding, now)) history else emptyList()
                (recent + requireNotNull(current).rate).takeLast(MobileRateHistory.MAX_SAMPLES)
            }
            rateObservation = current
        }
    }
    var summaryRequestId by remember { mutableLongStateOf(0L) }
    LaunchedEffect(monitor, foreground, refresh, period) {
        val requestId = ++summaryRequestId
        // A confirmed batch refers to the history the user reviewed; stop on any reload.
        if (stopping) stopJob?.cancel()
        if (foreground) {
            loading = true
            summary = null
            // A selection belongs to the history the user actually reviewed, not the next query.
            selectedApps = emptyMap()
            pendingBatch = false
            usageAccessError = false
            try {
                val result = monitor.summary(period)
                if (summaryRequestId == requestId) summary = result
            } finally {
                if (summaryRequestId == requestId) loading = false
            }
        } else loading = false
    }

    val comparisonTarget = remember(comparisonHost, comparisonPort) { ComparisonEndpoint.parse(comparisonHost, comparisonPort) }
    fun editComparisonEndpoint() {
        endpointDraftHost = comparisonHost
        endpointDraftPort = comparisonPort
        endpointEditorOpen = true
    }
    fun isProtected(app: AppTraffic) = app.systemProtected || app.packageNames.any { it in protectedApps }
    val ranked = remember(summary?.apps, trafficSort) { TrafficRanking.sort(summary?.apps.orEmpty(), trafficSort) }
    val searchResults = remember(ranked, historyQuery) { TrafficRanking.search(ranked, historyQuery) }
    val shown = remember(searchResults, filter, protectedApps) { searchResults.filter { filter == "all" || isProtected(it) } }
    val visible = if (details) shown else searchResults
    val visibleTotals = remember(visible) { TrafficRanking.visibleTotals(visible) }
    val hiddenSelections = remember(selectedApps, visible) { TrafficRanking.hiddenSelectionCount(selectedApps.keys, visible) }

    fun stopSelected() {
        if (stopping) return
        val targets = selectedApps.values.mapNotNull { app -> app.packageNames.singleOrNull()?.let { StopTarget(app.uid, it, app.label) } }
        if (targets.isEmpty()) {
            notice = "Выберите приложения."
            return
        }
        if (!ShizukuManager.isReady()) {
            notice = "Для общей остановки нужен запущенный Shizuku с разрешением. Без него используйте «Стоп» у каждого приложения и системные настройки."
            return
        }
        stopResults = emptyList()
        notice = "Отправляем команды…"
        stopping = true
        stopJob = scope.launch {
            try {
                val initial = BoundedNetworkConditions.queries.read { CellularNetwork.active(appContext) }
                    ?: throw StopHalted("Мобильная сеть недоступна или её не удалось проверить. Команды не отправлены.")
                BatchStop.run(targets, { monitor.canStopNow(it) }, { target ->
                    when (StopCommandGuard.run(initial,
                        foreground = { lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) },
                        currentNetwork = { BoundedNetworkConditions.queries.read { CellularNetwork.active(appContext) } },
                        revalidate = { monitor.canStopNow(target) },
                        shizukuReady = ShizukuManager::isReady,
                        send = { ShizukuManager.forceStopApp(target.packageName) })) {
                        StopCommandResult.SENT -> true
                        StopCommandResult.FAILED -> false
                        StopCommandResult.BACKGROUND -> throw StopHalted("Приложение свёрнуто; оставшиеся команды не отправлены.")
                        StopCommandResult.NETWORK_UNKNOWN_OR_CHANGED -> throw StopHalted("Сеть изменилась или её не удалось проверить; оставшиеся команды не отправлены.")
                        StopCommandResult.PROTECTED_OR_CHANGED -> throw StopHalted("Не пройдена повторная проверка защиты; оставшиеся команды не отправлены.")
                        StopCommandResult.SHIZUKU_UNAVAILABLE -> throw StopHalted("Shizuku недоступен; оставшиеся команды не отправлены.")
                    }
                }, { result ->
                    stopResults = stopResults + result
                    if (result.outcome != StopOutcome.FAILED) selectedApps = selectedApps - result.target.packageName
                })
                notice = "Проверка команд завершена. Успех команды не доказывает, что приложение использовало сеть или что связь улучшилась."
            } catch (e: CancellationException) {
                notice = "Оставшиеся команды отменены. Уже запущенная команда могла выполниться."
                throw e
            } catch (e: StopHalted) {
                notice = e.message
            } catch (_: Exception) {
                notice = "Не удалось завершить обработку. Уже запущенная команда могла выполниться."
            } finally {
                stopping = false
                stopJob = null
            }
        }
    }

    fun startManualOptimization(compare: Boolean) {
        if (dataSaverBusy || optimizationJob?.isActive == true || awaitingManualSettings) return
        val target = comparisonTarget
        if (compare && target == null) { optimizationMessage = "Проверьте адрес TCP-замера."; return }
        manualSettingsReturned = false
        manualComparisonRequested = compare
        dataSaverBusy = true
        optimizationMessage = if (compare) "Измеряем задержку перед открытием настроек…" else "Открываем настройки Android…"
        optimizationJob = scope.launch {
            try {
                if (compare) {
                    optimizer.start(requireNotNull(target))
                    snapshotFlow { optimizer.state.phase }.first { it == LoadPhase.READY || it == LoadPhase.IDLE }
                } else optimizer.clear()
                currentCoroutineContext().ensureActive()
                if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
                // A failed baseline does not prevent the user from opening Android settings.
                awaitingManualSettings = true
                if (!dataSaver.openSettings { settingsLauncher.launch(it) }) {
                    awaitingManualSettings = false
                    optimizationMessage = "Не удалось открыть настройки. Найдите «Экономия трафика» в настройках Android."
                } else {
                    optimizationMessage = "Включите экономию трафика в Android и вернитесь в приложение."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                awaitingManualSettings = false
                optimizationMessage = "Не удалось открыть настройки. Найдите «Экономия трафика» в настройках Android."
            } finally {
                dataSaverBusy = false
                optimizationJob = null
            }
        }
    }

    fun measureAfterManualSettings() {
        manualSettingsReturned = false
        if (!optimizer.canApplyChange()) {
            optimizationMessage = "Сравнение недоступно: нет исходного замера или мобильная сеть изменилась. Состояние системной настройки не подтверждено."
            return
        }
        dataSaverBusy = true
        optimizationMessage = "Повторяем замер. Состояние системной настройки приложение проверить не может."
        optimizationJob = scope.launch {
            try {
                optimizer.measureAfter()
                val phase = snapshotFlow { optimizer.state.phase }
                    .first { it == LoadPhase.RESULT || it == LoadPhase.READY || it == LoadPhase.IDLE }
                optimizationMessage = if (phase == LoadPhase.RESULT)
                    "Замеры готовы. Проверьте настройку в Android: её состояние не подтверждено."
                else "Повторный замер не удался. Проверьте настройку в Android."
            } catch (e: CancellationException) {
                throw e
            } finally {
                dataSaverBusy = false
                optimizationJob = null
            }
        }
    }

    fun startOptimization(compare: Boolean) {
        if (dataSaverBusy || optimizationJob?.isActive == true) return
        val target = comparisonTarget
        if (compare && target == null) { optimizationMessage = "Проверьте адрес TCP-замера."; return }
        manualSettingsReturned = false
        dataSaverBusy = true
        optimizationMessage = if (compare) "Измеряем задержку до изменений…" else "Проверяем настройку…"
        optimizationJob = scope.launch {
            try {
                if (compare) {
                    optimizer.start(requireNotNull(target))
                    val baselinePhase = snapshotFlow { optimizer.state.phase }
                        .first { it == LoadPhase.READY || it == LoadPhase.IDLE }
                    if (baselinePhase != LoadPhase.READY) {
                        optimizationMessage = (optimizer.state.message.ifEmpty { "Исходный замер не удался." }) + " Настройка не изменена."
                        return@launch
                    }
                } else optimizer.clear()
                optimizationMessage = "Проверяем и ограничиваем фоновые загрузки…"
                val result = OneTapOptimization.apply(object : OneTapOperations {
                    override fun canContinue() = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                        ShizukuManager.isReady() && (!compare || optimizer.canApplyChange())
                    override suspend fun readGlobalSetting() = ShizukuManager.globalDataSaverEnabled()
                    override suspend fun enableDataSaver() = ShizukuManager.setDataSaver(true)
                })
                globalDataSaver = ShizukuManager.globalDataSaverEnabled()
                dataSaverRefresh++
                when (result) {
                    OneTapResult.ENABLED -> {
                        if (!compare) {
                            optimizationMessage = "Экономия трафика включена. Сравнение не выполнялось."
                            return@launch
                        }
                        optimizationMessage = "Фоновые загрузки ограничены. Повторяем замер…"
                        delay(1_000)
                        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) || !optimizer.canApplyChange()) {
                            optimizationMessage = "Настройка включена, но сравнение прервано. Проверить или выключить её можно ниже."
                            return@launch
                        }
                        optimizer.measureAfter()
                        val finalPhase = snapshotFlow { optimizer.state.phase }
                            .first { it == LoadPhase.RESULT || it == LoadPhase.READY || it == LoadPhase.IDLE }
                        optimizationMessage = if (finalPhase == LoadPhase.RESULT)
                            "Экономия трафика включена. Сравнение — ниже."
                        else "Настройка включена, но повторный замер не удался."
                    }
                    OneTapResult.ALREADY_ENABLED -> optimizationMessage = "Экономия трафика уже была включена. Новых изменений нет."
                    OneTapResult.UNAVAILABLE -> optimizationMessage = "Не удалось проверить настройку. Изменений нет."
                    OneTapResult.UNCONFIRMED -> optimizationMessage = "Не удалось подтвердить изменение. Проверьте настройку ниже."
                    OneTapResult.INTERRUPTED -> optimizationMessage = "Оптимизация прервана. Настройка могла измениться — проверьте её ниже."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                optimizationMessage = "Не удалось завершить оптимизацию. Проверьте настройку ниже."
            } finally {
                dataSaverBusy = false
                optimizationJob = null
            }
        }
    }

    if (endpointEditorOpen) {
        val draftTarget = remember(endpointDraftHost, endpointDraftPort) { ComparisonEndpoint.parse(endpointDraftHost, endpointDraftPort) }
        AlertDialog(
            onDismissRequest = { endpointEditorOpen = false },
            title = { Text("Адрес для сравнения") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Укажите домен или IP и TCP-порт. IPv4 — без ведущих нулей. Это не пинг игрового UDP-сервера.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = endpointDraftHost, onValueChange = { endpointDraftHost = it },
                        label = { Text("Домен или IP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = endpointDraftPort, onValueChange = { endpointDraftPort = it },
                        label = { Text("TCP-порт") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (draftTarget == null) Text("Проверьте адрес и порт от 1 до 65535.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { endpointDraftHost = ComparisonEndpoint.DEFAULT_HOST; endpointDraftPort = ComparisonEndpoint.DEFAULT_PORT }) { Text("По умолчанию") }
                }
            },
            confirmButton = { TextButton(enabled = draftTarget != null, onClick = {
                if (draftTarget != null) {
                    comparisonHost = draftTarget.host
                    comparisonPort = draftTarget.port.toString()
                    endpointPreferences.edit().putString("host", comparisonHost).putString("port", comparisonPort).apply()
                    endpointEditorOpen = false
                }
            }) { Text("Применить адрес") } },
            dismissButton = { TextButton(onClick = { endpointEditorOpen = false }) { Text("Отмена") } }
        )
    }

    if (pendingOptimization && !endpointEditorOpen) {
        val ready = ShizukuManager.isReady()
        AlertDialog(
            onDismissRequest = { pendingOptimization = false },
            title = { Text("Оптимизировать сеть?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(if (ready)
                        "Включим экономию трафика на лимитных сетях, включая Wi‑Fi. Уведомления могут задерживаться. Настройка действует до отключения; улучшение не гарантировано."
                        else "Откроем настройки Android. Экономия трафика ограничивает фон на лимитных сетях, включая Wi‑Fi; уведомления могут задерживаться. Действует до отключения, улучшение не гарантировано.")
                    Row(Modifier.fillMaxWidth().clickable { if (ready) compareAutomatic = !compareAutomatic else compareManual = !compareManual }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = if (ready) compareAutomatic else compareManual, onCheckedChange = { if (ready) compareAutomatic = it else compareManual = it })
                        Text("Сравнить задержку до и после")
                    }
                    if (if (ready) compareAutomatic else compareManual) {
                        EndpointButton(comparisonTarget?.let(ComparisonEndpoint::label), ::editComparisonEndpoint)
                        Text("Каждая серия — 6 TCP-подключений с паузой 1 секунда между попытками; с ожиданием ответов может занять дольше 5 секунд. Это не пинг игры.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = { TextButton(onClick = {
                pendingOptimization = false
                if (ready) startOptimization(compareAutomatic) else startManualOptimization(compareManual)
            }) { Text("Начать") } },
            dismissButton = { TextButton(onClick = { pendingOptimization = false }) { Text("Отмена") } }
        )
    }

    if (manualSettingsReturned) {
        AlertDialog(
            onDismissRequest = { manualSettingsReturned = false },
            title = { Text("Проверили настройку?") },
            text = { Text(if (optimizer.state.phase == LoadPhase.READY)
                "Если вы включили экономию трафика в Android, можно повторить замер. Приложение не может надёжно подтвердить общесистемное состояние."
                else if (manualComparisonRequested) "Исходный замер недоступен, поэтому сравнение невозможно. Проверьте переключатель экономии трафика в Android."
                else "Экономию трафика нужно включить вручную в Android. Проверьте переключатель: приложение не может надёжно подтвердить его общесистемное состояние.") },
            confirmButton = {
                if (optimizer.state.phase == LoadPhase.READY) TextButton(onClick = { measureAfterManualSettings() }) { Text("Я включил — измерить снова") }
                else TextButton(onClick = { manualSettingsReturned = false }) { Text("Понятно") }
            },
            dismissButton = {
                if (optimizer.state.phase == LoadPhase.READY) TextButton(onClick = { manualSettingsReturned = false; optimizer.clear(); optimizationMessage = "Состояние экономии трафика проверьте в настройках Android." }) { Text("Отмена") }
            }
        )
    }

    fun openManualApp(app: StopTarget, backgroundData: Boolean) {
        pendingManualApp = null
        if (manualAppBusy || dataSaverBusy || awaitingManualSettings || awaitingAppSettings) return
        val compare = backgroundData && manualAppCompare
        val target = comparisonTarget
        if (compare && target == null) { manualAppNotice = "Проверьте адрес TCP-замера."; return }
        appSettingsReturned = false
        optimizationMessage = null
        manualAppBusy = true
        manualAppNotice = if (compare) "Измеряем задержку до изменений…" else null
        manualAppJob = scope.launch {
            try {
                if (!monitor.canStopNow(app)) {
                    manualAppNotice = "Не пройдена проверка защиты; настройки не открыты."
                    return@launch
                }
                if (compare) {
                    optimizer.start(requireNotNull(target))
                    snapshotFlow { optimizer.state.phase }.first { it == LoadPhase.READY || it == LoadPhase.IDLE }
                } else optimizer.clear()
                currentCoroutineContext().ensureActive()
                if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
                // Revalidate after the potentially long measurement, before launching Android settings.
                if (!monitor.canStopNow(app)) {
                    optimizer.clear()
                    manualAppNotice = "Не пройдена проверка защиты; настройки не открыты."
                    return@launch
                }
                currentCoroutineContext().ensureActive()
                if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
                manualAppNotice = if (backgroundData) {
                    if (compare) {
                        appSettingsLabel = app.label
                        awaitingAppSettings = true
                    }
                    val destination = monitor.openBackgroundDataSettings(app.packageName,
                        if (compare) { intent -> appSettingsLauncher.launch(intent) } else null)
                    if (destination == ManualSettingsDestination.UNAVAILABLE) {
                        awaitingAppSettings = false
                        optimizer.clear()
                    }
                    when (destination) {
                        ManualSettingsDestination.DATA_USAGE -> "Проверьте имя приложения и настройте «Фоновые данные» в Android. Изменение не подтверждено."
                        ManualSettingsDestination.APP_DETAILS -> "Откройте «Мобильные данные и Wi‑Fi» и настройте «Фоновые данные» в Android. Изменение не подтверждено."
                        ManualSettingsDestination.UNAVAILABLE -> "Не удалось открыть настройки приложения."
                    }
                } else if (monitor.openAppSettings(app.packageName)) "В Android нажмите «Остановить», если хотите. Остановка не подтверждена."
                else "Не удалось открыть настройки приложения."
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { awaitingAppSettings = false; optimizer.clear(); manualAppNotice = "Не удалось открыть настройки приложения." }
            finally { manualAppBusy = false; manualAppJob = null }
        }
    }

    if (appSettingsReturned) {
        AlertDialog(
            onDismissRequest = { appSettingsReturned = false; optimizer.clear() },
            title = { Text("Сравнить задержку?") },
            text = { Text(if (optimizer.state.phase == LoadPhase.READY)
                "Можно повторить замер после настройки «$appSettingsLabel». Приложение не может проверить, изменили ли вы переключатель. Разница замеров не доказывает ускорение."
                else "Исходный замер недоступен или сеть изменилась. Настройку фоновых данных проверьте в Android.") },
            confirmButton = {
                if (optimizer.state.phase == LoadPhase.READY) TextButton(onClick = { appSettingsReturned = false; measureAfterManualSettings() }) { Text("Измерить после") }
                else TextButton(onClick = { appSettingsReturned = false; optimizer.clear() }) { Text("Понятно") }
            },
            dismissButton = {
                if (optimizer.state.phase == LoadPhase.READY) TextButton(onClick = { appSettingsReturned = false; optimizer.clear() }) { Text("Отмена") }
            }
        )
    }

    if (manualPickerOpen) {
        val found = remember(manualApps, manualAppQuery, pinnedApps) { ManualAppList.search(manualApps.orEmpty(), manualAppQuery, pinnedApps) }
        AlertDialog(
            onDismissRequest = { manualPickerOpen = false },
            title = { Text("Выберите приложение") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Закреплённые — вверху. Список не показывает активность или состояние настроек.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = manualAppQuery, onValueChange = { manualAppQuery = it }, singleLine = true,
                        label = { Text("Поиск приложений") }, modifier = Modifier.fillMaxWidth())
                    when {
                        manualAppsLoading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        manualAppsBusy -> ManualAppsBusyMessage()
                        manualApps == null -> Text("Не удалось загрузить список приложений.")
                        found.isEmpty() -> Text("Подходящих приложений нет.")
                        else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                            items(found, key = { it.packageName }) { app ->
                                TextButton(onClick = { manualPickerOpen = false; manualAppCompare = false; pendingManualApp = app }, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.fillMaxWidth()) {
                                        Text(app.label)
                                        Text(if (app.packageName in pinnedApps) "Закреплено · ${app.packageName}" else app.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { manualPickerOpen = false }) { Text("Закрыть") } },
            dismissButton = {
                if (pinnedApps.isNotEmpty()) TextButton(onClick = { appPins.clear(); pinnedApps = appPins.packages() }) { Text("Сбросить закреплённые") }
            }
        )
    }

    pendingManualApp?.takeIf { !endpointEditorOpen }?.let { app ->
        AlertDialog(
            onDismissRequest = { pendingManualApp = null },
            title = { Text("Настроить ${app.label}?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ManualBackgroundDataAdvice()
                    Row(Modifier.fillMaxWidth().clickable {
                        appPins.setPinned(app.packageName, app.packageName !in pinnedApps)
                        pinnedApps = appPins.packages()
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = app.packageName in pinnedApps, onCheckedChange = {
                            appPins.setPinned(app.packageName, it)
                            pinnedApps = appPins.packages()
                        })
                        Text("Закрепить для быстрого доступа")
                    }
                    Row(Modifier.fillMaxWidth().clickable { manualAppCompare = !manualAppCompare }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = manualAppCompare, onCheckedChange = { manualAppCompare = it })
                        Text("Сравнить задержку до и после")
                    }
                    if (manualAppCompare) EndpointButton(comparisonTarget?.let(ComparisonEndpoint::label), ::editComparisonEndpoint)
                }
            },
            confirmButton = { TextButton(onClick = { openManualApp(app, backgroundData = true) }) { Text("Настроить фон") } },
            dismissButton = { Row {
                TextButton(onClick = { openManualApp(app, backgroundData = false) }) { Text("Остановить") }
                TextButton(onClick = { pendingManualApp = null }) { Text("Отмена") }
            } }
        )
    }

    pendingDataSaver?.let { enable ->
        AlertDialog(
            onDismissRequest = { pendingDataSaver = null },
            title = { Text(if (enable) "Ограничить фоновые загрузки?" else "Выключить экономию трафика?") },
            text = { Text(if (enable)
                "Android ограничит часть фонового трафика на лимитных сетях, включая лимитный Wi‑Fi. Уведомления и синхронизация могут задержаться. Настройка действует на всём устройстве и останется включённой, пока вы её не выключите."
                else "Экономия трафика выключится для всего устройства. Фоновые загрузки снова смогут использовать сеть.") },
            confirmButton = { TextButton(onClick = {
                pendingDataSaver = null
                dataSaverBusy = true
                dataSaverMessage = null
                optimizationMessage = null
                scope.launch {
                    try {
                        val current = ShizukuManager.globalDataSaverEnabled()
                        if (current == null || current != !enable) {
                            globalDataSaver = current
                            dataSaverMessage = "Настройка изменилась или недоступна. Проверьте её и повторите."
                            return@launch
                        }
                        val sent = ShizukuManager.setDataSaver(enable)
                        var observed = ShizukuManager.globalDataSaverEnabled()
                        repeat(4) {
                            if (observed != enable) {
                                delay(250)
                                observed = ShizukuManager.globalDataSaverEnabled()
                            }
                        }
                        globalDataSaver = observed
                        dataSaverRefresh++
                        shizukuReady = ShizukuManager.isReady()
                        dataSaverMessage = if (sent && observed == enable) {
                            if (enable) "Экономия трафика включена." else "Экономия трафика выключена."
                        } else "Не удалось подтвердить изменение. Проверьте системные настройки."
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        globalDataSaver = null
                        dataSaverRefresh++
                        dataSaverMessage = "Не удалось подтвердить изменение. Проверьте системные настройки."
                    } finally { dataSaverBusy = false }
                }
            }) { Text(if (enable) "Включить" else "Выключить") } },
            dismissButton = { TextButton(onClick = { pendingDataSaver = null }) { Text("Отмена") } }
        )
    }

    pendingStop?.let { app ->
        AlertDialog(
            onDismissRequest = { pendingStop = null },
            title = { Text("Остановить ${app.label}?") },
            text = { Text("Принудительная остановка влияет на всё приложение, не только мобильный интернет: могут прерваться загрузки, фоновые задачи и уведомления. Без Shizuku откроется системная карточка, где действие нужно подтвердить вручную.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingStop = null
                    val pkg = app.packageNames.singleOrNull()
                    if (pkg != null && !isProtected(app) && !stopping) {
                        stopping = true
                        stopJob = scope.launch {
                            try {
                                val initial = if (ShizukuManager.isReady())
                                    BoundedNetworkConditions.queries.read { CellularNetwork.active(appContext) } else null
                                if (initial == null && ShizukuManager.isReady()) {
                                    notice = "Мобильная сеть недоступна или её не удалось проверить; команда не отправлена."
                                } else {
                                    val target = StopTarget(app.uid, pkg, app.label)
                                    val allowed = monitor.canStopNow(target)
                                    currentCoroutineContext().ensureActive()
                                    if (!allowed) {
                                        notice = "Не пройдена проверка защиты; команда не отправлена."
                                    } else {
                                        val result = if (initial == null) StopCommandResult.SHIZUKU_UNAVAILABLE else
                                            StopCommandGuard.run(initial,
                                                foreground = { lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) },
                                                currentNetwork = { BoundedNetworkConditions.queries.read { CellularNetwork.active(appContext) } },
                                                revalidate = { monitor.canStopNow(target) },
                                                shizukuReady = ShizukuManager::isReady,
                                                send = { ShizukuManager.forceStopApp(pkg) })
                                        when (result) {
                                            StopCommandResult.SENT -> {
                                                notice = "Команда остановки принята: ${app.label}. Эффект на сеть не проверен."
                                                selectedApps = selectedApps - pkg
                                            }
                                            StopCommandResult.BACKGROUND -> notice = "Приложение свёрнуто; команда не отправлена."
                                            StopCommandResult.NETWORK_UNKNOWN_OR_CHANGED -> notice = "Сеть изменилась или её не удалось проверить; команда не отправлена."
                                            StopCommandResult.PROTECTED_OR_CHANGED -> notice = "Не пройдена повторная проверка защиты; команда не отправлена."
                                            StopCommandResult.FAILED, StopCommandResult.SHIZUKU_UNAVAILABLE -> {
                                                currentCoroutineContext().ensureActive()
                                                notice = if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) "Действие отменено: приложение свёрнуто."
                                                else if (monitor.openAppSettings(pkg)) "Открыта карточка приложения; при необходимости нажмите «Остановить»."
                                                else "Не удалось открыть карточку приложения."
                                            }
                                        }
                                    }
                                }
                            } catch (e: CancellationException) {
                                notice = "Действие отменено. Уже запущенная команда могла выполниться."
                                throw e
                            } catch (_: Exception) {
                                notice = "Не удалось выполнить действие."
                            } finally { stopping = false; stopJob = null }
                        }
                    }
                }) { Text("Продолжить") }
            },
            dismissButton = { TextButton(onClick = { pendingStop = null }) { Text("Отмена") } }
        )
    }

    if (pendingBatch) {
        AlertDialog(
            onDismissRequest = { pendingBatch = false },
            title = { Text("Остановить выбранные приложения?") },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Остановятся целые приложения, не только их мобильный трафик. Могут прерваться загрузки, фоновые задачи и уведомления. История расхода не доказывает, что они сейчас активны. Для общей остановки необходим Shizuku.")
                    selectedApps.values.forEach { app -> Text("• ${app.label} (${app.packageNames.singleOrNull() ?: "—"})", style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = { TextButton(onClick = { pendingBatch = false; stopSelected() }) { Text("Остановить выбранные") } },
            dismissButton = { TextButton(onClick = { pendingBatch = false }) { Text("Отмена") } }
        )
    }

    LazyColumn(modifier = modifier.fillMaxSize().padding(14.dp), state = trafficListState, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            SectionHeader("ТРАФИК · МОБИЛЬНАЯ СЕТЬ", "Нагрузка, история расхода и ручные ограничения")
            if (!expert) TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Скрыть дополнительные действия" else "Показать дополнительные действия") }
        }
        item {
            LoadOptimizationCard(optimizer, details, dataSaverStatus, globalDataSaver, dataSaverBusy || manualAppBusy, dataSaverMessage, optimizationMessage, optimizationJob?.isActive == true || manualAppJob?.isActive == true,
                onOptimize = { compareManual = false; compareAutomatic = true; pendingOptimization = true },
                onManualApps = { manualAppQuery = ""; manualPickerOpen = true },
                endpointLabel = comparisonTarget?.let(ComparisonEndpoint::label), onEditEndpoint = ::editComparisonEndpoint,
                onStartComparison = { comparisonTarget?.let { optimizer.start(it) } ?: run { optimizationMessage = "Проверьте адрес TCP-замера." } },
                manualAppBusy = manualAppBusy, manualAppNotice = manualAppNotice,
                onCancelOptimization = { manualAppJob?.cancel(); optimizationJob?.cancel(); optimizer.clear(); manualAppNotice = "Действие остановлено."; optimizationMessage = "Остановлено. Настройка могла измениться — проверьте её ниже." },
                onDirectChange = { pendingDataSaver = it }, openDataSaver = { dataSaver.openSettings() },
                dataSaverLoading = dataSaverLoading, onRefreshDataSaver = { dataSaverRefresh++ })
        }
        item {
            DoxaizCard(accent = if (rate != null) AccentCyan else null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("ПЕРЕДАЧА ДАННЫХ", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        StatusPill(if (loadMeasuring) "Идёт замер" else if (rate != null) "Данные есть" else "Нет данных",
                            if (loadMeasuring) PillTone.WARNING else if (rate != null) PillTone.GOOD else PillTone.NEUTRAL)
                    }
                    MobileRateValue(rate, stale = foreground && rateObservation != null && rate == null)
                    Text(if (details) "Среднее между двумя снимками, обычно за 2 секунды. Все мобильные интерфейсы, не отдельные приложения; раздача может учитываться по-разному." else "Среднее за последний интервал: все мобильные интерфейсы, не отдельные приложения.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TrafficNetworkConditions(networkSnapshot, foreground, maxOf(networkSnapshotClock, SystemClock.elapsedRealtime()), details)
                    if (loadMeasuring) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        TextButton(onClick = { loadSequence++; loadJob?.cancel(); loadJob = null; loadMeasuring = false; loadResult = null }) { Text("Отменить замер нагрузки") }
                    } else {
                        OutlinedButton(onClick = {
                            // Wait for the periodic post-sample snapshot instead of blocking the UI.
                            networkSnapshot = null
                            val sequence = ++loadSequence
                            (loadResult as? MobileLoadResult.Success)?.let { previousLoad = it.sample }
                            loadMeasuring = true; loadResult = null
                            loadJob = scope.launch {
                                try {
                                    val result = MobileLoadProbePolicy.run { monitor.measureMobileLoad() }
                                    if (sequence == loadSequence) loadResult = result
                                } finally {
                                    if (sequence == loadSequence) { loadMeasuring = false; loadJob = null }
                                }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("Измерить нагрузку за 10 секунд") }
                    }
                    when (val result = loadResult) {
                        is MobileLoadResult.Success -> {
                            val sample = result.sample
                            Text("За ${sample.durationMs / 1000} с: ↓ ${formatBytes(sample.received)} · ↑ ${formatBytes(sample.sent)}\nВ среднем: ↓ ${formatRate(sample.rxPerSecond)} · ↑ ${formatRate(sample.txPerSecond)}", style = MaterialTheme.typography.bodyMedium)
                            Text("Наибольшая средняя за короткий интервал: ↓ ${formatRate(sample.peakReceived.bytesPerSecond)} (${"%.1f".format(sample.peakReceived.durationMs / 1000.0)} с) · ↑ ${formatRate(sample.peakSent.bytesPerSecond)} (${"%.1f".format(sample.peakSent.durationMs / 1000.0)} с)", style = MaterialTheme.typography.bodySmall)
                            previousLoad?.let { before ->
                                MobileLoadComparisonText(before, sample, maxOf(loadComparisonClock, SystemClock.elapsedRealtime()),
                                    if (foreground) freshNetworkSnapshot.reliableFor(sample.last.networkId, sample.last.elapsedMs, maxOf(networkSnapshotClock, SystemClock.elapsedRealtime())) else null)
                            }
                            MobileLoadGuidance(details)
                        }
                        is MobileLoadResult.Failure -> Text(when (result.reason) {
                            MobileLoadFailure.NO_MOBILE -> "Выберите мобильный интернет. При подключении через VPN замер недоступен."
                            MobileLoadFailure.COUNTERS_UNAVAILABLE -> "Android не предоставил мобильные счётчики."
                            MobileLoadFailure.COUNTERS_BUSY -> "Проверка счётчиков ещё выполняется. Подождите или перезапустите приложение."
                            MobileLoadFailure.NETWORK_CHANGED -> "Сеть изменилась или её нельзя проверить. Повторите замер."
                            MobileLoadFailure.INVALID_SAMPLE -> "Замер прерван или счётчики сброшены. Повторите."
                        }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        null -> Unit
                    }
                    previousLoad?.let { previous ->
                        Text("Прошлый: ${previous.durationMs / 1000} с · ↓ ${formatBytes(previous.received)} · ↑ ${formatBytes(previous.sent)}; в среднем ↓ ${formatRate(previous.rxPerSecond)} · ↑ ${formatRate(previous.txPerSecond)}\nНаибольшая средняя за интервал: ↓ ${formatRate(previous.peakReceived.bytesPerSecond)} (${"%.1f".format(previous.peakReceived.durationMs / 1000.0)} с) · ↑ ${formatRate(previous.peakSent.bytesPerSecond)} (${"%.1f".format(previous.peakSent.durationMs / 1000.0)} с)", style = MaterialTheme.typography.bodySmall)
                        Text("Замеры могли проходить в разное время и в разных сетях.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (details) MobileRateHistoryChart(history, fresh = rate != null)
                    Text("Проверить историю за выбранный период (не текущую активность):", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick = {
                        trafficSort = TrafficSort.RECEIVED
                        filter = "all"
                        historyQuery = ""
                        scope.launch { trafficListState.scrollToItem(TRAFFIC_HISTORY_CARD_INDEX) }
                    }, enabled = !loadMeasuring, modifier = Modifier.fillMaxWidth()) { Text("История скачивания ↓") }
                    OutlinedButton(onClick = {
                        trafficSort = TrafficSort.SENT
                        filter = "all"
                        historyQuery = ""
                        scope.launch { trafficListState.scrollToItem(TRAFFIC_HISTORY_CARD_INDEX) }
                    }, enabled = !loadMeasuring, modifier = Modifier.fillMaxWidth()) { Text("История отдачи ↑") }
            }
        }
        item(key = "traffic-history") {
            DoxaizCard {
                    SectionHeader("РАСХОД МОБИЛЬНЫХ ДАННЫХ", "История, а не текущая активность")
                    Text("Сортировка истории: " + when (trafficSort) {
                        TrafficSort.TOTAL -> "общий расход"
                        TrafficSort.RECEIVED -> "скачивание"
                        TrafficSort.SENT -> "отдача"
                        TrafficSort.OUTSIDE_FOREGROUND -> "условно фон"
                    }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TrafficPeriod.entries.forEach { choice ->
                            FilterChip(selected = period == choice, onClick = { period = choice }, label = { Text(choice.label) })
                        }
                    }
                    Text(if (details) "7 дней включают сегодня; месяц считается с первого числа. Данные относятся только к мобильным сетям и могут обновляться с задержкой. Это не текущая скорость и не счёт оператора." else "Данные могут запаздывать.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!loading && summary?.status == TrafficSummaryStatus.READY) {
                        summary?.window?.let { Text("Период: ${formatWindow(it)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        val apps = summary?.apps.orEmpty()
                        if (apps.isNotEmpty()) {
                            val total = apps.fold(0L) { sum, app -> saturatedAdd(sum, app.totalBytes) }
                            Text("Всего по доступным записям: ${formatBytes(total)}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            Text("Включает доступные системные UID и раздачу, если Android их предоставил; статистика может быть неполной.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Сортировать за период", style = MaterialTheme.typography.labelMedium)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = trafficSort == TrafficSort.TOTAL, onClick = { trafficSort = TrafficSort.TOTAL }, label = { Text("Всего") })
                                FilterChip(selected = trafficSort == TrafficSort.RECEIVED, onClick = { trafficSort = TrafficSort.RECEIVED }, label = { Text("Скачивание ↓") })
                                FilterChip(selected = trafficSort == TrafficSort.SENT, onClick = { trafficSort = TrafficSort.SENT }, label = { Text("Отдача ↑") })
                                FilterChip(selected = trafficSort == TrafficSort.OUTSIDE_FOREGROUND, onClick = { trafficSort = TrafficSort.OUTSIDE_FOREGROUND }, label = { Text("Условно фон") })
                            }
                            Text("Скачивание и отдача — история за период, а не активность сейчас. Условно фон — расход, не отнесённый Android к foreground, не точный фон; данные могут запаздывать.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (apps.isNotEmpty() || historyQuery.isNotBlank()) {
                            TrafficHistorySearch(historyQuery, visible.size) { historyQuery = it }
                        }
                        if ((historyQuery.isNotBlank() || (details && filter == "white")) && visible.isNotEmpty()) {
                            TrafficVisibleSummary(visibleTotals)
                        }
                    }
                    when {
                        loading -> Text("Получаем статистику…", style = MaterialTheme.typography.bodySmall)
                        summary?.status == TrafficSummaryStatus.NO_ACCESS -> {
                            Text("Нужен доступ к истории использования приложений.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            OutlinedButton(onClick = { usageAccessError = !monitor.openUsageAccess() }) { Text("Предоставить доступ") }
                            if (usageAccessError) Text("Не удалось открыть настройки. Откройте доступ к истории использования в настройках Android вручную.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        summary?.status == TrafficSummaryStatus.BUSY -> TrafficSummaryBusyMessage()
                        summary?.status == TrafficSummaryStatus.UNAVAILABLE -> Text("Android не предоставил данные. Попробуйте обновить позже.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        summary?.apps?.isEmpty() == true -> Text("За этот период данных пока нет или Android их ещё не обновил.", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedButton(onClick = { refresh++ }, enabled = !loading, modifier = Modifier.fillMaxWidth()) { Text("Обновить статистику") }
            }
        }
        if (details) item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("all" to "Все", "white" to "Белый список").forEach { (key, label) ->
                    FilterChip(selected = filter == key, onClick = { filter = key }, label = { Text(label) })
                }
            }
            Text("Белый список защищает от остановки в этом приложении. Блокировка сети пока недоступна. Системные компоненты и общие UID защищены автоматически.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text("Выберите ненужные приложения ниже: ${selectedApps.size}/${StopPolicy.MAX_TARGETS}", style = MaterialTheme.typography.bodyMedium)
            Text("Это история, не текущая нагрузка. Выбор сбрасывается при обновлении или смене периода. Остановка действует на всё приложение и может затронуть уведомления.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (hiddenSelections > 0) {
                Text("Скрыто фильтром: $hiddenSelections. Перед остановкой проверьте полный список в подтверждении.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(onClick = { pendingBatch = true }, enabled = selectedApps.isNotEmpty() && !stopping && !loading, modifier = Modifier.fillMaxWidth()) { Text("Остановить выбранные через Shizuku") }
            if (stopping) TextButton(onClick = { stopJob?.cancel() }) { Text("Отменить оставшиеся команды") }
            if (selectedApps.isNotEmpty() && !stopping) TextButton(onClick = { selectedApps = emptyMap() }) { Text("Очистить выбор") }
            stopResults.forEach { result ->
                val text = when (result.outcome) {
                    StopOutcome.SENT -> "команда принята"
                    StopOutcome.FAILED -> "не удалось отправить команду"
                    StopOutcome.PROTECTED_OR_CHANGED -> "пропущено: защита или ошибка проверки"
                }
                Text("${result.target.label}: $text", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            notice?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
            if (!loading && summary?.status == TrafficSummaryStatus.READY && shown.isEmpty() && filter == "white" && (historyQuery.isBlank() || searchResults.isNotEmpty())) {
                Text(if (historyQuery.isNotBlank()) "Среди защищённых записей ничего не найдено." else "Защищённых записей за этот период нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!details && notice != null) item {
            Text(notice!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        if (!loading && summary?.status == TrafficSummaryStatus.READY && summary?.apps?.isNotEmpty() == true && historyQuery.isNotBlank() && searchResults.isEmpty()) item {
            Text("По запросу ничего не найдено.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(visible, key = { it.uid }) { app ->
            if (!details) {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(app.label, style = MaterialTheme.typography.titleSmall)
                        Text("За период: ${formatBytes(app.totalBytes)} · ↓ ${formatBytes(app.rxBytes)} · ↑ ${formatBytes(app.txBytes)}", color = MaterialTheme.colorScheme.primary)
                        Text(outsideForegroundText(app), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (app.packageNames.size > 1) Text("Общие данные нескольких приложений.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (!isProtected(app) && app.packageNames.size == 1) {
                            TextButton(onClick = {
                                manualAppCompare = false
                                pendingManualApp = StopTarget(app.uid, app.packageNames.single(), app.label)
                            }, enabled = !stopping && !manualAppBusy && !dataSaverBusy) { Text("Настроить фон") }
                        }
                    }
                }
            } else {
            val userProtected = app.packageNames.singleOrNull()?.let { it in protectedApps } == true
            val pkg = app.packageNames.singleOrNull()
            TrafficRow(app, userProtected, selected = pkg != null && pkg in selectedApps, enabled = !stopping,
                onProtection = { protect ->
                    pkg?.let {
                        monitor.setProtected(it, protect)
                        protectedApps = monitor.protectedByUser()
                        if (protect) selectedApps = selectedApps - it
                    }
                },
                onSelect = { choose ->
                    if (pkg != null && !isProtected(app)) {
                        if (!choose) selectedApps = selectedApps - pkg
                        else if (selectedApps.size < StopPolicy.MAX_TARGETS) selectedApps = selectedApps + (pkg to app)
                        else notice = "Можно выбрать не более ${StopPolicy.MAX_TARGETS} приложений за раз."
                    }
                },
                onManualSettings = {
                    if (pkg != null && !isProtected(app) && !manualAppBusy && !dataSaverBusy) {
                        manualAppCompare = false
                        pendingManualApp = StopTarget(app.uid, pkg, app.label)
                    }
                },
                onStop = { pendingStop = app })
            }
        }
    }
}

/** This is the app-specific restriction, not the global system switch. */
@Composable
internal fun DataSaverAppStatus(status: DataSaverStatus, loading: Boolean, onRefresh: () -> Unit) {
    val value = if (loading) "проверяем…" else when (status) {
        DataSaverStatus.OFF -> "без ограничений"
        DataSaverStatus.ON -> "ограничен"
        DataSaverStatus.ON_APP_EXEMPT -> "в исключениях"
        DataSaverStatus.UNKNOWN -> "неизвестно"
    }
    Text("Фоновый трафик этого приложения: $value", style = MaterialTheme.typography.bodySmall)
    if (!loading && status == DataSaverStatus.UNKNOWN) {
        TextButton(onClick = onRefresh) { Text("Повторить проверку") }
    }
}

@Composable
private fun EndpointButton(label: String?, onEdit: () -> Unit, enabled: Boolean = true) {
    Column {
        OutlinedButton(onClick = onEdit, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text("Адрес: ${label ?: "не задан"}", maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text("DNS (для домена) и TCP-запросы: провайдер DNS и целевой сервер могут их видеть.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun LoadOptimizationCard(
    controller: LoadOptimizationController,
    details: Boolean,
    dataSaverStatus: DataSaverStatus,
    globalDataSaver: Boolean?,
    dataSaverBusy: Boolean,
    dataSaverMessage: String?,
    optimizationMessage: String?,
    optimizationRunning: Boolean,
    onOptimize: () -> Unit,
    onManualApps: () -> Unit,
    endpointLabel: String?,
    onEditEndpoint: () -> Unit,
    onStartComparison: () -> Unit,
    manualAppBusy: Boolean,
    manualAppNotice: String?,
    onCancelOptimization: () -> Unit,
    onDirectChange: (Boolean) -> Unit,
    openDataSaver: () -> Boolean,
    dataSaverLoading: Boolean,
    onRefreshDataSaver: () -> Unit
) {
    val state = controller.state
    var settingsUnavailable by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("СНИЗИТЬ НАГРУЗКУ НА СЕТЬ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text("Попробуйте сократить ненужные фоновые загрузки.", style = MaterialTheme.typography.titleSmall)
            Button(onClick = onOptimize, enabled = !dataSaverBusy && state.phase != LoadPhase.BASELINE && state.phase != LoadPhase.CHECKING, modifier = Modifier.fillMaxWidth()) { Text("Оптимизировать сеть") }
            OutlinedButton(onClick = onManualApps, enabled = !manualAppBusy && !dataSaverBusy, modifier = Modifier.fillMaxWidth()) { Text("Настроить фон приложений") }
            manualAppNotice?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
            optimizationMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
            if (optimizationRunning) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                TextButton(onClick = onCancelOptimization) { Text("Остановить") }
            }
            state.endpoint?.let { Text("Цель замера: $it", style = MaterialTheme.typography.bodySmall) }
            state.resolvedEndpoint?.takeIf { it != state.endpoint }?.let { Text("Подключение к IP: $it", style = MaterialTheme.typography.bodySmall) }
            state.before?.let {
                Text("До: ${loadSampleText(it)}", style = MaterialTheme.typography.bodyMedium)
                tcpDistributionText(it)?.let { text -> Text(text, style = MaterialTheme.typography.bodySmall) }
                Text("Передача во время серии до: ${probeTrafficText(it)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.after?.let { after ->
                Text("После: ${loadSampleText(after)}", style = MaterialTheme.typography.bodyMedium)
                tcpDistributionText(after)?.let { text -> Text(text, style = MaterialTheme.typography.bodySmall) }
                Text("Передача во время серии после: ${probeTrafficText(after)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                state.before?.let { before ->
                    LoadComparison.delta(before, after)?.let { delta ->
                        val text = when {
                            delta < 0 -> "Задержка ниже на ${-delta} мс"
                            delta > 0 -> "Задержка выше на $delta мс"
                            else -> "Задержка не изменилась"
                        }
                        Text(text, style = MaterialTheme.typography.titleMedium, color = when {
                            delta < 0 -> AccentGreen
                            delta > 0 -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        })
                    }
                }
                Text("Это разница двух замеров, причина изменения неизвестна.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state.before != null) Text("Задержка — только успешные подключения к выбранному адресу, не пинг игры. Трафик общий для мобильных интерфейсов, включая тест; он может запаздывать и не показывает активность отдельных приложений.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!optimizationRunning && details && state.message.isNotEmpty())
                Text(state.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!optimizationRunning && details) {
                when (state.phase) {
                    LoadPhase.IDLE -> {
                        EndpointButton(endpointLabel, onEditEndpoint, enabled = !dataSaverBusy)
                        OutlinedButton(onClick = onStartComparison, enabled = !dataSaverBusy && endpointLabel != null, modifier = Modifier.fillMaxWidth()) { Text("Начать сравнение") }
                    }
                    LoadPhase.BASELINE, LoadPhase.CHECKING -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    LoadPhase.READY, LoadPhase.RESULT -> OutlinedButton(onClick = controller::measureAfter, enabled = !dataSaverBusy, modifier = Modifier.fillMaxWidth()) { Text("Измерить после изменений") }
                }
                if (state.phase != LoadPhase.IDLE) TextButton(onClick = { controller.clear() }, enabled = !dataSaverBusy) { Text(if (state.phase == LoadPhase.BASELINE || state.phase == LoadPhase.CHECKING) "Отменить" else "Начать заново") }
            }
            HorizontalDivider()
            DataSaverAppStatus(dataSaverStatus, dataSaverLoading, onRefreshDataSaver)
            if (globalDataSaver != null) Text("Экономия трафика Android: " + if (globalDataSaver) "включена" else "выключена", style = MaterialTheme.typography.titleSmall)
            Text("На лимитных сетях ограничивает фоновые загрузки. Эффект не гарантирован.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (globalDataSaver != null) {
                val enable = !globalDataSaver
                Button(onClick = { onDirectChange(enable) }, enabled = !dataSaverBusy && state.phase != LoadPhase.BASELINE && state.phase != LoadPhase.CHECKING, modifier = Modifier.fillMaxWidth()) {
                    Text(if (dataSaverBusy) "Меняем настройку…" else if (enable) "Включить через Shizuku" else "Выключить через Shizuku")
                }
            }
            OutlinedButton(onClick = { settingsUnavailable = !openDataSaver() }, enabled = !dataSaverBusy && state.phase != LoadPhase.BASELINE && state.phase != LoadPhase.CHECKING, modifier = Modifier.fillMaxWidth()) { Text("Настроить экономию трафика") }
            dataSaverMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
            if (settingsUnavailable) Text("Не удалось открыть настройки. Найдите «Экономия трафика» в настройках Android вручную.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            Text("Настройка действует на всё устройство и может задержать уведомления. Без Shizuku настройте её в Android.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (details) {
                Text("TCP-задержка до выбранного адреса — не скорость и не пинг игры.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Шесть TCP-подключений к одному IP с паузой 1 секунда между попытками; требуется минимум четыре ответа. Даже такая короткая серия не отражает все будущие изменения сети. При USB-модеме проверьте загрузки на ПК. Остановка приложений доступна ниже после подтверждения и влияет на всё приложение.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Для сравнения скорости используйте два спидтеста в Инструменты → Замеры (от 1 до 15 МБ в зависимости от режима, плюс служебный трафик). При сворачивании текущий замер отменяется; разница доступна менее 10 минут после первого замера, если сеть и режим совпадают. Это не гарантирует непрерывность связи между замерами.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MobileLoadComparisonText(before: MobileLoadSample, after: MobileLoadSample, nowElapsedMs: Long,
                                    reliableNetwork: Boolean?) {
    val report = MobileLoadComparisonReportBuilder.build(before, after, nowElapsedMs, reliableNetwork)
    Text(report.headline, style = MaterialTheme.typography.bodySmall,
        color = if (report.explanation.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
    if (report.explanation.isNotEmpty()) {
        Text(report.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun loadSampleText(sample: LoadSample): String =
    "средняя ${sample.averageMs} мс · средняя разница ${sample.jitterMs} мс · ${sample.successes}/${sample.attempts} успешных"

private fun tcpDistributionText(sample: LoadSample): String? =
    if (sample.medianMs != null && sample.maximumMs != null)
        "Медиана: ${sample.medianMs} мс · максимум успешных: ${sample.maximumMs} мс" else null

private fun probeTrafficText(sample: LoadSample): String = sample.traffic?.let {
    "↓ ${formatRate(it.rxPerSecond)} · ↑ ${formatRate(it.txPerSecond)} за ${"%.1f".format(it.durationMs / 1000.0)} с"
} ?: "нет надёжных данных (счётчики или длительность серии)"

private fun outsideForegroundText(app: AppTraffic): String =
    "Условно фон: " + (app.outsideForegroundBytes?.let(::formatBytes) ?: "нет данных")

@Composable
private fun TrafficRow(app: AppTraffic, userProtected: Boolean, selected: Boolean, enabled: Boolean, onProtection: (Boolean) -> Unit, onSelect: (Boolean) -> Unit, onManualSettings: () -> Unit, onStop: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(app.label + if (app.systemProtected || userProtected) " 🛡" else "", style = MaterialTheme.typography.titleSmall)
            Text("Всего ${formatBytes(app.totalBytes)} · ↓ ${formatBytes(app.rxBytes)} · ↑ ${formatBytes(app.txBytes)}", style = MaterialTheme.typography.bodySmall, color = AccentCyan)
            Text(outsideForegroundText(app), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (app.packageNames.size > 1) Text("Общий UID: данные нельзя надёжно разделить между приложениями.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (app.systemProtected) {
                    Text("Системная защита", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    TextButton(onClick = { onProtection(!userProtected) }, enabled = enabled) { Text(if (userProtected) "Убрать защиту" else "Защитить") }
                    TextButton(onClick = onManualSettings, enabled = enabled && !userProtected) { Text("Фон") }
                    TextButton(onClick = onStop, enabled = enabled && !userProtected) { Text("Стоп") }
                }
            }
            if (!app.systemProtected && !userProtected && app.packageNames.size == 1) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = selected, onCheckedChange = onSelect, enabled = enabled)
                    Text("Выбрать для остановки", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun formatWindow(window: TrafficWindow): String {
    val formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.getDefault()).withZone(ZoneId.of(window.zoneId))
    return "${formatter.format(Instant.ofEpochMilli(window.startMs))} — ${formatter.format(Instant.ofEpochMilli(window.endMs))}"
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.2f ГБ".format(bytes / 1_000_000_000.0)
    bytes >= 1_000_000 -> "%.1f МБ".format(bytes / 1_000_000.0)
    bytes >= 1_000 -> "%.1f КБ".format(bytes / 1_000.0)
    else -> "$bytes Б"
}
private fun formatRate(bytesPerSecond: Double): String = when {
    bytesPerSecond >= 1_000_000 -> "%.2f МБ/с".format(bytesPerSecond / 1_000_000)
    bytesPerSecond >= 1_000 -> "%.1f КБ/с".format(bytesPerSecond / 1_000)
    else -> "%.0f Б/с".format(bytesPerSecond)
}

/** Hide both graph and peaks when the latest counter observation becomes stale. */
@Composable
internal fun MobileRateHistoryChart(history: List<MobileRate>, fresh: Boolean) {
    if (!fresh || MobileRateHistory.peaks(history) == null) return
    TrafficGraph(history.takeLast(MobileRateHistory.MAX_SAMPLES))
    MobileRateHistorySummary(history)
    Text("Приём — голубой · отдача — фиолетовый. Пики могут быть в разные интервалы; это не скорость приложения.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Text alternative for the graph: two independent maxima of interval averages. */
@Composable
internal fun MobileRateHistorySummary(history: List<MobileRate>) {
    MobileRateHistory.peaks(history)?.let { peaks ->
        Text("Интервалов: ${peaks.samples} · пики: ↓ ${formatRate(peaks.received)} · ↑ ${formatRate(peaks.sent)}",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TrafficGraph(history: List<MobileRate>) {
    Canvas(Modifier.fillMaxWidth().height(100.dp)) {
        if (history.size < 2) return@Canvas
        val maxValue = history.maxOf { maxOf(it.rxBytesPerSecond, it.txBytesPerSecond) }.coerceAtLeast(1.0)
        val step = size.width / (history.size - 1)
        listOf(AccentCyan to { r: MobileRate -> r.rxBytesPerSecond }, AccentViolet to { r: MobileRate -> r.txBytesPerSecond }).forEach { (color, value) ->
            val path = Path()
            history.forEachIndexed { i, sample ->
                val x = step * i
                val y = size.height - (value(sample) / maxValue).toFloat() * (size.height - 10f) - 5f
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(2.5f))
        }
        drawLine(Color.Gray.copy(alpha = 0.3f), Offset(0f, 5f), Offset(size.width, 5f), 1f)
    }
}
