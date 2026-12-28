package dev.heems.labdeck.display

import dev.heems.labdeck.checks.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayModeTest {
    @Test
    fun allClearWhenEveryServiceIsUp() {
        val health = displayHealth(listOf(Status.UP, Status.UP, Status.UP))
        assertTrue(health.allClear)
        assertEquals("All clear", displayHealthBanner(health, away = false, permissionOff = false, sample = false))
    }

    @Test
    fun bannerNamesDownAndDegradedCounts() {
        val health = displayHealth(listOf(Status.DOWN, Status.SLOW, Status.UP, Status.UNKNOWN, Status.UP))
        assertEquals(1, health.down)
        assertEquals(1, health.degraded)
        assertEquals(
            "1 down · 1 degraded · 1 unknown",
            displayHealthBanner(health, away = false, permissionOff = false, sample = false),
        )
    }

    @Test
    fun sampleAndAwayBannersStayLabeled() {
        val health = displayHealth(listOf(Status.UP, Status.DOWN, Status.SLOW, Status.UNKNOWN, Status.UP))
        assertEquals(
            "Sample display · 1 down · 1 degraded · 1 unknown",
            displayHealthBanner(health, away = false, permissionOff = false, sample = true),
        )
        assertEquals(
            "Away · 1 down · 1 degraded · 1 unknown",
            displayHealthBanner(health, away = true, permissionOff = false, sample = false),
        )
        assertEquals(
            "Local network access is off · 1 down · 1 degraded · 1 unknown",
            displayHealthBanner(health, away = false, permissionOff = true, sample = false),
        )
    }

    @Test
    fun keepScreenOnFollowsPlugLockAndPolicy() {
        assertFalse(shouldKeepScreenOn(displayOpen = false, locked = false, DisplayKeepAwake.ALWAYS, pluggedIn = true))
        assertFalse(shouldKeepScreenOn(displayOpen = true, locked = true, DisplayKeepAwake.ALWAYS, pluggedIn = true))
        assertTrue(shouldKeepScreenOn(displayOpen = true, locked = false, DisplayKeepAwake.WHILE_PLUGGED_IN, pluggedIn = true))
        assertFalse(shouldKeepScreenOn(displayOpen = true, locked = false, DisplayKeepAwake.WHILE_PLUGGED_IN, pluggedIn = false))
        assertTrue(shouldKeepScreenOn(displayOpen = true, locked = false, DisplayKeepAwake.ALWAYS, pluggedIn = false))
        assertFalse(shouldKeepScreenOn(displayOpen = true, locked = false, DisplayKeepAwake.NEVER, pluggedIn = true))
    }

    @Test
    fun defaultKeepAwakeIsWhilePluggedIn() {
        assertEquals(DisplayKeepAwake.WHILE_PLUGGED_IN, DisplayKeepAwake.parse(null))
        assertEquals(DisplayKeepAwake.WHILE_PLUGGED_IN, DisplayKeepAwake.parse("nope"))
        assertEquals(DisplayKeepAwake.ALWAYS, DisplayKeepAwake.parse("ALWAYS"))
    }

    @Test
    fun refreshPausesWhenAwayLockedSampleOrNoPermission() {
        assertTrue(
            displayRefreshAllowed(
                displayOpen = true,
                locked = false,
                demoMode = false,
                intervalSeconds = 30,
                atHome = true,
                vpn = false,
                permitted = true,
                appVisible = true,
            ),
        )
        assertFalse(
            displayRefreshAllowed(true, locked = true, demoMode = false, 30, atHome = true, vpn = false, permitted = true, appVisible = true),
        )
        assertFalse(
            displayRefreshAllowed(true, locked = false, demoMode = true, 30, atHome = true, vpn = false, permitted = true, appVisible = true),
        )
        assertFalse(
            displayRefreshAllowed(true, locked = false, demoMode = false, 30, atHome = false, vpn = false, permitted = true, appVisible = true),
        )
        assertFalse(
            displayRefreshAllowed(true, locked = false, demoMode = false, 30, atHome = true, vpn = false, permitted = false, appVisible = true),
        )
        assertTrue(
            displayRefreshAllowed(true, locked = false, demoMode = false, 30, atHome = false, vpn = true, permitted = false, appVisible = true),
        )
        assertFalse(
            displayRefreshAllowed(true, locked = false, demoMode = false, 0, atHome = true, vpn = false, permitted = true, appVisible = true),
        )
        assertFalse(
            displayRefreshAllowed(true, locked = false, demoMode = false, 30, atHome = true, vpn = false, permitted = true, appVisible = false),
        )
    }

    @Test
    fun gridUsesFewerColumnsOnNarrowOrLargeFontWindows() {
        assertEquals(1, displayGridColumns(320f, 1f))
        assertEquals(2, displayGridColumns(600f, 1f))
        assertEquals(3, displayGridColumns(900f, 1f))
        assertEquals(4, displayGridColumns(1280f, 1f))
        assertEquals(1, displayGridColumns(411f, 2f))
        assertEquals(2, displayGridColumns(1280f, 2f))
    }

    @Test
    fun pixelShiftStaysSmallAndOffWhenDisabled() {
        assertEquals(0 to 0, displayPixelShift(3, enabled = false))
        val shifted = displayPixelShift(1, enabled = true)
        assertTrue(kotlin.math.abs(shifted.first) <= 6)
        assertTrue(kotlin.math.abs(shifted.second) <= 6)
    }

    @Test
    fun refreshIntervalFallsBackToThirtySeconds() {
        assertEquals(30, displayRefreshSeconds(30))
        assertEquals(0, displayRefreshSeconds(0))
        assertEquals(30, displayRefreshSeconds(12))
    }
}
