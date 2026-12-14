package com.doxaiz.netoptimizer.ui.traffic

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doxaiz.netoptimizer.core.traffic.MobileRate
import com.doxaiz.netoptimizer.core.traffic.DataSaverStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrafficSummaryBusyTest {
    @get:Rule val compose = createComposeRule()

    @Test fun appSpecificDataSaverStatusSupportsRetryWithoutClaimingGlobalState() {
        val loading = mutableStateOf(true)
        val status = mutableStateOf(DataSaverStatus.UNKNOWN)
        var attempts = 0
        compose.setContent { DataSaverAppStatus(status.value, loading.value) { attempts++ } }
        compose.onNodeWithText("Фоновый трафик этого приложения: проверяем…").assertIsDisplayed()
        compose.onNodeWithText("Повторить проверку").assertDoesNotExist()
        compose.runOnIdle { loading.value = false }
        compose.onNodeWithText("Фоновый трафик этого приложения: неизвестно").assertIsDisplayed()
        compose.onNodeWithText("Повторить проверку").performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(1, attempts); status.value = DataSaverStatus.ON_APP_EXEMPT }
        compose.onNodeWithText("Фоновый трафик этого приложения: в исключениях").assertIsDisplayed()
        compose.onNodeWithText("Повторить проверку").assertDoesNotExist()
    }

    @Test fun unfinishedQueriesAreNotPresentedAsEmptyHistory() {
        compose.setContent { TrafficSummaryBusyMessage() }
        compose.onNodeWithText("Предыдущие запросы статистики ещё завершаются. Подождите или перезапустите приложение.").assertIsDisplayed()
        compose.onNodeWithText("За этот период данных пока нет или Android их ещё не обновил.").assertDoesNotExist()
    }
    @Test fun busyAppListIsNotDescribedAsEmpty() {
        compose.setContent { ManualAppsBusyMessage() }
        compose.onNodeWithText("Предыдущие запросы списка ещё завершаются. Закройте и попробуйте позже или перезапустите приложение.").assertIsDisplayed()
        compose.onNodeWithText("Подходящих приложений нет.").assertDoesNotExist()
    }

    @Test fun graphHasTextualPeaksAndHidesInvalidSamples() {
        compose.setContent { MobileRateHistorySummary(listOf(MobileRate(0.0, 2.0), MobileRate(1.0, 0.0))) }
        compose.onNodeWithText("Интервалов: 2 · пики: ↓ 1 Б/с · ↑ 2 Б/с").assertIsDisplayed()
    }
    @Test fun graphDoesNotInventPeaksForInvalidIntervals() {
        compose.setContent { MobileRateHistorySummary(listOf(MobileRate(0.0, 2.0), MobileRate(Double.NaN, 0.0))) }
        compose.onNodeWithText("Интервалов: 2 · пики: ↓ 0 Б/с · ↑ 2 Б/с").assertDoesNotExist()
    }

    @Test fun staleGraphAndItsPeaksDisappear() {
        val fresh = mutableStateOf(true)
        compose.setContent { MobileRateHistoryChart(listOf(MobileRate(0.0, 2.0), MobileRate(1.0, 0.0)), fresh.value) }
        val label = "Интервалов: 2 · пики: ↓ 1 Б/с · ↑ 2 Б/с"
        compose.onNodeWithText(label).assertIsDisplayed()
        compose.runOnIdle { fresh.value = false }
        compose.onNodeWithText(label).assertDoesNotExist()
    }

}
