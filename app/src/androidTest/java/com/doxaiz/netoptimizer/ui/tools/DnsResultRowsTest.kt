package com.doxaiz.netoptimizer.ui.tools

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doxaiz.netoptimizer.core.dns.DnsServer
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DnsResultRowsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun equalMediansAreBothMarkedAndClearlyExplained() {
        val rows = listOf(
            DnsServer("Первый", "1.1.1.1", "", 10, 5),
            DnsServer("Второй", "8.8.8.8", "", 10, 3),
            DnsServer("Третий", "9.9.9.9", "", 11, 5)
        )
        compose.setContent { DnsResultRows(rows) }
        compose.onAllNodesWithText("★  ").assertCountEquals(2)
        compose.onNodeWithText("★ Одинаковая наименьшая медиана; DNS не менялся.").assertIsDisplayed()
        compose.onNodeWithText("3/5 ответов").assertIsDisplayed()
    }

    @Test fun incompleteAndInvalidSamplesDoNotShowFalseMedians() {
        val rows = listOf(DnsServer("Нет ответа", "1.1.1.1", "", 2, 2),
            DnsServer("Ошибка данных", "8.8.8.8", "", 1, 9))
        compose.setContent { DnsResultRows(rows) }
        compose.onAllNodesWithText("—").assertCountEquals(2)
        compose.onNodeWithText("2/5 ответов").assertIsDisplayed()
        compose.onNodeWithText("9/5 ответов").assertDoesNotExist()
        compose.onAllNodesWithText("★  ").assertCountEquals(0)
    }
}
