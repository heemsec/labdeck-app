package dev.heems.labdeck.ui.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.R
import dev.heems.labdeck.data.CheckType
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.net.normalizeServiceUrl
import dev.heems.labdeck.ui.DashboardViewModel
import dev.heems.labdeck.ui.LocalAppContainer
import dev.heems.labdeck.ui.icons.ServiceIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ServiceEditorScreen(
    existing: ServiceEntity?,
    model: DashboardViewModel,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val draft = existing?.id ?: "new"
    var name by rememberSaveable(draft) { mutableStateOf(existing?.name ?: "") }
    var group by rememberSaveable(draft) { mutableStateOf(existing?.groupName ?: "Server") }
    var url by rememberSaveable(draft) { mutableStateOf(existing?.url ?: "") }
    var icon by rememberSaveable(draft) { mutableStateOf(existing?.iconKey ?: "") }
    var tags by rememberSaveable(draft) { mutableStateOf(existing?.tags ?: "") }
    var type by rememberSaveable(draft) { mutableStateOf(existing?.checkType ?: CheckType.HTTP.name) }
    var timeout by rememberSaveable(draft) { mutableStateOf((existing?.timeoutMs ?: 5000).toString()) }
    var slow by rememberSaveable(draft) { mutableStateOf((existing?.slowThresholdMs ?: 1000).toString()) }
    var dependsOnServiceId by rememberSaveable(draft) { mutableStateOf(existing?.dependsOnServiceId ?: "") }
    var dependsOnDeviceId by rememberSaveable(draft) { mutableStateOf(existing?.dependsOnDeviceId ?: "") }
    var peerServices by remember { mutableStateOf(emptyList<ServiceEntity>()) }
    var peerDevices by remember { mutableStateOf(emptyList<dev.heems.labdeck.data.DeviceEntity>()) }
    androidx.compose.runtime.LaunchedEffect(draft) {
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            val all = container.database.services().list()
            val selfId = existing?.id
            peerServices = all.filter { peer ->
                peer.id != selfId && (selfId == null || !dev.heems.labdeck.data.dependsOnWouldCycle(all, selfId, peer.id))
            }
            peerDevices = container.database.devices().list()
        }
    }
    var error by remember { mutableStateOf<String?>(null) }
    var issues by remember { mutableStateOf(emptyList<dev.heems.labdeck.data.FieldIssue>()) }
    fun fieldError(field: String) = issues.firstOrNull { it.field == field }?.message
    var pendingIcon by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(if (existing == null) stringResource(R.string.dashboard_add) else "Edit", style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.editor_examples), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            container.templateExamples.take(3).forEach { example ->
                TextButton(onClick = {
                    name = example.name
                    group = example.group
                    url = ""
                    icon = example.iconKey
                    type = example.checkType
                }) { Text(example.group) }
            }
        }
        OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.editor_name)) }, isError = fieldError("name") != null, supportingText = { fieldError("name")?.let { Text(it) } }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(group, { group = it }, label = { Text(stringResource(R.string.editor_group)) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(url, { url = it }, label = { Text(stringResource(R.string.editor_url)) }, isError = fieldError("url") != null, modifier = Modifier.fillMaxWidth(), supportingText = {
            val issue = fieldError("url")
            if (issue != null) Text(issue) else {
                val shown = normalizeServiceUrl(url).normalized
                if (shown != null && shown != url.trim()) Text(stringResource(R.string.editor_will_save, shown))
            }
        })
        val httpLogin = url.trim().startsWith("http://")
        val httpOrigin = dev.heems.labdeck.widget.loginOrigin(normalizeServiceUrl(url).normalized ?: url.trim())
        var allowHttp by rememberSaveable(draft, httpOrigin) {
            mutableStateOf(httpOrigin != null && container.settings.readNow().cleartextHosts.lineSequence().any { it.trim() == httpOrigin })
        }
        if (httpLogin) {
            Row {
                androidx.compose.material3.Checkbox(checked = allowHttp, onCheckedChange = { allowHttp = it })
                Text("Allow plain HTTP login for this service")
            }
            Text("The password is sent without encryption.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedTextField(icon, { icon = it }, label = { Text("Icon") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(tags, { tags = it }, label = { Text("Tags") }, isError = fieldError("tags") != null, modifier = Modifier.fillMaxWidth(), supportingText = {
            Text(fieldError("tags") ?: "Comma-separated. Search matches these as well as the name.")
        })
        Text("Icon order: your image, bundled mark, cached favicon, monogram.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                        dev.heems.labdeck.net.readCapped(-1, stream, 2 * 1024 * 1024)
                    }
                    val bitmap = bytes?.let { dev.heems.labdeck.ui.icons.decodeUserImage(it) }
                    if (bitmap == null) {
                        error = "That image could not be saved."
                    } else if (existing != null) {
                        pendingIcon = null
                        if (!dev.heems.labdeck.ui.icons.FaviconStore.saveBitmap(context, existing.id, bitmap, favicon = false)) {
                            error = "That image could not be saved."
                        } else {
                            error = null
                        }
                    } else {
                        pendingIcon = bitmap
                        error = null
                    }
                }
            }
            TextButton(onClick = {
                picker.launch(
                    androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            }) { Text(if (pendingIcon == null) "Your image" else "Your image ready") }
            TextButton(onClick = {
                icon = "@monogram"
                if (existing != null) dev.heems.labdeck.ui.icons.FaviconStore.userFile(context, existing.id).delete()
            }) { Text("Monogram") }
        }
        if (existing != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    scope.launch {
                        val page = dev.heems.labdeck.net.normalizeServiceUrl(url).normalized ?: url.trim()
                        val https = page.startsWith("https://")
                        val key = dev.heems.labdeck.net.tls.HostKey.from(page)
                        if (https && (key == null || container.pins.peek(key) == null)) {
                            error = "Approve the certificate before fetching an icon."
                            return@launch
                        }
                        val allowed = withContext(Dispatchers.IO) {
                            dev.heems.labdeck.ui.icons.iconCaptureAllowed(page, page, container.gate)
                        }
                        if (!allowed) {
                            error = "That address is not on the LAN."
                            return@launch
                        }
                        val host = key?.host
                        val fetched = withContext(Dispatchers.IO) {
                            dev.heems.labdeck.ui.icons.FaviconStore.fetch(container.pinnedClients.forUrl(page), page)
                        }
                        val saved = withContext(Dispatchers.IO) {
                            fetched.getOrNull()?.let { bytes ->
                                host != null && dev.heems.labdeck.ui.icons.FaviconStore.saveBytes(context, existing.id, bytes, host)
                            } ?: false
                        }
                        error = fetched.exceptionOrNull()?.message ?: if (saved) null else "No icon from this service."
                    }
                }) { Text("Fetch icon") }
                TextButton(onClick = { dev.heems.labdeck.ui.icons.FaviconStore.clear(context, existing.id) }) { Text("Clear icon") }
            }
        }
        Text(ServiceIcons.all.joinToString("  ") { it.key }.take(180), style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(type, { type = it.uppercase() }, label = { Text("HTTP, TCP, or REACH") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(timeout, { timeout = it }, label = { Text("Timeout ms") }, isError = fieldError("timeout") != null, supportingText = { fieldError("timeout")?.let { Text(it) } }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(slow, { slow = it }, label = { Text("Slow after ms") }, isError = fieldError("slow") != null, supportingText = { fieldError("slow")?.let { Text(it) } }, modifier = Modifier.fillMaxWidth())
        Text(stringResource(R.string.diagnose_depends), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.diagnose_depends_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.fillMaxWidth().selectableGroup()) {
            DependsChoice(
                label = stringResource(R.string.diagnose_depends_none),
                selected = dependsOnServiceId.isBlank() && dependsOnDeviceId.isBlank(),
                onSelect = {
                    dependsOnServiceId = ""
                    dependsOnDeviceId = ""
                },
            )
            peerServices.forEach { peer ->
                DependsChoice(
                    label = "Service: ${peer.name}",
                    selected = dependsOnServiceId == peer.id,
                    onSelect = {
                        dependsOnServiceId = peer.id
                        dependsOnDeviceId = ""
                    },
                )
            }
            peerDevices.forEach { device ->
                DependsChoice(
                    label = "Device: ${device.name}",
                    selected = dependsOnDeviceId == device.id,
                    onSelect = {
                        dependsOnDeviceId = device.id
                        dependsOnServiceId = ""
                    },
                )
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(onClick = {
            val found = dev.heems.labdeck.data.validateServiceFields(name, url, tags, timeout, slow)
            issues = found
            if (found.isNotEmpty()) return@Button
            val shown = normalizeServiceUrl(url).normalized ?: url.trim()
            url = shown
            scope.launch {
                val previousHost = existing?.url?.let { dev.heems.labdeck.net.tls.HostKey.from(it)?.host }
                val nextHost = dev.heems.labdeck.net.tls.HostKey.from(shown)?.host
                if (existing != null && previousHost != null && nextHost != null && !previousHost.equals(nextHost, ignoreCase = true)) {
                    dev.heems.labdeck.ui.icons.FaviconStore.clearFavicon(context, existing.id)
                }
                val draft = (existing ?: container.repository.newService()).copy(
                    name = name.ifBlank { "Service" },
                    groupName = group.ifBlank { "Server" },
                    url = shown,
                    iconKey = icon,
                    tags = tags,
                    checkType = type.ifBlank { CheckType.HTTP.name },
                    timeoutMs = timeout.toLongOrNull() ?: 5000,
                    slowThresholdMs = slow.toLongOrNull() ?: 1000,
                    dependsOnServiceId = dependsOnServiceId.takeIf { it.isNotBlank() && it != existing?.id },
                    dependsOnDeviceId = dependsOnDeviceId.takeIf { it.isNotBlank() },
                )
                val decision = model.save(draft)
                if (decision.allowed && shown.startsWith("http://")) {
                    val origin = dev.heems.labdeck.widget.loginOrigin(shown)
                    if (origin != null) container.settings.setCleartextHost(origin, allowHttp)
                }
                if (decision.allowed) {
                    pendingIcon?.let { bitmap ->
                        withContext(Dispatchers.IO) {
                            dev.heems.labdeck.ui.icons.FaviconStore.saveBitmap(context, draft.id, bitmap, favicon = false)
                        }
                        pendingIcon = null
                    }
                    onDone()
                } else {
                    error = decision.reasonCode.name
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.editor_save)) }
        if (existing != null) {
            TextButton(onClick = { scope.launch { model.delete(existing.id); onDone() } }) {
                Text(stringResource(R.string.editor_delete))
            }
        }
    }
}

@Composable
private fun DependsChoice(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
