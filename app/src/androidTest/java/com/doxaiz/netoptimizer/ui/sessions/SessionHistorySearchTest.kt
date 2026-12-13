package com.doxaiz.netoptimizer.ui.sessions

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doxaiz.netoptimizer.core.session.SessionHistoryRange
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SessionHistorySearchTest {
    @get:Rule val compose = createComposeRule()

    @Test fun searchWarnsAboutHiddenSelectionAndCanBeClearedAtLargeFont() {
        val query = mutableStateOf("")
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                Column { SessionHistorySearchField(query.value, 1, if (query.value.isEmpty()) 0 else 1) { query.value = it } }
            }
        }
        compose.onNodeWithText("Найти сессию").performTextInput("игра")
        compose.onNodeWithText("Найдено: 1").assertIsDisplayed()
        compose.onNodeWithText("Выбрано вне поиска: 1").assertIsDisplayed()
        compose.onNodeWithText("Очистить поиск").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("", query.value) }
        compose.onNodeWithText("Выбрано вне поиска: 1").assertDoesNotExist()
    }

    @Test fun historyRangeProvidesTextWithoutInventingUnknownValues() {
        val range = mutableStateOf<SessionHistoryRange?>(null)
        compose.setContent { SessionHistoryRangeText(range.value) }
        compose.onNodeWithText("Сохранено серий: 3 · последняя: 40 мс · диапазон: 10–40 мс").assertDoesNotExist()
        compose.runOnIdle { range.value = SessionHistoryRange(3, 40, 10, 40) }
        compose.onNodeWithText("Сохранено серий: 3 · последняя: 40 мс · диапазон: 10–40 мс").assertIsDisplayed()
    }
}
