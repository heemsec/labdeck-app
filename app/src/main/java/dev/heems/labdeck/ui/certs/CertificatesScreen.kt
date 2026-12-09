package dev.heems.labdeck.ui.certs

import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    var pending by remember { mutableStateOf<CertPinEntity?>(null) }
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = onClose) { Text("Close") }
        Text("Certificates", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Pins stay on this phone. Removing one asks again the next time that host is opened.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (pins.isEmpty()) Text("No certificates saved yet.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(pins.values.sortedBy { it.host }, key = { "${it.host}:${it.port}" }) { pin ->
                val marked = highlightHost != null && pin.host.equals(highlightHost, ignoreCase = true)
                Text(pinLine(pin), color = if (marked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                TextButton(onClick = { pending = pin }) { Text("Remove ${pin.host}") }
            }
        }
    }
    pending?.let { pin ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Remove ${pin.host}") },
            text = { Text("The next visit asks for this certificate again.") },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    scope.launch {
                        container.pins.remove(dev.heems.labdeck.net.tls.HostKey.of(pin.host, pin.port))
                        WebViewSsl.forget(container.sessions)
                        WebViewSsl.clearProfiles(container.applicationContext, listOf("svc-${pin.host}"))
                    }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Keep") } },
        )
    }
}

fun pinLine(pin: CertPinEntity): String {
    val expiry = pin.observedNotAfter ?: pin.notAfter
    val day = if (expiry <= 0L) "no expiry" else java.time.Instant.ofEpochMilli(expiry).toString().take(10)
    val fingerprint = (pin.certSha256 ?: pin.spkiSha256).orEmpty().take(16)
    return "${pin.host}:${pin.port}  ${pin.mode}\n${pin.subject}\n${pin.issuer}\n$fingerprint  $day"
}

object WebViewSsl {
    private val views = Collections.newSetFromMap(WeakHashMap<WebView, Boolean>())

    fun track(webView: WebView) {
        views.add(webView)
    }

    fun forget(sessions: dev.heems.labdeck.ui.browser.BrowserSessions? = null) {
        val targets = (views + sessions?.webViews().orEmpty()).distinct()
        targets.forEach { view -> runCatching { view.clearSslPreferences() } }
    }

    fun clearProfiles(context: android.content.Context, names: List<String>) {
        names.forEach { name ->
            runCatching {
                val view = WebView(context)
                if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.MULTI_PROFILE)) {
                    androidx.webkit.WebViewCompat.setProfile(view, name)
                }
                view.clearSslPreferences()
                view.destroy()
            }
        }
    }
}
