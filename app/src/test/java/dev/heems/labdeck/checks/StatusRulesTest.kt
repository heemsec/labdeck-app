package dev.heems.labdeck.checks

import org.junit.Assert.assertEquals
import org.junit.Test

class StatusRulesTest {
    @Test
    fun firstFailureDoesNotBecomeDown() {
        val decision = StatusRules.decide(
            previous = Status.UP,
            streak = 0,
            success = false,
            latencyMs = 0,
            slowThresholdMs = 1_000,
            atHome = true,
        )
        assertEquals(Status.UP, decision.status)
        assertEquals(1, decision.streak)
    }

    @Test
    fun secondFailureBecomesDown() {
        val decision = StatusRules.decide(
            previous = Status.UP,
            streak = 1,
            success = false,
            latencyMs = 0,
            slowThresholdMs = 1_000,
            atHome = true,
        )
        assertEquals(Status.DOWN, decision.status)
        assertEquals(2, decision.streak)
    }

    @Test
    fun slowWhenOverThreshold() {
        val decision = StatusRules.decide(
            previous = null,
            streak = 0,
            success = true,
            latencyMs = 1_500,
            slowThresholdMs = 1_000,
            atHome = true,
        )
        assertEquals(Status.SLOW, decision.status)
        assertEquals(0, decision.streak)
    }

    @Test
    fun upWhenUnderThreshold() {
        val decision = StatusRules.decide(
            previous = Status.DOWN,
            streak = 2,
            success = true,
            latencyMs = 40,
            slowThresholdMs = 1_000,
            atHome = true,
        )
        assertEquals(Status.UP, decision.status)
    }

    @Test
    fun unknownWhenAway() {
        val decision = StatusRules.decide(
            previous = Status.UP,
            streak = 1,
            success = false,
            latencyMs = 0,
            slowThresholdMs = 1_000,
            atHome = false,
        )
        assertEquals(Status.UNKNOWN, decision.status)
        assertEquals(0, decision.streak)
    }
}
