package com.doxaiz.netoptimizer.ui.traffic

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrafficSummaryBusyTest {
    @get:Rule val compose = createComposeRule()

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

}
