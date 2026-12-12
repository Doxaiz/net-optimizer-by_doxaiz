package com.doxaiz.netoptimizer.core.traffic

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityManager

/** Read public Android state each time, never cache roles across an action. */
internal object DeviceInputProtection {
    fun read(context: Context): Set<String>? = protectedInputPackages(
        currentKeyboard = {
            val id = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ComponentName.unflattenFromString(id ?: "")?.packageName
        },
        enabledAccessibility = {
            val manager = context.getSystemService(AccessibilityManager::class.java)
                ?: error("Accessibility service unavailable")
            manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .map { it.resolveInfo?.serviceInfo?.packageName ?: error("Accessibility package unavailable") }
        }
    )
}
