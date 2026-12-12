package com.doxaiz.netoptimizer.core.net

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Offline parsing only; does not call the system resolver or contact any endpoint. */
@RunWith(AndroidJUnit4::class)
class CustomTargetInstrumentedTest {
    @Test fun rejectsAmbiguousLegacyIpv4FormsButKeepsNormalDomainsAndAddresses() {
        for (host in listOf("010.0.0.1", "1.2.3.04", "1.2.3.4.", "0x7f.1", "0X7F000001", "::ffff:010.0.0.1")) {
            assertNull(host, CustomTarget.parse(host, "443"))
        }
        assertEquals("192.0.2.1", CustomTarget.parse("192.0.2.1", "443")?.host)
        assertEquals("0x7f.example", CustomTarget.parse("0x7f.example", "443")?.host)
        assertEquals("2001:db8::1", CustomTarget.parse("[2001:db8::1]", "443")?.host)
        assertEquals("::ffff:192.0.2.1", CustomTarget.parse("::ffff:192.0.2.1", "443")?.host)
    }
}
