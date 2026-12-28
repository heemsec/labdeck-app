package dev.heems.labdeck.ui.discovery

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.discovery.DiscoveryCandidate
import dev.heems.labdeck.discovery.DiscoveryEnvironment
import dev.heems.labdeck.discovery.DiscoveryReport
import dev.heems.labdeck.discovery.DiscoverySource
import dev.heems.labdeck.discovery.ImportEnvironment
import dev.heems.labdeck.discovery.confirmDiscoveryAdd
import dev.heems.labdeck.discovery.discoveredService
import dev.heems.labdeck.integrations.GatedWire
import dev.heems.labdeck.integrations.IntegrationFields
import dev.heems.labdeck.integrations.kuma.UptimeKuma
import dev.heems.labdeck.integrations.npm.NginxProxyManager
import dev.heems.labdeck.integrations.proxmox.Proxmox
import dev.heems.labdeck.security.SecretBox
import dev.heems.labdeck.tools.ToolsDefaults
import dev.heems.labdeck.ui.LocalAppContainer
import dev.heems.labdeck.ui.icons.ServiceMark
import dev.heems.labdeck.ui.theme.LabDeckLargeIncreased
import dev.heems.labdeck.ui.theme.LabDeckType
import dev.heems.labdeck.widget.originSecretFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun DiscoveryPane(
    saved: List<ServiceEntity>,
    demoMode: Boolean,
    source: DiscoverySource,
    defaultScanFrom: String,
    onClose: () -> Unit,
    onAdded: (Int) -> Unit,
    modifier: Modifier = Modifier,
    finishOnboarding: Boolean = false,
) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    var scanFrom by remember(defaultScanFrom) { mutableStateOf(defaultScanFrom) }
    var report by remember(demoMode, source) { mutableStateOf<DiscoveryReport?>(null) }
    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var job by remember { mutableStateOf<Job?>(null) }
    var addedNote by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    fun start() {
        if (running) return
        running = true
        error = null
        addedNote = null
        report = null
        selected = emptySet()
        progress = if (demoMode) "Preparing the sample results…" else "Starting…"
        job = scope.launch {
            val permitted = container.localNetworkGranted()
            val vpn = container.engine.phase.value.vpn
            try {
                val result = if (source == DiscoverySource.LAN) {
                    val runner = dev.heems.labdeck.discovery.ServiceDiscoveryRunner(
                        gate = container.gate,
                        http = dev.heems.labdeck.net.gatedClient(container.gate, container::recordBlocked),
                        ports = ToolsDefaults.load(container.applicationContext),
                        onBlocked = container::recordBlocked,
                    )
                    runner.run(
                        saved = saved,
                        environment = DiscoveryEnvironment(
                            demoMode = demoMode,
                            permissionOff = !permitted && !vpn,
                            scanFrom = scanFrom,
                        ),
                    ) { done, total, host ->
                        scope.launch {
                            progress = if (demoMode) "Preparing the sample results…" else "Checking $host ($done of $total)"
                        }
                    }
                } else {
                    val fields = IntegrationFields(container.applicationContext)
                    val allowlist = container.settings.readNow().cleartextHosts.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                    val wire = GatedWire(container.gate, { container.pinnedClients.forUrl(it) }, allowlist)
                    val import = dev.heems.labdeck.discovery.ServiceImportRunner(
                        gate = container.gate,
                        proxmox = Proxmox(wire),
                        npm = NginxProxyManager(wire),
                        kuma = UptimeKuma(wire),
                    )
                    import.run(
                        saved = saved,
                        environment = importEnvironment(source, fields, container.secrets, demoMode, !permitted && !vpn),
                    ) { done, total, name ->
                        scope.launch {
                            progress = if (demoMode) "Preparing the sample results…" else "$name ($done of $total)"
                        }
                    }
                }
                report = result
                selected = result.candidates.filter { !it.duplicate && !it.missingAddress }.map { it.key }.toSet()
            } catch (cancelled: CancellationException) {
                report = DiscoveryReport(
                    sample = demoMode,
                    ranNetwork = !demoMode,
                    cancelled = true,
                    source = source,
                    headline = if (source == DiscoverySource.LAN) "Discovery stopped. Nothing was added." else "Import stopped. Nothing was added.",
                    candidates = emptyList(),
                )
            } catch (_: Exception) {
                error = if (source == DiscoverySource.LAN) "Discovery could not finish." else "Import could not finish."
            }
            running = false
            progress = ""
        }
    }

    fun cancel() {
        job?.cancel()
    }

    fun confirm() {
        if (saving || running) return
        val current = report ?: return
        if (demoMode) {
            addedNote = "Sample mode does not save services. Nothing was written."
            return
        }
        saving = true
        scope.launch {
            try {
                val currentSaved = container.repository.servicesOnce()
                val result = confirmDiscoveryAdd(current, selected, currentSaved) { candidate ->
                    container.repository.save(discoveredService(candidate)).allowed
                }
                report = result.report
                selected = result.selected
                addedNote = if (result.added == 0) {
                    "No services were added."
                } else {
                    "Added ${result.added} ${if (result.added == 1) "service" else "services"}."
                }
                onAdded(result.added)
            } finally {
                saving = false
            }
        }
    }

    DiscoveryScreen(
        source = source,
        demoMode = demoMode,
        scanFrom = scanFrom,
        onScanFromChange = { scanFrom = it },
        report = report,
        running = running || saving,
        progress = progress,
        error = error,
        selected = selected,
        addedNote = addedNote,
        finishOnboarding = finishOnboarding,
        onToggle = { key, on -> selected = if (on) selected + key else selected - key },
        onStart = { start() },
        onCancel = { cancel() },
        onConfirm = { confirm() },
        onClose = onClose,
        modifier = modifier,
    )
}

