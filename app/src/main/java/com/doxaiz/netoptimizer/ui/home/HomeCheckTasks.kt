package com.doxaiz.netoptimizer.ui.home

import com.doxaiz.netoptimizer.core.net.PingTestRunner

/** A cancelled home check keeps its slot until callback registration/cleanup actually returns. */
internal object HomeCheckTasks {
    const val TIMEOUT_MS = 120_000L
    val runner = PingTestRunner(maxOutstanding = 2)
}
