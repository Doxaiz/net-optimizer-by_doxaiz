package com.doxaiz.netoptimizer.core.traffic

import org.junit.Assert.*
import org.junit.Test

class ComparisonEndpointTest {
    @Test fun parsesAndLabelsSelectedHostAndPort() {
        val domain = ComparisonEndpoint.parse(" пример.рф ", "8443")!!
        assertEquals("xn--e1afmkfd.xn--p1ai:8443", ComparisonEndpoint.label(domain))
        assertEquals("192.0.2.1:1", ComparisonEndpoint.label(ComparisonEndpoint.parse("192.0.2.1", "1")!!))
        assertEquals("[2001:db8::1]:65535", ComparisonEndpoint.label(ComparisonEndpoint.parse("[2001:db8::1]", "65535")!!))
        assertEquals("[2001:db8::1]:53", ComparisonEndpoint.label(ComparisonEndpoint.parse("2001:db8::1", "53")!!))
        assertEquals("yandex.ru:443", ComparisonEndpoint.label(ComparisonEndpoint.parse(ComparisonEndpoint.DEFAULT_HOST, ComparisonEndpoint.DEFAULT_PORT)!!))
    }

    @Test fun neverSubstitutesDefaultForInvalidInput() {
        for ((host, port) in listOf("" to "443", "example.com" to "", "https://example.com" to "443", "999.1.1.1" to "443", "[2001:db8::gg]" to "443", "example.com" to "0", "example.com" to "65536")) {
            assertNull("$host:$port", ComparisonEndpoint.parse(host, port))
        }
    }

    @Test fun presetsAreAllValidEndpoints() {
        assertTrue(ComparisonEndpoint.PRESETS.isNotEmpty())
        for (preset in ComparisonEndpoint.PRESETS) {
            val parsed = ComparisonEndpoint.parse(preset.host, preset.port.toString())
            assertNotNull(preset.name, parsed)
            assertEquals(preset.port, parsed!!.port)
        }
    }

    @Test fun recentHistoryDeduplicatesBoundsAndRoundTrips() {
        var list = emptyList<com.doxaiz.netoptimizer.core.net.PingTarget>()
        for (i in 1..8) {
            list = ComparisonEndpointHistory.record(list, ComparisonEndpoint.parse("192.0.2.$i", "443")!!)
        }
        assertEquals(ComparisonEndpointHistory.MAX_RECENT, list.size)
        assertEquals("192.0.2.8", list.first().host)
        assertEquals("192.0.2.3", list.last().host)

        // Recording an existing target moves it to the front without duplicating.
        val moved = ComparisonEndpointHistory.record(list, ComparisonEndpoint.parse("192.0.2.5", "443")!!)
        assertEquals(ComparisonEndpointHistory.MAX_RECENT, moved.size)
        assertEquals("192.0.2.5", moved.first().host)

        val encoded = ComparisonEndpointHistory.encode(moved)
        val decoded = ComparisonEndpointHistory.decode(encoded)
        assertEquals(moved.map(ComparisonEndpoint::label), decoded.map(ComparisonEndpoint::label))
    }

    @Test fun decodeIgnoresMalformedAndInvalidLines() {
        val raw = listOf(
            "bad-line-without-tab",
            "https://invalid\t443",
            "1.1.1.1\t443",
            "1.1.1.1\t443",
            "2001:db8::1\t8443",
            "example.com\t99999"
        ).joinToString("\n")
        val decoded = ComparisonEndpointHistory.decode(raw)
        assertEquals(listOf("1.1.1.1:443", "[2001:db8::1]:8443"), decoded.map(ComparisonEndpoint::label))
    }
}
