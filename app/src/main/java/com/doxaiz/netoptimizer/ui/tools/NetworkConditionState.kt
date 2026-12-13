package com.doxaiz.netoptimizer.ui.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.doxaiz.netoptimizer.core.net.NetworkConditionSnapshot
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Never reuse the last snapshot after leaving the screen or returning to the foreground. */
@Composable
internal fun rememberNetworkConditionState(enabled: Boolean, resumeGeneration: Int, refreshGeneration: Int = 0,
                                          read: suspend () -> NetworkConditionSnapshot?): MutableState<NetworkConditionSnapshot?> {
    val state = remember { mutableStateOf<NetworkConditionSnapshot?>(null) }
    LaunchedEffect(enabled, resumeGeneration, refreshGeneration) {
        state.value = null
        if (enabled) {
            val result = read()
            currentCoroutineContext().ensureActive()
            state.value = result
        }
    }
    return state
}
