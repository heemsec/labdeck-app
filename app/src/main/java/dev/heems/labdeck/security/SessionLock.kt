package dev.heems.labdeck.security

import android.os.SystemClock

/**
 * One lock state for the activity, widget setup, and Quick Settings tiles.
 * The enabled flag and timeout are read live. A missing reader fails closed.
 */
object SessionLock {
    @Volatile var enabledNow: () -> Boolean = { true }
    @Volatile var timeoutNow: () -> Long = { 5 * 60_000L }
    @Volatile var clock: () -> Long = { SystemClock.elapsedRealtime() }

    @Volatile private var unlocked = false
    @Volatile private var backgroundAt: Long? = null

    fun blocks(nowMs: Long = clock()): Boolean {
        val enabled = runCatching { enabledNow() }.getOrElse { return true }
        if (!enabled) return false
        if (!unlocked) return true
        val left = backgroundAt ?: return false
        val timeout = runCatching { timeoutNow() }.getOrDefault(0L)
        return nowMs - left >= timeout
    }

    fun onStart(nowMs: Long = clock()) {
        if (blocks(nowMs)) unlocked = false
        backgroundAt = null
    }

    fun onStop(nowMs: Long = clock()) {
        backgroundAt = nowMs
    }

    fun onScreenOff() {
        if (runCatching { enabledNow() }.getOrDefault(true)) unlocked = false
    }

    fun unlock() {
        unlocked = true
        backgroundAt = null
    }

    fun resetForTest() {
        enabledNow = { true }
        timeoutNow = { 5 * 60_000L }
        clock = { 0L }
        unlocked = false
        backgroundAt = null
    }
}
