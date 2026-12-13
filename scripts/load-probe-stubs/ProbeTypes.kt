package com.doxaiz.netoptimizer.core.net

// Stand-ins for Android-dependent PingTester.kt when running this smoke test on the JVM.
enum class PingStatus { COMPLETED, NO_CELLULAR, NETWORK_CHANGED, NETWORK_CHECK_UNAVAILABLE, RESOLUTION_FAILED, LOW_BATTERY, BUSY, TIMED_OUT }
enum class PingResultValidity { MEASURED, NO_RESPONSE, INVALID }
