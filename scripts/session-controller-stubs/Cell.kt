package com.doxaiz.netoptimizer.core.cellular
import kotlinx.coroutines.flow.MutableStateFlow
class SignalMonitor { val state = MutableStateFlow(Signal()) }
class Signal(val observedAtElapsedMs: Long? = null,val modemAtElapsedMs: Long? = null,val operator: String = "",val operatorObservedAtElapsedMs: Long? = null,val rsrp: Int = 0,val band: String = "")
