package com.doxaiz.netoptimizer.core.traffic

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Synthetic data only; this does not exercise Android's historical statistics service. */
@RunWith(AndroidJUnit4::class)
class TrafficRankingInstrumentedTest {
    @Test fun readsCurrentInputProtectionFromAndroidWithoutChangingRoles() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val id = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        val keyboard = ComponentName.unflattenFromString(id ?: "")?.packageName
        val protected = DeviceInputProtection.read(context)
        if (keyboard == null) {
            assertNull(protected) // Fail closed if Android supplies no usable keyboard identity.
        } else {
            assertTrue(protected != null && keyboard in protected)
            val manager = context.getSystemService(AccessibilityManager::class.java)!!
            val services = manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            for (service in services) {
                val name = service.resolveInfo?.serviceInfo?.packageName
                if (!name.isNullOrBlank()) assertTrue(name in protected!!)
            }
        }
    }

    @Test fun comparesSyntheticMobileWindowsOnlyWhenCompatible() {
        fun sample(start: Long, network: Long, rx: Long, tx: Long, step: Long): MobileLoadSample =
            MobileLoadWindow.result((0..5).map { i -> MobileCounters(network, start + i * 2_000L, rx + i * step, tx + i * step) })!!
        val before = sample(1_000, 42, 100, 200, 500)
        val after = sample(12_000, 42, 3_000, 3_000, 100)
        val delta = MobileLoadComparison.difference(before, after, 22_000, reliableNetwork = true)!!
        assertEquals(-200.0, delta.rxBytesPerSecond, 0.001)
        assertEquals(-200.0, delta.txBytesPerSecond, 0.001)
        assertNull(MobileLoadComparison.difference(before, sample(12_000, 77, 3_000, 3_000, 100), 22_000, reliableNetwork = true))
        assertNull(MobileLoadComparison.difference(before, after, 611_000, reliableNetwork = true))
    }

    @Test fun ranksHistoricalDirectionsAndKeepsSharedUidIntact() {
        val apps = listOf(
            AppTraffic(9, "Upload", listOf("org.example.one"), 1, 90, false),
            AppTraffic(3, "Shared", listOf("org.example.two", "org.example.three"), 100, 2, true),
            AppTraffic(2, "Download", listOf("org.example.four"), 100, 2, false)
        )
        assertEquals(listOf(9, 2, 3), TrafficRanking.sort(apps, TrafficSort.SENT).map { it.uid })
        val downloaded = TrafficRanking.sort(apps, TrafficSort.RECEIVED)
        assertEquals(listOf(2, 3, 9), downloaded.map { it.uid })
        assertTrue(downloaded[1].systemProtected)
        assertEquals(listOf("org.example.two", "org.example.three"), downloaded[1].packageNames)
    }
    @Test fun networkInterruptionDropsTheLiveRateBaseline() {
        val tracker = MobileRateContinuity()
        val old = tracker.token()
        assertNull(tracker.record(MobileCounters(1, 1_000, 100, 200), old))
        assertEquals(MobileRate(50.0, 50.0), tracker.record(MobileCounters(1, 3_000, 200, 300), old))
        tracker.networkChanged()
        tracker.networkChanged()
        assertNull(tracker.record(MobileCounters(1, 5_000, 300, 400), old))
        val current = tracker.token()
        assertNull(tracker.record(MobileCounters(1, 7_000, 400, 500), current))
        assertEquals(MobileRate(50.0, 50.0), tracker.record(MobileCounters(1, 9_000, 500, 600), current))
    }
    @Test fun mobileRateRegistrationRetriesBeforeUsingData() = runBlocking {
        var attempts = 0
        var missing = 0
        val registered = withTimeout(3_000) {
            MobileRateRegistration.await(retryMs = 10, register = {
                attempts++
                if (attempts < 3) null else "registered"
            }, onUnavailable = { missing++ })
        }
        assertEquals("registered", registered)
        assertEquals(3, attempts)
        assertEquals(2, missing)
    }
    @Test fun oldMobileRateIsNotPresentedAsFresh() {
        val idle = MobileRateObservation(MobileRate(0.0, 0.0), 10_000)
        assertTrue(MobileRateFreshness.isFresh(idle, 16_000))
        assertTrue(!MobileRateFreshness.isFresh(idle, 16_001))
        assertTrue(!MobileRateFreshness.isFresh(null, 10_000))
        assertNull(MobileCounterRead.read { throw SecurityException("simulated") })
    }
}
