package dev.heems.labdeck.ui.browser

import android.content.Intent
import androidx.core.net.toUri
import android.webkit.WebView
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import dev.heems.labdeck.net.tls.MismatchReason
import dev.heems.labdeck.net.tls.PinMode
import dev.heems.labdeck.net.tls.TrustDecision
import dev.heems.labdeck.security.pin.PinApproval
import dev.heems.labdeck.net.tls.TrustEvaluator
import dev.heems.labdeck.net.tls.digestsEqual
import dev.heems.labdeck.net.tls.toObserved
import dev.heems.labdeck.net.tls.formatFingerprint
import dev.heems.labdeck.security.pin.PinRepository
import dev.heems.labdeck.ui.theme.LabDeckTheme
import dev.heems.labdeck.ui.theme.LabDeckThemeMode
import dev.heems.labdeck.ui.theme.LabDeckType
import java.lang.ref.WeakReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object BrowserNavigation {
    private var view: WeakReference<android.webkit.WebView>? = null

    fun bind(webView: android.webkit.WebView) {
        view = WeakReference(webView)
    }

    fun unbind(webView: android.webkit.WebView) {
        if (view?.get() == webView) view = null
    }

    fun back(): Boolean {
        val web = view?.get() ?: return false
        if (!web.canGoBack()) return false
        web.goBack()
        return true
    }
}

@Composable
fun BrowserScreen(
    service: ServiceEntity,
    gate: LanGate,
    pins: PinRepository,
    evaluator: TrustEvaluator,
    probe: CertProbe,
    autoAcceptSameKey: Boolean,
    onRenewed: (String) -> Unit,
    onBlocked: BlockedRecorder,
    onClose: () -> Unit,
    sessions: BrowserSessions = BrowserSessions(),
) {
    val scope = rememberCoroutineScope()
    val slot = sessions.slot(service.id)
    var phase by remember(service.id) { mutableStateOf(slot.phase) }
    LaunchedEffect(phase) { slot.phase = phase }
    var blockedUrl by remember { mutableStateOf<Pair<String, String>?>(null) }
    var review by remember { mutableStateOf<Pair<HostKey, TrustDecision>?>(null) }
    val key = HostKey.from(service.url)
    SideEffect {
        slot.hooks = BrowserSessions.Hooks(
        autoAcceptSameKey = { autoAcceptSameKey },
        onNavigationBlocked = { url, reason -> blockedUrl = url to reason },
        onTrust = { hostKey, decision, main ->
            if (main) {
                phase = if (decision is TrustDecision.NeedsApproval) {
                    BrowserPhase.Approve(decision)
                } else {
                    BrowserPhase.Mismatch(hostKey, decision)
                }
            } else {
                review = hostKey to decision
            }
        },
        onRenewed = { decision ->
            scope.launch {
                pins.renew(decision)
                onRenewed(decision.pin.host + ":" + decision.pin.port)
            }
        },
        mainFrame = { key },
        )
    }
    DisposableEffect(service.id) {
        onDispose {
            slot.hooks = BrowserSessions.Hooks()
            sessions.screenGone(service.id)
        }
    }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        BrowserBar(title = service.name, lock = phase.lockText(service.url), onClose = onClose)
        when (val current = phase) {
            BrowserPhase.Checking -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(
                    if (service.url.startsWith("http://")) "Opening this service…" else "Checking certificate…",
                    modifier = Modifier.padding(16.dp),
                )
                LaunchedEffect(service.id) {
                    val next = withContext(Dispatchers.IO) {
                        openPhase(service, key, gate, pins, evaluator, probe, autoAcceptSameKey, onRenewed)
                    }
                    if (next !is BrowserPhase.Page) sessions.prepareReload(service.id)
                    phase = next
                }
            }
            is BrowserPhase.Page -> AndroidView(
                factory = { context ->
                    sessions.obtain(service.id, context, service.url) { wrapped ->
                        WebView(wrapped).apply {
                        configureWebView(
                            this,
                            service.id,
                            service.url,
                            BrowserClient(
                                gate, pins, evaluator,
                                onBlocked = onBlocked,
                                hooks = { slot.hooks },
                            ),
                            gate,
                            onBlocked,
                        )
                        }
                    }.also { view ->
                        if (!slot.loaded) {
                            view.loadUrl(service.url)
                            slot.loaded = true
                        }
                        BrowserNavigation.bind(view)
                    }
                },
                onRelease = { view ->
                    sessions.detach(service.id)
                    BrowserNavigation.unbind(view)
                },
                modifier = Modifier.fillMaxSize(),
            )
            is BrowserPhase.Approve -> TofuSheet(
                observed = current.decision.observed,
                host = key?.value ?: service.url,
                options = current.decision.options,
                suggested = current.decision.suggested,
                expired = current.decision.expired,
                onTrust = { mode, allowExpired ->
                    scope.launch {
                        if (key == null) {
                            phase = BrowserPhase.Page
                            return@launch
                        }
                        when (val result = pins.approve(key, current.decision.observed, mode, allowExpired)) {
                            is PinApproval.Saved -> phase = BrowserPhase.Page
                            is PinApproval.NeedsRepin -> phase = BrowserPhase.Mismatch(
                                key,
                                TrustDecision.Mismatch(
                                    result.existing,
                                    current.decision.observed,
                                    sameKey = false,
                                    reason = MismatchReason.DIFFERENT_CERT,
                                ),
                            )
                            is PinApproval.Refused -> phase = BrowserPhase.Failed(result.reason)
                        }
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
                        val fresh = withContext(Dispatchers.IO) { probe.handshake(current.host) }
                        val observed = (fresh as? dev.heems.labdeck.net.tls.ProbeResult.Ok)?.chain?.firstOrNull()?.toObserved()
                        if (observed == null) {
                            phase = BrowserPhase.Failed("Couldn't read the certificate again. Nothing was pinned.")
                            return@launch
                        }
                        if (!digestsEqual(observed.certSha256, mismatch.observed.certSha256)) {
                            phase = BrowserPhase.Mismatch(
                                current.host,
                                TrustDecision.Mismatch(mismatch.pin, observed, mismatch.sameKey, mismatch.reason),
                            )
                            return@launch
                        }
                        when (val result = pins.repin(current.host, observed)) {
                            is PinApproval.Saved -> phase = BrowserPhase.Page
                            is PinApproval.Refused -> phase = BrowserPhase.Failed(result.reason)
                            is PinApproval.NeedsRepin -> phase = BrowserPhase.Failed("The saved certificate changed again. Nothing was pinned.")
                        }
                    }
                },
            )
            is BrowserPhase.Review -> LaunchedEffect(current.host, current.decision) {
                review = current.host to current.decision
                phase = BrowserPhase.Page
            }
            is BrowserPhase.Blocked -> BlockedLinkPane(url = current.url, reason = current.reason)
            is BrowserPhase.Failed -> Text(current.message, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
        }
    }
        review?.let { (host, decision) ->
            Column(Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(16.dp)) {
                Text("Blocked content from ${host.value}")
                TextButton(onClick = {
                    review = null
                    phase = if (decision is TrustDecision.NeedsApproval) BrowserPhase.Approve(decision) else BrowserPhase.Mismatch(host, decision)
                }) { Text("Review") }
            }
        }
        val overlay = blockedUrl
        if (overlay != null) {
            BlockedLinkPane(url = overlay.first, reason = overlay.second, modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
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
    val decision = gate.decide(service.url, dev.heems.labdeck.net.EvalMode.WEBVIEW_PREFLIGHT, asUrl = true)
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
                onRenewed(key.value)
                BrowserPhase.Page
            } else {
                BrowserPhase.Mismatch(key, TrustDecision.Mismatch(trust.pin, trust.observed, true, dev.heems.labdeck.net.tls.MismatchReason.DIFFERENT_CERT))
            }
            is TrustDecision.Mismatch -> BrowserPhase.Mismatch(key, trust)
        }
    }
}

