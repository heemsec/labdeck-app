package dev.heems.labdeck.ui.browser

import android.content.Context
import android.content.MutableContextWrapper
import android.view.ViewGroup
import android.webkit.WebView
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.TrustDecision

/**
 * One WebView per open service, kept by the activity ViewModel so a configuration
 * change reuses it. The view is created with a [MutableContextWrapper] whose base
 * is the activity only while the view is attached.
 */
class BrowserSessions(private val maxLive: Int = 3) {
    class Hooks(
        val autoAcceptSameKey: () -> Boolean = { false },
        val onNavigationBlocked: (String, String) -> Unit = { _, _ -> },
        val onTrust: (HostKey, TrustDecision, Boolean) -> Unit = { _, _, _ -> },
        val onRenewed: (TrustDecision.RenewedSameKey) -> Unit = {},
        val mainFrame: () -> HostKey? = { null },
    )

    class Slot {
        var webView: WebView? = null
        var wrapper: MutableContextWrapper? = null
        var loaded: Boolean = false
        var phase: BrowserPhase = BrowserPhase.Checking
        var pageUrl: String? = null
        var hooks: Hooks = Hooks()
    }

    private val slots = LinkedHashMap<String, Slot>(16, 0.75f, true)

    /** The browser the shell is showing. A dispose while this still matches is a pane move, not a close. */
    @Volatile
    var visibleId: String? = null

    internal var timerResumes: Int = 0

    fun slot(id: String): Slot = slots.getOrPut(id) { Slot() }

    fun obtain(id: String, activity: Context, pageUrl: String, create: (Context) -> WebView): WebView {
        val slot = slot(id)
        if (slot.pageUrl != null && slot.pageUrl != pageUrl) {
            destroyView(slot)
            slot.loaded = false
            slot.phase = BrowserPhase.Checking
        }
        slot.pageUrl = pageUrl
        val existing = slot.webView
        if (existing != null) {
            (existing.parent as? ViewGroup)?.removeView(existing)
            slot.wrapper?.baseContext = activity
            resume(existing)
            evict(id)
            return existing
        }
        val wrapper = MutableContextWrapper(activity.applicationContext)
        wrapper.baseContext = activity
        slot.wrapper = wrapper
        return create(wrapper).also {
            slot.webView = it
            resume(it)
            evict(id)
        }
    }

    /** The screen left composition. A pane move keeps the visible view. Closing destroys it. */
    fun screenGone(id: String) {
        if (visibleId == id) return
        destroy(id)
    }

    /** A resize keeps the open page and drops every other one, so a closed page is not left paused. */
    fun retainVisible() {
        val keep = visibleId
        slots.keys.toList().filter { it != keep }.forEach { destroy(it) }
    }

    fun detach(id: String) {
        val slot = slots[id] ?: return
        val view = slot.webView ?: return
        (view.parent as? ViewGroup)?.removeView(view)
        view.onPause()
        slot.hooks = Hooks()
        slot.wrapper?.baseContext = view.context.applicationContext
    }

    fun prepareReload(id: String) {
        slots[id]?.loaded = false
    }

    private fun resume(view: WebView) {
        timerResumes += 1
        view.onResume()
        view.resumeTimers()
    }

    fun pauseInBackground() {
        slots.values.forEach { slot -> slot.webView?.onPause() }
        slots.values.firstOrNull { it.webView != null }?.webView?.pauseTimers()
    }

    fun resumeOpen() {
        val open = listOfNotNull(visibleId?.let { slots[it] }).filter { it.webView != null }
        if (open.isEmpty()) return
        open.forEach { slot -> slot.webView?.let { resume(it) } }
    }

    fun webViews(): List<WebView> = slots.values.mapNotNull { it.webView }

    fun invalidate(id: String) {
        destroy(id)
    }

    fun destroy(id: String) {
        slots.remove(id)?.let { destroyView(it) }
    }

    fun destroyAll() {
        slots.keys.toList().forEach { destroy(it) }
    }

    private fun destroyView(slot: Slot) {
        slot.webView?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
        slot.webView = null
        slot.wrapper = null
        slot.loaded = false
    }

    private fun evict(keep: String) {
        while (slots.values.count { it.webView != null } > maxLive) {
            val eldest = slots.entries.firstOrNull { it.key != keep && it.value.webView != null } ?: return
            destroy(eldest.key)
        }
    }
}

/** The activity ViewModel publishes the sessions erase and delete should use. */
object BrowserSessionRegistry {
    @Volatile
    var current: BrowserSessions? = null
}
