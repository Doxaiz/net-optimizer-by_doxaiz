import com.doxaiz.netoptimizer.core.session.SessionInsights
import com.doxaiz.netoptimizer.core.session.SessionProgress
import com.doxaiz.netoptimizer.core.session.SessionLiveSummaries

fun main() {
    val encoded = (0 until 100_000).joinToString(",") + ",invalid,-1,100000,oops"
    check(SessionInsights.historyValues(encoded) == (99_881..100_000).toList())
    check(SessionInsights.historyValues("0,-1,invalid, +1,2147483647,2147483648") == listOf(0, 1, Int.MAX_VALUE))
    check(SessionInsights.historyValues("").isEmpty())
    val random = java.util.Random(41)
    repeat(300) {
        val input = List(random.nextInt(400)) {
            when (random.nextInt(6)) {
                0 -> "bad"
                1 -> "-1"
                2 -> " 2147483648 "
                else -> " ${random.nextInt(10_000)} "
            }
        }.joinToString(",")
        val expected = input.split(',').mapNotNull { it.trim().toIntOrNull()?.takeIf { n -> n >= 0 } }.takeLast(120)
        check(SessionInsights.historyValues(input) == expected)
    }
    check(SessionInsights.historyRange(emptyList()) == null)
    check(SessionLiveSummaries.from(SessionProgress()) == null)
    val first = SessionProgress().addCompleted(40, 6, 6)
    check(SessionLiveSummaries.from(first)?.latest?.contains("40 мс") == true)
    check(SessionLiveSummaries.from(first)?.change == null)
    check(SessionLiveSummaries.from(first.addCompleted(60, 6, 4))?.change?.contains("выше предыдущей на 20 мс") == true)
    check(SessionLiveSummaries.from(first.addCompleted(30, 6, 4))?.change?.contains("ниже предыдущей на 10 мс") == true)
    check(SessionLiveSummaries.from(first.addCompleted(-1, 6, 0))?.latest?.contains("40 мс") == true)
    check(SessionLiveSummaries.from(SessionProgress(history = listOf(-1), sampleCount = 1)) == null)
    val range = SessionInsights.historyRange((0..130).toList())!!
    check(range.count == 120 && range.latestMs == 130 && range.minimumMs == 11 && range.maximumMs == 130)
    check(SessionInsights.historyRange(listOf(Int.MAX_VALUE, -1, 0))?.maximumMs == Int.MAX_VALUE)
    println("Session history: bounded tail of 100,000 values; 300 randomized legacy cases match")
}
