package com.doxaiz.netoptimizer.ui.home

import android.os.SystemClock
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.doxaiz.netoptimizer.core.net.PingResult

/** Copy only on explicit user action. Clipboard delivery can be denied by the system. */
@Composable
internal fun HomeCopyButton(result: PingResult, completedAtMs: Long?, onCopy: (String) -> Unit,
                            clock: () -> Long = SystemClock::elapsedRealtime) {
    if (homeCopyReport(result, completedAtMs, clock()) == null) return
    var message by remember(result, completedAtMs) { mutableStateOf<String?>(null) }
    TextButton(onClick = {
        val report = homeCopyReport(result, completedAtMs, clock())
        message = try {
            if (report == null) "Результат недоступен." else {
                onCopy(report)
                "Результат скопирован."
            }
        } catch (_: Exception) { "Не удалось скопировать результат." }
    }) { Text("Скопировать результат") }
    message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}
