package dev.heems.labdeck.ui.services

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import dev.heems.labdeck.R
import dev.heems.labdeck.checks.Status
import dev.heems.labdeck.data.CheckResultEntity
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.ui.charts.Sparkline
import dev.heems.labdeck.ui.SectionMessage
import dev.heems.labdeck.ui.icons.ServiceMark
import dev.heems.labdeck.ui.theme.LabDeckLargeIncreased
import dev.heems.labdeck.ui.theme.LabDeckDesign
import dev.heems.labdeck.ui.theme.LabDeckType

@Composable
fun ServicesScreen(
    services: List<ServiceEntity>,
    latest: Map<String, CheckResultEntity>,
    grid: Boolean,
    onGridChange: (Boolean) -> Unit,
    onOpen: (ServiceEntity) -> Unit,
    onEdit: (String) -> Unit,
    onToggleFavorite: (ServiceEntity) -> Unit,
    onMoveFavorite: (String, String) -> Unit,
    onHistory: (ServiceEntity) -> Unit,
    onDiagnose: (String) -> Unit = {},
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    onClearRecents: () -> Unit = {},
    samples: Map<String, List<Long?>> = emptyMap(),
    sample: Boolean = false,
) {
    var query by remember { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var confirmExternal by remember { mutableStateOf<ServiceEntity?>(null) }
    var sampleDetail by remember { mutableStateOf<ServiceEntity?>(null) }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    if (services.isEmpty()) {
        Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            SectionMessage(
                title = "Services",
                body = "Every service you add shows up here, with its icon and the latest check.",
                icon = painterResource(R.drawable.ic_dns),
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onAdd, modifier = Modifier.padding(bottom = 24.dp)) { Text("Add service") }
        }
        return
    }
    val sections = if (query.isBlank()) groupServices(services) else listOf(ServiceSection("Results", rankServices(services, query)))
    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            label = { Text("Search name, host, or group") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                rankServices(services, query).firstOrNull()?.let { if (sample) sampleDetail = it else onOpen(it) }
            }),
        )
        ServiceToolbar(
            grid = grid,
            onGridChange = onGridChange,
            onClearRecents = onClearRecents,
        )
        val font = androidx.compose.ui.platform.LocalDensity.current.fontScale
        val list = !grid || font >= 1.3f
        LazyVerticalGrid(
            modifier = Modifier.weight(1f),
            columns = GridCells.Adaptive(if (list) 280.dp else 136.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                sections.forEach { section ->
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        Text(section.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    }
                    items(section.services, key = { it.id }) { service ->
                        val status = latest[service.id]?.status?.let { runCatching { Status.valueOf(it) }.getOrNull() } ?: Status.UNKNOWN
                        ServiceTile(
                            service = service,
                            status = status,
                            menuOpen = menuFor == service.id,
                            onOpen = { if (sample) sampleDetail = service else onOpen(service) },
                            onLongPress = { menuFor = service.id },
                            onDismiss = { menuFor = null },
                            onCopy = {
                                clipboard.setText(AnnotatedString(service.url))
                                menuFor = null
                            },
                            onEdit = {
                                menuFor = null
                                onEdit(service.id)
                            },
                            onFavorite = {
                                menuFor = null
                                onToggleFavorite(service)
                            },
                            onExternal = {
                                menuFor = null
                                confirmExternal = service
                            },
                            onHistory = { onHistory(service) },
                            onDiagnose = {
                                menuFor = null
                                onDiagnose(service.id)
                            },
                            samples = samples[service.id].orEmpty(),
                            sample = sample,
                            onMoveUp = {
                                val ids = section.services.map { it.id }
                                val index = ids.indexOf(service.id)
                                if (index > 0) onMoveFavorite(service.id, ids[index - 1])
                            },
                        )
                    }
                }
            }
        sampleDetail?.let { service ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { sampleDetail = null },
                title = { Text(service.name) },
                text = { Text("${service.url}\n${stringResource(R.string.sample_detail)}") },
                confirmButton = { TextButton(onClick = { sampleDetail = null }) { Text("OK") } },
            )
        }
        confirmExternal?.let { service ->
            Text("Open ${service.name} outside HomeLab Deck?", modifier = Modifier.padding(horizontal = 16.dp))
            TextButton(onClick = {
                if (dev.heems.labdeck.net.externalOpenAllowed(service.url)) {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, service.url.toUri())
                                .addCategory(Intent.CATEGORY_BROWSABLE)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }
                confirmExternal = null
            }) { Text("Open") }
            TextButton(onClick = { confirmExternal = null }) { Text("Cancel") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServiceToolbar(
    grid: Boolean,
    onGridChange: (Boolean) -> Unit,
    onClearRecents: () -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        TextButton(onClick = { onGridChange(!grid) }) {
            Text(if (grid) "List" else "Grid")
        }
        TextButton(onClick = onClearRecents) {
            Text("Clear recents")
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServiceTile(
    service: ServiceEntity,
    status: Status,
    menuOpen: Boolean,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onFavorite: () -> Unit,
    onExternal: () -> Unit,
    onHistory: () -> Unit,
    onDiagnose: () -> Unit,
    samples: List<Long?>,
    onMoveUp: () -> Unit,
    sample: Boolean = false,
) {
    val dot = LabDeckDesign.status.let { palette ->
        when (status) {
            Status.UP -> palette.upForeground
            Status.SLOW -> palette.slowForeground
            Status.DOWN -> palette.downForeground
            Status.UNKNOWN -> palette.unknownForeground
        }
    }
    Surface(
        shape = LabDeckLargeIncreased,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = if (status == Status.DOWN) BorderStroke(2.dp, LabDeckDesign.status.downForeground) else null,
    ) {
        Column(
            Modifier
                .combinedClickable(onClick = onOpen, onLongClick = onLongPress)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ServiceMark(service.iconKey, service.name, serviceId = service.id, serviceUrl = service.url)
            Text(
                service.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (service.needsAttention) Text(stringResource(R.string.needs_attention), style = MaterialTheme.typography.bodySmall)
            Text(
                serviceHost(service.url),
                style = LabDeckType.dataSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text("●", color = dot, style = MaterialTheme.typography.labelLarge)
            DropdownMenu(expanded = menuOpen, onDismissRequest = onDismiss) {
                DropdownMenuItem(text = { Text("Copy URL") }, onClick = onCopy)
                if (sample && (status == Status.DOWN || status == Status.SLOW)) {
                    DropdownMenuItem(text = { Text("Sample diagnose") }, onClick = onDiagnose)
                }
                if (!sample) {
                    DropdownMenuItem(text = { Text("History") }, onClick = { onDismiss(); onHistory() })
                    if (status == Status.DOWN || status == Status.SLOW) {
                        DropdownMenuItem(text = { Text("Diagnose") }, onClick = onDiagnose)
                    }
                    DropdownMenuItem(text = { Text("Open in system browser") }, onClick = onExternal)
                    DropdownMenuItem(text = { Text("Edit") }, onClick = onEdit)
                    DropdownMenuItem(text = { Text(if (service.favorite) "Unpin" else "Pin to favorites") }, onClick = onFavorite)
                    if (service.favorite) DropdownMenuItem(text = { Text("Move up") }, onClick = { onDismiss(); onMoveUp() })
                }
            }
        }
    }
}
