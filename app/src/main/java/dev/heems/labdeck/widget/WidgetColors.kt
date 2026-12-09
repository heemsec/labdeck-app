package dev.heems.labdeck.widget

import kotlin.math.pow

data class StatusInk(val day: Long, val night: Long)

object WidgetInks {
    val up = StatusInk(0xFF0F6E5AL, 0xFF8FD3C1L)
    val slow = StatusInk(0xFF8A4B00L, 0xFFE8B86AL)
    val down = StatusInk(0xFFB3261EL, 0xFFF48C84L)
    val unknown = StatusInk(0xFF565760L, 0xFFA3A4ABL)
    const val LIGHT_SURFACE = 0xFFFBFBFCL
    const val DARK_SURFACE = 0xFF141518L
}

fun relativeLuminance(argb: Long): Double {
    fun channel(bits: Int): Double {
        val value = bits / 255.0
        return if (value <= 0.03928) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
    }
    val color = argb.toInt()
    val r = channel((color shr 16) and 0xFF)
    val g = channel((color shr 8) and 0xFF)
    val b = channel(color and 0xFF)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

fun contrastRatio(foreground: Long, background: Long): Double {
    val lighter = maxOf(relativeLuminance(foreground), relativeLuminance(background))
    val darker = minOf(relativeLuminance(foreground), relativeLuminance(background))
    return (lighter + 0.05) / (darker + 0.05)
}

fun asOfLabel(epochMs: Long?, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
    if (epochMs == null) return ""
    val time = java.time.Instant.ofEpochMilli(epochMs).atZone(zone).toLocalTime()
    return "as of %02d:%02d".format(time.hour, time.minute)
}

class WidgetPushClock(var lastAt: Long = 0L, var lastHash: Int = 0, var pushes: Int = 0)

fun pushWidget(clock: WidgetPushClock, now: Long, hash: Int, force: Boolean, push: () -> Unit): Boolean {
    if (!force && !shouldPushWidget(now, clock.lastAt, hash, clock.lastHash)) return false
    clock.lastAt = now
    clock.lastHash = hash
    clock.pushes += 1
    push()
    return true
}
