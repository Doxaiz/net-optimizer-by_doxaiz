package com.doxaiz.netoptimizer.core.net

import org.junit.Assert.*
import org.junit.Test

class NetworkConditionTest {
    private val good = NetworkConditions(
        validated = true, captivePortal = false, notCongested = true, notSuspended = true,
        notRoaming = true, temporarilyUnmetered = false, metered = true,
        downstreamKbps = 12_000, upstreamKbps = 3_000
    )

    @Test fun freshnessRejectsExpiredMissingAndFutureObservations() {
        val snapshot = NetworkConditionSnapshot(42L, good, 12_000)
        assertTrue(snapshot.isFresh(12_000))
        assertTrue(snapshot.isFresh(22_000))
        assertFalse(snapshot.isFresh(22_001))
        assertFalse(snapshot.isFresh(11_999))
        assertFalse(snapshot.copy(observedAtElapsedMs = -1).isFresh(0))
        val missing: NetworkConditionSnapshot? = null
        assertFalse(missing.isFresh(12_000))
    }

    @Test fun conditionsOnlyApplyToTheirOwnNetworkAndRecentPostSampleSnapshots() {
        val snapshot = NetworkConditionSnapshot(42L, good, observedAtElapsedMs = 12_000)
        assertEquals(true, snapshot.reliableFor(42L, 11_000, 12_000))
        assertEquals(true, snapshot.reliableFor(42L, 12_000, 22_000))
        assertNull(snapshot.reliableFor(43L, 11_000, 12_000))
        assertNull(snapshot.reliableFor(42L, 12_001, 13_000)) // snapshot predates sample
        assertNull(snapshot.reliableFor(42L, 11_000, 22_001)) // expired
        assertNull(snapshot.reliableFor(42L, 11_000, 11_999)) // future timestamp
        assertNull(snapshot.reliableFor(42L, -1, 12_000))
        val unknown: NetworkConditionSnapshot? = null
        assertNull(unknown.reliableFor(42L, 11_000, 12_000))
        assertEquals(false, snapshot.copy(conditions = good.copy(validated = false)).reliableFor(42L, 11_000, 12_000))
        assertEquals(true, snapshot.copy(conditions = good.copy(notCongested = false)).reliableFor(42L, 11_000, 12_000))
    }

    @Test fun documentedCapabilitiesDecideTheLevel() {
        val verdict = NetworkConditionPolicy.verdict(good)
        assertEquals(NetworkConditionLevel.GOOD, verdict.level)
        assertTrue(verdict.headline.contains("не сообщает"))

        assertEquals(NetworkConditionLevel.UNUSABLE, NetworkConditionPolicy.verdict(good.copy(validated = false)).level)
        assertEquals(NetworkConditionLevel.UNUSABLE, NetworkConditionPolicy.verdict(good.copy(captivePortal = true)).level)
        assertEquals(NetworkConditionLevel.UNUSABLE, NetworkConditionPolicy.verdict(good.copy(notSuspended = false)).level)
        assertEquals(NetworkConditionLevel.CAUTION, NetworkConditionPolicy.verdict(good.copy(notCongested = false)).level)
        assertEquals(NetworkConditionLevel.CAUTION, NetworkConditionPolicy.verdict(good.copy(notRoaming = false)).level)
        assertEquals(NetworkConditionLevel.CAUTION,
            NetworkConditionPolicy.verdict(good.copy(temporarilyUnmetered = true, metered = true)).level)
    }

    @Test fun roamingAloneDoesNotClaimAnUnstableConnection() {
        val verdict = NetworkConditionPolicy.verdict(good.copy(notRoaming = false))
        assertEquals(NetworkConditionLevel.CAUTION, verdict.level)
        assertEquals("Есть особенности сети. Проверьте детали.", verdict.headline)
        assertTrue(verdict.details.any { it.contains("Роуминг") })
    }

    @Test fun captivePortalIsUnusableEvenWhenValidatedFlagArrivesLate() {
        val verdict = NetworkConditionPolicy.verdict(good.copy(captivePortal = true, validated = true))
        assertEquals(NetworkConditionLevel.UNUSABLE, verdict.level)
        assertTrue(verdict.details.any { it.contains("страницу входа") })
    }

    @Test fun missingBandwidthIsUnknownNotZero() {
        val verdict = NetworkConditionPolicy.verdict(good.copy(downstreamKbps = 0, upstreamKbps = 0))
        val text = verdict.details.single { it.contains("Оценка полосы") }
        assertTrue(text.contains("недоступна"))
        assertFalse(text.contains("0 кбит/с"))
        assertEquals(NetworkConditionLevel.GOOD, verdict.level)

        val oneWay = NetworkConditionPolicy.verdict(good.copy(downstreamKbps = 0, upstreamKbps = 3_000))
        val oneWayText = oneWay.details.single { it.contains("Оценка полосы") }
        assertTrue(oneWayText.contains("↑ 3000 кбит/с"))
        assertTrue(oneWayText.contains("данных нет"))
    }

    @Test fun cableBandwidthIsDescribedAsAnEstimate() {
        val text = NetworkConditionPolicy.verdict(good).details.single { it.contains("Оценка полосы") }
        assertTrue(text.contains("12000"))
        assertTrue(text.contains("не измеренная скорость"))
        assertTrue(NetworkConditionPolicy.verdict(good).details.none { it.contains("скорость канала измерена") })
    }

    @Test fun congestionWordingDoesNotBlameAppsOrProveCausality() {
        val verdict = NetworkConditionPolicy.verdict(good.copy(notCongested = false))
        val text = verdict.details.single { it.contains("возможную перегрузку") }
        assertTrue(text.contains("не измерялись"))
        assertFalse(text.lowercase().contains("виноват"))
    }
}
