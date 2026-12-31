package dev.heems.labdeck.ui.devices

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.integrations.CallFailure
import dev.heems.labdeck.integrations.CallResult
import dev.heems.labdeck.integrations.failureText
import dev.heems.labdeck.integrations.GatedWire
import dev.heems.labdeck.integrations.IntegrationFields
import dev.heems.labdeck.integrations.adguard.AdGuardHome
import dev.heems.labdeck.integrations.grafana.grafanaLinks
import dev.heems.labdeck.integrations.homeassistant.HomeAssistant
import dev.heems.labdeck.integrations.homeassistant.WakeWatch
import dev.heems.labdeck.integrations.homeassistant.tvDomain
import dev.heems.labdeck.integrations.homeassistant.wakeTargetIssue
import dev.heems.labdeck.integrations.homeassistant.wakeWatch
import dev.heems.labdeck.integrations.kuma.KumaOpinion
import dev.heems.labdeck.integrations.kuma.UptimeKuma
import dev.heems.labdeck.ui.status.KumaBadge
import dev.heems.labdeck.integrations.npm.NginxProxyManager
import dev.heems.labdeck.integrations.proxmox.PowerAction
import dev.heems.labdeck.integrations.proxmox.proxmoxTokenShape
import dev.heems.labdeck.integrations.proxmox.Proxmox
import dev.heems.labdeck.integrations.proxmox.PveGuest
import dev.heems.labdeck.data.CertPinEntity
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.ObservedCert
import dev.heems.labdeck.net.tls.PinMode
import dev.heems.labdeck.net.tls.ProbeResult
import dev.heems.labdeck.net.tls.digestsEqual
import dev.heems.labdeck.net.tls.formatFingerprint
import dev.heems.labdeck.net.tls.toObserved
import dev.heems.labdeck.security.SecretBox
import dev.heems.labdeck.security.pin.PinApproval
import dev.heems.labdeck.ui.theme.LabDeckType
import dev.heems.labdeck.ui.LocalAppContainer
import dev.heems.labdeck.widget.adGuardLoginFor
import dev.heems.labdeck.widget.encodeOriginSecret
import dev.heems.labdeck.widget.loginOrigin
import dev.heems.labdeck.widget.originSecretFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DevicesScreen(
    modifier: Modifier = Modifier,
    onOpenUrl: (String) -> Unit = {},
    onImport: (dev.heems.labdeck.discovery.DiscoverySource) -> Unit = {},
) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val fields = remember { IntegrationFields(context) }
    val scope = rememberCoroutineScope()
    val settings by container.settings.flow.collectAsState(initial = container.settings.readNow())
    var note by remember { mutableStateOf("") }
    var kumaOpinion by remember { mutableStateOf<KumaOpinion?>(null) }
    var moonlight by remember { mutableStateOf(false) }
    var retryWake by remember { mutableStateOf(false) }
    var wakeJob by remember { mutableStateOf<Job?>(null) }
    var confirmGuest by remember { mutableStateOf<PveGuest?>(null) }
    var confirmAction by remember { mutableStateOf(PowerAction.START) }
    val secretDrafts = remember { mutableIntStateOf(0) }
    dev.heems.labdeck.ui.ReportSecrets(secretDrafts.intValue > 0)
    fun onSecretDraft(visible: Boolean) {
        secretDrafts.intValue = (secretDrafts.intValue + if (visible) 1 else -1).coerceAtLeast(0)
    }
    val allowlist = settings.cleartextHosts.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    fun wire() = GatedWire(container.gate, { container.pinnedClients.forUrl(it) }, allowlist)
    fun show(result: CallResult<*>, ok: String) {
        note = when (result) {
            is CallResult.Ok -> ok
            is CallResult.Failed -> failureText(result.failure)
        }
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Integrations", style = MaterialTheme.typography.headlineSmall)
        Text("Home Assistant")
        val haUrl = field(fields, IntegrationFields.HA_URL, "Home Assistant URL", SecretBox.HOME_ASSISTANT, container.secrets)
        OriginTools(haUrl, allowlist) { origin, on -> scope.launch { container.settings.setCleartextHost(origin, on) } }
        SecretField("Long-lived token", originSaved(container.secrets, SecretBox.HOME_ASSISTANT, haUrl), ::onSecretDraft) {
            note = saveBound(container.secrets, SecretBox.HOME_ASSISTANT, haUrl, it) ?: "Saved"
        }
        val mac = field(fields, IntegrationFields.HA_MAC, "PC MAC")
        val ip = field(fields, IntegrationFields.HA_IP, "PC IP")
        val watch = field(fields, IntegrationFields.HA_WATCH, "PC entity to watch")
        fun wakePc() {
            if (wakeJob?.isActive == true) return
            val token = readBound(container.secrets, SecretBox.HOME_ASSISTANT, haUrl)
            if (token == null) {
                note = failureText(CallFailure.UNAUTHORIZED)
                return
            }
            wakeTargetIssue(container.gate, mac, ip)?.let {
                note = it
                return
            }
            moonlight = false
            retryWake = false
            wakeJob = scope.launch {
                val sent = withContext(Dispatchers.IO) { HomeAssistant(wire()).wakePc(haUrl, token, mac, ip) }
                if (sent is CallResult.Failed) {
                    note = failureText(sent.failure)
                    retryWake = true
                    return@launch
                }
                if (watch.isBlank()) {
                    note = "Wake sent"
                    retryWake = true
                    return@launch
                }
                val started = System.currentTimeMillis()
                while (true) {
                    val state = withContext(Dispatchers.IO) { HomeAssistant(wire()).state(haUrl, token, watch) }
                    if (state is CallResult.Failed) {
                        note = failureText(state.failure)
                        retryWake = true
                        return@launch
                    }
                    val value = (state as CallResult.Ok).value.state
                    when (wakeWatch(System.currentTimeMillis() - started, value)) {
                        WakeWatch.Up -> {
                            note = "Awake"
                            moonlight = true
                            retryWake = false
                            return@launch
                        }
                        WakeWatch.TimedOut -> {
                            note = "Still down"
                            moonlight = true
                            retryWake = true
                            return@launch
                        }
                        WakeWatch.Waiting -> {
                            note = "Waking…"
                            delay(3_000)
                        }
                    }
                }
            }
        }
        Button(onClick = { wakePc() }) { Text("Wake PC") }
        if (moonlight) {
            Button(onClick = {
                val launch = context.packageManager.getLaunchIntentForPackage("com.limelight")
                if (launch == null) note = "Moonlight is not installed."
                else context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { Text("Open Moonlight") }
        }
        if (retryWake) Button(onClick = { wakePc() }) { Text("Retry") }
        val tv = field(fields, IntegrationFields.HA_TV, "TV entity")
        val tvKind = field(fields, IntegrationFields.HA_TV_KIND, "TV domain (media_player or switch)")
        Button(onClick = {
            scope.launch {
                val token = readBound(container.secrets, SecretBox.HOME_ASSISTANT, haUrl) ?: return@launch run { note = failureText(CallFailure.UNAUTHORIZED) }
                val domain = tvDomain(tvKind) ?: return@launch run { note = "Use media_player or switch." }
                show(withContext(Dispatchers.IO) { HomeAssistant(wire()).turnOn(haUrl, token, domain, tv) }, "TV on")
            }
        }) { Text("Turn on TV") }
        val vacuum = field(fields, IntegrationFields.HA_VACUUM, "Vacuum entity")
        Button(onClick = {
            scope.launch {
                val token = readBound(container.secrets, SecretBox.HOME_ASSISTANT, haUrl) ?: return@launch run { note = failureText(CallFailure.UNAUTHORIZED) }
                show(withContext(Dispatchers.IO) { HomeAssistant(wire()).vacuumStart(haUrl, token, vacuum) }, "Vacuum started")
            }
        }) { Text("Start vacuum") }
        Button(onClick = {
            scope.launch {
                val token = readBound(container.secrets, SecretBox.HOME_ASSISTANT, haUrl) ?: return@launch run { note = failureText(CallFailure.UNAUTHORIZED) }
                show(withContext(Dispatchers.IO) { HomeAssistant(wire()).vacuumReturn(haUrl, token, vacuum) }, "Vacuum returning")
            }
        }) { Text("Return vacuum") }
        val button = field(fields, IntegrationFields.HA_BUTTON, "ESPHome button entity")
        Button(onClick = {
            scope.launch {
                val token = readBound(container.secrets, SecretBox.HOME_ASSISTANT, haUrl) ?: return@launch run { note = failureText(CallFailure.UNAUTHORIZED) }
                show(withContext(Dispatchers.IO) { HomeAssistant(wire()).pressButton(haUrl, token, button) }, "Button pressed")
            }
        }) { Text("Press button") }
        if (haUrl.startsWith("http://")) Text("Unencrypted")

        Text("AdGuard Home")
        Text("Uses the Pause tile login. Pause for 1, 10, or 60 minutes, or turn protection back on.")
        val services by container.repository.services.collectAsState(initial = emptyList())
        val adguard = services.firstOrNull { it.id == settings.adguardServiceId }
        listOf(1, 10, 60).forEach { minutes ->
            Button(onClick = {
                scope.launch {
                    val service = adguard
                    val stored = container.secrets.get(SecretBox.ADGUARD).orEmpty()
                    val login = service?.let { adGuardLoginFor(stored, it.url) }
                    if (service == null || login == null) {
                        note = "Check the saved login"
                        return@launch
                    }
                    show(
                        withContext(Dispatchers.IO) {
                            AdGuardHome(wire()).pause(service.url, login.first, login.second, minutes)
                        },
                        "Paused $minutes min",
                    )
                }
            }) { Text("Pause $minutes min") }
        }
        Button(onClick = {
            scope.launch {
                val service = adguard
                val stored = container.secrets.get(SecretBox.ADGUARD).orEmpty()
                val login = service?.let { adGuardLoginFor(stored, it.url) }
                if (service == null || login == null) {
                    note = "Check the saved login"
                    return@launch
                }
                val status = withContext(Dispatchers.IO) { AdGuardHome(wire()).status(service.url, login.first, login.second) }
                val stats = withContext(Dispatchers.IO) { AdGuardHome(wire()).stats(service.url, login.first, login.second) }
                note = when {
                    status is CallResult.Ok && stats is CallResult.Ok ->
                        "${status.value.version} · ${stats.value.queries} queries · ${stats.value.percentBlocked}% blocked · ${stats.value.topBlocked}"
                    status is CallResult.Failed -> failureText(status.failure)
                    stats is CallResult.Failed -> failureText(stats.failure)
                    else -> "Couldn't read AdGuard"
                }
            }
        }) { Text("Refresh AdGuard") }
        Button(onClick = {
            scope.launch {
                val service = adguard
                val stored = container.secrets.get(SecretBox.ADGUARD).orEmpty()
                val login = service?.let { adGuardLoginFor(stored, it.url) }
                if (service == null || login == null) {
                    note = "Check the saved login"
                    return@launch
                }
                show(withContext(Dispatchers.IO) { AdGuardHome(wire()).enable(service.url, login.first, login.second) }, "Protection on")
            }
        }) { Text("Turn protection on") }
        if (adguard?.url?.startsWith("http://") == true) Text("Unencrypted")

        Text("Proxmox")
        val pveUrl = field(fields, IntegrationFields.PVE_URL, "Proxmox URL", SecretBox.PROXMOX, container.secrets)
        OriginTools(pveUrl, allowlist) { origin, on -> scope.launch { container.settings.setCleartextHost(origin, on) } }
        SecretField("Read token user@realm!id=secret", originSaved(container.secrets, SecretBox.PROXMOX, pveUrl), ::onSecretDraft) {
            note = if (!proxmoxTokenShape(it)) "Use user@realm!tokenid=secret." else saveBound(container.secrets, SecretBox.PROXMOX, pveUrl, it) ?: "Saved"
        }
        var powerOn by remember { mutableStateOf(fields.flag(IntegrationFields.PVE_POWER)) }
        RowCheck(powerOn) {
            powerOn = it
            fields.putFlag(IntegrationFields.PVE_POWER, it)
        }
        SecretField("Power token user@realm!id=secret", originSaved(container.secrets, SecretBox.PROXMOX_POWER, pveUrl), ::onSecretDraft) {
            note = if (!proxmoxTokenShape(it)) "Use user@realm!tokenid=secret." else saveBound(container.secrets, SecretBox.PROXMOX_POWER, pveUrl, it) ?: "Saved"
        }
        var guests by remember { mutableStateOf(emptyList<PveGuest>()) }
        Button(onClick = {
            scope.launch {
                val token = readBound(container.secrets, SecretBox.PROXMOX, pveUrl)
                if (token == null || !token.contains('@') || !token.contains('!') || !token.contains('=')) {
                    note = "Use user@realm!tokenid=secret."
                    return@launch
                }
                val read = withContext(Dispatchers.IO) { Proxmox(wire()).resources(pveUrl, token) }
                if (read is CallResult.Ok) {
                    guests = read.value.second
                    val node = read.value.first.firstOrNull()
                    note = node?.let { "${it.name} CPU ${it.cpuPercent}% RAM ${it.memPercent}% up ${it.uptimeSeconds}s" } ?: "${guests.size} guests"
                } else note = failureText((read as CallResult.Failed).failure)
            }
        }) { Text("Read Proxmox") }
        Button(onClick = { onImport(dev.heems.labdeck.discovery.DiscoverySource.PROXMOX) }) { Text("Import services from Proxmox") }
        if (powerOn) guests.forEach { guest ->
            Text("${guest.name} ${guest.status}")
            Button(onClick = { confirmGuest = guest; confirmAction = PowerAction.START }) { Text("Start ${guest.name}") }
            Button(onClick = { confirmGuest = guest; confirmAction = PowerAction.SHUTDOWN }) { Text("Shut down ${guest.name}") }
            Button(onClick = { confirmGuest = guest; confirmAction = PowerAction.REBOOT }) { Text("Reboot ${guest.name}") }
        }
        if (pveUrl.startsWith("http://")) Text("Unencrypted")

        Text("Nginx Proxy Manager")
        val npmUrl = field(fields, IntegrationFields.NPM_URL, "NPM URL", SecretBox.NPM, container.secrets)
        OriginTools(npmUrl, allowlist) { origin, on -> scope.launch { container.settings.setCleartextHost(origin, on) } }
        SecretField("Email and password, one per line", originSaved(container.secrets, SecretBox.NPM, npmUrl), ::onSecretDraft) {
            note = saveBound(container.secrets, SecretBox.NPM, npmUrl, it) ?: "Saved"
        }
        Button(onClick = {
            scope.launch {
                val saved = readBound(container.secrets, SecretBox.NPM, npmUrl)?.split('\n', limit = 2).orEmpty()
                if (saved.size < 2) {
                    note = failureText(CallFailure.UNAUTHORIZED)
                    return@launch
                }
                val client = NginxProxyManager(wire())
                val session = withContext(Dispatchers.IO) { client.login(npmUrl, saved[0], saved[1]) }
                if (session is CallResult.Failed) {
                    note = failureText(session.failure)
                    return@launch
                }
                val summary = withContext(Dispatchers.IO) { client.summary(npmUrl, (session as CallResult.Ok).value.token) }
                note = if (summary is CallResult.Ok) {
                    "${summary.value.hostCount} proxy hosts · soonest ${summary.value.soonestCert}"
                } else failureText((summary as CallResult.Failed).failure)
            }
        }) { Text("Read NPM") }
        Button(onClick = { onImport(dev.heems.labdeck.discovery.DiscoverySource.NPM) }) { Text("Import services from Nginx Proxy Manager") }
        if (npmUrl.startsWith("http://")) Text("Unencrypted")

        Text("Uptime Kuma")
        val kumaUrl = field(fields, IntegrationFields.KUMA_URL, "Kuma URL")
        OriginTools(kumaUrl, allowlist) { origin, on -> scope.launch { container.settings.setCleartextHost(origin, on) } }
        val slug = field(fields, IntegrationFields.KUMA_SLUG, "Status page slug")
        Button(onClick = {
            scope.launch {
                val opinion = withContext(Dispatchers.IO) { UptimeKuma(wire()).opinion(kumaUrl, slug) }
                if (opinion is CallResult.Ok) {
                    kumaOpinion = opinion.value
                    note = opinion.value.monitors
                } else {
                    kumaOpinion = null
                    note = failureText((opinion as CallResult.Failed).failure)
                }
            }
        }) { Text("Second opinion") }
        Button(onClick = { onImport(dev.heems.labdeck.discovery.DiscoverySource.UPTIME_KUMA) }) { Text("Import services from Uptime Kuma") }
        if (kumaUrl.startsWith("http://")) Text("Unencrypted")
        kumaOpinion?.let { opinion ->
            KumaBadge(opinion.verdict)
            Text("${opinion.counts.down} down")
        }

        Text("Grafana")
        val grafana = field(fields, IntegrationFields.GRAFANA, "Dashboard URLs, one per line")
        grafanaLinks(grafana).forEach { url ->
            TextButton(onClick = {
                if (!container.gate.decide(url, asUrl = true).allowed) note = failureText(CallFailure.BLOCKED)
                else onOpenUrl(url)
            }) { Text(if (url.startsWith("http://")) "Unencrypted $url" else url) }
        }
        if (note.isNotEmpty()) Text(note)
    }
    val pending = confirmGuest
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { confirmGuest = null },
            title = { Text("Confirm ${confirmAction.name.lowercase()} ${pending.name}") },
            text = { Text("This uses the power token.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmGuest = null
                    scope.launch {
                        val token = readBound(container.secrets, SecretBox.PROXMOX_POWER, pveUrlFrom(fields))
                        show(
                            withContext(Dispatchers.IO) {
                                Proxmox(wire()).power(pveUrlFrom(fields), token, fields.flag(IntegrationFields.PVE_POWER), true, pending, confirmAction)
                            },
                            "${confirmAction.name} sent",
                        )
                    }
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { confirmGuest = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun field(
    fields: IntegrationFields,
    key: String,
    label: String,
    secretKey: String? = null,
    secrets: SecretBox? = null,
): String {
    var value by remember { mutableStateOf(fields.get(key)) }
    OutlinedTextField(
        value,
        { next ->
            val previous = loginOrigin(value)
            val updated = loginOrigin(next)
            if (secretKey != null && secrets != null && previous != null && updated != null && previous != updated) {
                secrets.remove(secretKey)
            }
            value = next
            fields.put(key, next)
        },
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
    )
    return value
}

@Composable
private fun SecretField(label: String, saved: Boolean, onDraftVisible: (Boolean) -> Unit, onSave: (String) -> Unit) {
    var value by remember { mutableStateOf("") }
    androidx.compose.runtime.DisposableEffect(value.isNotEmpty()) {
        val showing = value.isNotEmpty()
        if (showing) onDraftVisible(true)
        onDispose { if (showing) onDraftVisible(false) }
    }
    OutlinedTextField(
        value,
        { value = it },
        label = { Text(if (saved && value.isEmpty()) "$label (saved)" else label) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(onClick = {
        if (value.isNotBlank()) onSave(value.trim())
        value = ""
    }) { Text("Save secret") }
}

@Composable
private fun RowCheck(checked: Boolean, onChange: (Boolean) -> Unit) {
    androidx.compose.foundation.layout.Row {
        Checkbox(checked, onChange)
        Text("Allow power actions with a separate token")
    }
}

private fun pveUrlFrom(fields: IntegrationFields) = fields.get(IntegrationFields.PVE_URL)

private fun saveBound(secrets: SecretBox, key: String, url: String, secret: String): String? {
    val origin = loginOrigin(url) ?: return "Enter a URL before saving the token."
    secrets.put(key, encodeOriginSecret(origin, secret))
    return null
}

private fun readBound(secrets: SecretBox, key: String, url: String): String? =
    secrets.get(key)?.let { originSecretFor(it, url) }

private fun originSaved(secrets: SecretBox, key: String, url: String): Boolean = readBound(secrets, key, url) != null

private data class CertOffer(
    val key: HostKey,
    val observed: ObservedCert,
    val existing: CertPinEntity?,
    val trustInvalid: Boolean = false,
)

@Composable
private fun OriginTools(url: String, allowlist: Set<String>, onAllow: (String, Boolean) -> Unit) {
    val origin = loginOrigin(url)
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    var review by remember(url) { mutableStateOf<String?>(null) }
    var offer by remember(url) { mutableStateOf<CertOffer?>(null) }
    if (url.trim().startsWith("http://")) Text("Unencrypted")
    if (origin != null && url.trim().startsWith("http://")) {
        var allowed by remember(origin, allowlist) { mutableStateOf(origin in allowlist) }
        Row {
            Checkbox(allowed, onCheckedChange = {
                allowed = it
                onAllow(origin, it)
            })
            Text("Allow plain HTTP for this origin")
        }
    }
    if (url.trim().startsWith("https://")) {
        Button(onClick = {
            val key = HostKey.from(url) ?: return@Button
            scope.launch {
                when (val probe = withContext(Dispatchers.IO) { container.probe.handshake(key) }) {
                    is ProbeResult.Ok -> {
                        val observed = probe.chain.first().toObserved()
                        offer = CertOffer(key, observed, container.pins.peek(key))
                        review = null
                    }
                    is ProbeResult.Blocked -> review = "That address is not on the LAN."
                    is ProbeResult.Failed -> review = probe.message
                }
            }
        }) { Text("Review certificate") }
        review?.let { Text(it) }
    }
    offer?.let { current ->
        CertTrustDialog(
            offer = current,
            onTrustInvalid = { offer = current.copy(trustInvalid = it) },
            onCancel = { offer = null },
            onTrust = {
                scope.launch {
                    val changed = current.existing != null &&
                        !digestsEqual(current.existing.certSha256, current.observed.certSha256)
                    if (changed) {
                        when (val result = container.pins.repin(current.key, current.observed, current.trustInvalid)) {
                            is PinApproval.Saved -> review = "Trusted the new certificate for ${current.key.value}"
                            is PinApproval.Refused -> review = result.reason
                            is PinApproval.NeedsRepin -> review = "The saved certificate changed again. Review it."
                        }
                    } else {
                        when (
                            val result = container.pins.approve(
                                current.key,
                                current.observed,
                                PinMode.LEAF,
                                current.trustInvalid,
                            )
                        ) {
                            is PinApproval.Saved -> review = "Trusted ${current.key.value}"
                            is PinApproval.NeedsRepin -> {
                                offer = current.copy(existing = result.existing)
                                return@launch
                            }
                            is PinApproval.Refused -> review = result.reason
                        }
                    }
                    offer = null
                }
            },
        )
    }
}

@Composable
private fun CertTrustDialog(
    offer: CertOffer,
    onTrustInvalid: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onTrust: () -> Unit,
) {
    val now = System.currentTimeMillis()
    val changed = offer.existing != null && !digestsEqual(offer.existing.certSha256, offer.observed.certSha256)
    val valid = offer.observed.currentlyValid(now)
    val warning = when {
        now < offer.observed.notBefore -> "This certificate is not valid yet."
        now > offer.observed.notAfter -> "This certificate is expired."
        else -> null
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (changed) "Certificate changed" else "Trust this certificate?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(offer.key.value, style = LabDeckType.dataMedium)
                Text("Presented")
                Text(formatFingerprint(offer.observed.certSha256), style = LabDeckType.dataSmall)
                Text(offer.observed.subject)
                Text(offer.observed.issuer, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Valid ${certWindow(offer.observed)}", style = LabDeckType.dataSmall)
                if (changed) {
                    Text("The saved certificate is different. Trust replaces it.")
                    Text("Saved")
                    offer.existing?.certSha256?.let { Text(formatFingerprint(it), style = LabDeckType.dataSmall) }
                }
                warning?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (!valid) {
                    Row {
                        Checkbox(offer.trustInvalid, onTrustInvalid)
                        Text("Trust it anyway")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onTrust, enabled = valid || offer.trustInvalid) { Text("Trust") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

private fun certWindow(observed: ObservedCert): String {
    val format = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
    return "${format.format(java.util.Date(observed.notBefore))} to ${format.format(java.util.Date(observed.notAfter))}"
}
