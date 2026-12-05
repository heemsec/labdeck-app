package dev.heems.labdeck.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.BuildConfig
import dev.heems.labdeck.R
import dev.heems.labdeck.data.BlockedRequestEntity
import dev.heems.labdeck.net.ConfigResult
import dev.heems.labdeck.net.LanConfig
import dev.heems.labdeck.ui.LocalAppContainer
import dev.heems.labdeck.ui.theme.LabDeckType
import dev.heems.labdeck.ui.theme.LabDeckDesign
import dev.heems.labdeck.ui.theme.LabDeckLargeIncreased
import dev.heems.labdeck.ui.theme.LabDeckThemeMode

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
) {
    val container = LocalAppContainer.current
    val spacing = LabDeckDesign.spacing
    val transparentItem = ListItemDefaults.colors(containerColor = Color.Transparent)
    val hairline = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                    blocked.take(20).forEach { item ->
                        ListItem(
                            supportingContent = {
                                Text("${item.reasonCode} · ${item.source}", style = LabDeckType.dataSmall)
                            },
                            colors = transparentItem,
                        ) {
                            Text("${item.host}:${item.port}", style = LabDeckType.dataMedium)
                        }
                    }
                }
            }
        }
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var quietStart by remember { mutableStateOf(container.settings.readNow().quietStart) }
        var quietEnd by remember { mutableStateOf(container.settings.readNow().quietEnd) }
        var notifyDenied by remember { mutableStateOf(false) }
        val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notifyDenied = !granted
        }
        SectionLabel(text = "Notifications", modifier = Modifier.padding(top = spacing.space6, bottom = spacing.space2))
        Text(
            "LabDeck posts an alert when a service stays down, when it comes back, and when a certificate is close to expiring. Quiet hours are delivered silently. They are not dropped. A flapping service stays as one alert.",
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
        OutlinedTextField(
            value = quietStart,
            onValueChange = {
                quietStart = it
                scope.launch { container.settings.setQuietHours(it, quietEnd) }
            },
            label = { Text("Quiet hours start") },
            supportingText = { Text("Local time, 22:00. Leave blank to post with sound.") },
            modifier = Modifier.fillMaxWidth().padding(top = spacing.space2),
        )
        OutlinedTextField(
            value = quietEnd,
            onValueChange = {
                quietEnd = it
                scope.launch { container.settings.setQuietHours(quietStart, it) }
            },
            label = { Text("Quiet hours end") },
            supportingText = { Text("Local time, 07:00. A range that passes midnight is fine.") },
            modifier = Modifier.fillMaxWidth(),
        )
        SectionLabel(
            text = stringResource(R.string.settings_section_about),
            modifier = Modifier.padding(top = spacing.space6, bottom = spacing.space2),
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
                Text(
                    text = stringResource(R.string.settings_about),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = spacing.space4, vertical = spacing.space3),
                )
                Text(
                    text = stringResource(R.string.settings_licenses),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(
                        start = spacing.space4,
                        end = spacing.space4,
                        bottom = spacing.space4,
                    ),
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

private fun LabDeckThemeMode.labelRes(): Int = when (this) {
    LabDeckThemeMode.Dark -> R.string.settings_theme_dark
    LabDeckThemeMode.Light -> R.string.settings_theme_light
    LabDeckThemeMode.System -> R.string.settings_theme_system
}
