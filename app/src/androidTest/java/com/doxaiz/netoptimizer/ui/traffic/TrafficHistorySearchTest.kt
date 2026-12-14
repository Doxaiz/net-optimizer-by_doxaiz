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
import com.doxaiz.netoptimizer.core.traffic.MobileRate
import com.doxaiz.netoptimizer.core.traffic.VisibleTrafficTotals
import com.doxaiz.netoptimizer.core.net.NetworkConditions
import com.doxaiz.netoptimizer.core.net.NetworkConditionSnapshot
import com.doxaiz.netoptimizer.core.traffic.MobileRateObservation
import com.doxaiz.netoptimizer.core.traffic.MobileRateFreshness
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrafficHistorySearchTest {
    @get:Rule val compose = createComposeRule()

    @Test fun backgroundRestrictionAdviceDistinguishesTheDataSaverException() {
        compose.setContent { ManualBackgroundDataAdvice() }
        compose.onNodeWithText("Отключение «Фоновых данных» ограничивает фон. «Неограниченный трафик» — исключение из экономии. Уведомления могут задержаться. «Остановить» завершает приложение.").assertIsDisplayed()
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
    @Test fun visibleHistoryTotalsAndUnavailableTotalsStayDistinct() {
        val totals = mutableStateOf<VisibleTrafficTotals?>(VisibleTrafficTotals(2, 15, 9))
        compose.setContent { TrafficVisibleSummary(totals.value) }
        compose.onNodeWithText("Видимых записей: 2 · ↓ 15 Б · ↑ 9 Б").assertIsDisplayed()
        compose.runOnIdle { totals.value = null }
        compose.onNodeWithText("Сумма видимых записей недоступна.").assertIsDisplayed()
        compose.onNodeWithText("Видимых записей: 2 · ↓ 15 Б · ↑ 9 Б").assertDoesNotExist()
    }

    @Test fun staleMobileRateDoesNotLookLikeZeroTraffic() {
        val now = mutableStateOf(10_000L)
        val observation = MobileRateObservation(MobileRate(0.0, 0.0), 10_000)
        compose.setContent {
            val fresh = MobileRateFreshness.isFresh(observation, now.value)
            Column { MobileRateValue(if (fresh) observation.rate else null, stale = !fresh) }
        }
        compose.onNodeWithText("↓ 0 Б/с  ·  ↑ 0 Б/с").assertIsDisplayed()
        compose.runOnIdle { now.value = 16_001L }
        compose.onNodeWithText("↓ 0 Б/с  ·  ↑ 0 Б/с").assertDoesNotExist()
        compose.onNodeWithText("Нет данных").assertIsDisplayed()
        compose.onNodeWithText("Последний опрос устарел. Ждём обновления.").assertIsDisplayed()
    }
    @Test fun mobileLoadGuidanceKeepsEssentialCaveatsAtDoubleFontSize() {
        val details = mutableStateOf(false)
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                Column { MobileLoadGuidance(details.value) }
            }
        }
        compose.onNodeWithText("Пики — средние за интервалы, которые могут различаться, не мгновенная скорость. Это общий мобильный трафик, не скорость тарифа или отдельного приложения.").assertIsDisplayed()
        compose.onNodeWithText("Раздача может учитываться по-разному. Причина изменений неизвестна; при всплеске приостановите ненужные загрузки и повторите замер.").assertDoesNotExist()
        compose.runOnIdle { details.value = true }
        compose.onNodeWithText("Раздача может учитываться по-разному. Причина изменений неизвестна; при всплеске приостановите ненужные загрузки и повторите замер.").assertIsDisplayed()
    }
    @Test fun staleNetworkConditionsNoLongerLookCurrent() {
        val now = mutableStateOf(12_000L)
        val foreground = mutableStateOf(true)
        val conditions = NetworkConditions(true, false, true, true, true, false, true, 12_000, 3_000)
        val snapshot = NetworkConditionSnapshot(42, conditions, 12_000)
        compose.setContent { Column { TrafficNetworkConditions(snapshot, foreground.value, now.value, details = false) } }
        compose.onNodeWithText("Android не сообщает об ограничениях сети.").assertIsDisplayed()
        compose.runOnIdle { now.value = 22_001L }
        compose.onNodeWithText("Android не сообщает об ограничениях сети.").assertDoesNotExist()
        compose.onNodeWithText("Условия сети устарели. Ожидаем обновление.").assertIsDisplayed()
        compose.runOnIdle { foreground.value = false }
        compose.onNodeWithText("Условия сети устарели. Ожидаем обновление.").assertDoesNotExist()
    }
}
