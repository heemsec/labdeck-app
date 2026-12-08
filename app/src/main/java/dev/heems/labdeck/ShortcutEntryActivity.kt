package dev.heems.labdeck

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import dev.heems.labdeck.ui.shortcuts.ACTION_OPEN_SERVICE
import dev.heems.labdeck.ui.shortcuts.EXTRA_SERVICE_ID
import dev.heems.labdeck.ui.shortcuts.Entry
import dev.heems.labdeck.ui.shortcuts.EntryParser
import dev.heems.labdeck.ui.shortcuts.PendingEntryStore

/**
 * Static shortcuts are launched with CLEAR_TASK. This activity absorbs that flag and
 * forwards only a destination or a service id to MainActivity.
 */
class ShortcutEntryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val entry = EntryParser.parse(intent)
        if (entry != null) {
            PendingEntryStore.hold(entry)
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(intent.action)
                    .apply {
                        (entry as? Entry.OpenService)?.id?.let { putExtra(EXTRA_SERVICE_ID, it) }
                        (entry as? Entry.Destination)?.name?.let {
                            putExtra(dev.heems.labdeck.ui.shortcuts.EXTRA_DESTINATION, it)
                        }
                        if (entry is Entry.Recheck) action = dev.heems.labdeck.ui.shortcuts.ACTION_RECHECK
                    }
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }
        finish()
    }
}
