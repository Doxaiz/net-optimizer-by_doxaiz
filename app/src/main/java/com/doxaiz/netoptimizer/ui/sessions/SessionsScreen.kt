package com.doxaiz.netoptimizer.ui.sessions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.doxaiz.netoptimizer.DoxaizApp
import com.doxaiz.netoptimizer.core.data.SessionEntity
import com.doxaiz.netoptimizer.core.session.MetricLevel
import com.doxaiz.netoptimizer.core.session.SessionController
import com.doxaiz.netoptimizer.core.session.SessionExportWriter
import com.doxaiz.netoptimizer.core.session.SessionInsights
import com.doxaiz.netoptimizer.core.session.SessionLiveSummaries
import com.doxaiz.netoptimizer.core.session.sessionConnectionSummary
import com.doxaiz.netoptimizer.core.session.SessionProgress
import com.doxaiz.netoptimizer.core.session.SessionExportResult
import com.doxaiz.netoptimizer.core.session.SessionExports
import com.doxaiz.netoptimizer.core.session.SessionHistorySearch
import com.doxaiz.netoptimizer.core.session.SessionHistoryRange
import com.doxaiz.netoptimizer.core.session.SessionPhase
import com.doxaiz.netoptimizer.core.util.OnboardingPrefs
import com.doxaiz.netoptimizer.ui.home.WorkMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface HistoryResult {
    data object Loading : HistoryResult
    data object Error : HistoryResult
    data class Loaded(val sessions: List<SessionEntity>) : HistoryResult
}

