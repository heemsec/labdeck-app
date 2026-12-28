package dev.heems.labdeck.ui.checkup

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.R
import dev.heems.labdeck.checks.CheckupEnvironment
import dev.heems.labdeck.checks.CheckupFinding
import dev.heems.labdeck.checks.CheckupReport
import dev.heems.labdeck.checks.CheckupServiceOutcome
import dev.heems.labdeck.checks.CheckupServiceResult
import dev.heems.labdeck.checks.CheckupSeverity
import dev.heems.labdeck.checks.SavedCa
import dev.heems.labdeck.data.SampleCatalog
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.ui.LocalAppContainer
import dev.heems.labdeck.ui.theme.LabDeckDesign
import dev.heems.labdeck.ui.theme.LabDeckLargeIncreased
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CheckupPane(
    services: List<ServiceEntity>,
    demoMode: Boolean,
    onClose: () -> Unit,
    onOpenService: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    var report by remember(demoMode, services.map { it.id }) { mutableStateOf<CheckupReport?>(null) }
    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    fun run() {
        if (running) return
        running = true
        error = null
        progress = if (demoMode) "Preparing the sample checkup…" else "Starting the checkup…"
        scope.launch {
            val saved = container.settings.readNow()
            val phase = if (saved.demoMode) container.engine.phase.value else container.engine.refreshPresence()
            val permitted = container.localNetworkGranted()
            val vpn = phase.vpn
            val environment = CheckupEnvironment(
                demoMode = saved.demoMode,
                atHome = (permitted && phase.home) || vpn,
                permissionOff = !permitted && !vpn,
                cleartextHosts = saved.cleartextHosts.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet(),
            )
            val cas = if (saved.demoMode) {
                emptyList()
            } else {
                withContext(Dispatchers.IO) {
                    container.database.trustedCas().list().map { SavedCa(it.label, it.notAfter) }
                }
            }
            report = runCatching {
                container.checkup.run(services, cas, environment) { done, total, name ->
                    withContext(Dispatchers.Main) {
                        progress = if (name.isBlank()) "Finishing…" else "Checking $name ($done of $total)"
                    }
                }
            }.getOrElse {
                error = "The security checkup could not finish."
                null
            }
            running = false
            progress = ""
        }
    }
    CheckupScreen(
        report = report,
        running = running,
        progress = progress,
        error = error,
        demoMode = demoMode,
        serviceCount = services.size,
        onRun = { run() },
        onClose = onClose,
        onOpenService = onOpenService,
        canOpen = { id -> SampleCatalog.allowsLiveOpen(id, demoMode) },
        modifier = modifier,
    )
}

