package com.doxaiz.netoptimizer.ui.tools

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

/** Opening the shortcut should reveal the start even when this tab was already selected. */
@Composable
internal fun SpeedShortcutEffect(
    requested: Boolean,
    sectionKey: Any,
    listState: LazyListState,
    selectTests: () -> Unit,
    consumed: () -> Unit
) {
    LaunchedEffect(requested, sectionKey, listState) {
        if (requested) {
            selectTests()
            consumed()
        }
        // A section or request change can restart this effect; every restart resets
        // the list, so there are no competing scroll coroutines cancelling each other.
        listState.scrollToItem(0)
    }
}
