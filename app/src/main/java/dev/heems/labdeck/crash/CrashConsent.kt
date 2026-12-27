package dev.heems.labdeck.crash

import android.annotation.SuppressLint
import android.content.Context

/** Separate from DataStore so Application.onCreate can read it without waiting. */
class CrashConsent(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("crash_consent", Context.MODE_PRIVATE)

    fun enabled(): Boolean = prefs.getBoolean("enabled", false)

    fun consentedAt(): Long = prefs.getLong("at", 0L)

    @SuppressLint("ApplySharedPref")
    fun set(enabled: Boolean, nowMs: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putBoolean("enabled", enabled)
            .putLong("at", if (enabled) nowMs else 0L)
            .commit()
    }

    @SuppressLint("ApplySharedPref")
    fun clear() {
        prefs.edit().clear().commit()
    }
}
