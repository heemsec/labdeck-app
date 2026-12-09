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
        var closed: Boolean = false
        var pageUrl: String? = null
        var hooks: Hooks = Hooks()
    }

    private val slots = LinkedHashMap<String, Slot>(16, 0.75f, true)

    fun slot(id: String): Slot = slots.getOrPut(id) { Slot() }

    fun obtain(id: String, activity: Context, pageUrl: String, create: (Context) -> WebView): WebView {
        val slot = slot(id)
        if (slot.pageUrl != null && slot.pageUrl != pageUrl) {
            destroyView(slot)
            slot.loaded = false
            slot.phase = BrowserPhase.Checking
        }
        slot.pageUrl = pageUrl
        slot.closed = false
        val existing = slot.webView
        if (existing != null) {
            (existing.parent as? ViewGroup)?.removeView(existing)
            slot.wrapper?.baseContext = activity
            existing.onResume()
            existing.resumeTimers()
            evict(id)
            return existing
        }
        val wrapper = MutableContextWrapper(activity.applicationContext)
        wrapper.baseContext = activity
        slot.wrapper = wrapper
        return create(wrapper).also {
            slot.webView = it
            evict(id)
        }
    }

    fun detach(id: String) {
        val slot = slots[id] ?: return
        val view = slot.webView ?: return
        (view.parent as? ViewGroup)?.removeView(view)
        view.onPause()
        slot.wrapper?.baseContext = view.context.applicationContext
    }

    /** The browser was closed. The next open runs the certificate check again. */
    fun close(id: String) {
        val slot = slots[id] ?: return
        slot.closed = true
        slot.phase = BrowserPhase.Checking
        slot.webView?.onPause()
        if (slots.values.none { it.webView != null && !it.closed }) {
            slot.webView?.pauseTimers()
        }
    }

    fun pauseInBackground() {
        slots.values.forEach { slot -> slot.webView?.onPause() }
        slots.values.firstOrNull { it.webView != null }?.webView?.pauseTimers()
    }

    fun resumeOpen() {
        val open = slots.values.filter { it.webView != null && !it.closed }
        if (open.isEmpty()) return
        open.forEach { it.webView?.onResume() }
        open.first().webView?.resumeTimers()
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
