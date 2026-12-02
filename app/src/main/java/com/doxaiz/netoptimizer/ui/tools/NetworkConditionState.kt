package com.doxaiz.netoptimizer.ui.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.doxaiz.netoptimizer.core.net.NetworkConditions

/** Never reuse the last snapshot after leaving the screen or returning to the foreground. */
@Composable
internal fun rememberNetworkConditionState(enabled: Boolean, resumeGeneration: Int, read: () -> NetworkConditions?): MutableState<NetworkConditions?> {
    val state = remember { mutableStateOf<NetworkConditions?>(null) }
    LaunchedEffect(enabled, resumeGeneration) {
        state.value = null
        if (enabled) state.value = read()
    }
    return state
}
