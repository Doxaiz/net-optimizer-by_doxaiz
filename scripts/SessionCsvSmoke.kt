package com.doxaiz.netoptimizer.core.session

import com.doxaiz.netoptimizer.core.data.SessionEntity
import java.io.File

/** Write synthetic data only. The output is parsed independently by Python's csv module. */
fun main(args: Array<String>) {
    val prefixes = listOf("=", "+", "-", "@", "＝", "＋", "－", "＠")
    val inputs = prefixes.flatMap { prefix -> listOf("", " ", "　").map { it + prefix + "1+1;\"x\"" } } +
        listOf("\tplain", " \tplain", "\rplain", " \rplain", "\nplain", " \nplain", "Обычная сессия", "multiline\ntext")
    val sessions = inputs.mapIndexed { index, name ->
        SessionEntity(index.toLong(), name, 0, "Игра", 61, 50, 70, 10, 1.5, 2, -90,
            "B3", "DNS", "Оператор", "40,60", false)
    }
    File(args.single()).bufferedWriter(Charsets.UTF_8).use { SessionCsv.write(it, sessions) }
    check(sessions.map { it.name } == inputs)
}
