package dev.heems.labdeck.crash

import android.content.Context
import androidx.core.content.edit

/** Separate from DataStore so Application.onCreate can read it without waiting. */
class CrashConsent(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("crash_consent", Context.MODE_PRIVATE)

    fun enabled(): Boolean = prefs.getBoolean("enabled", false)

    fun consentedAt(): Long = prefs.getLong("at", 0L)

    fun set(enabled: Boolean, nowMs: Long = System.currentTimeMillis()) {
        prefs.edit(commit = true) {
            putBoolean("enabled", enabled)
            putLong("at", if (enabled) nowMs else 0L)
        }
    }

    fun clear() {
        prefs.edit(commit = true) { clear() }
    }
}
