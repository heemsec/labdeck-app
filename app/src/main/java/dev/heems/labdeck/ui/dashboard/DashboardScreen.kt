package dev.heems.labdeck.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.heems.labdeck.R
import dev.heems.labdeck.checks.CheckPhase
import dev.heems.labdeck.checks.Status
import dev.heems.labdeck.data.CheckResultEntity
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.ui.DashboardViewModel
import dev.heems.labdeck.ui.LocalAppContainer
import dev.heems.labdeck.ui.SectionMessage
import dev.heems.labdeck.ui.charts.Sparkline
import dev.heems.labdeck.ui.icons.ServiceMark
import dev.heems.labdeck.ui.status.StatusChip
import dev.heems.labdeck.ui.brand.Brand
import dev.heems.labdeck.ui.brand.showsTagline
import dev.heems.labdeck.ui.theme.LabDeckLargeIncreased
import dev.heems.labdeck.ui.theme.LabDeckType
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    onHistory: (String) -> Unit = {},
    onDiagnose: (String) -> Unit = {},
    onCheckup: () -> Unit = {},
    onDiscover: () -> Unit = {},
    onDisplay: () -> Unit = {},
    samples: Map<String, List<Long?>> = emptyMap(),
) {
    val container = LocalAppContainer.current
    val model: DashboardViewModel = viewModel(factory = DashboardViewModel.factory(container))
    val services by model.services.collectAsStateWithLifecycle()
    val results by model.results.collectAsStateWithLifecycle()
    val phase by model.phase.collectAsStateWithLifecycle()
    val renewal by container.renewalNotice.collectAsStateWithLifecycle()
    val savedSettings by container.settings.flow.collectAsStateWithLifecycle(container.settings.readNow())
    val demo = savedSettings.demoMode
    var devices by androidx.compose.runtime.remember { mutableStateOf(listOf<dev.heems.labdeck.checks.KnownDevice>()) }
    var proxmoxHost by androidx.compose.runtime.remember { mutableStateOf<String?>(null) }
    LaunchedEffect(demo) {
        if (demo) {
            devices = emptyList()
            proxmoxHost = null
            return@LaunchedEffect
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            devices = container.database.devices().list().map {
                dev.heems.labdeck.checks.KnownDevice(it.id, it.name, it.host)
            }
            proxmoxHost = dev.heems.labdeck.checks.proxmoxHostOf(
                dev.heems.labdeck.integrations.IntegrationFields(container.applicationContext)
                    .get(dev.heems.labdeck.integrations.IntegrationFields.PVE_URL),
            )
        }
    }
    LaunchedEffect(demo) {
        if (demo) return@LaunchedEffect
        while (true) {
            model.refresh()
            delay(30_000)
        }
    }
    val shown = if (demo) {
        dev.heems.labdeck.data.SampleCatalog.services(container.applicationContext)
    } else {
        services
    }
    Column(modifier.fillMaxSize()) {
        if (demo) {
            Text(
                stringResource(R.string.sample_banner),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        if (shown.isEmpty()) {
            Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                SectionMessage(
                    title = stringResource(R.string.nav_dashboard),
                    body = stringResource(R.string.dashboard_empty),
                    icon = painterResource(R.drawable.ic_dashboard),
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onAdd, modifier = Modifier.padding(bottom = 8.dp).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.dashboard_add))
                }
                TextButton(onClick = onDiscover, modifier = Modifier.padding(bottom = 8.dp).heightIn(min = 48.dp)) {
                    Text(if (demo) "Sample discovery" else "Find services")
                }
                TextButton(onClick = onCheckup, modifier = Modifier.padding(bottom = 8.dp).heightIn(min = 48.dp)) {
                    Text(if (demo) "Sample security checkup" else "Security checkup")
                }
                TextButton(onClick = onDisplay, modifier = Modifier.padding(bottom = 24.dp).heightIn(min = 48.dp)) {
                    Text(stringResource(if (demo) R.string.display_mode_sample else R.string.display_mode))
                }
            }
        } else {
            val latest = if (demo) {
                dev.heems.labdeck.data.SampleCatalog.results(shown)
            } else {
                results.associateBy { it.targetId }
            }
            var sampleDetail by rememberSaveable { mutableStateOf<String?>(null) }
            val sampleService = shown.firstOrNull { it.id == sampleDetail }
            PullToRefreshBox(
                isRefreshing = phase.checking,
                onRefresh = { if (!demo) model.refresh() },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item {
                        val context = androidx.compose.ui.platform.LocalContext.current
                        val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                        val resumeTick = androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
                        androidx.compose.runtime.DisposableEffect(owner) {
                            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) resumeTick.intValue++
                            }
                            owner.lifecycle.addObserver(observer)
                            onDispose { owner.lifecycle.removeObserver(observer) }
                        }
                        val alertsOn = androidx.compose.runtime.remember(resumeTick.intValue) {
                            dev.heems.labdeck.checks.alertsEnabled(context)
                        }
                        if (!alertsOn) {
                            TextButton(onClick = {
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName),
                                )
                            }) { Text("Alerts are off") }
                        }
                    }
                    renewal?.let { notice ->
                        item { Text(notice, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth()) }
                    }
                    item { HealthHeader(shown, latest, phase, onAdd, onDisplay, demo, Modifier.fillMaxWidth()) }
                    item {
                        TextButton(
                            onClick = onDiscover,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(if (demo) "Sample discovery" else "Find services") }
                        TextButton(
                            onClick = onCheckup,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(if (demo) "Sample security checkup" else "Security checkup") }
                        TextButton(
                            onClick = onDisplay,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(stringResource(if (demo) R.string.display_mode_sample else R.string.display_mode)) }
                    }
                    val downs = shown.filter { statusOf(latest[it.id]) == Status.DOWN }
                    if (downs.size >= 2) {
                        item {
                            val members = downs.map {
                                dev.heems.labdeck.checks.OutageMember(
                                    id = it.id,
                                    name = it.name,
                                    host = dev.heems.labdeck.checks.hostOfServiceUrl(it.url),
                                    dependsOnServiceId = it.dependsOnServiceId,
                                    dependsOnDeviceId = it.dependsOnDeviceId,
                                )
                            }
                            val all = shown.map {
                                dev.heems.labdeck.checks.OutageMember(
                                    id = it.id,
                                    name = it.name,
                                    host = dev.heems.labdeck.checks.hostOfServiceUrl(it.url),
                                    dependsOnServiceId = it.dependsOnServiceId,
                                    dependsOnDeviceId = it.dependsOnDeviceId,
                                )
                            }
                            val grouped = dev.heems.labdeck.checks.groupedOutage(members, all, devices, proxmoxHost, simultaneous = false)
                            androidx.compose.material3.Surface(
                                shape = LabDeckLargeIncreased,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(grouped?.title ?: "${downs.size} services are down", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        grouped?.body ?: downs.joinToString(", ") { it.name },
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    downs.forEach { service ->
                                        TextButton(onClick = { onDiagnose(service.id) }) {
                                            Text(if (demo) "Sample diagnose ${service.name}" else "Diagnose ${service.name}")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    val groups = shown.groupBy { it.groupName }.toSortedMap()
                    items(groups.keys.toList(), key = { it }) { group ->
                        GroupSection(
                            name = group,
                            services = groups.getValue(group).sortedWith(compareBy<ServiceEntity> { statusOf(latest[it.id]) != Status.DOWN }.thenBy { it.sortOrder }),
                            latest = latest,
                            onEdit = onEdit,
                            onOpen = { id ->
                                if (dev.heems.labdeck.data.SampleCatalog.isSample(id)) sampleDetail = id else onOpen(id)
                            },
                            onHistory = onHistory,
                            onDiagnose = onDiagnose,
                            samples = samples,
                            onRecheck = model::recheck,
                            onDelete = model::delete,
                            sample = demo,
                        )
                    }
                }
            }
            sampleService?.let { service ->
                AlertDialog(
                    onDismissRequest = { sampleDetail = null },
                    title = { Text(service.name) },
                    text = {
                        Text("${service.url}\n${stringResource(R.string.sample_detail)}")
                    },
                    confirmButton = { TextButton(onClick = { sampleDetail = null }) { Text("OK") } },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HealthHeader(
    services: List<ServiceEntity>,
    latest: Map<String, CheckResultEntity>,
    phase: CheckPhase,
    onAdd: () -> Unit,
    onDisplay: () -> Unit,
    sample: Boolean,
    modifier: Modifier = Modifier,
) {
    val up = services.count { statusOf(latest[it.id]).let { status -> status == Status.UP || status == Status.SLOW } }
    val summary = dashboardStatusSummary(services.map { statusOf(latest[it.id]) })
    val stacked = LocalDensity.current.fontScale > 1.3f
    Surface(shape = LabDeckLargeIncreased, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showsTagline(Brand.TAGLINE)) {
                Text(
                    Brand.TAGLINE,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        lineHeight = MaterialTheme.typography.bodyLarge.lineHeight,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("$up / ${services.size}", style = LabDeckType.dataLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(verdict(up, services.size), style = MaterialTheme.typography.titleSmall)
                    LocationLine(phase)
                    TextButton(onClick = onAdd) { Text(stringResource(R.string.dashboard_add)) }
                    androidx.compose.material3.Button(onClick = onDisplay, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(if (sample) R.string.display_mode_sample else R.string.display_mode))
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("$up / ${services.size}", style = LabDeckType.dataLarge, color = MaterialTheme.colorScheme.onSurface)
                    Column(Modifier.weight(1f)) {
                        Text(verdict(up, services.size), style = MaterialTheme.typography.titleSmall)
                        LocationLine(phase)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        TextButton(onClick = onAdd) { Text(stringResource(R.string.dashboard_add)) }
                        androidx.compose.material3.Button(onClick = onDisplay, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(if (sample) R.string.display_mode_sample else R.string.display_mode))
                        }
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                summary.forEach { (status, count) ->
                    StatusChip(status, count = count)
                }
            }
        }
    }
}

@Composable
private fun LocationLine(phase: CheckPhase) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (phase.permitted && !phase.home) {
            Icon(painterResource(R.drawable.ic_wifi_off), contentDescription = null, modifier = Modifier.size(14.dp))
        }
        Text(
            when {
                !phase.permitted -> stringResource(R.string.dashboard_permission)
                phase.home -> stringResource(R.string.dashboard_home)
                else -> stringResource(R.string.dashboard_away)
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun GroupSection(
    name: String,
    services: List<ServiceEntity>,
    latest: Map<String, CheckResultEntity>,
    samples: Map<String, List<Long?>>,
    onEdit: (String) -> Unit,
    onOpen: (String) -> Unit,
    onHistory: (String) -> Unit,
    onDiagnose: (String) -> Unit,
    onRecheck: (String) -> Unit,
    onDelete: (String) -> Unit,
    sample: Boolean = false,
) {
    var open by rememberSaveable(name) { mutableStateOf(true) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(painterResource(groupIcon(name)), null, Modifier.size(20.dp))
            Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 8.dp).weight(1f))
            Text("${services.count { statusOf(latest[it.id]) == Status.UP || statusOf(latest[it.id]) == Status.SLOW }}/${services.size}", style = LabDeckType.dataSmall)
            TextButton(onClick = { open = !open }) {
                Text(stringResource(if (open) R.string.dashboard_hide else R.string.dashboard_show))
            }
        }
        if (open) {
            services.forEach { service ->
                ServiceCard(service, latest[service.id], samples[service.id].orEmpty(), onEdit, onOpen, onHistory, onDiagnose, onRecheck, onDelete, sample)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServiceCard(
    service: ServiceEntity,
    result: CheckResultEntity?,
    samples: List<Long?>,
    onEdit: (String) -> Unit,
    onOpen: (String) -> Unit,
    onHistory: (String) -> Unit,
    onDiagnose: (String) -> Unit,
    onRecheck: (String) -> Unit,
    onDelete: (String) -> Unit,
    sample: Boolean = false,
) {
    val status = statusOf(result)
    var menu by rememberSaveable { mutableStateOf(false) }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(if (status == Status.DOWN) 2.dp else 1.dp, if (status == Status.DOWN) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        val attention = if (service.needsAttention) ", needs attention" else ""
        val spoken = "${service.name}$attention, status ${status.name.lowercase().replaceFirstChar { it.uppercase() }}, ${latency(result)}"
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < 360.dp || LocalDensity.current.fontScale >= 1.3f
            Row(
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(onClick = { onOpen(service.id) }, onLongClick = { menu = true })
                    .semantics(mergeDescendants = true) { contentDescription = spoken }
                    .padding(16.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ServiceMark(service.iconKey, service.name, serviceId = service.id, serviceUrl = service.url)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            service.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (!compact) StatusChip(status)
                    }
                    if (service.needsAttention) Text(stringResource(R.string.needs_attention), style = MaterialTheme.typography.bodySmall)
                    Text(latency(result), style = LabDeckType.dataMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (compact) StatusChip(status)
                    if (samples.count { it != null } >= 2) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        Sparkline(samples, status, onClick = if (sample) null else ({ onHistory(service.id) }))
                    }
                }
                IconButton(onClick = { menu = true }) {
                    Icon(painterResource(R.drawable.ic_settings), contentDescription = "Service actions")
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Open") }, onClick = { menu = false; onOpen(service.id) })
                        if (sample && (status == Status.DOWN || status == Status.SLOW)) {
                            DropdownMenuItem(text = { Text("Sample diagnose") }, onClick = { menu = false; onDiagnose(service.id) })
                        }
                        if (!sample) {
                            DropdownMenuItem(text = { Text("History") }, onClick = { menu = false; onHistory(service.id) })
                            if (status == Status.DOWN || status == Status.SLOW) {
                                DropdownMenuItem(text = { Text("Diagnose") }, onClick = { menu = false; onDiagnose(service.id) })
                            }
                            DropdownMenuItem(text = { Text("Recheck") }, onClick = { menu = false; onRecheck(service.id) })
                            DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit(service.id) })
                            DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete(service.id) })
                        }
                    }
                }
            }
        }
    }
}

internal fun statusOf(result: CheckResultEntity?): Status =
    result?.status?.let { runCatching { Status.valueOf(it) }.getOrNull() } ?: Status.UNKNOWN

private fun latency(result: CheckResultEntity?): String =
    result?.latencyMs?.let { "$it ms" } ?: "—"

internal fun verdict(up: Int, total: Int): String = when {
    total > 0 && up == total -> "All systems up"
    else -> "${total - up} not up"
}

internal fun dashboardStatusSummary(statuses: List<Status>): List<Pair<Status, Int>> {
    val order = listOf(Status.DOWN, Status.SLOW, Status.UNKNOWN, Status.UP)
    return order.mapNotNull { status ->
        val count = statuses.count { it == status }
        if (count == 0) null else status to count
    }
}

private fun groupIcon(name: String): Int = when (name.lowercase()) {
    "server" -> R.drawable.ic_dns
    "monitoring" -> R.drawable.ic_monitoring
    "network" -> R.drawable.ic_lan
    "home" -> R.drawable.ic_home_symbol
    "desktop" -> R.drawable.ic_desktop_windows
    else -> R.drawable.ic_dns
}
