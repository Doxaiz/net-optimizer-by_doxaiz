package com.doxaiz.netoptimizer.ui.traffic

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrafficHistorySearchTest {
    @get:Rule val compose = createComposeRule()

    @Test fun backgroundRestrictionAdviceDistinguishesTheDataSaverException() {
        compose.setContent { ManualBackgroundDataAdvice() }
        compose.onNodeWithText("В Android найдите «Фоновые данные», если доступны. «Неограниченный трафик» — исключение из экономии. Уведомления могут задержаться. «Остановить» завершает приложение.").assertIsDisplayed()
    }

    @Test fun clearSearchRemainsUsableAtDoubleFontScale() {
        val query = mutableStateOf("музыка")
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                Column { TrafficHistorySearch(query.value, 1) { query.value = it } }
            }
        }
        compose.onNodeWithText("Совпадений в истории: 1").assertIsDisplayed()
        compose.onNodeWithText("Очистить поиск").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("", query.value) }
    }

    @Test fun searchCanBeEnteredAndCleared() {
        val query = mutableStateOf("")
        compose.setContent {
            Column { TrafficHistorySearch(query.value, if (query.value.isBlank()) 3 else 1) { query.value = it } }
        }
        compose.onNodeWithText("Найти приложение").performTextInput("музыка")
        compose.onNodeWithText("Совпадений в истории: 1").assertIsDisplayed()
        compose.onNodeWithText("Очистить поиск").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("", query.value) }
        compose.onNodeWithText("Очистить поиск").assertDoesNotExist()
    }
}
