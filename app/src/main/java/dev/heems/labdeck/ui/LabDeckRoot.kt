package dev.heems.labdeck.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.ui.certs.CertificatesScreen
import dev.heems.labdeck.ui.panes.PaneChoice
import dev.heems.labdeck.ui.panes.rememberLabDeckPane
import dev.heems.labdeck.ui.panes.rememberLabDeckPaneDirective
import dev.heems.labdeck.ui.shortcuts.Entry
import dev.heems.labdeck.ui.shortcuts.PendingEntryStore
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.heems.labdeck.ui.navigation.LabDeckNavigationBar
import dev.heems.labdeck.ui.navigation.LabDeckNavigationRail
import dev.heems.labdeck.ui.navigation.rememberNavigationLayoutMetrics
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.heems.labdeck.ui.browser.BrowserSessionModel
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import dev.heems.labdeck.ui.browser.BlockedRecorder
import dev.heems.labdeck.ui.browser.BrowserScreen
import dev.heems.labdeck.ui.checkup.CheckupPane
import dev.heems.labdeck.ui.diagnostics.DiagnosePane
import dev.heems.labdeck.discovery.DiscoverySource
import dev.heems.labdeck.ui.discovery.DiscoveryPane
import dev.heems.labdeck.ui.history.HistoryScreen
import dev.heems.labdeck.ui.services.ServicesScreen
import dev.heems.labdeck.ui.services.launchDecision
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.heems.labdeck.ui.dashboard.DashboardScreen
import dev.heems.labdeck.ui.devices.DevicesScreen
import dev.heems.labdeck.ui.editor.ServiceEditorScreen
import dev.heems.labdeck.ui.onboarding.OnboardingScreen
import dev.heems.labdeck.ui.navigation.Destination
import dev.heems.labdeck.ui.navigation.filledIcon
import dev.heems.labdeck.ui.navigation.outlinedIcon
import dev.heems.labdeck.ui.navigation.titleRes
import dev.heems.labdeck.ui.settings.SettingsScreen
import dev.heems.labdeck.ui.theme.LabDeckTheme
import dev.heems.labdeck.ui.theme.LabDeckThemeMode
import dev.heems.labdeck.ui.tools.ToolsScreen

