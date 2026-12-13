package com.doxaiz.netoptimizer.core.session

import com.doxaiz.netoptimizer.core.data.SessionEntity
import java.io.Writer
import java.time.Instant

/** CSV is a human-readable export, not an importable backup. The caller owns the writer. */
object SessionCsv {
    private const val CHUNK_SIZE = 4096
    private data class Cell(val value: String, val text: Boolean = false)
    private fun text(value: String) = Cell(value, text = true)
    private fun number(value: Any?) = Cell(value?.toString().orEmpty())
    private val header = listOf(
        "id", "started_at_utc", "name", "mode", "duration_seconds", "avg_batch_tcp_ms",
        "max_batch_tcp_ms", "failed_tcp_percent", "speed_mbps", "drops", "signal_dbm_at_save",
        "band_at_save", "dns_name", "operator_at_save", "recent_batch_averages_ms", "pinned"
    ).map(::Cell)

    fun write(writer: Writer, sessions: List<SessionEntity>, checkCancelled: () -> Unit = {}) {
        writer.write('\uFEFF'.code) // UTF-8 BOM for spreadsheet programs.
        writeRow(writer, header, checkCancelled)
        for (session in sessions) {
            checkCancelled()
            val cells = listOf(
                number(session.id),
                Cell(Instant.ofEpochMilli(session.timestamp).toString()),
                text(session.name),
                text(session.mode),
                number(session.durationSec.takeIf { it >= 0 }),
                number(session.avgPingMs.takeIf { it >= 0 }),
                number(session.maxPingMs.takeIf { it >= 0 }),
                number(session.lossPercent.takeIf { it in 0..100 }),
                number(session.avgSpeedMbps.takeIf { it.isFinite() && it >= 0 }),
                number(session.dropsCount.takeIf { it >= 0 }),
                number(session.avgRsrp.takeIf { it in -160..-30 }),
                text(session.band),
                text(session.dnsName),
                text(session.operator),
                text(session.pingHistory),
                number(if (session.pinned) 1 else 0)
            )
            writeRow(writer, cells, checkCancelled)
        }
    }

    private fun writeRow(writer: Writer, cells: List<Cell>, checkCancelled: () -> Unit) {
        cells.forEachIndexed { index, cell ->
            if (index > 0) writer.write(";")
            writer.write("\"")
            if (cell.text && needsPrefix(cell.value, checkCancelled)) writer.write("'")
            // Stream bounded pieces rather than constructing an escaped copy of a potentially large field.
            var start = 0
            while (start < cell.value.length) {
                val end = start + minOf(CHUNK_SIZE, cell.value.length - start)
                var section = start
                for (i in start until end) {
                    if (cell.value[i] == '"') {
                        writer.write(cell.value, section, i - section)
                        writer.write("\"\"")
                        section = i + 1
                    }
                }
                writer.write(cell.value, section, end - section)
                start = end
                if (start < cell.value.length) checkCancelled()
            }
            writer.write("\"")
        }
        writer.write("\r\n")
    }

    /** Mitigate spreadsheet formula execution, including after leading whitespace/control characters. */
    private fun needsPrefix(value: String, checkCancelled: () -> Unit): Boolean {
        var index = 0
        var controlPrefix = false
        while (index < value.length && (value[index].isWhitespace() || value[index].isISOControl())) {
            if (value[index] == '\t' || value[index] == '\r' || value[index] == '\n') controlPrefix = true
            index++
            if (index % CHUNK_SIZE == 0 && index < value.length) checkCancelled()
        }
        return controlPrefix || (index < value.length && value[index] in "=+-@＝＋－＠")
    }
}
