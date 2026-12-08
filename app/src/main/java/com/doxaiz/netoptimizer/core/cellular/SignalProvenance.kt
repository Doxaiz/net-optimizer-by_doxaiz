package com.doxaiz.netoptimizer.core.cellular

/** getAllCellInfo can include registered cells from different radios; it does not establish a SIM match. */
internal object SignalProvenance {
    const val NOTICE = "Одна из зарегистрированных сот. При нескольких SIM она может не относиться к мобильным данным."
}
