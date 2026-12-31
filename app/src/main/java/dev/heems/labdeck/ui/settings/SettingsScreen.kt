package dev.heems.labdeck.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.coroutines.withContext
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.BuildConfig
import dev.heems.labdeck.ui.brand.LegalDocument
import dev.heems.labdeck.ui.brand.LegalPage
import androidx.glance.appwidget.updateAll
import dev.heems.labdeck.R
import dev.heems.labdeck.data.BlockedRequestEntity
import dev.heems.labdeck.net.ConfigResult
import dev.heems.labdeck.net.LanConfig
import dev.heems.labdeck.ui.LocalAppContainer
import dev.heems.labdeck.ui.theme.LabDeckType
import dev.heems.labdeck.ui.theme.LabDeckDesign
import dev.heems.labdeck.ui.theme.LabDeckLargeIncreased
import dev.heems.labdeck.checks.formatQuietMinutes
import dev.heems.labdeck.ui.theme.LabDeckThemeMode

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    themeMode: LabDeckThemeMode,
    onThemeModeChange: (LabDeckThemeMode) -> Unit,
    useMaterialYou: Boolean,
    onUseMaterialYouChange: (Boolean) -> Unit,
    probeHost: String,
    onProbeHostChange: (String) -> Unit,
    vpnCidr: String,
    vpnConfirmed: Boolean,
    onVpnCidrChange: (String) -> Unit,
    onVpnConfirm: () -> Unit,
    suffixes: String,
    onSuffixesChange: (String) -> Unit,
    blocked: List<BlockedRequestEntity>,
    modifier: Modifier = Modifier,
    onOpenCertificates: () -> Unit = {},
    onOpenCheckup: () -> Unit = {},
    onOpenDiscovery: () -> Unit = {},
    onOpenDisplay: () -> Unit = {},
) {
    val container = LocalAppContainer.current
    val sessions = androidx.lifecycle.viewmodel.compose.viewModel<dev.heems.labdeck.ui.browser.BrowserSessionModel>().sessions
    val spacing = LabDeckDesign.spacing
    val transparentItem = ListItemDefaults.colors(containerColor = Color.Transparent)
    val hairline = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    var legalName by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val legal = legalName?.let { runCatching { LegalPage.valueOf(it) }.getOrNull() }
    val openLegal = legal
    if (openLegal != null) {
        LegalDocument(openLegal, onBack = { legalName = null }, modifier)
        return
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.screenHorizontal)
            .padding(top = spacing.space6, bottom = spacing.space8),
    ) {
        Text(
            text = stringResource(R.string.nav_settings),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        SectionLabel(
            text = stringResource(R.string.settings_section_appearance),
            modifier = Modifier.padding(top = spacing.space6, bottom = spacing.space2),
        )
        Surface(
            shape = LabDeckLargeIncreased,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = hairline,
        ) {
            Column(modifier = Modifier.padding(vertical = spacing.space2)) {
                Text(
                    text = stringResource(R.string.settings_theme),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = spacing.space4, vertical = spacing.space2),
                )
                val modes = LabDeckThemeMode.entries
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.space4),
                ) {
                    modes.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                        ) {
                            Text(stringResource(mode.labelRes()))
                        }
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(top = spacing.space3),
                )
                ListItem(
                    supportingContent = {
                        Text(stringResource(R.string.settings_material_you_hint))
                    },
                    trailingContent = {
                        Switch(
                            checked = useMaterialYou,
                            onCheckedChange = onUseMaterialYouChange,
                        )
                    },
                    colors = transparentItem,
                ) {
                    Text(stringResource(R.string.settings_material_you))
                }
            }
        }
        SectionLabel(
            text = stringResource(R.string.settings_section_network),
            modifier = Modifier.padding(top = spacing.space6, bottom = spacing.space2),
        )
        Surface(
            shape = LabDeckLargeIncreased,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = hairline,
        ) {
            Column(
                modifier = Modifier.padding(spacing.space4),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(spacing.space3),
            ) {
                OutlinedTextField(
                    value = probeHost,
                    onValueChange = onProbeHostChange,
                    label = { Text(stringResource(R.string.settings_probe)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = vpnCidr,
                    onValueChange = onVpnCidrChange,
                    label = { Text(stringResource(R.string.settings_vpn)) },
                    supportingText = { Text(stringResource(R.string.settings_vpn_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                val vpnEntries = vpnCidr.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
                val vpnCheck = LanConfig.vpnList(vpnEntries, confirmed = vpnConfirmed)
                when (vpnCheck.result) {
                    ConfigResult.WARN_CONFIRM_REQUIRED -> {
                        Text(
                            stringResource(R.string.settings_vpn_confirm),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(onClick = onVpnConfirm) {
                            Text(stringResource(R.string.settings_vpn_confirm_action))
                        }
                    }
                    ConfigResult.INVALID -> Text(
                        vpnCheck.reasonCode.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    else -> vpnCheck.indexedWarnings.forEach { warning ->
                        Text(
                            stringResource(R.string.settings_suffix_warning, warning.index, warning.code),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                OutlinedTextField(
                    value = suffixes,
                    onValueChange = onSuffixesChange,
                    label = { Text(stringResource(R.string.settings_suffixes)) },
                    supportingText = {
                        val notes = suffixes.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
                            .map { LanConfig.suffix(it) }
                            .filter { it.warnings.isNotEmpty() || it.result == ConfigResult.INVALID }
                        if (notes.isNotEmpty()) {
                            Text(
                                notes.joinToString("\n") { check ->
                                    val code = check.warnings.joinToString(", ").ifEmpty { check.reasonCode.orEmpty() }
                                    "${check.canonical ?: ""} $code".trim()
                                },
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        val demoSettings by container.settings.flow.collectAsStateWithLifecycle(container.settings.readNow())
        val demoScope = rememberCoroutineScope()
        val demoContext = LocalContext.current
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.sample_switch))
            Switch(checked = demoSettings.demoMode, onCheckedChange = { on ->
                demoScope.launch {
                    container.settings.setDemoMode(on)
                    (demoContext.applicationContext as? dev.heems.labdeck.LabDeckApplication)?.let {
                        dev.heems.labdeck.widget.pushWidgetFrom(it, force = true)
                    }
                }
            })
        }
        Text(stringResource(R.string.sample_switch_hint), style = MaterialTheme.typography.bodyMedium)
        SectionLabel(text = "Privacy", modifier = Modifier.padding(top = spacing.space6, bottom = spacing.space2))
        val privacyScope = rememberCoroutineScope()
        val privacyContext = LocalContext.current
        val privacyResources = LocalResources.current
        val activity = androidx.activity.compose.LocalActivity.current
        var screenshotsOff by remember { mutableStateOf(container.settings.readNow().flagSecure) }
        var appLockOn by remember { mutableStateOf(container.settings.readNow().appLock) }
        var crashOn by remember { mutableStateOf(dev.heems.labdeck.crash.CrashConsent(privacyContext).enabled()) }
        var passphrase by remember { mutableStateOf("") }
        var passphraseAgain by remember { mutableStateOf("") }
        var tilePasswordVisible by remember { mutableStateOf(false) }
        val showingSecrets = dev.heems.labdeck.security.secretsVisible(passphrase, passphraseAgain) || tilePasswordVisible
        dev.heems.labdeck.ui.ReportSecrets(showingSecrets)
        var includeSecrets by remember { mutableStateOf(false) }
        var exportNote by remember { mutableStateOf("") }
        var pendingImport by remember { mutableStateOf<ByteArray?>(null) }
        var skipPins by remember { mutableStateOf(false) }
        var blockedFilter by remember { mutableStateOf("All") }
        var blockedQuery by remember { mutableStateOf("") }
        var blockedDetail by remember { mutableStateOf<BlockedRequestEntity?>(null) }
        val createExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            privacyScope.launch {
                val payload = dev.heems.labdeck.export.ExportStore.snapshot(container.database, container.settings, container.secrets, includeSecrets)
                val bytes = withContext(kotlinx.coroutines.Dispatchers.Default) {
                    dev.heems.labdeck.export.ExportStore.seal(passphrase, payload, includeSecrets)
                }
                privacyContext.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                val readBack = privacyContext.contentResolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArray(dev.heems.labdeck.export.ExportContainer.MAX_FILE + 1)
                    var offset = 0
                    while (offset < buffer.size) {
                        val read = input.read(buffer, offset, buffer.size - offset)
                        if (read < 0) break
                        offset += read
                    }
                    buffer.copyOf(offset)
                }
                val verified = readBack != null && withContext(kotlinx.coroutines.Dispatchers.Default) {
                    dev.heems.labdeck.export.ExportContainer.read(readBack, passphrase) is dev.heems.labdeck.export.ExportRead.Ok
                }
                exportNote = if (verified) "Export saved and checked." else "The saved file could not be read back."
            }
        }
        val openImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            privacyScope.launch {
                val bytes = privacyContext.contentResolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArray(dev.heems.labdeck.export.ExportContainer.MAX_FILE + 1)
                    var offset = 0
                    while (offset < buffer.size) {
                        val read = input.read(buffer, offset, buffer.size - offset)
                        if (read < 0) break
                        offset += read
                    }
                    buffer.copyOf(offset)
                } ?: return@launch
                val read = withContext(kotlinx.coroutines.Dispatchers.Default) {
                    dev.heems.labdeck.export.ExportContainer.read(bytes, passphrase)
                }
                when (read) {
                    is dev.heems.labdeck.export.ExportRead.Failed -> exportNote = when (read.code) {
                        "DECRYPT_FAILED" -> "Wrong passphrase, or the file was changed or damaged."
                        "BAD_MAGIC" -> "This isn't a HomeLab Deck export."
                        else -> read.code
                    }
                    is dev.heems.labdeck.export.ExportRead.Ok -> {
                        pendingImport = read.payload
                        val skipped = dev.heems.labdeck.export.ExportStore.skippedDeviceNotes(read.payload, container.gate)
                        exportNote = dev.heems.labdeck.export.ExportStore.summary(read.payload) +
                            if (skipped.isEmpty()) {
                                ""
                            } else {
                                " " + privacyResources.getQuantityString(
                                    R.plurals.import_skipped_devices,
                                    skipped.size,
                                    skipped.size,
                                    skipped.joinToString(", "),
                                )
                            }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.settings_flag_secure))
            Switch(checked = screenshotsOff, onCheckedChange = {
                if (!it) {
                    confirmAuth(activity) {
                        screenshotsOff = false
                        privacyScope.launch { container.settings.setFlagSecure(false) }
                    }
                    return@Switch
                }
                screenshotsOff = it
                privacyScope.launch { container.settings.setFlagSecure(it) }
            })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.settings_app_lock))
            Switch(checked = appLockOn, onCheckedChange = {
                if (!it) {
                    confirmAuth(activity) {
                        appLockOn = false
                        privacyScope.launch {
                            container.settings.setAppLock(false)
                        }
                    }
                    return@Switch
                }
                confirmAuth(activity) {
                    appLockOn = true
                    privacyScope.launch {
                        container.settings.setAppLock(true)
                    }
                }
            })
        }
        TextButton(onClick = {
            confirmAuth(activity) {
                val next = when (container.settings.readNow().lockTimeoutMs) {
                    0L -> 30_000L
                    30_000L -> 60_000L
                    60_000L -> 5 * 60_000L
                    5 * 60_000L -> 15 * 60_000L
                    15 * 60_000L -> 60 * 60_000L
                    else -> 0L
                }
                privacyScope.launch { container.settings.setLockTimeoutMs(next) }
            }
        }) { Text("Lock after ${container.settings.readNow().lockTimeoutMs / 1000} seconds in the background") }
        var reauthOn by remember { mutableStateOf(container.settings.readNow().reauthActions) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Ask again before sensitive actions")
            Switch(checked = reauthOn, onCheckedChange = { on ->
                val apply = {
                    reauthOn = on
                    privacyScope.launch { container.settings.setReauthActions(on) }
                    Unit
                }
                if (!on) confirmAuth(activity, apply) else apply()
            })
        }
        if (dev.heems.labdeck.crash.CrashReporting.available) {
            Text(stringResource(R.string.settings_crash_hint), style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_crash))
                Switch(checked = crashOn, onCheckedChange = { enabled ->
                    crashOn = enabled
                    if (enabled) {
                        dev.heems.labdeck.crash.CrashConsent(privacyContext).set(true)
                        (privacyContext.applicationContext as? dev.heems.labdeck.LabDeckApplication)?.let {
                            dev.heems.labdeck.crash.CrashReporting.start(it)
                        }
                    } else {
                        dev.heems.labdeck.crash.CrashReporting.disable(privacyContext)
                    }
                })
            }
        } else {
            Text(stringResource(R.string.settings_crash_hint), style = MaterialTheme.typography.bodyMedium)
        }
        androidx.compose.runtime.LaunchedEffect(screenshotsOff, appLockOn, showingSecrets) {
            val window = activity?.window ?: return@LaunchedEffect
            dev.heems.labdeck.security.applySecureWindow(window, screenshotsOff, showingSecrets, lockOn = appLockOn)
        }
        OutlinedTextField(passphrase, { passphrase = it }, label = { Text("Export passphrase") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(passphraseAgain, { passphraseAgain = it }, label = { Text("Export passphrase again") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Include tokens and passwords")
            Switch(checked = includeSecrets, onCheckedChange = { on ->
                if (on) confirmAuth(activity) { includeSecrets = true } else includeSecrets = false
            })
        }
        Button(onClick = {
            when {
                passphrase.length < 12 -> exportNote = "Use at least 12 characters."
                passphrase != passphraseAgain -> exportNote = "The two passphrases do not match."
                includeSecrets -> confirmAuth(activity) { createExport.launch("homelabdeck.labdeck") }
                else -> createExport.launch("homelabdeck.labdeck")
            }
        }) { Text(stringResource(R.string.settings_export)) }
        Button(onClick = { openImport.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.settings_import)) }
        if (exportNote.isNotEmpty()) Text(exportNote)
        pendingImport?.let { payload ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Import certificate pins")
                Switch(checked = !skipPins, onCheckedChange = { skipPins = !it })
            }
            Button(onClick = {
                val apply = {
                    privacyScope.launch {
                        dev.heems.labdeck.export.ExportStore.replace(
                            container.database,
                            container.settings,
                            container.secrets,
                            payload,
                            container.gate,
                            importPins = !skipPins,
                            boundOrigins = listOf(
                                dev.heems.labdeck.integrations.IntegrationFields.HA_URL,
                                dev.heems.labdeck.integrations.IntegrationFields.PVE_URL,
                                dev.heems.labdeck.integrations.IntegrationFields.NPM_URL,
                            ).mapNotNull { key ->
                                dev.heems.labdeck.widget.loginOrigin(
                                    dev.heems.labdeck.integrations.IntegrationFields(privacyContext).get(key),
                                )
                            }.toSet(),
                        )
                        container.engine.reconcilePostedOutages()
                        val skipped = dev.heems.labdeck.export.ExportStore.skippedDeviceNotes(payload, container.gate)
                        pendingImport = null
                        exportNote = if (skipped.isEmpty()) {
                            privacyResources.getString(R.string.import_replaced)
                        } else {
                            privacyResources.getString(
                                R.string.import_replaced_skipped,
                                privacyResources.getQuantityString(
                                    R.plurals.import_skipped_devices_done,
                                    skipped.size,
                                    skipped.size,
                                    skipped.joinToString(", "),
                                ),
                            )
                        }
                    }
                    Unit
                }
                val saved = container.settings.readNow()
                val secretsInFile = runCatching {
                    Json.parseToJsonElement(payload.decodeToString()).jsonObject["secrets"]?.jsonObject?.isNotEmpty() == true
                }.getOrDefault(false)
                val host = activity as? androidx.fragment.app.FragmentActivity
                val canAuth = host != null && androidx.biometric.BiometricManager.from(host).canAuthenticate(
                    androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                ) == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
                val mustAuth = saved.reauthActions || (secretsInFile && canAuth)
                if (mustAuth) confirmAuth(activity, apply) else apply()
            }) { Text("Replace with this export") }
        }
        Text("Devices and custom certificate files are included in the export.")
        SectionLabel(
            text = stringResource(R.string.settings_section_blocked),
            modifier = Modifier.padding(top = spacing.space6, bottom = spacing.space2),
        )
        Surface(
            shape = LabDeckLargeIncreased,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = hairline,
        ) {
            Column {
                if (blocked.isEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_blocked_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(spacing.space4),
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("All", "Browser", "Checks", "Tools", "Integrations").forEach { chip ->
                            TextButton(onClick = { blockedFilter = chip }) { Text(chip) }
                        }
                    }
                    OutlinedTextField(blockedQuery, { blockedQuery = it }, label = { Text("Host contains") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    blocked.filter { item ->
                        val sourceOk = when (blockedFilter) {
                            "Browser" -> item.source.contains("webview", true) || item.source.contains("browser", true)
                            "Checks" -> item.source.contains("check", true)
                            "Tools" -> item.source.startsWith("TOOL")
                            "Integrations" -> item.source.contains("http", true) || item.source.contains("api", true)
                            else -> true
                        }
                        sourceOk && (blockedQuery.isBlank() || item.host.contains(blockedQuery, ignoreCase = true))
                    }.forEach { item ->
                        ListItem(
                            supportingContent = {
                                Text("${item.reasonCode} · ${item.source} · ×${item.count}", style = LabDeckType.dataSmall)
                            },
                            colors = transparentItem,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            TextButton(onClick = { blockedDetail = item }) {
                                Text("${item.host}:${item.port}", style = LabDeckType.dataMedium)
                            }
                        }
                    }
                }
                var clearBlocked by remember { mutableStateOf(false) }
                TextButton(onClick = {
                    if (container.settings.readNow().reauthActions) confirmAuth(activity) { clearBlocked = true }
                    else clearBlocked = true
                }) {
                    Text(stringResource(R.string.settings_blocked_clear))
                }
                if (clearBlocked) {
                    AlertDialog(
                        onDismissRequest = { clearBlocked = false },
                        confirmButton = {
                            TextButton(onClick = {
                                clearBlocked = false
                                privacyScope.launch { container.repository.clearBlocked() }
                            }) { Text("Clear") }
                        },
                        dismissButton = { TextButton(onClick = { clearBlocked = false }) { Text("Cancel") } },
                        text = { Text("Clear the blocked-request log?") },
                    )
                }
                blockedDetail?.let { item ->
                    AlertDialog(
                        onDismissRequest = { blockedDetail = null },
                        confirmButton = { TextButton(onClick = { blockedDetail = null }) { Text("Close") } },
                        title = { Text(item.host) },
                        text = {
                            Text("Port ${item.port}\nSource ${item.source}\nReason ${item.reasonCode}\nSeen ${item.count} time(s)\nLast ${item.timestamp}")
                        },
                    )
                }
            }
        }
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var quietStart by remember { mutableStateOf(container.settings.readNow().quietStartMinutes) }
        var quietEnd by remember { mutableStateOf(container.settings.readNow().quietEndMinutes) }
        var picking by remember { mutableStateOf<String?>(null) }
        var notifyDenied by remember { mutableStateOf(false) }
        val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notifyDenied = !granted
        }
        SectionLabel(text = "Notifications", modifier = Modifier.padding(top = spacing.space6, bottom = spacing.space2))
        Text(
            "HomeLab Deck posts an alert when a service stays down, when it comes back, and when a certificate is close to expiring. Quiet hours are delivered silently. They are not dropped. A flapping service stays as one alert.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(onClick = {
            if (Build.VERSION.SDK_INT >= 33) notify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }) { Text("Allow notifications") }
        if (notifyDenied) {
            Text("Notifications stay off until you allow them in system settings.")
            Button(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .setData("package:${context.packageName}".toUri()),
                )
            }) { Text("Open settings") }
        }
        TextButton(onClick = { picking = "start" }) {
            Text("Quiet hours start: ${formatQuietMinutes(quietStart) ?: "Off"}")
        }
        TextButton(onClick = { picking = "end" }) {
            Text("Quiet hours end: ${formatQuietMinutes(quietEnd) ?: "Off"}")
        }
        TextButton(onClick = {
            quietStart = null
            quietEnd = null
            scope.launch { container.settings.setQuietHours(null, null) }
        }) { Text("Clear quiet hours") }
        if (picking != null) {
            val current = if (picking == "start") quietStart else quietEnd
            val state = rememberTimePickerState(
                initialHour = (current ?: 22 * 60) / 60,
                initialMinute = (current ?: 0) % 60,
                is24Hour = true,
            )
            AlertDialog(
                onDismissRequest = { picking = null },
                confirmButton = {
                    TextButton(onClick = {
                        val minutes = state.hour * 60 + state.minute
                        if (picking == "start") quietStart = minutes else quietEnd = minutes
                        val start = if (picking == "start") minutes else quietStart
                        val end = if (picking == "end") minutes else quietEnd
                        scope.launch {
                            if (dev.heems.labdeck.data.quietHoursIssue(start, end) == null && start != null && start == end) {
                                container.settings.setQuietHours(null, null)
                            } else {
                                container.settings.setQuietHours(start, end)
                            }
                        }
                        picking = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { picking = null }) { Text("Cancel") } },
                text = { TimePicker(state) },
            )
        }
        dev.heems.labdeck.widget.TileSetup(container, onPasswordVisible = { tilePasswordVisible = it })
        var eraseOpen by remember { mutableStateOf(false) }
        var eraseTyped by remember { mutableStateOf("") }
        TextButton(onClick = { eraseOpen = true; eraseTyped = "" }) {
            Text(stringResource(R.string.settings_erase))
        }
        if (eraseOpen) {
            AlertDialog(
                onDismissRequest = { eraseOpen = false },
                title = { Text(stringResource(R.string.settings_erase)) },
                text = {
                    Column {
                        Text(stringResource(R.string.settings_erase_body))
                        OutlinedTextField(
                            eraseTyped,
                            { eraseTyped = it },
                            label = { Text("ERASE") },
                            modifier = Modifier.fillMaxWidth().padding(top = spacing.space3),
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = dev.heems.labdeck.data.erasePhraseMatches(eraseTyped),
                        onClick = {
                            scope.launch {
                                val ids = container.repository.servicesOnce().map { "svc-${it.id}" }
                                dev.heems.labdeck.data.eraseAllLocalData(
                                    context,
                                    container.database,
                                    container.settings,
                                    sessions,
                                    dev.heems.labdeck.data.EraseHooks(
                                        profileNames = { dev.heems.labdeck.data.androidProfileNames() },
                                        deleteProfile = { name ->
                                            if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.MULTI_PROFILE)) {
                                                runCatching { dev.heems.labdeck.data.deleteNamedProfile(name) }
                                            }
                                        },
                                        removeDynamicShortcuts = {
                                            androidx.core.content.pm.ShortcutManagerCompat.removeAllDynamicShortcuts(context)
                                        },
                                        disablePinnedShortcuts = { pinned ->
                                            androidx.core.content.pm.ShortcutManagerCompat.disableShortcuts(context, pinned, "Removed")
                                        },
                                        pinnedIds = { ids },
                                        dropMemory = {
                                            container.pins.dropMemory()
                                            container.pinnedClients.clear()
                                        },
                                        clearSecrets = { container.secrets.clear() },
                                        refreshWidget = {
                                            runCatching {
                                                kotlinx.coroutines.runBlocking {
                                                    dev.heems.labdeck.widget.LabDeckWidget().updateAll(context)
                                                }
                                            }
                                        },
                                    ),
                                )
                                eraseOpen = false
                                val restart = android.content.Intent(context, dev.heems.labdeck.MainActivity::class.java)
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
                                context.startActivity(restart)
                                android.os.Process.killProcess(android.os.Process.myPid())
                            }
                        },
                    ) { Text(stringResource(R.string.settings_erase)) }
                },
                dismissButton = { TextButton(onClick = { eraseOpen = false }) { Text("Cancel") } },
            )
        }
        SectionLabel(
            text = stringResource(R.string.settings_section_display),
            modifier = Modifier.padding(top = spacing.space6, bottom = spacing.space2),
        )
        Surface(
            shape = LabDeckLargeIncreased,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = hairline,
        ) {
            Column(modifier = Modifier.padding(vertical = spacing.space2)) {
                Text(
                    text = stringResource(R.string.settings_display_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = spacing.space4, vertical = spacing.space2),
                )
                TextButton(
                    onClick = onOpenDisplay,
                    modifier = Modifier.padding(horizontal = spacing.space2).heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.settings_display_open)) }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(top = spacing.space2),
                )
                Text(
                    text = stringResource(R.string.settings_display_awake),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = spacing.space4, vertical = spacing.space2),
                )
                val awakeChoices = listOf(
                    "WHILE_PLUGGED_IN" to R.string.settings_display_awake_plugged,
                    "ALWAYS" to R.string.settings_display_awake_always,
                    "NEVER" to R.string.settings_display_awake_never,
                )
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.space4),
                    horizontalArrangement = Arrangement.spacedBy(spacing.space2),
                    verticalArrangement = Arrangement.spacedBy(spacing.space2),
                ) {
                    awakeChoices.forEach { (value, label) ->
                        val selected = demoSettings.displayKeepAwake == value
                        if (selected) {
                            Button(
                                onClick = { demoScope.launch { container.settings.setDisplayKeepAwake(value) } },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text(stringResource(label)) }
                        } else {
                            TextButton(
                                onClick = { demoScope.launch { container.settings.setDisplayKeepAwake(value) } },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text(stringResource(label)) }
                        }
                    }
                }
                ListItem(
                    supportingContent = { Text(stringResource(R.string.settings_display_night_hint)) },
                    trailingContent = {
                        Switch(
                            checked = demoSettings.displayNight,
                            onCheckedChange = { on -> demoScope.launch { container.settings.setDisplayNight(on) } },
                        )
                    },
                    colors = transparentItem,
                ) { Text(stringResource(R.string.settings_display_night)) }
                ListItem(
                    supportingContent = { Text(stringResource(R.string.settings_display_shift_hint)) },
                    trailingContent = {
                        Switch(
                            checked = demoSettings.displayPixelShift,
                            onCheckedChange = { on -> demoScope.launch { container.settings.setDisplayPixelShift(on) } },
                        )
                    },
                    colors = transparentItem,
                ) { Text(stringResource(R.string.settings_display_shift)) }
                Text(
                    text = stringResource(R.string.settings_display_refresh),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = spacing.space4, vertical = spacing.space2),
                )
                val refreshChoices = listOf(
                    0 to R.string.settings_display_refresh_off,
                    15 to R.string.settings_display_refresh_15,
                    30 to R.string.settings_display_refresh_30,
                    60 to R.string.settings_display_refresh_60,
                )
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.space4, vertical = spacing.space2),
                    horizontalArrangement = Arrangement.spacedBy(spacing.space2),
                    verticalArrangement = Arrangement.spacedBy(spacing.space2),
                ) {
                    refreshChoices.forEach { (value, label) ->
                        val selected = demoSettings.displayRefreshSeconds == value
                        if (selected) {
                            Button(
                                onClick = { demoScope.launch { container.settings.setDisplayRefreshSeconds(value) } },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text(stringResource(label)) }
                        } else {
                            TextButton(
                                onClick = { demoScope.launch { container.settings.setDisplayRefreshSeconds(value) } },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text(stringResource(label)) }
                        }
                    }
                }
            }
        }
        TextButton(onClick = onOpenDiscovery, modifier = Modifier.padding(top = spacing.space4).heightIn(min = 48.dp)) {
            Text("Find services")
        }
        TextButton(onClick = onOpenCheckup, modifier = Modifier.padding(top = spacing.space2).heightIn(min = 48.dp)) {
            Text(stringResource(R.string.settings_checkup))
        }
        TextButton(onClick = onOpenCertificates, modifier = Modifier.padding(top = spacing.space2).heightIn(min = 48.dp)) {
            Text(stringResource(R.string.settings_certificates))
        }
        SectionLabel(
            text = stringResource(R.string.settings_section_about),
            modifier = Modifier.padding(top = spacing.space2, bottom = spacing.space2),
        )
        Surface(
            shape = LabDeckLargeIncreased,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = hairline,
        ) {
            Column {
                ListItem(
                    supportingContent = {
                        Text(
                            stringResource(
                                R.string.settings_package,
                                container.applicationContext.packageName,
                            ),
                        )
                    },
                    colors = transparentItem,
                ) {
                    Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TextButton(onClick = { legalName = LegalPage.Licenses.name }, modifier = Modifier.padding(horizontal = spacing.space2)) {
                    Text("Licenses")
                }
                TextButton(onClick = { legalName = LegalPage.Privacy.name }, modifier = Modifier.padding(horizontal = spacing.space2)) {
                    Text(stringResource(R.string.settings_privacy))
                }
                TextButton(onClick = { legalName = LegalPage.Terms.name }, modifier = Modifier.padding(horizontal = spacing.space2)) {
                    Text(stringResource(R.string.settings_terms))
                }
                Text(
                    text = stringResource(R.string.settings_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = spacing.space4, vertical = spacing.space3),
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier.padding(horizontal = LabDeckDesign.spacing.space1),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun confirmAuth(activity: android.app.Activity?, onOk: () -> Unit) {
    val host = activity as? androidx.fragment.app.FragmentActivity ?: return
    val prompt = androidx.biometric.BiometricPrompt(
        host,
        androidx.core.content.ContextCompat.getMainExecutor(host),
        object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) {
                onOk()
            }
        },
    )
    prompt.authenticate(
        androidx.biometric.BiometricPrompt.PromptInfo.Builder()
            .setTitle("Confirm")
            .setAllowedAuthenticators(
                androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
            .build(),
    )
}

private fun LabDeckThemeMode.labelRes(): Int = when (this) {
    LabDeckThemeMode.Dark -> R.string.settings_theme_dark
    LabDeckThemeMode.Light -> R.string.settings_theme_light
    LabDeckThemeMode.System -> R.string.settings_theme_system
}
