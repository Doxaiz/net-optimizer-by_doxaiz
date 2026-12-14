import com.doxaiz.netoptimizer.core.session.SessionInsights
import com.doxaiz.netoptimizer.core.session.SessionProgress
import com.doxaiz.netoptimizer.core.session.SessionLiveSummaries
import com.doxaiz.netoptimizer.core.session.sessionConnectionSummary

fun main() {
    val encoded = (0 until 100_000).joinToString(",") + ",invalid,-1,100000,oops"
    check(SessionInsights.historyValues(encoded) == (99_881..100_000).toList())
    check(SessionInsights.historyValues("0,-1,invalid, +1,2147483647,2147483648") == listOf(0, 1, Int.MAX_VALUE))
    check(SessionInsights.historyValues("").isEmpty())
    check(SessionInsights.historyValues(",,0,,,1,,") == listOf(0, 1))
    check(SessionInsights.historyValues(" ,\t+0002 , -0, 2147483648, +,  7 ") == listOf(2, 0, 7))
    val oldPrefix = "bad,".repeat(1_000_000)
    val completeTail = (1..120).joinToString(",")
    check(SessionInsights.historyValues(oldPrefix + completeTail) == (1..120).toList())
    check(SessionInsights.historyValues("7," + "bad,".repeat(10_000)) == listOf(7))
    val random = java.util.Random(41)
    repeat(1_000) {
        val input = List(random.nextInt(400)) {
            when (random.nextInt(10)) {
                0 -> "bad"
                1 -> "-1"
                2 -> " 2147483648 "
                3 -> ""
                4 -> "-0"
                5 -> "\u2003+7\u2003"
                else -> " ${random.nextInt(10_000)} "
            }
        }.joinToString(",")
        val expected = input.split(',').mapNotNull { it.trim().toIntOrNull()?.takeIf { n -> n >= 0 } }.takeLast(120)
        check(SessionInsights.historyValues(input) == expected)
    }
    check(SessionInsights.historyRange(emptyList()) == null)
    check(SessionLiveSummaries.from(SessionProgress()) == null)
    check(sessionConnectionSummary(SessionProgress()) == null)
    check(sessionConnectionSummary(SessionProgress(attempts = 1, failures = 2)) == null)
    val failedSeries = SessionProgress().addCompleted(-1, 6, 0)
    check(sessionConnectionSummary(failedSeries) == "Успешных TCP-подключений за сессию: 0 из 6. Это не потеря пакетов.")
    check(sessionConnectionSummary(failedSeries.addCompleted(40, 6, 4))?.contains("4 из 12") == true)
    check(sessionConnectionSummary(SessionProgress(attempts = Long.MAX_VALUE, failures = Long.MAX_VALUE))?.contains("0 из ${Long.MAX_VALUE}") == true)
    val first = SessionProgress().addCompleted(40, 6, 6)
    check(SessionLiveSummaries.from(first)?.latest?.contains("40 мс") == true)
    check(SessionLiveSummaries.from(first)?.change == null)
    check(SessionLiveSummaries.from(first.addCompleted(60, 6, 4))?.change?.contains("выше предыдущей на 20 мс") == true)
    check(SessionLiveSummaries.from(first.addCompleted(30, 6, 4))?.change?.contains("ниже предыдущей на 10 мс") == true)
    check(SessionLiveSummaries.from(first.addCompleted(-1, 6, 0))?.latest?.contains("40 мс") == true)
    check(SessionLiveSummaries.from(SessionProgress(history = listOf(-1), sampleCount = 1)) == null)
    repeat(10_000) {
        val attempts = random.nextLong().ushr(1)
        val failures = if (attempts == Long.MAX_VALUE) 0 else random.nextLong().ushr(1) % (attempts + 1)
        val text = sessionConnectionSummary(SessionProgress(attempts = attempts, failures = failures))
        if (attempts == 0L) check(text == null)
        else check(text == "Успешных TCP-подключений за сессию: ${attempts - failures} из $attempts. Это не потеря пакетов.")
        check(sessionConnectionSummary(SessionProgress(attempts = attempts, failures = -1)) == null)
    }
    val range = SessionInsights.historyRange((0..130).toList())!!
    check(range.count == 120 && range.latestMs == 130 && range.minimumMs == 11 && range.maximumMs == 130)
    check(SessionInsights.historyRange(listOf(Int.MAX_VALUE, -1, 0))?.maximumMs == Int.MAX_VALUE)
    println("Session history: bounded tail of 100,000 values; 1,000 randomized legacy cases and 10,000 connection totals checked")
}
