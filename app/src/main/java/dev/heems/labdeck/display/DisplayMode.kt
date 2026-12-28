package dev.heems.labdeck.display

import dev.heems.labdeck.checks.Status

enum class DisplayKeepAwake {
    WHILE_PLUGGED_IN,
    ALWAYS,
    NEVER,
    ;

    companion object {
        fun parse(raw: String?): DisplayKeepAwake =
            entries.firstOrNull { it.name == raw } ?: WHILE_PLUGGED_IN
    }
}

data class DisplayHealth(
    val down: Int,
    val degraded: Int,
    val unknown: Int,
    val up: Int,
    val total: Int,
) {
    val allClear: Boolean get() = total > 0 && down == 0 && degraded == 0 && unknown == 0
}

fun displayHealth(statuses: List<Status>): DisplayHealth = DisplayHealth(
    down = statuses.count { it == Status.DOWN },
    degraded = statuses.count { it == Status.SLOW },
    unknown = statuses.count { it == Status.UNKNOWN },
    up = statuses.count { it == Status.UP },
    total = statuses.size,
)

fun displayHealthBanner(
    health: DisplayHealth,
    away: Boolean,
    permissionOff: Boolean,
    sample: Boolean,
): String {
    val counts = when {
        health.total == 0 -> "No services"
        health.allClear -> "All clear"
        else -> buildList {
            if (health.down > 0) add("${health.down} down")
            if (health.degraded > 0) add("${health.degraded} degraded")
            if (health.unknown > 0) add("${health.unknown} unknown")
        }.joinToString(" · ")
    }
    val prefix = when {
        sample -> "Sample display"
        permissionOff -> "Local network access is off"
        away -> "Away"
        else -> null
    }
    return if (prefix == null) counts else "$prefix · $counts"
}

fun shouldKeepScreenOn(
    displayOpen: Boolean,
    locked: Boolean,
    policy: DisplayKeepAwake,
    pluggedIn: Boolean,
): Boolean {
    if (!displayOpen || locked) return false
    return when (policy) {
        DisplayKeepAwake.WHILE_PLUGGED_IN -> pluggedIn
        DisplayKeepAwake.ALWAYS -> true
        DisplayKeepAwake.NEVER -> false
    }
}

fun displayRefreshAllowed(
    displayOpen: Boolean,
    locked: Boolean,
    demoMode: Boolean,
    intervalSeconds: Int,
    atHome: Boolean,
    vpn: Boolean,
    permitted: Boolean,
    appVisible: Boolean,
): Boolean {
    if (!displayOpen || locked || demoMode || !appVisible) return false
    if (intervalSeconds <= 0) return false
    if (!permitted && !vpn) return false
    if (!atHome && !vpn) return false
    return true
}

fun displayRefreshSeconds(raw: Int): Int = when (raw) {
    0, 15, 30, 60 -> raw
    else -> 30
}

fun displayGridColumns(widthDp: Float, fontScale: Float): Int {
    val usable = widthDp / fontScale.coerceAtLeast(1f)
    return when {
        usable >= 1100f -> 4
        usable >= 760f -> 3
        usable >= 480f -> 2
        else -> 1
    }
}

fun displayPixelShift(tick: Int, enabled: Boolean): Pair<Int, Int> {
    if (!enabled) return 0 to 0
    val steps = listOf(0 to 0, 6 to 0, 6 to 6, 0 to 6, -6 to 6, -6 to 0, -6 to -6, 0 to -6)
    return steps[tick.mod(steps.size)]
}

fun displayStatusWord(status: Status): String = when (status) {
    Status.UP -> "Up"
    Status.SLOW -> "Slow"
    Status.DOWN -> "Down"
    Status.UNKNOWN -> "Unknown"
}

fun displayLatency(latencyMs: Long?): String = latencyMs?.let { "$it ms" } ?: "—"
