package dev.heems.labdeck.ui.devices

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.integrations.CallResult
import dev.heems.labdeck.integrations.GatedWire
import dev.heems.labdeck.integrations.IntegrationFields
import dev.heems.labdeck.integrations.adguard.AdGuardHome
import dev.heems.labdeck.integrations.grafana.grafanaLinks
import dev.heems.labdeck.integrations.homeassistant.HomeAssistant
import dev.heems.labdeck.integrations.homeassistant.WakeWatch
import dev.heems.labdeck.integrations.homeassistant.wakeWatch
import dev.heems.labdeck.integrations.kuma.UptimeKuma
import dev.heems.labdeck.integrations.npm.NginxProxyManager
import dev.heems.labdeck.integrations.proxmox.PowerAction
import dev.heems.labdeck.integrations.proxmox.Proxmox
import dev.heems.labdeck.integrations.proxmox.PveGuest
import dev.heems.labdeck.security.SecretBox
import dev.heems.labdeck.ui.LocalAppContainer
import dev.heems.labdeck.widget.adGuardLoginFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DevicesScreen(modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val fields = remember { IntegrationFields(context) }
    val scope = rememberCoroutineScope()
    val settings by container.settings.flow.collectAsState(initial = container.settings.readNow())
    var note by remember { mutableStateOf("") }
    var confirmGuest by remember { mutableStateOf<PveGuest?>(null) }
    var confirmAction by remember { mutableStateOf(PowerAction.START) }
    val allowlist = settings.cleartextHosts.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    fun wire() = GatedWire(container.gate, { container.pinnedClients.forUrl(it) }, allowlist)
    fun show(result: CallResult<*>, ok: String) {
        note = when (result) {
            is CallResult.Ok -> ok
            is CallResult.Failed -> result.failure.name
        }
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Integrations", style = MaterialTheme.typography.headlineSmall)
        Text("Home Assistant")
        val haUrl = field(fields, IntegrationFields.HA_URL, "Home Assistant URL")
        secretField("Long-lived token", container.secrets.has(SecretBox.HOME_ASSISTANT)) { container.secrets.put(SecretBox.HOME_ASSISTANT, it) }
        val mac = field(fields, IntegrationFields.HA_MAC, "PC MAC")
        val ip = field(fields, IntegrationFields.HA_IP, "PC IP")
        val watch = field(fields, IntegrationFields.HA_WATCH, "PC entity to watch")
        Button(onClick = {
            val token = container.secrets.get(SecretBox.HOME_ASSISTANT).orEmpty()
            scope.launch {
                val sent = withContext(Dispatchers.IO) { HomeAssistant(wire()).wakePc(haUrl, token, mac, ip) }
                if (sent is CallResult.Failed) {
                    note = sent.failure.name
                    return@launch
                }
                if (watch.isBlank()) {
                    note = "Wake sent"
                    return@launch
                }
                val started = System.currentTimeMillis()
                while (true) {
                    val state = withContext(Dispatchers.IO) { HomeAssistant(wire()).state(haUrl, token, watch) }
                    val value = (state as? CallResult.Ok)?.value?.state
                    when (wakeWatch(System.currentTimeMillis() - started, value)) {
                        WakeWatch.Up -> {
                            note = "Open Moonlight"
                            val launch = context.packageManager.getLaunchIntentForPackage("com.limelight")
                            if (launch != null) context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            else note = "Moonlight is not installed"
                            return@launch
                        }
                        WakeWatch.TimedOut -> {
                            note = "Still down"
                            return@launch
                        }
                        WakeWatch.Waiting -> {
                            note = "Waking…"
                            delay(3_000)
                        }
                    }
                }
            }
        }) { Text("Wake PC") }
        val tv = field(fields, IntegrationFields.HA_TV, "TV entity")
        val tvKind = field(fields, IntegrationFields.HA_TV_KIND, "TV domain (media_player or switch)")
        Button(onClick = {
            scope.launch {
                val token = container.secrets.get(SecretBox.HOME_ASSISTANT).orEmpty()
                val domain = tvKind.ifBlank { "media_player" }
                show(withContext(Dispatchers.IO) { HomeAssistant(wire()).turnOn(haUrl, token, domain, tv) }, "TV on")
            }
        }) { Text("Turn on TV") }
        val vacuum = field(fields, IntegrationFields.HA_VACUUM, "Vacuum entity")
        Button(onClick = {
            scope.launch {
                val token = container.secrets.get(SecretBox.HOME_ASSISTANT).orEmpty()
                show(withContext(Dispatchers.IO) { HomeAssistant(wire()).vacuumStart(haUrl, token, vacuum) }, "Vacuum started")
            }
        }) { Text("Start vacuum") }
        Button(onClick = {
            scope.launch {
                val token = container.secrets.get(SecretBox.HOME_ASSISTANT).orEmpty()
                show(withContext(Dispatchers.IO) { HomeAssistant(wire()).vacuumReturn(haUrl, token, vacuum) }, "Vacuum returning")
            }
        }) { Text("Return vacuum") }
        val button = field(fields, IntegrationFields.HA_BUTTON, "ESPHome button entity")
        Button(onClick = {
            scope.launch {
                val token = container.secrets.get(SecretBox.HOME_ASSISTANT).orEmpty()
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
                    status is CallResult.Failed -> status.failure.name
                    stats is CallResult.Failed -> stats.failure.name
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
        val pveUrl = field(fields, IntegrationFields.PVE_URL, "Proxmox URL")
        secretField("Read token", container.secrets.has(SecretBox.PROXMOX)) { container.secrets.put(SecretBox.PROXMOX, it) }
        var powerOn by remember { mutableStateOf(fields.flag(IntegrationFields.PVE_POWER)) }
        RowCheck(powerOn) {
            powerOn = it
            fields.putFlag(IntegrationFields.PVE_POWER, it)
        }
        secretField("Power token", container.secrets.has(SecretBox.PROXMOX_POWER)) { container.secrets.put(SecretBox.PROXMOX_POWER, it) }
        var guests by remember { mutableStateOf(emptyList<PveGuest>()) }
        Button(onClick = {
            scope.launch {
                val token = container.secrets.get(SecretBox.PROXMOX).orEmpty()
                val read = withContext(Dispatchers.IO) { Proxmox(wire()).resources(pveUrl, token) }
                if (read is CallResult.Ok) {
                    guests = read.value.second
                    val node = read.value.first.firstOrNull()
                    note = node?.let { "${it.name} CPU ${it.cpuPercent}% RAM ${it.memPercent}%" } ?: "${guests.size} guests"
                } else note = (read as CallResult.Failed).failure.name
            }
        }) { Text("Read Proxmox") }
        guests.forEach { guest ->
            Text("${guest.name} ${guest.status}")
            Button(onClick = {
                confirmGuest = guest
                confirmAction = PowerAction.START
            }) { Text("Start ${guest.name}") }
        }
        if (pveUrl.startsWith("http://")) Text("Unencrypted")

        Text("Nginx Proxy Manager")
        val npmUrl = field(fields, IntegrationFields.NPM_URL, "NPM URL")
        secretField("Email and password, one per line", container.secrets.has(SecretBox.NPM)) { container.secrets.put(SecretBox.NPM, it) }
        Button(onClick = {
            scope.launch {
                val saved = container.secrets.get(SecretBox.NPM).orEmpty().split('\n', limit = 2)
                if (saved.size < 2) {
                    note = "Check the saved login"
                    return@launch
                }
                val client = NginxProxyManager(wire())
                val session = withContext(Dispatchers.IO) { client.login(npmUrl, saved[0], saved[1]) }
                if (session is CallResult.Failed) {
                    note = session.failure.name
                    return@launch
                }
                val summary = withContext(Dispatchers.IO) { client.summary(npmUrl, (session as CallResult.Ok).value.token) }
                note = if (summary is CallResult.Ok) {
                    "${summary.value.hostCount} proxy hosts · soonest ${summary.value.soonestCert}"
                } else (summary as CallResult.Failed).failure.name
            }
        }) { Text("Read NPM") }
        if (npmUrl.startsWith("http://")) Text("Unencrypted")

        Text("Uptime Kuma")
        val kumaUrl = field(fields, IntegrationFields.KUMA_URL, "Kuma URL")
        val slug = field(fields, IntegrationFields.KUMA_SLUG, "Status page slug")
        Button(onClick = {
            scope.launch {
                val opinion = withContext(Dispatchers.IO) { UptimeKuma(wire()).opinion(kumaUrl, slug) }
                note = if (opinion is CallResult.Ok) "Kuma ${opinion.value.name}" else (opinion as CallResult.Failed).failure.name
            }
        }) { Text("Second opinion") }

        Text("Grafana")
        val grafana = field(fields, IntegrationFields.GRAFANA, "Dashboard URLs, one per line")
        grafanaLinks(grafana).forEach { url ->
            Text(url)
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
                        val token = container.secrets.get(SecretBox.PROXMOX_POWER)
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
private fun field(fields: IntegrationFields, key: String, label: String): String {
    var value by remember { mutableStateOf(fields.get(key)) }
    OutlinedTextField(
        value,
        {
            value = it
            fields.put(key, it)
        },
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
    )
    return value
}

@Composable
private fun secretField(label: String, saved: Boolean, onSave: (String) -> Unit) {
    var value by remember { mutableStateOf("") }
    OutlinedTextField(
        value,
        { value = it },
        label = { Text(if (saved && value.isEmpty()) "$label (saved)" else label) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(onClick = {
        if (value.isNotBlank()) onSave(value)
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
