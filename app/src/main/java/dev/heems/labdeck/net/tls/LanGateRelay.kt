package dev.heems.labdeck.net.tls

/**
 * Loopback WebSocket relay. Disabled until the on-device P-3 test passes on a Fold:
 * the WebView must answer proxy 407s, including WebSocket upgrades, through
 * onReceivedHttpAuthRequest. Shipping the proxy before that would open a loopback
 * port other apps could use to reach the LAN.
 */
object LanGateRelay {
    const val ENABLED_BY_DEFAULT = false

    fun status(userEnabled: Boolean): String = when {
        !ENABLED_BY_DEFAULT && !userEnabled ->
            "Off. The relay stays disabled until the on-device P-3 test passes."
        userEnabled && !ENABLED_BY_DEFAULT ->
            "The switch is saved, but this build still does not open the proxy."
        else -> "Running."
    }
}
