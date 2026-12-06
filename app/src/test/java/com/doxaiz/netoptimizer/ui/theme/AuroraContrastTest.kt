package com.doxaiz.netoptimizer.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class AuroraContrastTest {
    private fun contrast(a: Color, b: Color): Float {
        val first = a.luminance()
        val second = b.luminance()
        return (maxOf(first, second) + 0.05f) / (minOf(first, second) + 0.05f)
    }

    @Test fun primaryTextAndControlsRemainReadableOnTheirSurfaces() {
        val scheme = AuroraScheme
        val pairs = listOf(
            scheme.onBackground to scheme.background,
            scheme.onSurface to scheme.surface,
            scheme.onSurface to scheme.surfaceVariant,
            scheme.onSurfaceVariant to scheme.surfaceVariant,
            scheme.onSurfaceVariant to scheme.surface,
            scheme.primary to scheme.surfaceVariant,
            scheme.onPrimary to scheme.primary,
            scheme.onPrimaryContainer to scheme.primaryContainer
        )
        pairs.forEach { (foreground, background) ->
            assertTrue("Contrast must be at least 4.5:1, got ${contrast(foreground, background)}", contrast(foreground, background) >= 4.5f)
        }
    }
}
