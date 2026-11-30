package dev.heems.labdeck.checks

enum class Status {
    UP,
    SLOW,
    DOWN,
    UNKNOWN,
}

data class StatusDecision(
    val status: Status,
    val streak: Int,
    val error: String?,
)

object StatusRules {
    fun decide(
        previous: Status?,
        streak: Int,
        success: Boolean,
        latencyMs: Long,
        slowThresholdMs: Long,
        atHome: Boolean,
    ): StatusDecision {
        if (!atHome) return StatusDecision(Status.UNKNOWN, 0, "Away")
        if (!success) {
            val nextStreak = streak + 1
            if (nextStreak >= 2) return StatusDecision(Status.DOWN, nextStreak, "No reply")
            val held = previous?.takeIf { it == Status.UP || it == Status.SLOW } ?: Status.UNKNOWN
            return StatusDecision(held, nextStreak, "No reply")
        }
        val status = if (latencyMs > slowThresholdMs) Status.SLOW else Status.UP
        return StatusDecision(status, 0, null)
    }
}
