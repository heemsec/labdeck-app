package dev.heems.labdeck.security

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionLockTest {
    @After
    fun reset() {
        SessionLock.resetForTest()
    }

    @Test
    fun backgroundTimeoutBlocksTilesAndWidgetSetup() {
        var enabled = true
        SessionLock.enabledNow = { enabled }
        SessionLock.timeoutNow = { 5 * 60_000L }
        SessionLock.unlock()
        assertFalse(SessionLock.blocks(1_000))
        SessionLock.onStop(1_000)
        assertFalse(SessionLock.blocks(1_000 + 60_000))
        assertTrue(SessionLock.blocks(1_000 + 5 * 60_000))
    }

    @Test
    fun turningTheLockOnIsReadLive() {
        var enabled = false
        SessionLock.enabledNow = { enabled }
        SessionLock.unlock()
        assertFalse(SessionLock.blocks(0))
        enabled = true
        SessionLock.onScreenOff()
        assertTrue(SessionLock.blocks(0))
    }

    @Test
    fun aFailedSettingsReadStaysLocked() {
        SessionLock.enabledNow = { error("settings unavailable") }
        SessionLock.unlock()
        assertTrue(SessionLock.blocks(0))
    }
}
