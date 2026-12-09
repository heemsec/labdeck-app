package dev.heems.labdeck.ui.browser

import android.view.ViewGroup
import android.webkit.WebView

/**
 * One WebView per open service. A pane change reparents that instance instead of loading the page again.
 */
class BrowserSessions {
    class Slot {
        var webView: WebView? = null
        var loaded: Boolean = false
        var phase: BrowserPhase = BrowserPhase.Checking
    }

    private val slots = LinkedHashMap<String, Slot>()

    fun slot(id: String): Slot = slots.getOrPut(id) { Slot() }

    fun obtain(id: String, create: () -> WebView): WebView {
        val slot = slot(id)
        val existing = slot.webView
        if (existing != null) {
            (existing.parent as? ViewGroup)?.removeView(existing)
            return existing
        }
        return create().also { slot.webView = it }
    }

    fun webViews(): List<WebView> = slots.values.mapNotNull { it.webView }

    fun destroy(id: String) {
        slots.remove(id)?.webView?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
    }

    fun destroyAll() {
        slots.keys.toList().forEach { destroy(it) }
    }
}
