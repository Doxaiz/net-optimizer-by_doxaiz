package com.doxaiz.netoptimizer.core.traffic

import org.junit.Assert.*
import org.junit.Test
import java.util.TimeZone

class TrafficHistoryTest {
    @Test fun loadEntriesRoundTripAndBound() {
        var list = emptyList<MobileLoadEntry>()
        for (i in 1..25) {
            list = TrafficHistoryCodec.appendLoad(
                list,
                MobileLoadEntry(timestampMs = 1_700_000_000_000L + i * 1_000L, durationMs = 10_000L, received = i * 1024L, sent = i * 512L)
            )
        }
        assertEquals(TrafficHistoryCodec.MAX_ENTRIES, list.size)
        assertEquals(25 * 1024L, list.first().received)
        assertEquals(6 * 1024L, list.last().received)

        val decoded = TrafficHistoryCodec.decodeLoads(TrafficHistoryCodec.encodeLoads(list))
        assertEquals(list, decoded)
    }

    @Test fun tcpEntriesRoundTripSanitizeAndBound() {
        var list = emptyList<TcpComparisonEntry>()
        for (i in 1..22) {
            list = TrafficHistoryCodec.appendTcp(
                list,
                TcpComparisonEntry(
                    timestampMs = 1_700_000_000_000L + i * 1_000L,
                    endpoint = "1.1.1.1:443",
                    resolvedEndpoint = "1.1.1.1:443",
                    beforeAvgMs = 60 + i,
                    beforeJitterMs = 5,
                    afterAvgMs = 50 + i,
                    afterJitterMs = 4,
                    deltaMs = -10L
                )
            )
        }
        assertEquals(TrafficHistoryCodec.MAX_ENTRIES, list.size)
        val decoded = TrafficHistoryCodec.decodeTcp(TrafficHistoryCodec.encodeTcp(list))
        assertEquals(list, decoded)
    }

    @Test fun decodeIgnoresMalformedLines() {
        val badLoads = "not-enough\n-1\t10000\t100\t100\n1700000000000\t0\t100\t100\n1700000000000\t10000\t-5\t10\n1700000000000\t10000\t2048\t1024"
        val loads = TrafficHistoryCodec.decodeLoads(badLoads)
        assertEquals(1, loads.size)
        assertEquals(2048L, loads.first().received)

        val badTcp = "short\n0\t1.1.1.1:443\t1.1.1.1:443\t10\t1\t9\t1\t-1\n1700000000000\t\t1.1.1.1:443\t10\t1\t9\t1\t-1\n1700000000000\tyandex.ru:443\t77.88.55.242:443\t42\t3\t38\t2\t-4"
        val tcp = TrafficHistoryCodec.decodeTcp(badTcp)
        assertEquals(1, tcp.size)
        assertEquals("yandex.ru:443", tcp.first().endpoint)
        assertEquals(-4L, tcp.first().deltaMs)
    }

    @Test fun exportTextIncludesBothSectionsAndDisclaimer() {
        val load = MobileLoadEntry(timestampMs = 1_700_000_000_000L, durationMs = 10_000L, received = 204_800L, sent = 51_200L)
        val tcp = TcpComparisonEntry(
            timestampMs = 1_700_000_060_000L,
            endpoint = "yandex.ru:443",
            resolvedEndpoint = "77.88.55.242:443",
            beforeAvgMs = 64,
            beforeJitterMs = 6,
            afterAvgMs = 52,
            afterJitterMs = 4,
            deltaMs = -12L
        )
        val text = TrafficHistoryCodec.exportText(listOf(load), listOf(tcp), TimeZone.getTimeZone("UTC"))
        assertTrue(text.contains("Net Optimizer — история замеров"))
        assertTrue(text.contains("не доказывает причину"))
        assertTrue(text.contains("Короткие замеры мобильного трафика (1)"))
        assertTrue(text.contains("200.0 КБ"))
        assertTrue(text.contains("TCP-сравнения задержки (1)"))
        assertTrue(text.contains("yandex.ru:443 (77.88.55.242:443)"))
        assertTrue(text.contains("разница -12 мс"))
    }

    @Test fun speedEntriesRoundTripAndExport() {
        val entry = SpeedTestEntry(timestampMs = 1_700_000_120_000L, downloadMbps = 34.5, uploadMbps = 12.3, bufferbloatMs = 18)
        val decoded = TrafficHistoryCodec.decodeSpeed(TrafficHistoryCodec.encodeSpeed(listOf(entry)))
        assertEquals(1, decoded.size)
        assertEquals(34.5, decoded.first().downloadMbps!!, 0.01)
        assertEquals(12.3, decoded.first().uploadMbps!!, 0.01)
        assertEquals(18, decoded.first().bufferbloatMs)

        val text = TrafficHistoryCodec.exportText(emptyList(), emptyList(), TimeZone.getTimeZone("UTC"), listOf(entry))
        assertTrue(text.contains("Тесты скорости и буферблата (1)"))
        assertTrue(text.contains("34.5 Мбит/с"))
        assertTrue(text.contains("буферблат +18 мс"))
    }
}
