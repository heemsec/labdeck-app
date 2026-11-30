package dev.heems.labdeck.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.pow

class StatusColorTest {
    @Test
    fun graphiteTokensAndStatusContrast() {
        val dark = labDeckDarkColorScheme()
        val light = labDeckLightColorScheme()
        assertEquals(Color(0xFF0F1012), dark.background)
        assertEquals(Color(0xFF141518), dark.surface)
        assertEquals(Color(0xFF18191C), dark.surfaceContainer)
        assertEquals(Color(0xFFA99BFA), dark.primary)
        assertEquals(Color(0xFFF6F6F7), light.background)
        assertEquals(Color(0xFFFBFBFC), light.surface)
        assertEquals(Color(0xFFFFFFFF), light.surfaceContainer)
        assertEquals(Color(0xFF5A43DB), light.primary)
        assertEquals(Color.Transparent, dark.surfaceTint)
        assertEquals(Color.Transparent, light.surfaceTint)
        assertEquals(Color(0xFF8FD3C1), LabDeckStatus.dark.upForeground)
        assertEquals(Color(0xFFE8B86A), LabDeckStatus.dark.slowForeground)
        assertEquals(Color(0xFFF48C84), LabDeckStatus.dark.downForeground)
        assertEquals(Color(0xFF0F6E5A), LabDeckStatus.light.upForeground)
        assertEquals(Color(0xFF8A4B00), LabDeckStatus.light.slowForeground)
        assertEquals(Color(0xFFB3261E), LabDeckStatus.light.downForeground)

        val pairs = listOf(
            dark.onSurface to dark.background,
            dark.onSurface to dark.surface,
            dark.onSurface to dark.surfaceContainer,
            dark.onSurfaceVariant to dark.surfaceContainer,
            dark.onPrimary to dark.primary,
            dark.onPrimary to dark.primaryContainer,
            LabDeckStatus.dark.upForeground to dark.surfaceContainer,
            LabDeckStatus.dark.upForeground to LabDeckStatus.dark.upBackground,
            LabDeckStatus.dark.slowForeground to dark.surfaceContainer,
            LabDeckStatus.dark.slowForeground to LabDeckStatus.dark.slowBackground,
            LabDeckStatus.dark.downForeground to dark.surfaceContainer,
            LabDeckStatus.dark.downForeground to LabDeckStatus.dark.downBackground,
            LabDeckStatus.dark.unknownForeground to dark.surfaceContainer,
            light.onSurface to light.background,
            light.onSurface to light.surface,
            light.onSurface to light.surfaceContainer,
            light.onSurfaceVariant to light.surfaceContainer,
            light.onPrimary to light.primary,
            light.onPrimary to light.primaryContainer,
            LabDeckStatus.light.upForeground to light.surfaceContainer,
            LabDeckStatus.light.upForeground to LabDeckStatus.light.upBackground,
            LabDeckStatus.light.slowForeground to light.surfaceContainer,
            LabDeckStatus.light.slowForeground to LabDeckStatus.light.slowBackground,
            LabDeckStatus.light.downForeground to light.surfaceContainer,
            LabDeckStatus.light.downForeground to LabDeckStatus.light.downBackground,
            LabDeckStatus.light.unknownForeground to light.surfaceContainer,
        )
        pairs.forEach { (foreground, background) ->
            assertTrue("$foreground on $background", contrast(foreground, background) >= 4.5)
        }
    }
}

private fun contrast(foreground: Color, background: Color): Double {
    val lighter = max(luminance(foreground), luminance(background))
    val darker = kotlin.math.min(luminance(foreground), luminance(background))
    return (lighter + 0.05) / (darker + 0.05)
}

private fun luminance(color: Color): Double {
    fun channel(value: Float): Double {
        val srgb = value.toDouble()
        return if (srgb <= 0.04045) srgb / 12.92 else ((srgb + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
}
