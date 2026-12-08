package dev.heems.labdeck.ui.shortcuts

import android.content.Intent

const val ACTION_RECHECK = "dev.heems.labdeck.RECHECK"
const val ACTION_OPEN_SERVICE = "dev.heems.labdeck.OPEN_SERVICE"
const val ACTION_OPEN_DESTINATION = "dev.heems.labdeck.OPEN_DESTINATION"
const val EXTRA_SERVICE_ID = "dev.heems.labdeck.SERVICE_ID"
const val EXTRA_DESTINATION = "dev.heems.labdeck.DESTINATION"

private val SERVICE_ID = Regex("^[A-Za-z0-9._:-]{1,80}$")
private val DESTINATIONS = setOf("Dashboard", "Services", "Devices", "Tools", "Settings")

sealed interface Entry {
    data object Recheck : Entry
    data class OpenService(val id: String) : Entry
    data class Destination(val name: String) : Entry
}

object EntryParser {
    fun parse(intent: Intent?): Entry? {
        if (intent == null) return null
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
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

/** Holds one shortcut entry until the activity is ready. Entries expire after 120 seconds. */
object PendingEntryStore {
    const val TTL_MS = 120_000L
    private var held: Pair<Entry, Long>? = null

    fun hold(entry: Entry, now: Long = System.currentTimeMillis()) {
        held = entry to now
    }

    fun take(now: Long = System.currentTimeMillis()): Entry? {
        val current = held ?: return null
        if (now - current.second > TTL_MS) {
            held = null
            return null
        }
        held = null
        return current.first
    }

    fun drop() {
        held = null
    }
}