private fun importEnvironment(
    source: DiscoverySource,
    fields: IntegrationFields,
    secrets: SecretBox,
    demoMode: Boolean,
    permissionOff: Boolean,
): ImportEnvironment = when (source) {
    DiscoverySource.PROXMOX -> {
        val url = fields.get(IntegrationFields.PVE_URL)
        ImportEnvironment(
            demoMode = demoMode,
            permissionOff = permissionOff,
            source = source,
            baseUrl = url,
            token = secrets.get(SecretBox.PROXMOX)?.let { originSecretFor(it, url) }.orEmpty(),
        )
    }
    DiscoverySource.NPM -> {
        val url = fields.get(IntegrationFields.NPM_URL)
        val saved = secrets.get(SecretBox.NPM)?.let { originSecretFor(it, url) }?.split('\n', limit = 2).orEmpty()
        ImportEnvironment(
            demoMode = demoMode,
            permissionOff = permissionOff,
            source = source,
            baseUrl = url,
            identity = saved.getOrNull(0).orEmpty(),
            secret = saved.getOrNull(1).orEmpty(),
        )
    }
    DiscoverySource.UPTIME_KUMA -> ImportEnvironment(
        demoMode = demoMode,
        permissionOff = permissionOff,
        source = source,
        baseUrl = fields.get(IntegrationFields.KUMA_URL),
        slug = fields.get(IntegrationFields.KUMA_SLUG),
    )
    DiscoverySource.LAN -> ImportEnvironment(demoMode, permissionOff, source, "")
}

