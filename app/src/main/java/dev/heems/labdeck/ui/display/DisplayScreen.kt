package dev.heems.labdeck.ui.display

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.heems.labdeck.R
import dev.heems.labdeck.checks.CheckPhase
import dev.heems.labdeck.checks.KnownDevice
import dev.heems.labdeck.checks.OutageMember
import dev.heems.labdeck.checks.Status
import dev.heems.labdeck.checks.groupedOutage
import dev.heems.labdeck.checks.hostOfServiceUrl
import dev.heems.labdeck.checks.proxmoxHostOf
import dev.heems.labdeck.data.CheckResultEntity
import dev.heems.labdeck.data.LabSettings
import dev.heems.labdeck.data.SampleCatalog
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.display.DisplayKeepAwake
import dev.heems.labdeck.display.displayGridColumns
import dev.heems.labdeck.display.displayHealth
import dev.heems.labdeck.display.displayHealthBanner
import dev.heems.labdeck.display.displayLatency
import dev.heems.labdeck.display.displayPixelShift
import dev.heems.labdeck.display.displayRefreshAllowed
import dev.heems.labdeck.display.displayStatusWord
import dev.heems.labdeck.integrations.IntegrationFields
import dev.heems.labdeck.security.devicePluggedIn
import dev.heems.labdeck.ui.LocalAppContainer
import dev.heems.labdeck.ui.dashboard.statusOf
import dev.heems.labdeck.ui.status.StatusChip
import dev.heems.labdeck.ui.theme.LabDeckDesign
import dev.heems.labdeck.ui.theme.LabDeckLargeIncreased
import dev.heems.labdeck.ui.theme.LabDeckTheme
import dev.heems.labdeck.ui.theme.LabDeckThemeMode
import dev.heems.labdeck.ui.theme.LabDeckType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun DisplayPane(
    services: List<ServiceEntity>,
    results: Map<String, CheckResultEntity>,
    phase: CheckPhase,
    demoMode: Boolean,
    settings: LabSettings,
    locked: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val night = settings.displayNight
    if (night) {
        LabDeckTheme(themeMode = LabDeckThemeMode.Dark, useMaterialYou = false) {
            DisplayContent(
                services = services,
                results = results,
                phase = phase,
                demoMode = demoMode,
                settings = settings,
                locked = locked,
                onClose = onClose,
                modifier = modifier,
            )
        }
    } else {
        DisplayContent(
            services = services,
            results = results,
            phase = phase,
            demoMode = demoMode,
            settings = settings,
            locked = locked,
            onClose = onClose,
            modifier = modifier,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DisplayContent(
    services: List<ServiceEntity>,
    results: Map<String, CheckResultEntity>,
    phase: CheckPhase,
    demoMode: Boolean,
    settings: LabSettings,
    locked: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var shiftTick by remember { mutableIntStateOf(0) }
    var controlsVisible by rememberSaveable { mutableStateOf(true) }
    var pluggedIn by remember { mutableStateOf(devicePluggedIn(context)) }
    var devices by remember { mutableStateOf(listOf<KnownDevice>()) }
    var proxmoxHost by remember { mutableStateOf<String?>(null) }
    val livePhase by container.engine.phase.collectAsStateWithLifecycle()
    val shownPhase = if (demoMode) phase else livePhase
    val shownResults = if (demoMode) SampleCatalog.results(services) else results
    val statuses = services.map { statusOf(shownResults[it.id]) }
    val health = displayHealth(statuses)
    val permissionOff = !demoMode && !shownPhase.permitted && !shownPhase.vpn
    val away = !demoMode && shownPhase.permitted && !shownPhase.home && !shownPhase.vpn
    val banner = displayHealthBanner(health, away = away, permissionOff = permissionOff, sample = demoMode)
    val keepAwake = DisplayKeepAwake.parse(settings.displayKeepAwake)
    val shift = displayPixelShift(shiftTick, settings.displayPixelShift)
    val dim = if (settings.displayNight) 0.88f else 1f

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                pluggedIn = devicePluggedIn(context)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000)
        }
    }
    LaunchedEffect(settings.displayPixelShift) {
        if (!settings.displayPixelShift) {
            shiftTick = 0
            return@LaunchedEffect
        }
        while (true) {
            delay(60_000)
            shiftTick += 1
        }
    }
    LaunchedEffect(controlsVisible) {
        if (!controlsVisible) return@LaunchedEffect
        delay(8_000)
        controlsVisible = false
    }
    LaunchedEffect(demoMode) {
        if (demoMode) {
            devices = emptyList()
            proxmoxHost = null
            return@LaunchedEffect
        }
        withContext(Dispatchers.IO) {
            devices = container.database.devices().list().map { KnownDevice(it.id, it.name, it.host) }
            proxmoxHost = proxmoxHostOf(IntegrationFields(container.applicationContext).get(IntegrationFields.PVE_URL))
        }
    }
    LaunchedEffect(demoMode, locked, settings.displayRefreshSeconds, lifecycleOwner) {
        if (demoMode || locked) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val interval = settings.displayRefreshSeconds
            if (interval <= 0) return@repeatOnLifecycle
            while (true) {
                delay(interval * 1_000L)
                val permitted = container.localNetworkGranted()
                val presence = container.engine.refreshPresence()
                val allowed = displayRefreshAllowed(
                    displayOpen = true,
                    locked = locked,
                    demoMode = demoMode,
                    intervalSeconds = interval,
                    atHome = presence.home,
                    vpn = presence.vpn,
                    permitted = permitted || presence.permitted,
                    appVisible = true,
                )
                if (allowed) container.engine.checkAll()
            }
        }
    }

    val downs = services.filter { statusOf(shownResults[it.id]) == Status.DOWN }
    val outage = if (downs.isEmpty()) {
        null
    } else if (downs.size >= 2) {
        val members = downs.map { it.toOutageMember() }
        val all = services.map { it.toOutageMember() }
        groupedOutage(members, all, devices, proxmoxHost, simultaneous = false)
    } else {
        null
    }
    val outageText = when {
        downs.isEmpty() && statuses.any { it == Status.SLOW } ->
            services.filter { statusOf(shownResults[it.id]) == Status.SLOW }.joinToString(", ") { it.name } + " degraded"
        downs.size == 1 -> "${downs.first().name} is down"
        outage != null -> "${outage.title}. ${outage.body}"
        downs.isNotEmpty() -> downs.joinToString(", ") { it.name } + " are down"
        else -> null
    }

    val density = LocalDensity.current
    val windowWidthDp = with(density) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp().value }
    val columns = displayGridColumns(windowWidthDp, density.fontScale)
    val stackedHeader = windowWidthDp < 520f || density.fontScale >= 1.3f
    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = dim))
            .clickable { controlsVisible = true }
            .offset(shift.first.dp, shift.second.dp)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Button(
            onClick = onClose,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.display_exit)) }
        if (demoMode) {
            Text(
                stringResource(R.string.display_sample_banner),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            banner,
            style = if (stackedHeader) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.displaySmall,
        )
        Text(formatClock(nowMs), style = MaterialTheme.typography.displaySmall)
        Text(
            lastCheckedLabel(shownPhase.checkedAt, demoMode, nowMs),
            style = LabDeckType.dataLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (health.down > 0) StatusChip(Status.DOWN, count = health.down)
            if (health.degraded > 0) StatusChip(Status.SLOW, count = health.degraded)
            if (health.unknown > 0) StatusChip(Status.UNKNOWN, count = health.unknown)
            if (health.up > 0) StatusChip(Status.UP, count = health.up)
        }
        if (outageText != null) {
            Surface(
                shape = LabDeckLargeIncreased,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    outageText,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        if (services.isEmpty()) {
            Text(
                stringResource(R.string.display_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            services.chunked(columns).forEach { row ->
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEach { service ->
                        Box(Modifier.weight(1f)) {
                            DisplayServiceTile(service, shownResults[service.id])
                        }
                    }
                    repeat(columns - row.size) {
                        Box(Modifier.weight(1f))
                    }
                }
            }
        }
        Text(
            keepAwakeLabel(keepAwake, pluggedIn),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (controlsVisible) {
            Text(
                stringResource(R.string.display_tap_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DisplayServiceTile(service: ServiceEntity, result: CheckResultEntity?) {
    val status = statusOf(result)
    val palette = LabDeckDesign.status
    val word = displayStatusWord(status)
    val latency = displayLatency(result?.latencyMs)
    val spoken = "${service.name}, status $word, $latency"
    val border = if (status == Status.DOWN) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(if (status == Status.DOWN) 2.dp else 1.dp, border),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 112.dp)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            androidx.compose.foundation.layout.Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(statusIcon(status)),
                    contentDescription = null,
                    tint = statusColor(status, palette),
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    word,
                    style = MaterialTheme.typography.titleLarge,
                    color = statusColor(status, palette),
                )
            }
            Text(
                service.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                latency,
                style = LabDeckType.dataLarge,
                color = if (status == Status.SLOW) palette.slowForeground else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private fun ServiceEntity.toOutageMember() = OutageMember(
    id = id,
    name = name,
    host = hostOfServiceUrl(url),
    dependsOnServiceId = dependsOnServiceId,
    dependsOnDeviceId = dependsOnDeviceId,
)

private fun statusIcon(status: Status): Int = when (status) {
    Status.UP -> R.drawable.ic_check_circle
    Status.SLOW -> R.drawable.ic_schedule
    Status.DOWN -> R.drawable.ic_error_filled
    Status.UNKNOWN -> R.drawable.ic_help
}

private fun statusColor(status: Status, palette: dev.heems.labdeck.ui.theme.LabDeckStatusColors) = when (status) {
    Status.UP -> palette.upForeground
    Status.SLOW -> palette.slowForeground
    Status.DOWN -> palette.downForeground
    Status.UNKNOWN -> palette.unknownForeground
}

private fun formatClock(nowMs: Long): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(nowMs))

private fun lastCheckedLabel(checkedAt: Long?, sample: Boolean, nowMs: Long): String {
    if (sample) return "Sample statuses"
    if (checkedAt == null) return "Not checked yet"
    val age = (nowMs - checkedAt).coerceAtLeast(0L)
    val minutes = age / 60_000L
    return when {
        minutes < 1L -> "Checked just now"
        minutes == 1L -> "Checked 1 minute ago"
        minutes < 60L -> "Checked $minutes minutes ago"
        else -> "Checked at ${formatClock(checkedAt)}"
    }
}

private fun keepAwakeLabel(policy: DisplayKeepAwake, pluggedIn: Boolean): String = when (policy) {
    DisplayKeepAwake.WHILE_PLUGGED_IN ->
        if (pluggedIn) "Keeping the screen on while plugged in" else "Screen timeout follows the system while on battery"
    DisplayKeepAwake.ALWAYS -> "Keeping the screen on, including on battery"
    DisplayKeepAwake.NEVER -> "Following the normal screen timeout"
}
