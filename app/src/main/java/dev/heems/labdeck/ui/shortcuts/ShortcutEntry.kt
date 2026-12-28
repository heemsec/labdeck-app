package dev.heems.labdeck.ui.shortcuts

import android.content.Intent
import java.util.UUID

const val ACTION_RECHECK = "dev.heems.labdeck.RECHECK"
const val ACTION_OPEN_SERVICE = "dev.heems.labdeck.OPEN_SERVICE"
const val ACTION_OPEN_DESTINATION = "dev.heems.labdeck.OPEN_DESTINATION"
const val EXTRA_SERVICE_ID = "dev.heems.labdeck.SERVICE_ID"
const val EXTRA_DESTINATION = "dev.heems.labdeck.DESTINATION"
const val EXTRA_INTERNAL_TOKEN = "dev.heems.labdeck.INTERNAL_TOKEN"

private val SERVICE_ID = Regex("^[A-Za-z0-9._:-]{1,80}$")
private val DESTINATIONS = setOf("Dashboard", "Services", "Devices", "Tools", "Settings")

sealed interface Entry {
    data object Recheck : Entry
    data class OpenService(val id: String) : Entry
    data class Destination(val name: String) : Entry
    data class OpenHistory(val id: String) : Entry
    data class OpenCert(val host: String) : Entry
    data class OpenDiagnose(val id: String) : Entry
    data object OpenDashboard : Entry
}

object EntryParser {
    fun parse(intent: Intent?): Entry? {
        if (intent == null) return null
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
        val history = intent.getStringExtra("dev.heems.labdeck.OPEN_HISTORY")
        if (history != null && SERVICE_ID.matches(history)) return Entry.OpenHistory(history)
        val diagnose = intent.getStringExtra("dev.heems.labdeck.OPEN_DIAGNOSE")
        if (diagnose != null && SERVICE_ID.matches(diagnose)) return Entry.OpenDiagnose(diagnose)
        if (intent.getBooleanExtra("dev.heems.labdeck.OPEN_DASHBOARD", false)) return Entry.OpenDashboard
        val cert = intent.getStringExtra("dev.heems.labdeck.OPEN_CERT")
        if (!cert.isNullOrBlank() && cert.length <= 253 && cert.none { it.isWhitespace() }) return Entry.OpenCert(cert)
        return when (intent.action) {
            ACTION_RECHECK -> Entry.Recheck
            ACTION_OPEN_SERVICE -> {
                val id = intent.getStringExtra(EXTRA_SERVICE_ID) ?: return null
                if (!SERVICE_ID.matches(id)) return null
                Entry.OpenService(id)
            }
            ACTION_OPEN_DESTINATION -> {
                val name = intent.getStringExtra(EXTRA_DESTINATION) ?: return null
                if (name !in DESTINATIONS) return null
                Entry.Destination(name)
            }
            Intent.ACTION_VIEW -> {
                val host = intent.data?.host ?: return null
                if (host == "services") Entry.Destination("Services") else null
            }
            else -> null
        }
    }
}

/**
 * Holds one shortcut entry until the activity is ready. Entries expire after 120 seconds.
 * Only a launch that carries the token from [hold] is accepted. A plain or external launch calls [drop].
 * There is no app lock until Phase 7, so [drop] is the discard for those launches, not a cancelled unlock.
 */
object PendingEntryStore {
    const val TTL_MS = 120_000L
    private val lock = Any()
    private var held: Pair<Entry, Long>? = null
    private var token: String? = null

    fun hold(entry: Entry, now: Long = System.currentTimeMillis()): String = synchronized(lock) {
        val issued = UUID.randomUUID().toString()
        held = entry to now
        token = issued
        issued
    }

    fun matches(presented: String, now: Long = System.currentTimeMillis()): Boolean = synchronized(lock) {
        val current = held ?: return false
        if (presented != token || now - current.second > TTL_MS) return false
        true
    }

    fun launchAccepted(intent: Intent?): Boolean {
        val presented = intent?.getStringExtra(EXTRA_INTERNAL_TOKEN) ?: return false
        return matches(presented)
    }

    fun take(now: Long = System.currentTimeMillis()): Entry? = synchronized(lock) {
        val current = held ?: return null
        if (now - current.second > TTL_MS) {
            held = null
            token = null
            return null
        }
        held = null
        token = null
        current.first
    }

    fun drop() = synchronized(lock) {
        held = null
        token = null
    }
}
