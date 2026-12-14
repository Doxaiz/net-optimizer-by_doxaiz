package com.doxaiz.netoptimizer.ui.sessions

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doxaiz.netoptimizer.core.data.SessionEntity
import com.doxaiz.netoptimizer.core.session.SessionHistoryRange
import com.doxaiz.netoptimizer.core.session.SessionProgress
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
        compose.onNodeWithText("Выбрано вне фильтра: 1").assertIsDisplayed()
        compose.onNodeWithText("Очистить поиск").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("", query.value) }
        compose.onNodeWithText("Выбрано вне фильтра: 1").assertDoesNotExist()
    }

    @Test fun pinnedFilterKeepsHiddenSelectionVisibleAndCanBeCleared() {
        val pinned = mutableStateOf(false)
        compose.setContent {
            Column { SessionHistorySearchField("", if (pinned.value) 1 else 2, if (pinned.value) 1 else 0,
                pinnedOnly = pinned.value, onPinnedOnlyChange = { pinned.value = it }) {} }
        }
        compose.onNodeWithText("Только закреплённые").assertIsNotSelected().performClick()
        compose.onNodeWithText("Только закреплённые").assertIsSelected()
        compose.onNodeWithText("Выбрано вне фильтра: 1").assertIsDisplayed()
        compose.onNodeWithText("Найдено: 1").assertIsDisplayed()
        compose.onNodeWithText("Только закреплённые").performClick().assertIsNotSelected()
        compose.onNodeWithText("Выбрано вне фильтра: 1").assertDoesNotExist()
    }

    @Test fun liveProgressSeparatesPreviousSuccessfulSeriesFromMissingData() {
        val progress = mutableStateOf(SessionProgress())
        compose.setContent { Column { SessionLiveProgress(progress.value) } }
        compose.onNodeWithText("Пока нет успешных серий.").assertIsDisplayed()
        compose.runOnIdle { progress.value = progress.value.addCompleted(-1, 6, 0) }
        compose.onNodeWithText("Успешных TCP-подключений за сессию: 0 из 6. Это не потеря пакетов.").assertIsDisplayed()
        compose.onNodeWithText("Пока нет успешных серий.").assertIsDisplayed()
        compose.runOnIdle { progress.value = progress.value.addCompleted(40, 6, 6).addCompleted(60, 6, 4) }
        compose.onNodeWithText("Успешных TCP-подключений за сессию: 10 из 18. Это не потеря пакетов.").assertIsDisplayed()
        compose.onNodeWithText("Последняя успешная серия: 60 мс. Это не текущий пинг игры.").assertIsDisplayed()
        compose.onNodeWithText("Последняя успешная серия выше предыдущей на 20 мс. Условия могли измениться.").assertIsDisplayed()
        compose.runOnIdle { progress.value = progress.value.addCompleted(-1, 6, 0) }
        compose.onNodeWithText("Последняя успешная серия: 60 мс. Это не текущий пинг игры.").assertIsDisplayed()
    }

    @Test fun historyRangeProvidesTextWithoutInventingUnknownValues() {
        val range = mutableStateOf<SessionHistoryRange?>(null)
        compose.setContent { SessionHistoryRangeText(range.value) }
        compose.onNodeWithText("Сохранено серий: 3 · последняя: 40 мс · диапазон: 10–40 мс").assertDoesNotExist()
        compose.runOnIdle { range.value = SessionHistoryRange(3, 40, 10, 40) }
        compose.onNodeWithText("Сохранено серий: 3 · последняя: 40 мс · диапазон: 10–40 мс").assertIsDisplayed()
    }
    @Test fun clearSelectionWorksIndependentlyOfSearch() {
        val count = mutableStateOf(2)
        compose.setContent { SessionSelectionControls(count.value) { count.value = 0 } }
        compose.onNodeWithText("Для сравнения: 2 из 2").assertIsDisplayed()
        compose.onNodeWithText("Снять выбор").performClick()
        compose.onNodeWithText("Снять выбор").assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, count.value) }
    }

    @Test fun selectionStateIsAvailableWithoutRelyingOnColor() {
        val selected = mutableStateOf(false)
        val session = SessionEntity(1, "Вечер", 1, "Игра", 10, 30, 40, 0, -1.0, 0, 0, "", "", "Оператор", "", false)
        compose.setContent { SessionHistoryItem(session, selected.value) { selected.value = !selected.value } }
        compose.onNodeWithText("Вечер").assertIsNotSelected().performClick()
        compose.onNodeWithText("Вечер").assertIsSelected().performClick()
        compose.onNodeWithText("Вечер").assertIsNotSelected()
    }

    @Test fun exportCanBeCancelledEvenAfterDetailsAreHidden() {
        val exporting = mutableStateOf(true)
        compose.setContent { SessionExportControls(details = false, exporting = exporting.value, canExport = true,
            onExport = { error("Export unavailable") }, onCancel = { exporting.value = false }) }
        compose.onNodeWithText("Отменить сохранение").assertIsDisplayed().performClick()
        compose.onNodeWithText("Отменить сохранение").assertDoesNotExist()
    }

}