@Composable
fun DiscoveryScreen(
    source: DiscoverySource,
    demoMode: Boolean,
    scanFrom: String,
    onScanFromChange: (String) -> Unit,
    report: DiscoveryReport?,
    running: Boolean,
    progress: String,
    error: String?,
    selected: Set<String>,
    addedNote: String?,
    finishOnboarding: Boolean,
    onToggle: (String, Boolean) -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = when (source) {
        DiscoverySource.LAN -> if (demoMode) "Sample discovery" else "Find services"
        DiscoverySource.PROXMOX -> if (demoMode) "Sample Proxmox import" else "Import from Proxmox"
        DiscoverySource.UPTIME_KUMA -> if (demoMode) "Sample Uptime Kuma import" else "Import from Uptime Kuma"
        DiscoverySource.NPM -> if (demoMode) "Sample Nginx Proxy Manager import" else "Import from Nginx Proxy Manager"
    }
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) { Text("Close") }
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(
            when {
                demoMode && source == DiscoverySource.LAN ->
                    "Sample discovery. Nothing is checked on the network, and nothing is saved."
                demoMode ->
                    "Sample import. Nothing is checked on the network, and nothing is saved."
                source == DiscoverySource.LAN ->
                    "HomeLab Deck looks for common services on this network. It stays on the LAN, does not trust a new certificate, and adds nothing until you confirm."
                else ->
                    "This reads the integration you already connected. The saved login is sent only to that address. Nothing is added until you confirm."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Start this when you want it. HomeLab Deck does not scan or import on its own.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (source == DiscoverySource.LAN) {
            OutlinedTextField(
                value = scanFrom,
                onValueChange = onScanFromChange,
                label = { Text("This phone's LAN address") },
                supportingText = { Text("Used to choose the /24 to scan. Example: 192.168.1.20") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !running,
            )
        }
        if (running) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.semantics { contentDescription = "Running discovery" },
            ) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                Text(progress.ifBlank { "Looking…" }, style = MaterialTheme.typography.bodyMedium)
            }
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Cancel") }
        } else {
            Button(
                onClick = onStart,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(
                    when {
                        demoMode && report == null && source == DiscoverySource.LAN -> "Run sample discovery"
                        demoMode && source == DiscoverySource.LAN -> "Run sample discovery again"
                        demoMode && report == null -> "Run sample import"
                        demoMode -> "Run sample import again"
                        report == null && source == DiscoverySource.LAN -> "Find services"
                        report == null -> "Read services"
                        source == DiscoverySource.LAN -> "Find again"
                        else -> "Read again"
                    },
                )
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        addedNote?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        if (report == null && !running) {
            Text(
                if (source == DiscoverySource.LAN) {
                    "Manual setup stays available. You can add a service yourself at any time."
                } else {
                    "Connect the integration first, then start the import."
                },
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        report?.let { result ->
            SummaryCard(result)
            result.candidates.forEach { candidate ->
                CandidateCard(
                    candidate = candidate,
                    checked = candidate.key in selected,
                    enabled = !candidate.duplicate && !candidate.missingAddress && !running,
                    onToggle = { onToggle(candidate.key, it) },
                )
            }
            val addable = result.candidates.count { it.key in selected && !it.duplicate && !it.missingAddress }
            Button(
                onClick = onConfirm,
                enabled = addable > 0 && !running,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(
                    when {
                        demoMode -> "Review sample selection"
                        addable == 1 -> "Add 1 service"
                        else -> "Add $addable services"
                    },
                )
            }
            if (finishOnboarding) {
                Text(
                    "You can also skip and add services later.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!result.ranNetwork) {
                Text(
                    if (result.sample) "No network checks ran. Sample results are labeled examples." else "No network checks ran.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SummaryCard(report: DiscoveryReport) {
    Surface(
        shape = LabDeckLargeIncreased,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (report.sample) "Sample result" else "Result", style = MaterialTheme.typography.titleSmall)
            Text(report.headline, style = MaterialTheme.typography.bodyLarge)
            val ready = report.candidates.count { !it.duplicate && !it.missingAddress }
            val duplicates = report.candidates.count { it.duplicate }
            val missing = report.candidates.count { it.missingAddress }
            Text(
                "$ready ready to add · $duplicates already saved · $missing without an address",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CandidateCard(
    candidate: DiscoveryCandidate,
    checked: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val status = when {
        candidate.missingAddress -> "No address"
        candidate.duplicate -> "Already saved"
        candidate.sample -> "Sample"
        else -> "Found"
    }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked && enabled,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onToggle,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = "${candidate.name}, $status, ${candidate.url.ifBlank { "no address" }}"
            },
    ) {
        Row(
            Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked && enabled, onCheckedChange = null, enabled = enabled)
            ServiceMark(iconKey = candidate.iconKey, name = candidate.name, modifier = Modifier.size(40.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(candidate.name, style = MaterialTheme.typography.titleMedium)
                Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (candidate.url.isNotBlank()) {
                    Text(candidate.url, style = LabDeckType.dataMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(candidate.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(candidate.groupName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
