package dev.heems.labdeck.ui.browser

import android.content.Intent
import androidx.core.net.toUri
import android.webkit.WebView
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.heems.labdeck.data.CertPinEntity
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.tls.CertProbe
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.ObservedCert
import dev.heems.labdeck.net.tls.PinMode
import dev.heems.labdeck.net.tls.TrustDecision
import dev.heems.labdeck.net.tls.TrustEvaluator
import dev.heems.labdeck.net.tls.formatFingerprint
import dev.heems.labdeck.security.pin.PinRepository
import dev.heems.labdeck.ui.theme.LabDeckTheme
import dev.heems.labdeck.ui.theme.LabDeckThemeMode
import dev.heems.labdeck.ui.theme.LabDeckType
import kotlinx.coroutines.launch

@Composable
fun BrowserScreen(
    service: ServiceEntity,
    gate: LanGate,
    pins: PinRepository,
    evaluator: TrustEvaluator,
    probe: CertProbe,
    autoAcceptSameKey: Boolean,
    onRenewed: (String) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var phase by remember(service.id) { mutableStateOf<BrowserPhase>(BrowserPhase.Checking) }
    var blockedUrl by remember { mutableStateOf<String?>(null) }
    val key = HostKey.from(service.url)
    Column(Modifier.fillMaxSize()) {
        BrowserBar(title = service.name, lock = phase.lockText(), onClose = onClose)
        when (val current = phase) {
            BrowserPhase.Checking -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Checking certificate…", modifier = Modifier.padding(16.dp))
                LaunchedEffect(service.id) {
                    phase = openPhase(service, key, gate, pins, evaluator, probe, autoAcceptSameKey, onRenewed)
                }
            }
            is BrowserPhase.Page -> AndroidView(
                factory = { context ->
                    WebView(context).apply {
                        configureWebView(
                            this,
                            service.id,
                            BrowserClient(
                                gate, pins, evaluator, { autoAcceptSameKey },
                                onBlocked = { _, _ -> },
                                onNavigationBlocked = { blockedUrl = it },
                                onTrust = { phase = BrowserPhase.Mismatch(it) },
                                onRenewed = { decision ->
                                    scope.launch {
                                        pins.renew(decision)
                                        onRenewed(decision.pin.host)
                                    }
                                },
                            ),
                        )
                        loadUrl(service.url)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            is BrowserPhase.Approve -> TofuSheet(
                observed = current.decision.observed,
                host = key?.value ?: service.url,
                onTrust = {
                    scope.launch {
                        if (key != null) pins.approve(key, current.decision.observed, PinMode.LEAF, current.decision.expired)
                        phase = BrowserPhase.Page
                    }
                },
                onCancel = onClose,
            )
            is BrowserPhase.Mismatch -> MismatchPane(
                decision = current.decision,
                onReject = onClose,
                onApprove = {
                    val mismatch = current.decision as? TrustDecision.Mismatch ?: return@MismatchPane
                    scope.launch {
                        if (key != null) pins.repin(key, mismatch.observed)
                        phase = BrowserPhase.Page
                    }
                },
            )
            is BrowserPhase.Blocked -> BlockedLinkPane(url = current.url, reason = current.reason)
            is BrowserPhase.Failed -> Text(current.message, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
        }
        blockedUrl?.let { url ->
            BlockedLinkPane(url = url, reason = "BLOCKED_NOT_PRIVATE")
        }
    }
}

private suspend fun openPhase(
    service: ServiceEntity,
    key: HostKey?,
    gate: LanGate,
    pins: PinRepository,
    evaluator: TrustEvaluator,
    probe: CertProbe,
    autoAcceptSameKey: Boolean,
    onRenewed: (String) -> Unit,
): BrowserPhase {
    val decision = gate.decide(service.url, asUrl = true)
    if (!decision.allowed) return BrowserPhase.Blocked(service.url, decision.reason)
    if (key == null || service.url.startsWith("http://")) return BrowserPhase.Page
    return when (val handshake = probe.handshake(key)) {
        is dev.heems.labdeck.net.tls.ProbeResult.Blocked -> BrowserPhase.Blocked(service.url, handshake.reason)
        is dev.heems.labdeck.net.tls.ProbeResult.Failed -> BrowserPhase.Failed(handshake.message)
        is dev.heems.labdeck.net.tls.ProbeResult.Ok -> when (
            val trust = evaluator.evaluate(key, pins.peek(key), handshake.chain)
        ) {
            is TrustDecision.Trusted -> BrowserPhase.Page
            is TrustDecision.NeedsApproval -> BrowserPhase.Approve(trust)
            is TrustDecision.RenewedSameKey -> if (autoAcceptSameKey) {
                pins.renew(trust)
                onRenewed(trust.pin.host)
                BrowserPhase.Page
            } else {
                BrowserPhase.Mismatch(TrustDecision.Mismatch(trust.pin, trust.observed, true, dev.heems.labdeck.net.tls.MismatchReason.DIFFERENT_CERT))
            }
            is TrustDecision.Mismatch -> BrowserPhase.Mismatch(trust)
        }
    }
}

sealed interface BrowserPhase {
    data object Checking : BrowserPhase
    data object Page : BrowserPhase
    data class Approve(val decision: TrustDecision.NeedsApproval) : BrowserPhase
    data class Mismatch(val decision: TrustDecision) : BrowserPhase
    data class Blocked(val url: String, val reason: String) : BrowserPhase
    data class Failed(val message: String) : BrowserPhase
    fun lockText(): String = when (this) {
        is Mismatch -> "Certificate changed"
        is Blocked -> "Blocked"
        is Page -> "Locked"
        else -> "Checking"
    }
}

@Composable
fun BrowserBar(title: String, lock: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onClose) { Text("Close") }
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(lock, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun TofuSheet(observed: ObservedCert, host: String, onTrust: () -> Unit, onCancel: () -> Unit) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Trust this certificate?", style = MaterialTheme.typography.headlineSmall)
        Text(host, style = LabDeckType.dataMedium)
        Text(observed.subject)
        Text(observed.issuer, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (observed.certSha256.isNotBlank()) Text(formatFingerprint(observed.certSha256), style = LabDeckType.dataSmall)
        Button(onClick = onTrust, modifier = Modifier.fillMaxWidth()) { Text("Trust and continue") }
        TextButton(onClick = onCancel) { Text("Cancel") }
    }
}

@Composable
fun MismatchPane(decision: TrustDecision, onReject: () -> Unit, onApprove: () -> Unit) {
    val mismatch = decision as? TrustDecision.Mismatch
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Certificate changed", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.error)
        Text(if (mismatch?.sameKey == true) "Same key, likely a renewal" else "New key")
        mismatch?.let {
            Text("Approved", style = MaterialTheme.typography.titleSmall)
            Text(formatOrRaw(it.pin.certSha256), style = LabDeckType.dataSmall)
            Text("Now presented", style = MaterialTheme.typography.titleSmall)
            Text(formatOrRaw(it.observed.certSha256), style = LabDeckType.dataSmall)
        }
        Button(onClick = onReject) { Text("Reject") }
        OutlinedButton(onClick = onApprove) { Text("Approve") }
    }
}

@Composable
fun BlockedLinkPane(url: String, reason: String) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Blocked", style = MaterialTheme.typography.headlineSmall)
        Text(url, style = LabDeckType.dataSmall)
        Text(reason, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(url)) }) { Text("Copy link") }
        if (!confirm) {
            TextButton(onClick = { confirm = true }) { Text("Open in system browser") }
        } else {
            Text("Open this link outside LabDeck?")
            Button(onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { Text("Open") }
        }
    }
}

