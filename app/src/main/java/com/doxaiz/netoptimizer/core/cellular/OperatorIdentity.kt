package com.doxaiz.netoptimizer.core.cellular

/** TelephonyManager is tied to a subscription; this does not identify the data SIM. */
internal object OperatorIdentity {
    fun label(registeredName: String?, registeredMccMnc: String?): String =
        registeredName?.trim()?.takeIf { it.isNotEmpty() }
            ?: registeredMccMnc?.let { CarrierProfiles.find(it)?.name }
            ?: "—"
}
