package com.doxaiz.netoptimizer.ui.tools

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doxaiz.netoptimizer.core.cellular.SignalObservation
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SignalHistoryCardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun latestPollIsAvailableAsText() {
        compose.setContent { SignalHistoryCard(listOf(SignalObservation(1_000, -95, "4G")), 4_000) }
        compose.onNodeWithText("Последний опрос: 3 с назад · 4G · -95 дБм").assertIsDisplayed()
    }

    @Test fun missingOnlyPollStillShowsWhenPhoneWasChecked() {
        compose.setContent { SignalHistoryCard(listOf(SignalObservation(1_000, null, "4G")), 4_000) }
        compose.onNodeWithText("Нет свежих данных LTE или 5G.").assertIsDisplayed()
        compose.onNodeWithText("Последний опрос: 3 с назад · нет данных").assertIsDisplayed()
    }

    @Test fun emptyHistoryWaitsForFirstPoll() {
        compose.setContent { SignalHistoryCard(emptyList(), 4_000) }
        compose.onNodeWithText("Ожидаем первый опрос.").assertIsDisplayed()
    }

    @Test fun countsDistinguishReportedTechnologiesAndMissingPolls() {
        compose.setContent {
            SignalHistoryCard(listOf(SignalObservation(1_000, -95, "4G"), SignalObservation(2_000, -110, "5G"),
                SignalObservation(3_000, null, "5G")), 4_000)
        }
        compose.onNodeWithText("Опросов: 3 · 4G: 1 · 5G: 1 · без данных: 1").assertIsDisplayed()
    }

    @Test fun expiredHistoryDoesNotShowPollCounts() {
        compose.setContent { SignalHistoryCard(listOf(SignalObservation(1_000, -95, "4G")), 130_000) }
        compose.onNodeWithText("Опросов:", substring = true).assertDoesNotExist()
    }

    @Test fun signalSourceDoesNotImplyTheDataSimWasIdentified() {
        compose.setContent { SignalProvenanceNote() }
        compose.onNodeWithText("Одна из зарегистрированных сот. При нескольких SIM она может не относиться к мобильным данным.").assertIsDisplayed()
    }

    @Test fun unknownMeasurementAgeIsVisibleToTheUser() {
        compose.setContent { MeasurementAgeLabel(null, 0) }
        compose.onNodeWithText("Время проверки неизвестно. Условия сети могли измениться.").assertIsDisplayed()
    }

    @Test fun missingLatestPollDoesNotPresentOldValueAsCurrent() {
        compose.setContent {
            SignalHistoryCard(listOf(SignalObservation(1_000, -95, "4G"), SignalObservation(4_000, null, "5G")), 4_000)
        }
        compose.onNodeWithText("Последний опрос: 0 с назад · нет данных").assertIsDisplayed()
    }
    @Test fun changeIsReadableWithoutInterpretingTheChart() {
        compose.setContent {
            SignalHistoryCard(listOf(SignalObservation(1_000, -100, "4G"), SignalObservation(4_000, -96, "4G")), 4_000)
        }
        compose.onNodeWithText("Между опросами: +4 дБ").assertIsDisplayed()
    }

    @Test fun technologyChangesDoNotShowAChangeNumber() {
        compose.setContent {
            SignalHistoryCard(listOf(SignalObservation(1_000, -100, "4G"), SignalObservation(4_000, -96, "5G")), 4_000)
        }
        compose.onNodeWithText("Между опросами:", substring = true).assertDoesNotExist()
    }
}