@Composable
fun LabDeckRoot(
    startDestination: String = Destination.Dashboard.name,
    openHistoryId: String? = null,
    onHistoryConsumed: () -> Unit = {},
    openCertHost: String? = null,
    onCertConsumed: () -> Unit = {},
    entryTick: Int = 0,
    locked: Boolean = false,
    onUnlock: () -> Unit = {},
) {
    val container = LocalAppContainer.current
    val shell: ShellViewModel = viewModel(factory = ShellViewModel.factory(container))
    val dashboard: DashboardViewModel = viewModel(factory = DashboardViewModel.factory(container))
    val settings by shell.settings.collectAsStateWithLifecycle()
    val blocked by shell.blocked.collectAsStateWithLifecycle()
    val savedServices by dashboard.services.collectAsState()
    val results by dashboard.results.collectAsStateWithLifecycle()
    val phase by dashboard.phase.collectAsStateWithLifecycle()
    val sampleContext = androidx.compose.ui.platform.LocalContext.current
    val services = if (settings.demoMode) {
        dev.heems.labdeck.data.SampleCatalog.services(sampleContext)
    } else {
        savedServices
    }
    val latestResults = if (settings.demoMode) {
        dev.heems.labdeck.data.SampleCatalog.results(services)
    } else {
        results.associateBy { it.targetId }
    }
    val rawWindow by dashboard.rawWindow.collectAsStateWithLifecycle()
    val samples = rawWindow.groupBy { it.targetId }.mapValues { (_, rows) ->
        rows.sortedBy { it.ts }.takeLast(12).map { it.latencyMs }
    }
    var destinationName by rememberSaveable { mutableStateOf(startDestination) }
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    var browserId by rememberSaveable { mutableStateOf<String?>(null) }
    var historyId by rememberSaveable { mutableStateOf<String?>(null) }
    var diagnoseId by rememberSaveable { mutableStateOf<String?>(null) }
    var diagnoseTick by rememberSaveable { mutableStateOf(0) }
    var certHost by rememberSaveable { mutableStateOf<String?>(null) }
    var checkupOpen by rememberSaveable { mutableStateOf(false) }
    var discoveryOpen by rememberSaveable { mutableStateOf(false) }
    var importSourceName by rememberSaveable { mutableStateOf<String?>(null) }
    var displayOpen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val sampleFlow = androidx.compose.runtime.remember(historyId) { dashboard.samplesOf(historyId) }
    val hourFlow = androidx.compose.runtime.remember(historyId) { dashboard.hoursOf(historyId) }
    val dayFlow = androidx.compose.runtime.remember(historyId) { dashboard.daysOf(historyId) }
    val historySamples by sampleFlow.collectAsStateWithLifecycle(emptyList())
    val historyHours by hourFlow.collectAsStateWithLifecycle(emptyList())
    val historyDays by dayFlow.collectAsStateWithLifecycle(emptyList())
    androidx.compose.runtime.LaunchedEffect(openCertHost) {
        if (openCertHost != null) {
            certHost = openCertHost
            onCertConsumed()
        }
    }
    androidx.compose.runtime.LaunchedEffect(browserId, services, settings.demoMode) {
        if (browserId != null && (!dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen(browserId!!, settings.demoMode) || services.none { it.id == browserId })) {
            browserId = null
        }
    }
    androidx.compose.runtime.LaunchedEffect(historyId, services, settings.demoMode) {
        if (historyId != null && (!dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen(historyId!!, settings.demoMode) || services.none { it.id == historyId })) {
            historyId = null
        }
    }
    androidx.compose.runtime.LaunchedEffect(diagnoseId, services, settings.demoMode) {
        if (diagnoseId != null && (!dev.heems.labdeck.data.SampleCatalog.allowsDiagnose(diagnoseId!!, settings.demoMode) || services.none { it.id == diagnoseId })) {
            diagnoseId = null
        }
    }
    androidx.compose.runtime.LaunchedEffect(entryTick) {
        when (val entry = PendingEntryStore.take()) {
            Entry.Recheck -> dashboard.refresh()
            is Entry.OpenService -> {
                destinationName = Destination.Services.name
                browserId = if (dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen(entry.id, settings.demoMode)) entry.id else null
            }
            is Entry.Destination -> destinationName = entry.name
            is Entry.OpenHistory -> {
                destinationName = Destination.Dashboard.name
                historyId = if (dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen(entry.id, settings.demoMode)) entry.id else null
            }
            is Entry.OpenDiagnose -> {
                destinationName = Destination.Dashboard.name
                diagnoseId = if (dev.heems.labdeck.data.SampleCatalog.allowsDiagnose(entry.id, settings.demoMode)) entry.id else null
                diagnoseTick += 1
            }
            Entry.OpenDashboard -> destinationName = Destination.Dashboard.name
            is Entry.OpenCert -> {
                destinationName = Destination.Dashboard.name
                certHost = entry.host
            }
            null -> Unit
        }
    }
    val navLabels = Destination.entries.associateWith { stringResource(it.titleRes()) }
    val navMetrics = rememberNavigationLayoutMetrics(Destination.entries.map { navLabels.getValue(it) })
    val pane = rememberLabDeckPane(navMetrics.railWidthDp)
    val paneDirective = rememberLabDeckPaneDirective(pane)
    val destination = Destination.valueOf(destinationName)
    val sessions = viewModel<BrowserSessionModel>().sessions
    var linkUrl by rememberSaveable { mutableStateOf<String?>(null) }
    val liveBrowserId = browserId?.takeIf { dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen(it, settings.demoMode) }
    val liveHistoryId = historyId?.takeIf { dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen(it, settings.demoMode) }
    val liveDiagnoseId = diagnoseId?.takeIf { dev.heems.labdeck.data.SampleCatalog.allowsDiagnose(it, settings.demoMode) }
    val discoveryVisible = discoveryOpen || importSourceName != null
    val browserCovered = !pane.twoPane && (certHost != null || liveHistoryId != null || liveDiagnoseId != null || editorId != null || checkupOpen || discoveryVisible || displayOpen)
    sessions.visibleId = if (linkUrl != null) "grafana" else browserShownId(destination.name, liveBrowserId, browserCovered)
    val detailVisible = detailBackEnabled(
        destination.name,
        liveBrowserId != null,
        liveHistoryId != null,
        editorId != null,
        certHost != null,
        liveDiagnoseId != null,
    )
    BackHandler(enabled = detailVisible || checkupOpen || discoveryVisible || displayOpen) {
        if (displayOpen) {
            displayOpen = false
            return@BackHandler
        }
        if (discoveryVisible) {
            discoveryOpen = false
            importSourceName = null
            return@BackHandler
        }
        if (checkupOpen) {
            checkupOpen = false
            return@BackHandler
        }
        if (liveBrowserId != null && dev.heems.labdeck.ui.browser.BrowserNavigation.back()) return@BackHandler
        browserId = null
        historyId = null
        diagnoseId = null
        editorId = null
        certHost = null
    }
    androidx.compose.runtime.LaunchedEffect(openHistoryId) {
        if (!openHistoryId.isNullOrBlank()) {
            historyId = if (dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen(openHistoryId, settings.demoMode)) openHistoryId else null
            onHistoryConsumed()
        }
    }
    val themeMode = settings.themeMode

    LabDeckTheme(
        themeMode = themeMode,
        useMaterialYou = settings.materialYou,
    ) {
        val activity = androidx.activity.compose.LocalActivity.current
        var secretsVisible by remember { mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(settings.flagSecure, settings.appLock, secretsVisible, locked) {
            val window = activity?.window ?: return@LaunchedEffect
            dev.heems.labdeck.security.applySecureWindow(
                window,
                settings.flagSecure,
                showingSecrets = secretsVisible && !locked,
                lockOn = settings.appLock,
            )
        }
        dev.heems.labdeck.ui.display.DisplayKeepAwakeEffect(
            displayOpen = displayOpen && settings.onboardingDone,
            locked = locked,
            policy = dev.heems.labdeck.display.DisplayKeepAwake.parse(settings.displayKeepAwake),
        )
        CompositionLocalProvider(LocalReportSecrets provides { secretsVisible = it }) {
        if (locked) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight)
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = if (maxWidth >= 600.dp) {
                        androidx.compose.ui.Alignment.CenterHorizontally
                    } else {
                        androidx.compose.ui.Alignment.Start
                    },
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            stringResource(dev.heems.labdeck.R.string.lock_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            stringResource(dev.heems.labdeck.R.string.lock_body),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        androidx.compose.material3.Button(onClick = onUnlock) {
                            Text(stringResource(dev.heems.labdeck.R.string.lock_unlock))
                        }
                    }
                }
            }
        } else {
        val itemColors = NavigationSuiteDefaults.itemColors(
            navigationBarItemColors = NavigationBarItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            navigationRailItemColors = NavigationRailItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
        val hideBar = displayOpen || (
            paneDirective.maxHorizontalPartitions < 2 && liveBrowserId != null &&
                (destination == Destination.Dashboard || destination == Destination.Services)
            )
        val navState = androidx.compose.material3.adaptive.navigationsuite.rememberNavigationSuiteScaffoldState()
        androidx.compose.runtime.LaunchedEffect(hideBar) {
            if (hideBar) navState.hide() else navState.show()
        }
        val useStandardNav = if (pane.nav == "BAR") navMetrics.barSlotsFit else navMetrics.railFits
        val content: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                val ownsDetail = destination == Destination.Dashboard || destination == Destination.Services
                val splitDetail = paneDirective.maxHorizontalPartitions >= 2 && settings.onboardingDone && ownsDetail
                when {
                    linkUrl != null -> BrowserScreen(
                        service = dev.heems.labdeck.data.ServiceEntity(
                            id = "grafana",
                            name = "Grafana",
                            groupName = "Monitoring",
                            url = linkUrl!!,
                            iconKey = "",
                            checkType = "HTTP",
                        ),
                        gate = container.gate,
                        pins = container.pins,
                        evaluator = container.evaluator,
                        probe = container.probe,
                        autoAcceptSameKey = settings.autoAcceptSameKey,
                        onRenewed = {},
                        onBlocked = BlockedRecorder { host, port, reason, source ->
                            container.recordBlocked(host, port, reason, source)
                        },
                        onClose = { linkUrl = null },
                        sessions = sessions,
                    )
                    !settings.onboardingDone -> OnboardingScreen(shell, dashboard, Modifier.fillMaxSize())
                    displayOpen -> dev.heems.labdeck.ui.display.DisplayPane(
                        services = services,
                        results = latestResults,
                        phase = phase,
                        demoMode = settings.demoMode,
                        settings = settings,
                        locked = locked,
                        onClose = { displayOpen = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                    discoveryOpen || importSourceName != null -> DiscoveryPane(
                        saved = if (settings.demoMode) emptyList() else savedServices,
                        demoMode = settings.demoMode,
                        source = importSourceName?.let { runCatching { DiscoverySource.valueOf(it) }.getOrNull() } ?: DiscoverySource.LAN,
                        defaultScanFrom = settings.probeHost,
                        onClose = {
                            discoveryOpen = false
                            importSourceName = null
                        },
                        onAdded = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                    checkupOpen -> CheckupPane(
                        services = services,
                        demoMode = settings.demoMode,
                        onClose = { checkupOpen = false },
                        onOpenService = { id ->
                            if (dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen(id, settings.demoMode)) {
                                checkupOpen = false
                                destinationName = Destination.Services.name
                                dashboard.markOpened(id)
                                browserId = id
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    certHost != null && ownsDetail && !splitDetail -> CertificatesScreen(certHost, onClose = { certHost = null }, modifier = Modifier.fillMaxSize())
                    liveBrowserId != null && ownsDetail && !splitDetail -> {
                        val service = services.firstOrNull { it.id == liveBrowserId }
                        if (service == null) {
                            Text("That service is gone", modifier = Modifier.padding(16.dp))
                        } else {
                            BrowserScreen(
                                service = service,
                                gate = container.gate,
                                pins = container.pins,
                                evaluator = container.evaluator,
                                probe = container.probe,
                                autoAcceptSameKey = settings.autoAcceptSameKey,
                                onRenewed = { host ->
                                    val text = "Certificate renewed for $host (same key)"
                                    if (container.renewalNotice.value != text) container.renewalNotice.value = text
                                },
                                onBlocked = BlockedRecorder { host, port, reason, source ->
                                    container.recordBlocked(host, port, reason, source)
                                },
                                onClose = { browserId = null },
                                sessions = sessions,
                            )
                        }
                    }
                    liveDiagnoseId != null && ownsDetail && !splitDetail -> {
                        val service = services.firstOrNull { it.id == liveDiagnoseId }
                        if (service == null) {
                            Text("That service is gone", modifier = Modifier.padding(16.dp))
                        } else {
                            DiagnosePane(service, diagnoseTick, onClose = { diagnoseId = null }, modifier = Modifier.fillMaxSize())
                        }
                    }
                    liveHistoryId != null && ownsDetail && !splitDetail -> {
                        val service = services.firstOrNull { it.id == liveHistoryId }
                        if (service == null) {
                            Text("That service is gone", modifier = Modifier.padding(16.dp))
                        } else {
                            HistoryScreen(
                                service,
                                historySamples,
                                historyHours,
                                historyDays,
                                onClose = { historyId = null },
                                onDiagnose = {
                                    diagnoseId = service.id
                                    diagnoseTick += 1
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    editorId != null && ownsDetail && !splitDetail -> ServiceEditorScreen(
                        existing = services.firstOrNull { it.id == editorId },
                        model = dashboard,
                        onDone = { editorId = null },
                        modifier = Modifier.fillMaxSize(),
                    )
                    else -> if (splitDetail) {
                        Row(Modifier.fillMaxSize()) {
                            Box(Modifier.width(pane.listDp.dp).fillMaxHeight().clipToBounds()) {
                                if (destination == Destination.Services) {
                                    ServicesScreen(
                                        services = services,
                                        latest = latestResults,
                                        sample = settings.demoMode,
                                        grid = settings.servicesGrid,
                                        onGridChange = shell::setServicesGrid,
                                        onClearRecents = dashboard::clearRecents,
                                        onOpen = { service ->
                                            if (dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen(service.id, settings.demoMode)) {
                                                dashboard.markOpened(service.id)
                                                browserId = service.id
                                            }
                                        },
                                        onEdit = { editorId = it },
                                        onToggleFavorite = { dashboard.setFavorite(it, !it.favorite) },
                                        onMoveFavorite = { from, to -> dashboard.moveFavorite(services, from, to) },
                                        onHistory = { if (dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen(it.id, settings.demoMode)) historyId = it.id },
                                        onDiagnose = {
                                            if (dev.heems.labdeck.data.SampleCatalog.allowsDiagnose(it, settings.demoMode)) {
                                                diagnoseId = it
                                                diagnoseTick += 1
                                            }
                                        },
                                        samples = samples,
                                        onAdd = { editorId = "new" },
                                    )
                                } else {
                                    DashboardScreen(
                                        onAdd = { editorId = "new" },
                                        onEdit = { editorId = it },
                                        onOpen = {
                                            if (dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen(it, settings.demoMode)) {
                                                dashboard.markOpened(it)
                                                browserId = it
                                            }
                                        },
                                        onHistory = { if (dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen(it, settings.demoMode)) historyId = it },
                                        onDiagnose = {
                                            if (dev.heems.labdeck.data.SampleCatalog.allowsDiagnose(it, settings.demoMode)) {
                                                diagnoseId = it
                                                diagnoseTick += 1
                                            }
                                        },
                                        onCheckup = { checkupOpen = true },
                                        onDiscover = { discoveryOpen = true },
                                        onDisplay = { displayOpen = true },
                                        samples = samples,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            Box(Modifier.width(pane.spacerDp.dp))
                            Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
                                when {
                                    certHost != null -> CertificatesScreen(certHost, onClose = { certHost = null })
                                    liveBrowserId != null -> {
                                        val service = services.firstOrNull { it.id == liveBrowserId }
                                        if (service == null) Text("That service is gone") else BrowserScreen(
                                            service = service,
                                            gate = container.gate,
                                            pins = container.pins,
                                            evaluator = container.evaluator,
                                            probe = container.probe,
                                            autoAcceptSameKey = settings.autoAcceptSameKey,
                                            onRenewed = { host ->
                                                val text = "Certificate renewed for $host (same key)"
                                                if (container.renewalNotice.value != text) container.renewalNotice.value = text
                                            },
                                            onBlocked = BlockedRecorder { host, port, reason, source ->
                                                container.recordBlocked(host, port, reason, source)
                                            },
                                            onClose = { browserId = null },
                                sessions = sessions,
                                        )
                                    }
                                    liveDiagnoseId != null -> {
                                        val service = services.firstOrNull { it.id == liveDiagnoseId }
                                        if (service == null) Text("That service is gone") else DiagnosePane(service, diagnoseTick, onClose = { diagnoseId = null })
                                    }
                                    liveHistoryId != null -> {
                                        val service = services.firstOrNull { it.id == liveHistoryId }
                                        if (service == null) Text("That service is gone") else HistoryScreen(
                                            service,
                                            historySamples,
                                            historyHours,
                                            historyDays,
                                            { historyId = null },
                                            onDiagnose = {
                                                diagnoseId = service.id
                                                diagnoseTick += 1
                                            },
                                        )
                                    }
                                    editorId != null -> ServiceEditorScreen(services.firstOrNull { it.id == editorId }, dashboard, { editorId = null })
                                    else -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Select a service", style = MaterialTheme.typography.titleMedium)
                                        Text("Open one from the list.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    } else when (destination) {
                        Destination.Services -> ServicesScreen(
                            services = services,
                            latest = latestResults,
                            sample = settings.demoMode,
                            grid = settings.servicesGrid,
                            onGridChange = shell::setServicesGrid,
                            onClearRecents = dashboard::clearRecents,
                            onOpen = { service ->
                                if (dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen(service.id, settings.demoMode)) {
                                    dashboard.markOpened(service.id)
                                    scope.launch {
                                        val decision = withContext(Dispatchers.IO) { launchDecision(container.gate, service.url) }
                                        if (!decision.allowed) {
                                            val key = dev.heems.labdeck.net.tls.HostKey.from(service.url)
                                            container.recordBlocked(key?.host ?: decision.host, key?.port ?: 0, decision.reason, "webview")
                                        }
                                        browserId = service.id
                                    }
                                }
                            },
                            onEdit = { editorId = it },
                            onToggleFavorite = { dashboard.setFavorite(it, !it.favorite) },
                            onMoveFavorite = { from, to -> dashboard.moveFavorite(services, from, to) },
                            onHistory = { if (dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen(it.id, settings.demoMode)) historyId = it.id },
                            onDiagnose = {
                                if (dev.heems.labdeck.data.SampleCatalog.allowsDiagnose(it, settings.demoMode)) {
                                    diagnoseId = it
                                    diagnoseTick += 1
                                }
                            },
                            samples = samples,
                            onAdd = { editorId = "new" },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Destination.Dashboard -> DashboardScreen(
                            onAdd = { editorId = "new" },
                            onEdit = { editorId = it },
                            onOpen = {
                                if (dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen(it, settings.demoMode)) {
                                    dashboard.markOpened(it)
                                    browserId = it
                                }
                            },
                            onHistory = { if (dev.heems.labdeck.data.SampleCatalog.allowsLiveOpen(it, settings.demoMode)) historyId = it },
                            onDiagnose = {
                                if (dev.heems.labdeck.data.SampleCatalog.allowsDiagnose(it, settings.demoMode)) {
                                    diagnoseId = it
                                    diagnoseTick += 1
                                }
                            },
                            onCheckup = { checkupOpen = true },
                            onDiscover = { discoveryOpen = true },
                            onDisplay = { displayOpen = true },
                            samples = samples,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Destination.Devices -> DevicesScreen(
                            onOpenUrl = { linkUrl = it },
                            onImport = { source -> importSourceName = source.name },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Destination.Tools -> ToolsScreen(
                            Modifier.fillMaxWidth(),
                            onOpenCheckup = { checkupOpen = true },
                            onDiscover = { discoveryOpen = true },
                            onOpenDisplay = { displayOpen = true },
                        )
                        Destination.Settings -> SettingsScreen(
                            themeMode = themeMode,
                            onThemeModeChange = shell::setTheme,
                            useMaterialYou = settings.materialYou,
                            onUseMaterialYouChange = shell::setMaterialYou,
                            probeHost = settings.probeHost,
                            onProbeHostChange = shell::setProbe,
                            vpnCidr = settings.vpnCidr,
                            vpnConfirmed = settings.vpnConfirmed,
                            onVpnCidrChange = { shell.setVpn(it, confirmed = false) },
                            onVpnConfirm = { shell.setVpn(settings.vpnCidr, confirmed = true) },
                            suffixes = settings.suffixes,
                            onSuffixesChange = shell::setSuffixes,
                            blocked = blocked,
                            onOpenCertificates = { certHost = "" },
                            onOpenCheckup = { checkupOpen = true },
                            onOpenDiscovery = { discoveryOpen = true },
                            onOpenDisplay = { displayOpen = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        if (useStandardNav) {
            NavigationSuiteScaffold(
                layoutType = labDeckNavigationSuiteType(pane),
                state = navState,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
                navigationSuiteColors = NavigationSuiteDefaults.colors(
                    navigationBarContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    navigationRailContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                navigationSuiteItems = {
                    Destination.entries.forEach { item ->
                        val selected = destination == item
                        val label = navLabels.getValue(item)
                        item(
                            selected = selected,
                            onClick = {
                                checkupOpen = false
                                discoveryOpen = false
                                importSourceName = null
                                displayOpen = false
                                destinationName = item.name
                            },
                            icon = {
                                Icon(
                                    painter = painterResource(
                                        if (selected) item.filledIcon() else item.outlinedIcon(),
                                    ),
                                    contentDescription = null,
                                )
                            },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            },
                            colors = itemColors,
                        )
                    }
                },
            ) {
                content()
            }
        } else if (pane.nav == "BAR") {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) { content() }
                if (!hideBar) {
                    LabDeckNavigationBar(
                        selected = destination,
                        labels = navLabels,
                        onSelect = {
                            checkupOpen = false
                            discoveryOpen = false
                            importSourceName = null
                            displayOpen = false
                            destinationName = it.name
                        },
                        metrics = navMetrics,
                    )
                }
            }
        } else {
            Row(Modifier.fillMaxSize()) {
                if (!hideBar) {
                    LabDeckNavigationRail(
                        selected = destination,
                        labels = navLabels,
                        onSelect = {
                            checkupOpen = false
                            discoveryOpen = false
                            importSourceName = null
                            displayOpen = false
                            destinationName = it.name
                        },
                        railWidthDp = navMetrics.railWidthDp,
                    )
                }
                Box(Modifier.weight(1f).fillMaxHeight()) { content() }
            }
        }
        }
        }
    }
}

/**
 * Bar when the window is short, narrow, or tabletop. Rail otherwise.
 * Expanded width stays a rail, not a drawer.
 */
private fun labDeckNavigationSuiteType(pane: PaneChoice): NavigationSuiteType =
    if (pane.nav == "BAR") NavigationSuiteType.NavigationBar else NavigationSuiteType.NavigationRail

/** The browser is on screen only for Dashboard and Services. Other tabs must not keep it alive. */
fun browserShownId(destination: String, browserId: String?, covered: Boolean = false): String? {
    val ownsDetail = destination == "Dashboard" || destination == "Services"
    return if (ownsDetail && !covered) browserId else null
}

fun detailBackEnabled(
    destination: String,
    browserOpen: Boolean,
    historyOpen: Boolean,
    editorOpen: Boolean,
    certOpen: Boolean,
    diagnoseOpen: Boolean = false,
): Boolean {
    val ownsDetail = destination == "Dashboard" || destination == "Services"
    return ownsDetail && (browserOpen || historyOpen || editorOpen || certOpen || diagnoseOpen)
}

@Preview(name = "Phone", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = 0xFF0F1012)
@Composable
private fun LabDeckRootPhonePreview() {
    LabDeckRoot()
}

@Preview(name = "Unfolded", widthDp = 840, heightDp = 720, showBackground = true, backgroundColor = 0xFF0F1012)
@Composable
private fun LabDeckRootUnfoldedPreview() {
    LabDeckRoot()
}
