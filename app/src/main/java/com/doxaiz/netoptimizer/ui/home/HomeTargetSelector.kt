package com.doxaiz.netoptimizer.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

@Composable
internal fun HomeTargetSelector(target: HomeCheckTarget, enabled: Boolean, onSelect: (HomeCheckTarget) -> Unit) {
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(enabled) { if (!enabled) open = false }
    Column {
        Box {
            OutlinedButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text("Сайт для проверки: ${target.label} ▾")
            }
            DropdownMenu(expanded = open && enabled, onDismissRequest = { open = false }) {
                HomeCheckTarget.entries.forEach { option ->
                    DropdownMenuItem(text = { Text(option.label + if (option == target) " ✓" else "") }, onClick = {
                        open = false
                        if (option != target) onSelect(option)
                    })
                }
            }
        }
        Text("TCP до сайта, не до сервера игры.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
