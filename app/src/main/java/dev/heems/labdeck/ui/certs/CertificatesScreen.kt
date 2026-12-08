package dev.heems.labdeck.ui.certs

import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.data.CertPinEntity
import dev.heems.labdeck.ui.LocalAppContainer
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import java.util.Collections
import java.util.WeakHashMap

@Composable
fun CertificatesScreen(highlightHost: String?, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val pins by container.pins.snapshot.collectAsState()
    val scope = rememberCoroutineScope()
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = onClose) { Text("Close") }
        Text("Certificates", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Pins stay on this phone. Removing one asks again the next time that host is opened.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (pins.isEmpty()) Text("No certificates saved yet.")
        pins.values.sortedBy { it.host }.forEach { pin ->
            val marked = highlightHost != null && pin.host.equals(highlightHost, ignoreCase = true)
            Text(pinLine(pin), color = if (marked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            TextButton(onClick = {
                scope.launch {
                    container.pins.remove(dev.heems.labdeck.net.tls.HostKey.of(pin.host, pin.port))
                    WebViewSsl.forget()
                }
            }) { Text("Remove ${pin.host}") }
        }
    }
}

fun pinLine(pin: CertPinEntity): String = "${pin.host}:${pin.port}  ${pin.mode}"

object WebViewSsl {
    private val views = Collections.newSetFromMap(WeakHashMap<WebView, Boolean>())

    fun track(webView: WebView) {
        views.add(webView)
    }

    fun forget() {
        views.forEach { view -> runCatching { view.clearSslPreferences() } }
    }
}
