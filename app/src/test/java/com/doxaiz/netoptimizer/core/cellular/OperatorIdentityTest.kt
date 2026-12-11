package com.doxaiz.netoptimizer.core.cellular

import org.junit.Assert.assertEquals
import org.junit.Test

class OperatorIdentityTest {
    @Test fun systemNetworkNameTakesPrecedenceOverGenericProfile() {
        assertEquals("Yota", OperatorIdentity.label("  Yota  ", "25002"))
        assertEquals("Roaming network", OperatorIdentity.label("Roaming network", "25001"))
    }

    @Test fun missingNetworkInformationNeverInventsAHomeOperator() {
        assertEquals("—", OperatorIdentity.label(null, null))
        assertEquals("—", OperatorIdentity.label(" ", ""))
        assertEquals("—", OperatorIdentity.label(null, "99999"))
        assertEquals("МТС", OperatorIdentity.label(null, "25001"))
    }
}
