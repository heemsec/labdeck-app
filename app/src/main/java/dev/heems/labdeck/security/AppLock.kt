package dev.heems.labdeck.security

/** Privacy gate. The app starts locked. Background time uses a monotonic clock. */
class AppLock(
    private val enabled: () -> Boolean,
    private val timeoutMs: () -> Long = { 5 * 60_000 },
) {
    var locked: Boolean = true
        private set
    private var backgroundAt: Long? = null

    fun onStart(nowMs: Long) {
        if (!enabled()) {
            locked = false
            backgroundAt = null
            return
        }
        val left = backgroundAt
        if (left == null || nowMs - left >= timeoutMs()) locked = true
    }

    fun onStop(nowMs: Long) {
        backgroundAt = nowMs
    }

    fun onScreenOff() {
        if (enabled()) locked = true
    }

    fun unlock() {
        locked = false
        backgroundAt = null
    }
}