sealed interface BrowserPhase {
    data object Checking : BrowserPhase
    data object Page : BrowserPhase
    data class Approve(val decision: TrustDecision.NeedsApproval) : BrowserPhase
    data class Mismatch(val host: HostKey, val decision: TrustDecision) : BrowserPhase
    data class Review(val host: HostKey, val decision: TrustDecision) : BrowserPhase
    data class Blocked(val url: String, val reason: String) : BrowserPhase
    data class Failed(val message: String) : BrowserPhase
    fun lockText(url: String = ""): String = when {
        this is Page && url.trim().startsWith("http://") -> "Unencrypted"
        this is Mismatch -> "Certificate changed"
        this is Blocked -> "Blocked"
        this is Page -> "Locked"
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
fun TofuSheet(
    observed: ObservedCert,
    host: String,
    options: Set<PinMode>,
    suggested: PinMode,
    expired: Boolean,
    onTrust: (PinMode, Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    var mode by remember { mutableStateOf(suggested) }
    var allowExpired by remember { mutableStateOf(false) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Trust this certificate?", style = MaterialTheme.typography.headlineSmall)
        Text(host, style = LabDeckType.dataMedium)
        Text(observed.subject)
        Text(observed.issuer, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Valid ${observed.notBefore} to ${observed.notAfter}", style = LabDeckType.dataSmall)
        if (observed.sans.isNotEmpty()) Text(observed.sans.joinToString(), style = LabDeckType.dataSmall)
        if (observed.certSha256.length >= 64) Text(formatFingerprint(observed.certSha256), style = LabDeckType.dataSmall)
        if (observed.selfSigned) Text("Self-signed")
        options.forEach { option ->
            TextButton(onClick = { mode = option }) { Text(if (option == mode) "Selected: ${option.name}" else option.name) }
        }
        if (expired) {
            TextButton(onClick = { allowExpired = !allowExpired }) {
                Text(if (allowExpired) "Expired certificate will be trusted" else "Trust even though it is expired")
            }
        }
        Button(
            onClick = { onTrust(mode, allowExpired) },
            enabled = !expired || allowExpired,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Trust and continue") }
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
fun BlockedLinkPane(url: String, reason: String, modifier: Modifier = Modifier) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    val web = dev.heems.labdeck.net.externalOpenAllowed(url)
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Blocked", style = MaterialTheme.typography.headlineSmall)
        Text(url, style = LabDeckType.dataSmall)
        Text(reason, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(url)) }) { Text("Copy link") }
        if (web && !confirm) {
            TextButton(onClick = { confirm = true }) { Text("Open in system browser") }
        } else if (web) {
            Text("Open this link outside HomeLab Deck?")
            Button(onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, url.toUri())
                            .addCategory(Intent.CATEGORY_BROWSABLE)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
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
