package dev.heems.labdeck

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import dev.heems.labdeck.ui.shortcuts.EntryParser
import dev.heems.labdeck.ui.shortcuts.PendingEntryStore

/**
 * Static shortcuts are launched with CLEAR_TASK. This activity absorbs that flag and
 * forwards only a destination or a service id to MainActivity.
 */
class ShortcutEntryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = (application as LabDeckApplication).container.settings.readNow()
        dev.heems.labdeck.security.applySecureWindow(window, saved.flagSecure, showingSecrets = false, lockOn = saved.appLock)
        val entry = EntryParser.parse(intent)
        if (entry != null) {
            val token = PendingEntryStore.hold(entry)
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(dev.heems.labdeck.ui.shortcuts.EXTRA_INTERNAL_TOKEN, token)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }
        finish()
    }
}