@Composable
fun CertPanel(pin: CertPinEntity?, host: String, onRepin: () -> Unit, onRemove: () -> Unit) {
    Column(Modifier.padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Certificate", style = MaterialTheme.typography.headlineSmall)
        Text(host, style = LabDeckType.dataMedium)
        Text(if (pin == null) "Not pinned" else "Pinned")
        pin?.let {
            Text(it.subject)
            Text(it.issuer, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatOrRaw(it.certSha256), style = LabDeckType.dataSmall)
            TextButton(onClick = onRepin) { Text("Re-pin") }
            TextButton(onClick = onRemove) { Text("Remove pin") }
        }
    }
}

private fun formatOrRaw(hex: String?): String = hex?.takeIf { it.length >= 64 }?.let(::formatFingerprint) ?: hex.orEmpty()

@Preview(name = "Browser chrome", widthDp = 390, showBackground = true, backgroundColor = 0xFF0F1012)
@Composable
private fun BrowserChromePreview() {
    LabDeckTheme(LabDeckThemeMode.Dark) {
        Column {
            BrowserBar("Router", "Certificate changed", {})
            MismatchPane(
                TrustDecision.Mismatch(
                    pin = samplePin("AA".repeat(32)),
                    observed = sampleObserved("BB".repeat(32)),
                    sameKey = false,
                    reason = dev.heems.labdeck.net.tls.MismatchReason.DIFFERENT_CERT,
                ),
                onReject = {},
                onApprove = {},
            )
        }
    }
}

@Preview(name = "Cert panel", widthDp = 390, showBackground = true, backgroundColor = 0xFF0F1012)
@Composable
private fun CertPanelPreview() {
    LabDeckTheme(LabDeckThemeMode.Dark) {
        CertPanel(samplePin("80E96327B0203C3EB45263AEF3B10939A275A0052A29D00A5F30CEF8120CD00C"), "192.168.1.1:443", {}, {})
    }
}

private fun samplePin(sha: String) = CertPinEntity(
    host = "192.168.1.1",
    port = 443,
    mode = PinMode.LEAF.name,
    certSha256 = sha,
    spkiSha256 = sha,
    subject = "CN=router.lab",
    issuer = "CN=router.lab",
    notBefore = 0,
    notAfter = 0,
    approvedAt = 0,
)

private fun sampleObserved(sha: String) = dev.heems.labdeck.net.tls.ObservedCert(
    certSha256 = sha,
    spkiSha256 = sha,
    subject = "CN=router.lab",
    issuer = "CN=router.lab",
    sans = emptyList(),
    notBefore = 0,
    notAfter = 0,
    selfSigned = true,
    der = ByteArray(0),
)
