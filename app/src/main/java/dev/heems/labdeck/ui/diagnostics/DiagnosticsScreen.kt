package dev.heems.labdeck.ui.diagnostics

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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import dev.heems.labdeck.checks.DiagnosticEnvironment
import dev.heems.labdeck.checks.DiagnosticOutcome
import dev.heems.labdeck.checks.DiagnosticReport
import dev.heems.labdeck.checks.DiagnosticStep
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.ui.LocalAppContainer
import dev.heems.labdeck.ui.theme.LabDeckDesign
import kotlinx.coroutines.launch
import dev.heems.labdeck.ui.theme.LabDeckLargeIncreased
import dev.heems.labdeck.ui.theme.LabDeckType

@Composable
fun DiagnosePane(
    service: ServiceEntity,
    runTick: Int,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    var report by remember(service.id) { mutableStateOf<DiagnosticReport?>(null) }
    var running by remember(service.id) { mutableStateOf(false) }
    var error by remember(service.id) { mutableStateOf<String?>(null) }
    fun run() {
        if (running) return
        running = true
        error = null
        scope.launch {
            val saved = container.settings.readNow()
            val phase = if (saved.demoMode) container.engine.phase.value else container.engine.refreshPresence()
            val permitted = container.localNetworkGranted()
            val vpn = phase.vpn
            val environment = DiagnosticEnvironment(
                demoMode = saved.demoMode,
                atHome = (permitted && phase.home) || vpn,
                permissionOff = !permitted && !vpn,
            )
            report = runCatching { container.diagnostics.run(service, environment) }.getOrElse {
                error = "The diagnostic checks could not finish."
                null
            }
            running = false
        }
    }
    LaunchedEffect(service.id, runTick) { run() }
    DiagnosticsScreen(
        serviceName = service.name,
        report = report,
        running = running,
        error = error,
        onRun = { run() },
        onClose = onClose,
        modifier = modifier,
    )
}

@Composable
fun DiagnosticsScreen(
    serviceName: String,
    report: DiagnosticReport?,
    running: Boolean,
    error: String?,
    onRun: () -> Unit,
    onClose: () -> Unit,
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
        Text("Diagnose $serviceName", style = MaterialTheme.typography.headlineSmall)
        Text(
            if (report?.steps?.any { it.kind == dev.heems.labdeck.checks.DiagnosticStepKind.SAMPLE } == true) {
                "Sample diagnostics. Nothing is checked on the network."
            } else {
                "These checks stay on the LAN and do not change the service."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onRun,
            enabled = !running,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(if (report == null) "Run checks" else "Run again")
        }
        if (running) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.semantics { contentDescription = "Running diagnostic checks" },
            ) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                Text("Running DNS, reachability, port, and service checks…", style = MaterialTheme.typography.bodyMedium)
            }
        }
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        report?.let { result ->
            Surface(
                shape = LabDeckLargeIncreased,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Likely cause", style = MaterialTheme.typography.titleSmall)
                    Text(result.likelyCause, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Text("Checks", style = MaterialTheme.typography.titleSmall)
            result.steps.forEach { step -> StepCard(step) }
            Text("Suggested next steps", style = MaterialTheme.typography.titleSmall)
            result.nextSteps.forEachIndexed { index, step ->
                Text("${index + 1}. $step", style = MaterialTheme.typography.bodyMedium)
            }
            if (!result.ranNetwork) {
                Text(
                    "No network checks ran.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun StepCard(step: DiagnosticStep) {
    val palette = LabDeckDesign.status
    val (word, color) = when (step.outcome) {
        DiagnosticOutcome.PASS -> "Passed" to palette.upForeground
        DiagnosticOutcome.FAIL -> "Failed" to palette.downForeground
        DiagnosticOutcome.INCONCLUSIVE -> "Unclear" to palette.slowForeground
        DiagnosticOutcome.SKIP -> "Skipped" to palette.unknownForeground
    }
    val icon = when (step.outcome) {
        DiagnosticOutcome.PASS -> R.drawable.ic_check_circle
        DiagnosticOutcome.FAIL -> R.drawable.ic_error_filled
        DiagnosticOutcome.INCONCLUSIVE -> R.drawable.ic_schedule
        DiagnosticOutcome.SKIP -> R.drawable.ic_help
    }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "${step.title}, $word. ${step.detail}"
            },
    ) {
        Row(
            Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(step.title, style = MaterialTheme.typography.titleSmall)
                Text(word, style = MaterialTheme.typography.labelMedium, color = color)
                Text(step.detail, style = LabDeckType.dataMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
