package com.doxaiz.netoptimizer.ui.tools

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doxaiz.netoptimizer.core.net.KeepAliveStatus
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeepAliveControlTest {
    @get:Rule val compose = createComposeRule()

    @Test fun labelledSwitchCanBeEnabledAtLargeFont() {
        var requested: Boolean? = null
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                KeepAliveControl(KeepAliveStatus.STOPPED) { requested = it }
            }
        }
        compose.onNodeWithContentDescription("Поддержание соединения, эксперимент").assertIsDisplayed().assertIsOff().performClick()
        compose.runOnIdle { assertEquals(true, requested) }
        compose.onNodeWithText("Поддержание соединения · эксперимент").assertIsDisplayed()
        compose.onNodeWithText("Выключен").assertIsDisplayed()
    }

    @Test fun busyIsOnButNotReportedAsSent() {
        compose.setContent { KeepAliveControl(KeepAliveStatus.BUSY) {} }
        compose.onNodeWithContentDescription("Поддержание соединения, эксперимент").assertIsOn()
        compose.onNodeWithText("Предыдущие запросы ещё завершаются; будет повторная попытка").assertIsDisplayed()
        compose.onNodeWithText("Пакет отправлен системой; доставка не проверяется").assertDoesNotExist()
    }
}