@Composable
fun CheckupScreen(
    report: CheckupReport?,
    running: Boolean,
    progress: String,
    error: String?,
    demoMode: Boolean,
    serviceCount: Int,
    onRun: () -> Unit,
    onClose: () -> Unit,
    onOpenService: (String) -> Unit,
    canOpen: (String) -> Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) { Text("Close") }
        Text("Security checkup", style = MaterialTheme.typography.headlineSmall)
        Text(
            if (demoMode) {
                "Sample checkup. Nothing is checked on the network, and nothing is saved."
            } else {
                "This reviews saved services only. It stays on the LAN, does not scan the network, and does not change certificates or settings."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Run the checkup when you want a fresh look. HomeLab Deck does not start it on its own.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onRun,
            enabled = !running,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(
                when {
                    demoMode && report == null -> "Run sample checkup"
                    demoMode -> "Run sample checkup again"
                    report == null -> "Run checkup"
                    else -> "Run again"
                },
            )
        }
        if (running) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.semantics { contentDescription = "Running security checkup" },
            ) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                Text(progress.ifBlank { "Checking saved services…" }, style = MaterialTheme.typography.bodyMedium)
            }
        }
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        if (report == null && !running) {
            Text(
                if (serviceCount == 0) {
                    "Add a saved service, then run the checkup."
                } else {
                    "The checkup looks at unencrypted HTTP, certificates, and recommended security headers."
                },
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        report?.let { result ->
            SummaryCard(result)
            if (result.extraFindings.isNotEmpty()) {
                Text("Saved certificate authorities", style = MaterialTheme.typography.titleSmall)
                result.extraFindings.forEach { FindingCard(it, onOpen = null) }
            }
            Text("Services", style = MaterialTheme.typography.titleSmall)
            result.services.forEach { service ->
                ServiceResultCard(
                    result = service,
                    canOpen = canOpen(service.serviceId),
                    sample = result.sample,
                    onOpen = { onOpenService(service.serviceId) },
                )
            }
            if (!result.ranNetwork) {
                Text(
                    if (result.sample) {
                        "No network checks ran. Sample results are labeled examples."
                    } else {
                        "No network checks ran."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SummaryCard(report: CheckupReport) {
    Surface(
        shape = LabDeckLargeIncreased,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (report.sample) "Sample result" else "Result", style = MaterialTheme.typography.titleSmall)
            Text(report.headline, style = MaterialTheme.typography.bodyLarge)
            Text(
                "${report.findingsCount} with findings · ${report.recommendationCount} with recommendations · ${report.passedCount} passed · ${report.uncheckedCount} could not be checked",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ServiceResultCard(
    result: CheckupServiceResult,
    canOpen: Boolean,
    sample: Boolean,
    onOpen: () -> Unit,
) {
    val palette = LabDeckDesign.status
    val (word, color, icon) = when (result.outcome) {
        CheckupServiceOutcome.PASSED -> Triple("Passed", palette.upForeground, R.drawable.ic_check_circle)
        CheckupServiceOutcome.RECOMMENDATIONS -> Triple("Recommendations", palette.slowForeground, R.drawable.ic_schedule)
        CheckupServiceOutcome.FINDINGS -> Triple("Findings", palette.downForeground, R.drawable.ic_error_filled)
        CheckupServiceOutcome.UNCHECKED -> Triple("Could not check", palette.unknownForeground, R.drawable.ic_help)
    }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "${result.serviceName}, $word. ${result.summary}"
            },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(result.serviceName, style = MaterialTheme.typography.titleSmall)
                    Text(word, style = MaterialTheme.typography.labelMedium, color = color)
                    Text(result.summary, style = MaterialTheme.typography.bodyMedium)
                    result.uncheckedReason?.takeIf { result.outcome != CheckupServiceOutcome.UNCHECKED }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            result.findings.forEach { finding -> FindingBody(finding) }
            if (canOpen) {
                OutlinedButton(
                    onClick = onOpen,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Open ${result.serviceName}") }
            } else if (sample) {
                Text(
                    "Sample data. HomeLab Deck does not open this placeholder address.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FindingCard(finding: CheckupFinding, onOpen: (() -> Unit)?) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FindingBody(finding)
            if (onOpen != null) {
                OutlinedButton(onClick = onOpen, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Open ${finding.serviceName ?: "service"}")
                }
            }
        }
    }
}

@Composable
private fun FindingBody(finding: CheckupFinding) {
    val palette = LabDeckDesign.status
    val (word, color) = when (finding.severity) {
        CheckupSeverity.ISSUE -> "Needs attention" to palette.downForeground
        CheckupSeverity.WARNING -> "Warning" to palette.slowForeground
        CheckupSeverity.RECOMMENDATION -> "Recommendation" to MaterialTheme.colorScheme.secondary
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "${finding.title}, $word. ${finding.why} ${finding.fix}"
        },
    ) {
        Text(finding.title, style = MaterialTheme.typography.titleSmall)
        Text(word, style = MaterialTheme.typography.labelMedium, color = color)
        Text("Why this matters", style = MaterialTheme.typography.labelMedium)
        Text(finding.why, style = MaterialTheme.typography.bodyMedium)
        Text("Suggested fix", style = MaterialTheme.typography.labelMedium)
        Text(finding.fix, style = MaterialTheme.typography.bodyMedium)
    }
}