@Composable
fun SessionsScreen(modifier: Modifier = Modifier, controller: SessionController, foregroundSinceMs: Long?, expert: Boolean) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val details = expert || expanded
    val context = LocalContext.current
    val repo = remember { (context.applicationContext as DoxaizApp).sessionRepository }
    var historyReload by remember { mutableIntStateOf(0) }
    val historyFlow = remember(repo, historyReload) {
        repo.observeAll().map<List<SessionEntity>, HistoryResult> { HistoryResult.Loaded(it) }
            .catch { emit(HistoryResult.Error) }
    }
    val history by historyFlow.collectAsState(initial = HistoryResult.Loading)
    val sessions = (history as? HistoryResult.Loaded)?.sessions.orEmpty()
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val state = controller.state
    var selected by remember { mutableStateOf<List<Long>>(emptyList()) }
    var historyQuery by rememberSaveable { mutableStateOf("") }
    var pinnedOnly by rememberSaveable { mutableStateOf(false) }
    val filteredSessions = remember(sessions, historyQuery, pinnedOnly) { SessionHistorySearch.filter(sessions, historyQuery, pinnedOnly) }
    val hiddenSelection = remember(sessions, filteredSessions, selected) {
        SessionHistorySearch.hiddenSelectionCount(sessions, filteredSessions, selected)
    }
    // Only reconcile against a successfully loaded snapshot, never against loading/error placeholders.
    LaunchedEffect(history) {
        val loaded = history as? HistoryResult.Loaded ?: return@LaunchedEffect
        selected = SessionHistorySearch.reconcileSelection(loaded.sessions, selected)
    }
    var detailId by remember { mutableStateOf<Long?>(null) }
    var deleteId by remember { mutableStateOf<Long?>(null) }
    var operationMessage by remember { mutableStateOf("") }
    var confirmDiscard by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf("") }
    var exporting by remember { mutableStateOf(false) }
    var exportJob by remember { mutableStateOf<Job?>(null) }
    var pickerPending by rememberSaveable { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        pickerPending = false
        if (uri == null) {
            exportMessage = "Сохранение файла отменено."
        } else {
            exporting = true
            exportMessage = ""
            val task = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    val appContext = context.applicationContext
                    val result = SessionExports.limiter.export {
                        val snapshot = repo.observeAll().first()
                        SessionExportWriter.write(snapshot) { appContext.contentResolver.openOutputStream(uri, "wt") }
                    }
                    exportMessage = when (result) {
                        is SessionExportResult.Saved -> "Сохранён CSV: записей ${result.count}. Проверьте файл в выбранной папке."
                        SessionExportResult.Busy -> "Предыдущее сохранение ещё завершается. Выбранный файл может быть пустым. Подождите или перезапустите приложение."
                        SessionExportResult.TimedOut -> "Сохранение не завершилось вовремя. Файл может быть неполным; проверьте его перед повтором."
                    }
                } catch (e: CancellationException) {
                    exportMessage = "Сохранение отменено. Файл может быть неполным; проверьте его."
                    throw e
                } catch (_: Exception) {
                    exportMessage = "Не удалось сохранить CSV. Выбранный файл может быть неполным; попробуйте ещё раз."
                } finally {
                    exporting = false
                    exportJob = null
                }
            }
            exportJob = task.takeUnless { it.isCompleted }
        }
    }
    val detail = sessions.firstOrNull { it.id == detailId }
    val deleteTarget = sessions.firstOrNull { it.id == deleteId }

    LazyColumn(modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("СЕССИИ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text("История соединения", style = MaterialTheme.typography.headlineMedium)
            Text("Измеряйте задержку и сравнивайте сохранённые сессии.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!expert) TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Скрыть дополнительные действия" else "Показать дополнительные действия") }
        }
        item {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(when (state.phase) {
                        SessionPhase.RESTORING -> "ВОССТАНОВЛЕНИЕ"
                        SessionPhase.RECOVERY_ERROR -> "ЧЕРНОВИК НЕДОСТУПЕН"
                        SessionPhase.IDLE -> "РУЧНАЯ СЕССИЯ"
                        SessionPhase.STARTING -> "ПОДГОТОВКА"
                        SessionPhase.RUNNING -> "ИДЁТ ЗАМЕР"
                        SessionPhase.PAUSED -> "НА ПАУЗЕ"
                        SessionPhase.SAVING -> "СОХРАНЕНИЕ"
                        SessionPhase.DELETING -> "УДАЛЕНИЕ"
                    }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text("%02d:%02d".format(state.seconds / 60, state.seconds % 60), style = MaterialTheme.typography.headlineMedium)
                    Text("TCP до Яндекса · успешных серий: ${state.progress.sampleCount}. При сворачивании или заряде ниже 20% — пауза.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (details) Text("Черновик записывается примерно каждые 5 секунд и при паузе. При сбое запись может потеряться; восстановленная сессия будет на паузе.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (state.message.isNotEmpty()) Text(state.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (state.phase == SessionPhase.RUNNING || state.phase == SessionPhase.PAUSED) {
                        SessionLiveProgress(state.progress)
                    }
                    when (state.phase) {
                        SessionPhase.IDLE, SessionPhase.PAUSED -> {
                            Button(onClick = {
                                val mode = OnboardingPrefs.loadMode(context)?.let { runCatching { WorkMode.valueOf(it).label }.getOrNull() } ?: "Обычный"
                                controller.startOrResume(mode)
                            }, modifier = Modifier.fillMaxWidth()) { Text(if (state.phase == SessionPhase.IDLE) "Начать сессию" else "Продолжить") }
                            if (state.phase == SessionPhase.PAUSED) {
                                OutlinedButton(onClick = { controller.stopAndSave(foregroundSinceMs) }, modifier = Modifier.fillMaxWidth()) { Text("Остановить и сохранить") }
                                TextButton(onClick = { confirmDiscard = true }, modifier = Modifier.fillMaxWidth()) { Text("Удалить черновик") }
                            }
                        }
                        SessionPhase.STARTING -> {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            TextButton(onClick = { controller.pause() }, modifier = Modifier.fillMaxWidth()) { Text("Отменить запуск") }
                        }
                        SessionPhase.RUNNING -> {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { controller.pause() }, modifier = Modifier.weight(1f)) { Text("Пауза") }
                                Button(onClick = { controller.stopAndSave(foregroundSinceMs) }, modifier = Modifier.weight(1f)) { Text("Сохранить") }
                            }
                        }
                        SessionPhase.RESTORING, SessionPhase.SAVING, SessionPhase.DELETING -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        SessionPhase.RECOVERY_ERROR -> {
                            OutlinedButton(onClick = controller::restoreDraft, modifier = Modifier.fillMaxWidth()) { Text("Повторить восстановление") }
                            TextButton(onClick = { confirmDiscard = true }, modifier = Modifier.fillMaxWidth()) { Text("Удалить черновик") }
                        }
                    }
                }
            }
        }
        if (selected.size == 2) item {
            val a = sessions.firstOrNull { it.id == selected[0] }
            val b = sessions.firstOrNull { it.id == selected[1] }
            if (a != null && b != null) ComparisonCard(a, b)
        }
        if (detail != null) item {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ДЕТАЛИ СЕССИИ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text("${detail.name} · ${sessionDate(detail.timestamp)}", style = MaterialTheme.typography.titleMedium)
                    SessionMetric("Средняя TCP-задержка", ms(detail.avgPingMs), SessionInsights.latencyLevel(detail.avgPingMs), "${SessionInsights.latencyExplanation(detail.avgPingMs)} Среднее серий, каждая серия имеет одинаковый вес; оценка условная.")
                    SessionMetric("Неудачные TCP-подключения", percent(detail.lossPercent), SessionInsights.failureLevel(detail.lossPercent), "Доля неудачных попыток подключения к сайту, не потери пакетов в игре.")
                    Text("Наибольшая средняя задержка серии: ${ms(detail.maxPingMs)} · Длительность: ${SessionInsights.formatDuration(detail.durationSec)}", style = MaterialTheme.typography.bodySmall)
                    val signal = if (detail.avgRsrp in -160..-30) "${detail.avgRsrp} дБм" else "нет данных"
                    Text("При сохранении: ${detail.operator} · сигнал $signal · диапазон ${detail.band}. Последний опрос, не средний сигнал; данные могут устареть и относиться к разным SIM.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("ГРАФИК TCP-ЗАДЕРЖКИ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    val graphValues = remember(detail.pingHistory) { SessionInsights.historyValues(detail.pingHistory) }
                    SessionHistoryRangeText(SessionInsights.historyRange(graphValues))
                    PingGraph(graphValues)
                    Text("До 120 успешных серий: точка — среднее подключений. Неудачные серии и паузы не показаны.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            scope.launch {
                                try { repo.setPinned(detail.id, !detail.pinned); operationMessage = "" }
                                catch (e: CancellationException) { throw e }
                                catch (_: Exception) { operationMessage = "Не удалось изменить закрепление. Попробуйте ещё раз." }
                            }
                        }, modifier = Modifier.weight(1f)) { Text(if (detail.pinned) "Открепить" else "Закрепить") }
                        OutlinedButton(onClick = { deleteId = detail.id }, modifier = Modifier.weight(1f)) { Text("Удалить") }
                    }
                }
            }
        }
        item {
            Text("ИСТОРИЯ · ВЫБЕРИТЕ ДВЕ ДЛЯ СРАВНЕНИЯ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (sessions.isNotEmpty()) SessionHistorySearchField(historyQuery, filteredSessions.size, hiddenSelection,
                pinnedOnly = pinnedOnly, onPinnedOnlyChange = { pinnedOnly = it }) { historyQuery = it }
            SessionSelectionControls(selected.size) { selected = emptyList() }
            SessionExportControls(details, exporting, sessions.isNotEmpty() && !pickerPending, onExport = {
                try { pickerPending = true; exportLauncher.launch("doxaiz-sessions.csv") }
                catch (_: Exception) { pickerPending = false; exportMessage = "Не удалось открыть выбор файла в Android." }
            }, onCancel = { exportJob?.cancel() })
            if (details) Text("CSV содержит всю историю, не черновик. Файл не зашифрован и не восстанавливается в приложение; при выборе облака он передаётся провайдеру. В таблицах открывайте как текст: защита от формул не универсальна. Не закрывайте экран до завершения.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (state.phase == SessionPhase.RUNNING) Text("При выборе файла активная сессия может перейти на паузу.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (exportMessage.isNotEmpty()) Text(exportMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (operationMessage.isNotEmpty()) Text(operationMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        when (history) {
            HistoryResult.Loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            HistoryResult.Error -> item {
                Column {
                    Text("Не удалось загрузить историю сессий.", color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { historyReload++ }) { Text("Повторить") }
                }
            }
            is HistoryResult.Loaded -> if (sessions.isEmpty()) item { Text("Сохранённых сессий пока нет.", style = MaterialTheme.typography.bodyMedium) }
        }
        if (sessions.isNotEmpty() && filteredSessions.isEmpty() && (historyQuery.isNotBlank() || pinnedOnly)) item {
            Text(if (pinnedOnly && historyQuery.isBlank()) "Закреплённых сессий пока нет." else "По запросу сессий не найдено.", style = MaterialTheme.typography.bodyMedium)
        }
        items(filteredSessions, key = { it.id }) { s ->
            val isSelected = s.id in selected
            SessionHistoryItem(s, isSelected) {
                detailId = s.id
                selected = SessionHistorySearch.toggleSelection(selected, s.id)
                scope.launch { listState.animateScrollToItem(2) }
            }
        }
    }
    if (confirmDiscard) {
        AlertDialog(onDismissRequest = { confirmDiscard = false }, title = { Text("Удалить черновик?") },
            text = { Text("Несохранённые данные этой сессии будут удалены. История сохранённых сессий не изменится.") },
            confirmButton = { TextButton(onClick = { controller.discardDraft(); confirmDiscard = false }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Отмена") } })
    }
    if (deleteTarget != null) {
        AlertDialog(onDismissRequest = { deleteId = null }, title = { Text("Удалить сессию?") },
            text = { Text("${deleteTarget.name} от ${sessionDate(deleteTarget.timestamp)} будет удалена без возможности восстановления.") },
            confirmButton = { TextButton(onClick = {
                val id = deleteTarget.id
                deleteId = null
                scope.launch {
                    try { repo.delete(id); selected = selected - id; if (detailId == id) detailId = null; operationMessage = "" }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { operationMessage = "Не удалось удалить сессию. Попробуйте ещё раз." }
                }
            }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { deleteId = null }) { Text("Отмена") } })
    }
}

/** Previous results remain historical and may predate a pause or network change. */
@Composable
internal fun SessionLiveProgress(progress: SessionProgress) {
    val summary = SessionLiveSummaries.from(progress)
    sessionConnectionSummary(progress)?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (summary == null) {
        Text("Пока нет успешных серий.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        Text(summary.latest, style = MaterialTheme.typography.bodyMedium)
        summary.change?.let {
            Text("$it Условия могли измениться.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Cancellation stops waiting; a document provider may still be finishing a blocked write. */
@Composable
internal fun SessionExportControls(details: Boolean, exporting: Boolean, canExport: Boolean, onExport: () -> Unit, onCancel: () -> Unit) {
    if (details) OutlinedButton(onClick = onExport, enabled = canExport && !exporting, modifier = Modifier.fillMaxWidth()) {
        Text(if (exporting) "Сохраняем CSV…" else "Экспортировать историю в CSV")
    }
    if (exporting) TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Отменить сохранение") }
}

/** Selection is exposed as a checkbox state as well as a change of card color. */
@Composable
internal fun SessionHistoryItem(session: SessionEntity, selected: Boolean, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().selectable(selected = selected, role = Role.Checkbox, onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(session.name + if (session.pinned) " · Закреплено" else "", style = MaterialTheme.typography.titleMedium)
            Text("${sessionDate(session.timestamp)} · ${SessionInsights.formatDuration(session.durationSec)} · ${session.operator}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("TCP-задержка: ${ms(session.avgPingMs)} · Неудачные подключения: ${percent(session.lossPercent)}", color = metricColor(SessionInsights.latencyLevel(session.avgPingMs)))
        }
    }
}

/** Text alternative for the same saved successful series drawn in the graph. */
@Composable
internal fun SessionHistoryRangeText(range: SessionHistoryRange?) {
    if (range != null) Text("Сохранено серий: ${range.count} · последняя: ${range.latestMs} мс · диапазон: ${range.minimumMs}–${range.maximumMs} мс",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Clearing applies to all selected records, including those hidden by search. */
@Composable
internal fun SessionSelectionControls(count: Int, onClear: () -> Unit) {
    if (count > 0) {
        Text("Для сравнения: $count из 2", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onClear) { Text("Снять выбор") }
    }
}

/** Search does not remove selections or limit the CSV export. */
@Composable
internal fun SessionHistorySearchField(
    query: String,
    count: Int,
    hiddenSelection: Int,
    pinnedOnly: Boolean = false,
    onPinnedOnlyChange: (Boolean) -> Unit = {},
    onQueryChange: (String) -> Unit
) {
    OutlinedTextField(value = query, onValueChange = onQueryChange, singleLine = true,
        label = { Text("Найти сессию") }, modifier = Modifier.fillMaxWidth())
    FilterChip(selected = pinnedOnly, onClick = { onPinnedOnlyChange(!pinnedOnly) },
        label = { Text("Только закреплённые") })
    if (query.isNotBlank() || pinnedOnly) {
        Text("Найдено: $count", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (hiddenSelection > 0) Text("Выбрано вне фильтра: $hiddenSelection", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (query.isNotBlank()) TextButton(onClick = { onQueryChange("") }) { Text("Очистить поиск") }
    }
}

@Composable
private fun ComparisonCard(a: SessionEntity, b: SessionEntity) {
    val delta = SessionInsights.latencyDifference(a.avgPingMs, b.avgPingMs)
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("СРАВНЕНИЕ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text("1 · ${sessionDate(a.timestamp)} · ${a.mode}: ${ms(a.avgPingMs)} · ${percent(a.lossPercent)} неудачных", style = MaterialTheme.typography.bodyMedium)
            Text("2 · ${sessionDate(b.timestamp)} · ${b.mode}: ${ms(b.avgPingMs)} · ${percent(b.lossPercent)} неудачных", style = MaterialTheme.typography.bodyMedium)
            val difference = when {
                delta == null -> "Недостаточно данных для разницы задержки."
                delta == 0L -> "Средняя задержка одинакова."
                delta < 0 -> "Во второй сессии средняя задержка ниже на ${-delta} мс."
                else -> "Во второй сессии средняя задержка выше на $delta мс."
            }
            Text(difference, style = MaterialTheme.typography.bodyMedium)
            Text("Это TCP до сайта, не пинг игры. Условия замеров могут отличаться; разница не доказывает улучшение.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SessionMetric(label: String, value: String, level: MetricLevel, explanation: String) {
    Column {
        Text("$label: $value", color = metricColor(level), style = MaterialTheme.typography.bodyMedium)
        Text(explanation, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun metricColor(level: MetricLevel): Color = when (level) {
    MetricLevel.GOOD -> MaterialTheme.colorScheme.primary
    MetricLevel.CAUTION -> MaterialTheme.colorScheme.tertiary
    MetricLevel.POOR -> MaterialTheme.colorScheme.error
    MetricLevel.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun ms(value: Int): String = if (value >= 0) "$value мс" else "нет данных"
private fun percent(value: Int): String = if (value in 0..100) "$value%" else "нет данных"
private fun sessionDate(timestamp: Long): String = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(timestamp))

@Composable
private fun PingGraph(history: List<Int>) {
    if (history.size < 2) { Text("Для графика нужно минимум две успешные серии."); return }
    val lineColor = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(100.dp)) {
        val min = (history.minOrNull() ?: 0).toDouble() - 5.0
        val max = (history.maxOrNull() ?: 0).toDouble() + 5.0
        val path = Path()
        history.forEachIndexed { i, value ->
            val x = size.width * i / (history.size - 1)
            val y = size.height - (((value.toDouble() - min) / (max - min)) * size.height).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, lineColor, style = Stroke(3f))
    }
}
