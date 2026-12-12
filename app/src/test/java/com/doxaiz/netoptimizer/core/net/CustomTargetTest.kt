package com.doxaiz.netoptimizer.core.net

import org.junit.Assert.*
import org.junit.Test

class CustomTargetTest {
    @Test fun acceptsDomainsIpv4AndIpv6() {
        assertEquals("example.com", CustomTarget.parse(" example.com ", "443")?.host)
        assertEquals("1.1.1.1", CustomTarget.parse("1.1.1.1", "53")?.host)
        assertEquals("2001:db8::1", CustomTarget.parse("[2001:db8::1]", "65535")?.host)
        assertEquals("2001:db8::1", CustomTarget.parse("2001:db8::1", "1")?.host)
        assertEquals("xn--e1afmkfd.xn--p1ai", CustomTarget.parse("пример.рф", "443")?.host)
    }

    @Test fun ipv4IsUnambiguousDecimalAndEmbeddedIpv4IsChecked() {
        for (host in listOf("010.0.0.1", "1.02.3.4", "1.2.3.04", "1.2.3.4.", "0x7f.1", "0X7F000001", "0x7f.0.0.1", "::ffff:010.0.0.1")) {
            assertNull(host, CustomTarget.parse(host, "443"))
        }
        assertEquals("0.0.0.0", CustomTarget.parse("0.0.0.0", "1")?.host)
        assertEquals("255.255.255.255", CustomTarget.parse("255.255.255.255", "1")?.host)
        assertEquals("0x7f.example", CustomTarget.parse("0x7f.example", "443")?.host)
        assertEquals("example.com.", CustomTarget.parse("example.com.", "443")?.host)
        assertEquals("::ffff:192.0.2.1", CustomTarget.parse("::ffff:192.0.2.1", "443")?.host)
    }

    @Test fun rejectsInvalidAddressesAndPortsWithoutLookingUpDns() {
        listOf("", "https://example.com", "example.com/path", "999.1.1.1", "1.2.3", "-bad.example", "bad host", "[not-ipv6]", "2001:db8::gg", "fe80::1%wlan0").forEach {
            assertNull(it, CustomTarget.parse(it, "443"))
        }
        listOf("", "0", "65536", "-1", "abc").forEach {
            assertNull(it, CustomTarget.parse("example.com", it))
        }
    }
}
