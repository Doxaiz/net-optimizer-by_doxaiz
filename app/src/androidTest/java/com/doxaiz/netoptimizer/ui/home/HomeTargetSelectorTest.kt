package com.doxaiz.netoptimizer.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeTargetSelectorTest {
    @get:Rule val compose = createComposeRule()

    @Test fun choiceUpdatesAndIsDisabledDuringCheck() {
        var target by mutableStateOf(HomeCheckTarget.YANDEX)
        var enabled by mutableStateOf(true)
        compose.setContent { HomeTargetSelector(target, enabled) { target = it } }
        compose.onNodeWithText("Сайт для проверки: Яндекс ▾").performClick()
        compose.onNodeWithText("Telegram").performClick()
        compose.onNodeWithText("Сайт для проверки: Telegram ▾").assertIsDisplayed()
        compose.onNodeWithText("TCP до сайта, не до сервера игры.").assertIsDisplayed()
        compose.runOnIdle { enabled = false }
        compose.onNodeWithText("Сайт для проверки: Telegram ▾").assertIsNotEnabled()
    }
}
