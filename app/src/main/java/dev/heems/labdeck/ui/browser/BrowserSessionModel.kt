package dev.heems.labdeck.ui.browser

import android.app.Application
import androidx.lifecycle.AndroidViewModel

/** Survives a configuration change and is cleared when the activity is finished. */
class BrowserSessionModel(app: Application) : AndroidViewModel(app) {
    val sessions = BrowserSessions()

    init {
        BrowserSessionRegistry.current = sessions
    }

    override fun onCleared() {
        if (BrowserSessionRegistry.current === sessions) BrowserSessionRegistry.current = null
        sessions.destroyAll()
    }
}
