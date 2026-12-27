package dev.heems.labdeck.security

/** Process-wide lock state. The app starts locked and never restores an unlocked state. */
object SessionLock {
    @Volatile var enabled: Boolean = false
    @Volatile var locked: Boolean = true

    fun blocks(): Boolean = enabled && locked
}
