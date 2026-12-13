package com.doxaiz.netoptimizer.core.traffic

import com.doxaiz.netoptimizer.core.net.PingResultValidity
import com.doxaiz.netoptimizer.core.net.PingStatus
import org.junit.Assert.*
import org.junit.Test

class LoadProbeMessagesTest {
    @Test fun unfinishedAndInvalidResultsDoNotClaimConnectionFailures() {
        for (repeated in listOf(false, true)) {
            for (status in PingStatus.entries.filter { it != PingStatus.COMPLETED }) {
                val text = LoadProbeMessages.unsuccessful(status, PingResultValidity.INVALID, repeated)
                assertFalse("$status: $text", text.contains("4 успешных"))
                assertTrue(text.isNotBlank())
            }
            val invalid = LoadProbeMessages.unsuccessful(PingStatus.COMPLETED, PingResultValidity.INVALID, repeated)
            assertTrue(invalid.contains("недостоверен"))
            assertFalse(invalid.contains("4 успешных"))
            assertEquals(LoadProbeMessages.BUSY, LoadProbeMessages.unsuccessful(PingStatus.BUSY, PingResultValidity.INVALID, repeated))
        }
    }

    @Test fun completedSeriesWithInsufficientResponsesExplainsThreshold() {
        for (validity in listOf(PingResultValidity.MEASURED, PingResultValidity.NO_RESPONSE)) {
            assertTrue(LoadProbeMessages.unsuccessful(PingStatus.COMPLETED, validity, false).startsWith("Исходный"))
            assertTrue(LoadProbeMessages.unsuccessful(PingStatus.COMPLETED, validity, true).startsWith("Повторный"))
            assertTrue(LoadProbeMessages.unsuccessful(PingStatus.COMPLETED, validity, true).contains("4 успешных"))
        }
    }
}
