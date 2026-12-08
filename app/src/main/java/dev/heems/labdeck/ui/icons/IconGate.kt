package dev.heems.labdeck.ui.icons

import dev.heems.labdeck.net.EvalMode
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.tls.HostKey

/**
 * A cached icon is kept only when the page that produced it is the service itself and LanGate allows that host.
 */
fun iconCaptureAllowed(pageUrl: String?, serviceUrl: String, gate: LanGate): Boolean {
    if (pageUrl.isNullOrBlank()) return false
    val page = HostKey.from(pageUrl) ?: return false
    val service = HostKey.from(serviceUrl) ?: return false
    if (!page.host.equals(service.host, ignoreCase = true) || page.port != service.port) return false
    return gate.decide(pageUrl, EvalMode.WEBVIEW_PREFLIGHT, asUrl = true).allowed
}
