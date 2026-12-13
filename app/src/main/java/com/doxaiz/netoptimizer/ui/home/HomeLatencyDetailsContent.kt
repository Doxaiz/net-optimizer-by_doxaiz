package com.doxaiz.netoptimizer.ui.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.doxaiz.netoptimizer.core.net.PingResult

@Composable
internal fun HomeLatencyDetailsContent(result: PingResult, expanded: Boolean) {
    val info = homeLatencyDetails(result) ?: return
    info.partialNotice?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    if (expanded) {
        info.distribution?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        info.spread?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
