package com.doxaiz.netoptimizer.ui.tools

import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doxaiz.netoptimizer.core.net.LoadedLatency
import com.doxaiz.netoptimizer.core.net.SpeedResult
import com.doxaiz.netoptimizer.core.net.SpeedStatus
import com.doxaiz.netoptimizer.core.net.NetworkConditions
import com.doxaiz.netoptimizer.core.net.NetworkConditionSnapshot
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Synthetic states only: no emulator can be forced into a captive portal reliably, so the
 * rendered wording is checked with fixed capability sets instead of live network state.
 */
@RunWith(AndroidJUnit4::class)
class NetworkConditionsCardTest {
    @get:Rule val compose = createComposeRule()

    private val usable = NetworkConditions(
        validated = true, captivePortal = false, notCongested = true, notSuspended = true,
        notRoaming = true, temporarilyUnmetered = false, metered = true,
        downstreamKbps = 12_000, upstreamKbps = 3_000
    )

    @Test fun usableNetworkShowsNoRestrictionsClaim() {
        var refreshed = false
        compose.setContent { NetworkConditionsCardForTest(usable, onRefresh = { refreshed = true }) }
        compose.onNodeWithText("Android не сообщает об ограничениях сети.").assertIsDisplayed()
        compose.onNodeWithText("Без отметок").assertIsDisplayed()
        compose.onNodeWithText("Обновить условия сети").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue("refresh button must trigger a re-read", refreshed) }
    }

    @Test fun congestionIsCautionRatherThanUnusable() {
        compose.setContent { NetworkConditionsCardForTest(usable.copy(notCongested = false), onRefresh = {}) }
        compose.onNodeWithText("Осторожно").assertIsDisplayed()
        compose.onNodeWithText("Есть особенности сети. Проверьте детали.").assertIsDisplayed()
        compose.onNodeWithText("Проверить").assertDoesNotExist()
    }

    @Test fun captivePortalIsRenderedAsUnusableWithReason() {
        compose.setContent { NetworkConditionsCardForTest(usable.copy(validated = false, captivePortal = true), onRefresh = {}) }
        compose.onNodeWithText("Проверьте подключение перед замером.").assertIsDisplayed()
        compose.onNodeWithText("• Android обнаружил страницу входа в сеть. До входа часть запросов может не работать.").assertIsDisplayed()
        compose.onNodeWithText("• Android не подтвердил доступ в интернет. Возможны сбой проверки или вход в сеть.").assertIsDisplayed()
    }

    @Test fun conditionsAreRereadWhenScreenReturns() {
        val visible = mutableStateOf(true)
        val generation = mutableStateOf(0)
        var current: NetworkConditionSnapshot? = NetworkConditionSnapshot(42, usable, 1_000)
        var reads = 0
        compose.setContent {
            val state = rememberNetworkConditionState(visible.value, generation.value) { reads++; current }
            Text(if (state.value == null) "Условия недоступны" else "Условия получены")
        }
        compose.onNodeWithText("Условия получены").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, reads); visible.value = false; current = null }
        compose.onNodeWithText("Условия недоступны").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, reads); visible.value = true }
        compose.onNodeWithText("Условия недоступны").assertIsDisplayed()
        compose.runOnIdle { assertEquals(2, reads); current = NetworkConditionSnapshot(42, usable, 2_000); generation.value++ }
        compose.onNodeWithText("Условия получены").assertIsDisplayed()
        compose.runOnIdle { assertEquals(3, reads) }
    }

    @Test fun unavailableConditionsAreNotClaimedToProveNoNetwork() {
        compose.setContent { NetworkConditionsCardForTest(null, onRefresh = {}) }
        compose.onNodeWithText("Нет данных").assertIsDisplayed()
        compose.onNodeWithText("Условия мобильной сети недоступны: активная сеть может отсутствовать или Android не предоставил её данные.").assertIsDisplayed()
    }

    @Test fun missingBandwidthIsShownAsUnknown() {
        compose.setContent { NetworkConditionsCardForTest(usable.copy(downstreamKbps = 0, upstreamKbps = 0), onRefresh = {}) }
        compose.onNodeWithText("• Оценка полосы Android недоступна. Это не нулевая скорость.").assertIsDisplayed()
    }

    @Test fun failedTransferDoesNotShowLoadedLatency() {
        val latency = LoadedLatency(20, 140, 4, 4)
        compose.setContent {
            SpeedLatencyDetails(SpeedResult(null, 5.0, SpeedStatus.COMPLETED, latency, latency))
        }
        compose.onNodeWithText("ЗАДЕРЖКА ПРИ СКАЧИВАНИИ").assertDoesNotExist()
        compose.onNodeWithText("ЗАДЕРЖКА ПРИ ОТДАЧЕ").assertIsDisplayed()
        compose.onNodeWithText("20 → 140 мс · +120 мс").assertIsDisplayed()
    }

    @Test fun interruptedSpeedTestDoesNotShowLoadedLatency() {
        val latency = LoadedLatency(20, 140, 4, 4)
        compose.setContent {
            SpeedLatencyDetails(SpeedResult(10.0, 5.0, SpeedStatus.NETWORK_CHANGED, latency, latency))
        }
        compose.onNodeWithText("ЗАДЕРЖКА ПРИ СКАЧИВАНИИ").assertDoesNotExist()
        compose.onNodeWithText("ЗАДЕРЖКА ПРИ ОТДАЧЕ").assertDoesNotExist()
    }

    @Test fun staleSnapshotHidesOldVerdictAndCanBeRefreshed() {
        val now = mutableStateOf(1_000L)
        val snapshot = mutableStateOf<NetworkConditionSnapshot?>(NetworkConditionSnapshot(42, usable, 1_000))
        var refreshed = false
        compose.setContent {
            NetworkConditionsSnapshotCard(snapshot.value, true, now.value) {
                refreshed = true
                snapshot.value = NetworkConditionSnapshot(42, usable, now.value)
            }
        }
        compose.onNodeWithText("Android не сообщает об ограничениях сети.").assertIsDisplayed()
        compose.runOnIdle { now.value = 11_001L }
        compose.onNodeWithText("Android не сообщает об ограничениях сети.").assertDoesNotExist()
        compose.onNodeWithText("Условия сети устарели. Обновите данные.").assertIsDisplayed()
        compose.onNodeWithText("Обновить условия сети").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(refreshed) }
        compose.onNodeWithText("Android не сообщает об ограничениях сети.").assertIsDisplayed()
        compose.onNodeWithText("Условия сети устарели. Обновите данные.").assertDoesNotExist()
    }

    @Test fun cancelledSlowRefreshCannotOverwriteTheNewerSnapshot() {
        val refresh = mutableStateOf(0)
        val release = CompletableDeferred<Unit>()
        var reads = 0
        compose.setContent {
            val state = rememberNetworkConditionState(true, 0, refresh.value) {
                reads++
                if (reads == 1) {
                    withContext(NonCancellable) { release.await() }
                    NetworkConditionSnapshot(1, usable, 1_000)
                } else NetworkConditionSnapshot(2, usable, 2_000)
            }
            Text("Сеть: ${state.value?.networkHandle ?: 0}")
        }
        compose.onNodeWithText("Сеть: 0").assertIsDisplayed()
        compose.runOnIdle { refresh.value++ }
        compose.onNodeWithText("Сеть: 2").assertIsDisplayed()
        compose.runOnIdle { release.complete(Unit) }
        compose.waitForIdle()
        compose.onNodeWithText("Сеть: 2").assertIsDisplayed()
        compose.onNodeWithText("Сеть: 1").assertDoesNotExist()
    }

}
