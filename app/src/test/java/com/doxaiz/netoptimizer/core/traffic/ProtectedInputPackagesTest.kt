package com.doxaiz.netoptimizer.core.traffic

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException

class ProtectedInputPackagesTest {
    private val target = StopTarget(10123, "org.example.app", "Пример")
    private fun allowed(protected: Set<String>) =
        StopPolicy.eligible(target, 10001, target.uid, listOf(target.packageName), false, protected)

    @Test fun protectsCurrentKeyboardAndEachEnabledAccessibilityService() {
        val protected = protectedInputPackages({ target.packageName }, { listOf("other.reader", "other.switch") })!!
        assertEquals(setOf(target.packageName, "other.reader", "other.switch"), protected)
        assertFalse(allowed(protected))
        val reader = protectedInputPackages({ "other.keyboard" }, { listOf(target.packageName) })!!
        assertFalse(allowed(reader))
        assertTrue(allowed(protectedInputPackages({ "other.keyboard" }, { emptyList() })!!))
    }

    @Test fun rejectsMissingOrUnreliableServiceInformation() {
        assertNull(protectedInputPackages({ null }, { emptyList() }))
        assertNull(protectedInputPackages({ " " }, { emptyList() }))
        assertNull(protectedInputPackages({ "keyboard" }, { listOf("reader", "") }))
        assertNull(protectedInputPackages({ throw SecurityException() }, { emptyList() }))
        assertNull(protectedInputPackages({ "keyboard" }, { throw IllegalStateException() }))
    }

    @Test fun rolesAreReevaluatedAndCancellationPropagates() {
        var current = "other.keyboard"
        assertTrue(allowed(protectedInputPackages({ current }, { emptyList() })!!))
        current = target.packageName
        assertFalse(allowed(protectedInputPackages({ current }, { emptyList() })!!))
        try {
            protectedInputPackages({ throw CancellationException() }, { emptyList() })
            fail("cancellation must propagate")
        } catch (_: CancellationException) { }
    }
}
