package com.doxaiz.netoptimizer.ui.tools

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doxaiz.netoptimizer.core.net.SpeedResult
import com.doxaiz.netoptimizer.core.net.SpeedStatus
import com.doxaiz.netoptimizer.core.net.SpeedTestMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SpeedModeSelectorTest {
    @get:Rule val compose = createComposeRule()

    @Test fun selectingModeOnlyChangesSelection() {
        val selected = mutableStateOf(SpeedTestMode.ECONOMY)
        var changes = 0
        compose.setContent { SpeedModeSelector(selected.value, true) { changes++; selected.value = it } }
        compose.onNodeWithText("Экономный · до 3 МБ").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithText("Полный · до 15 МБ").performClick().assertIsSelected()
        compose.runOnIdle { assertEquals(SpeedTestMode.FULL, selected.value); assertEquals(1, changes) }
    }

    @Test fun modeCannotChangeDuringAnActiveTest() {
        compose.setContent { SpeedModeSelector(SpeedTestMode.ECONOMY, false) { error("should not be clickable") } }
        compose.onNodeWithText("Экономный · до 3 МБ").assertIsNotEnabled()
        compose.onNodeWithText("Полный · до 15 МБ").assertIsNotEnabled()
    }

    @Test fun comparisonsExplainDifferentModesInsteadOfDisplayingADifference() {
        val first = SpeedResult(10.0, 5.0, SpeedStatus.COMPLETED, networkHandle = 1, completedAtElapsedMs = 100, mode = SpeedTestMode.ECONOMY)
        val second = first.copy(downloadMbps = 12.0, completedAtElapsedMs = 200, mode = SpeedTestMode.FULL)
        compose.setContent { SpeedComparison(first, second, 200, onClear = {}) }
        compose.onNodeWithText("Режимы замеров различаются; разницу не показываем.").assertIsDisplayed()
    }
}
