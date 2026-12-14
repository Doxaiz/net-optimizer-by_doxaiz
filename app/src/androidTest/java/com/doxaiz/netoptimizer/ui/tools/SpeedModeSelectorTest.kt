package com.doxaiz.netoptimizer.ui.tools

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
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

    @Test fun shortcutReturnsToStartEvenWhenTestsWereAlreadySelected() {
        val requested = mutableStateOf(false)
        var selections = 0
        var consumed = 0
        lateinit var list: androidx.compose.foundation.lazy.LazyListState
        compose.setContent {
            list = rememberLazyListState()
            SpeedShortcutEffect(requested.value, "tests", list,
                selectTests = { selections++ },
                consumed = { consumed++; requested.value = false })
            LazyColumn(Modifier.height(150.dp).testTag("shortcut-list"), state = list) {
                items((0..29).toList()) { Text("Строка $it", modifier = Modifier.height(48.dp)) }
            }
        }
        compose.onNodeWithTag("shortcut-list").performScrollToIndex(20)
        compose.runOnIdle {
            assertEquals(20, list.firstVisibleItemIndex)
            requested.value = true
        }
        compose.runOnIdle {
            assertEquals(0, list.firstVisibleItemIndex)
            assertEquals(1, selections)
            assertEquals(1, consumed)
        }
    }

    @Test fun shortAdviceUsesMeasuredDirectionWithoutInventingResult() {
        val result = mutableStateOf(SpeedResult(null, null, SpeedStatus.COMPLETED))
        compose.setContent { SpeedQuickAdviceCard(result.value) }
        val text = "В тесте скачивание ниже 2 Мбит/с. Проверьте загрузки и повторите тест."
        compose.onNodeWithText(text).assertDoesNotExist()
        compose.runOnIdle { result.value = SpeedResult(1.0, null, SpeedStatus.COMPLETED) }
        compose.onNodeWithText(text).assertIsDisplayed()
        compose.runOnIdle { result.value = result.value.copy(status = SpeedStatus.NETWORK_CHANGED) }
        compose.onNodeWithText(text).assertDoesNotExist()
    }

    @Test fun selectingModeOnlyChangesSelection() {
        val selected = mutableStateOf(SpeedTestMode.ECONOMY)
        var changes = 0
        compose.setContent { SpeedModeSelector(selected.value, true) { changes++; selected.value = it } }
        compose.onNodeWithText("Экономный · до 3 МБ").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithText("Слабая сеть · до 1 МБ").performClick().assertIsSelected()
        compose.runOnIdle { assertEquals(SpeedTestMode.SLOW, selected.value); assertEquals(1, changes) }
        compose.onNodeWithText("Полный · до 15 МБ").performClick().assertIsSelected()
        compose.runOnIdle { assertEquals(SpeedTestMode.FULL, selected.value); assertEquals(2, changes) }
    }

    @Test fun fullModeIsReachableAtLargeFont() {
        val selected = mutableStateOf(SpeedTestMode.ECONOMY)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                SpeedModeSelector(selected.value, true) { selected.value = it }
            }
        }
        compose.onNodeWithText("Экономный · до 3 МБ").assertIsDisplayed()
        compose.onNodeWithText("Слабая сеть · до 1 МБ").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(SpeedTestMode.SLOW, selected.value) }
        compose.onNodeWithText("Полный · до 15 МБ").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(SpeedTestMode.FULL, selected.value) }
    }

    @Test fun modeCannotChangeDuringAnActiveTest() {
        compose.setContent { SpeedModeSelector(SpeedTestMode.ECONOMY, false) { error("should not be clickable") } }
        compose.onNodeWithText("Экономный · до 3 МБ").assertIsNotEnabled()
        compose.onNodeWithText("Полный · до 15 МБ").assertIsNotEnabled()
        compose.onNodeWithText("Слабая сеть · до 1 МБ").assertIsNotEnabled()
    }

    @Test fun comparisonsExplainDifferentModesInsteadOfDisplayingADifference() {
        val first = SpeedResult(10.0, 5.0, SpeedStatus.COMPLETED, networkHandle = 1, completedAtElapsedMs = 100, mode = SpeedTestMode.ECONOMY)
        val second = first.copy(downloadMbps = 12.0, completedAtElapsedMs = 200, mode = SpeedTestMode.FULL)
        compose.setContent { SpeedComparison(first, second, 200, onClear = {}) }
        compose.onNodeWithText("Режимы замеров различаются; разницу не показываем.").assertIsDisplayed()
    }
}
