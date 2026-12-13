package com.doxaiz.netoptimizer.core.session

import com.doxaiz.netoptimizer.core.data.SessionEntity
import java.io.File
import java.io.StringWriter
import java.util.concurrent.CancellationException

/** Write synthetic data only. The output is parsed independently by Python's csv module. */
fun main(args: Array<String>) {
    val prefixes = listOf("=", "+", "-", "@", "＝", "＋", "－", "＠")
    val inputs = prefixes.flatMap { prefix -> listOf("", " ", "　").map { it + prefix + "1+1;\"x\"" } } +
        listOf("\tplain", " \tplain", "\rplain", " \rplain", "\nplain", " \nplain", "Обычная сессия", "multiline\ntext")
    val sessions = inputs.mapIndexed { index, name ->
        SessionEntity(index.toLong(), name, 0, "Игра", 61, 50, 70, 10, 1.5, 2, -90,
            "B3", "DNS", "Оператор", "40,60", false)
    }
    // Differential check against a simple in-memory reference on short synthetic fields.
    val random = java.util.Random(42)
    val alphabet = listOf('a', ' ', '\t', '\r', '\n', '=', '+', '-', '@', '＝', '＋', '－', '＠', '"', ';', 'я')
    repeat(2000) {
        val value = buildString { repeat(random.nextInt(100)) { append(alphabet[random.nextInt(alphabet.size)]) } }
        val leading = value.takeWhile { it.isWhitespace() || it.isISOControl() }
        val first = value.drop(leading.length).firstOrNull()
        val dangerous = first != null && first in "=+-@＝＋－＠" || leading.any { it == '\t' || it == '\r' || it == '\n' }
        val expected = (if (dangerous) "'" else "") + value
        val output = StringWriter()
        SessionCsv.write(output, listOf(sessions.first().copy(name = value)))
        check(output.toString().contains("\"" + expected.replace("\"", "\"\"") + "\""))
    }
    val large = " ".repeat(4097) + "=value" + "x".repeat(4090) + "\";\nend"
    val largeWriter = StringWriter()
    SessionCsv.write(largeWriter, listOf(sessions.first().copy(name = large)))
    check(largeWriter.toString().contains("\"'" + large.replace("\"", "\"\"") + "\""))
    for (name in listOf("x".repeat(1_000_000), " ".repeat(1_000_000) + "=1")) {
        var checks = 0
        val partial = StringWriter()
        try {
            SessionCsv.write(partial, listOf(sessions.first().copy(name = name))) {
                if (++checks == 3) throw CancellationException("synthetic cancellation")
            }
            error("Cancellation not propagated")
        } catch (_: CancellationException) { }
        check(checks == 3 && partial.toString().length < 20_000)
    }
    File(args.single()).bufferedWriter(Charsets.UTF_8).use {
        SessionCsv.write(it, sessions + sessions.first().copy(id = 32, name = large))
    }
    check(sessions.map { it.name } == inputs)
}
