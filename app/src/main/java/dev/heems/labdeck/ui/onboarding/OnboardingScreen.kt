package dev.heems.labdeck.ui.onboarding

import android.annotation.SuppressLint
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.R
import dev.heems.labdeck.discovery.DiscoverySource
import dev.heems.labdeck.net.normalizeServiceUrl
import dev.heems.labdeck.ui.DashboardViewModel
import dev.heems.labdeck.ui.LocalAppContainer
import dev.heems.labdeck.ui.ShellViewModel
import dev.heems.labdeck.ui.discovery.DiscoveryPane
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    shell: ShellViewModel,
    dashboard: DashboardViewModel,
    modifier: Modifier = Modifier,
) {
    val container = LocalAppContainer.current
    var step by remember { mutableIntStateOf(if (Build.VERSION.SDK_INT >= 37) 0 else 1) }
    var probe by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var discover by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val savedServices by dashboard.services.collectAsState()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        step = 1
    }
    val alerts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    if (discover) {
        DiscoveryPane(
            saved = savedServices,
            demoMode = container.settings.readNow().demoMode,
            source = DiscoverySource.LAN,
            defaultScanFrom = probe.ifBlank { container.settings.readNow().probeHost },
            onClose = { discover = false },
            onAdded = { added ->
                if (added > 0) shell.finishOnboarding() else discover = false
            },
            finishOnboarding = true,
            modifier = modifier,
        )
        return
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.onboarding_title), style = MaterialTheme.typography.headlineSmall)
        when (step) {
            0 -> {
                Text(stringResource(R.string.onboarding_permission), style = MaterialTheme.typography.bodyLarge)
                Button(onClick = { permission.launch(localNetworkPermission()) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.onboarding_allow))
                }
                if (Build.VERSION.SDK_INT >= 33) {
                    Text("HomeLab Deck can notify you when a service stays down, comes back, or a certificate is close to expiring. You can skip this.")
                    Button(onClick = { alerts.launch(android.Manifest.permission.POST_NOTIFICATIONS) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Allow alerts") }
                }
                TextButton(onClick = { step = 1 }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.onboarding_skip)) }
            }
            1 -> {
                Text(stringResource(R.string.onboarding_probe), style = MaterialTheme.typography.bodyLarge)
                OutlinedTextField(probe, { probe = it }, label = { Text(stringResource(R.string.settings_probe)) }, modifier = Modifier.fillMaxWidth())
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(onClick = {
                    scope.launch {
                        shell.setProbe(probe.trim())
                        step = 2
                    }
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.onboarding_continue)) }
            }
            else -> {
                Text(stringResource(R.string.onboarding_service), style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Finding services is optional. HomeLab Deck does not scan until you ask, and nothing is added until you confirm.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { discover = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Find services on this network") }
                OutlinedButton(
                    onClick = { manual = !manual },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(if (manual) "Hide manual setup" else "Add a service yourself") }
                if (manual) {
                    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.editor_name)) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(url, { url = it }, label = { Text(stringResource(R.string.editor_url)) }, modifier = Modifier.fillMaxWidth(), supportingText = {
                        val shown = normalizeServiceUrl(url).normalized
                        if (shown != null && shown != url.trim()) Text(stringResource(R.string.editor_will_save, shown))
                    })
                    message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Button(onClick = {
                        val shown = normalizeServiceUrl(url).normalized ?: url.trim()
                        scope.launch {
                            val service = dev.heems.labdeck.data.ServiceEntity(
                                id = java.util.UUID.randomUUID().toString(),
                                name = name.ifBlank { "Service" },
                                groupName = "Server",
                                url = shown,
                                iconKey = "",
                                checkType = "HTTP",
                            )
                            val decision = dashboard.save(service)
                            if (decision.allowed) {
                                shell.finishOnboarding()
                            } else {
                                message = decision.reasonCode.name
                            }
                        }
                    }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.editor_save)) }
                }
                TextButton(onClick = { shell.finishOnboarding() }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.onboarding_skip)) }
            }
        }
    }
}

@SuppressLint("InlinedApi")
private fun localNetworkPermission(): String = android.Manifest.permission.ACCESS_LOCAL_NETWORK
