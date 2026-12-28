package dev.heems.labdeck.checks

import dev.heems.labdeck.data.CertAlertEntity
import dev.heems.labdeck.data.CheckResultEntity
import dev.heems.labdeck.data.CheckSampleEntity
import dev.heems.labdeck.data.LabDeckDatabase
import dev.heems.labdeck.data.TargetAlertEntity
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.data.SettingsStore
import dev.heems.labdeck.data.isPlaceholderUrl
import dev.heems.labdeck.net.GateDecision
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.tls.CertProbe
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.PinnedClientFactory
import dev.heems.labdeck.net.tls.ProbeResult
import dev.heems.labdeck.security.pin.PinRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI

internal suspend fun healthHttpSample(
    url: String,
    timeout: Long,
    http: OkHttpClient,
    pinnedClient: (String) -> OkHttpClient,
    certProbe: CertProbe,
    hasPin: (HostKey) -> Boolean,
): HttpSample {
    if (url.startsWith("https://")) {
        val key = HostKey.from(url)
        if (key != null && !hasPin(key)) {
            return when (val handshake = certProbe.handshake(key)) {
                is ProbeResult.Ok -> HttpSample(200, handshake.handshakeMs, handshake.chain.first().notAfter.time, "Approve certificate")
                is ProbeResult.Blocked -> HttpSample(null, 0, null, handshake.reason)
                is ProbeResult.Failed -> HttpSample(null, 0, null, handshake.message)
            }
        }
        return HttpChecks.execute(pinnedClient(url), url, timeout)
    }
        return HttpChecks.execute(pinnedClient(url), url, timeout)
}

data class CheckPhase(
    val home: Boolean = false,
    val vpn: Boolean = false,
    val permitted: Boolean = true,
    val checking: Boolean = false,
    val checkedAt: Long? = null,
)

class CheckEngine(
    private val database: LabDeckDatabase,
    private val settings: SettingsStore,
    private val gate: LanGate,
    private val http: OkHttpClient,
    private val pinned: PinnedClientFactory,
    private val certProbe: CertProbe,
    private val pins: PinRepository,
    private val permitted: () -> Boolean,
    private val vpnActive: () -> Boolean,
    private val onBlocked: (String, Int, String, String) -> Unit,
    private val postAlerts: (List<PlannedAlert>) -> Unit = {},
    private val cancelAlert: (String) -> Unit = {},
    private val onFinished: suspend () -> Unit = {},
    private val proxmoxHost: () -> String? = { null },
) {
    private val mutex = Mutex()
    private val _phase = MutableStateFlow(CheckPhase())
    val phase: StateFlow<CheckPhase> = _phase

    suspend fun checkAll() {
        if (settings.readNow().demoMode) return
        if (!mutex.tryLock()) return
        try {
            _phase.value = _phase.value.copy(checking = true)
            withContext(Dispatchers.IO) {
                runChecks()
                maintainHistoryIfDue()
                onFinished()
            }
        } finally {
            _phase.value = _phase.value.copy(checking = false, checkedAt = System.currentTimeMillis())
            mutex.unlock()
        }
    }

    suspend fun recheck(id: String) {
        if (settings.readNow().demoMode || id.startsWith("demo-")) return
        mutex.withLock { withContext(Dispatchers.IO) {
            val service = database.services().get(id) ?: return@withContext
            val snapshot = snapshot()
            val atHome = (snapshot.permitted && snapshot.home) || snapshot.vpn
            val current = settings.readNow()
            val note = checkOne(
                service,
                atHome,
                permissionOff = !snapshot.permitted && !snapshot.vpn,
                zone = java.time.ZoneId.systemDefault().id,
                quiet = quietHours(current.quietStartMinutes, current.quietEndMinutes),
            )
            if (note != null) postAlerts(listOf(planStatusAlert(service.id, service.name, note)))
            reconcilePostedOutages(quietHours(current.quietStartMinutes, current.quietEndMinutes) != null && note?.silent == true)
        } }
    }

    suspend fun refreshPresence(): CheckPhase = withContext(Dispatchers.IO) {
        if (settings.readNow().demoMode) return@withContext _phase.value
        val current = settings.readNow()
        val allowed = permitted()
        val vpn = vpnActive()
        val home = allowed && current.probeHost.isNotBlank() && hostAnswers(current.probeHost, 1_500)
        _phase.value = _phase.value.copy(home = home, vpn = vpn, permitted = allowed)
        _phase.value
    }

    suspend fun reconcilePostedOutages(quiet: Boolean = false) = withContext(Dispatchers.IO) {
        val current = settings.readNow()
        val zoneQuiet = quietHours(current.quietStartMinutes, current.quietEndMinutes)
        val silent = quiet || (zoneQuiet != null && inQuietNow(zoneQuiet))
        applyOutageReconcile(emptyList(), silent)
    }

    private suspend fun runChecks() {
        val services = database.services().list()
        val current = settings.readNow()
        val allowed = permitted()
        val vpn = vpnActive()
        val home = allowed && current.probeHost.isNotBlank() && hostAnswers(current.probeHost, 1_500)
        _phase.value = _phase.value.copy(home = home, vpn = vpn, permitted = allowed)
        val atHome = (allowed && home) || vpn
        val zone = java.time.ZoneId.systemDefault().id
        val quiet = quietHours(current.quietStartMinutes, current.quietEndMinutes)
        val planned = mutableListOf<PlannedAlert>()
        val kinds = mutableListOf<String>()
        val members = services.map { service ->
            OutageMember(
                id = service.id,
                name = service.name,
                host = hostOfServiceUrl(service.url),
                dependsOnServiceId = service.dependsOnServiceId,
                dependsOnDeviceId = service.dependsOnDeviceId,
            )
        }
        services.forEach { service ->
            val note = try {
                kotlinx.coroutines.withTimeout(45_000) {
                    checkOne(service, atHome, permissionOff = !allowed && !vpn, zone = zone, quiet = quiet)
                }
            } catch (_: TimeoutCancellationException) {
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                null
            }
            if (note != null) {
                planned += planStatusAlert(service.id, service.name, note)
                kinds += note.kind
            }
        }
        val devices = database.devices().list().map { KnownDevice(it.id, it.name, it.host) }
        val openDowns = openDownServices(services)
        val stored = decodeOutageGroups(settings.readNow().outageGroups)
        val reconciled = reconcileOutageNotifications(
            planned.toList(),
            openDowns,
            stored,
            members,
            devices,
            proxmoxHost(),
            quiet = quiet != null && inQuietNow(quiet),
        )
        reconciled.cancel.forEach(cancelAlert)
        settings.setOutageGroups(encodeOutageGroups(reconciled.groups))
        planned.clear()
        planned += reconciled.post
        val now = System.currentTimeMillis()
        pins.snapshot.value.forEach { (key, pin) ->
            val seen = pin.observedNotAfter ?: if (pin.mode == dev.heems.labdeck.net.tls.PinMode.LEAF.name) pin.notAfter else null
            if (seen == null) return@forEach
            val last = database.certAlerts().get(key.value)
            val decision = certAlert(
                isoUtc(now),
                isoUtc(seen),
                zone,
                last?.lastLocalDate,
                last?.lastLevel,
                quiet,
            )
            if (decision.second) {
                planned += planCertAlert(key.value, decision.first, decision.third == true)
                database.certAlerts().upsert(
                    CertAlertEntity(key.value, zoneLocalDate(now, zone), decision.first),
                )
            }
        }
        if (planned.isNotEmpty()) postAlerts(finishCycle(planned, kinds))
    }

    private suspend fun snapshot(): CheckPhase = _phase.value

    private suspend fun openDownServices(services: List<ServiceEntity>): List<OpenDownService> {
        val alerts = database.alerts().list().associateBy { it.targetId }
        return services.map { service ->
            val row = alerts[service.id]
            OpenDownService(
                id = service.id,
                name = service.name,
                muted = service.muted || row?.muted == true,
                flapping = row?.flapping == true,
                alertOpen = row?.alertOpen == true,
                status = row?.status ?: "UNKNOWN",
            )
        }
    }

    private suspend fun applyOutageReconcile(cycleAlerts: List<PlannedAlert>, quiet: Boolean) {
        val services = database.services().list()
        val members = services.map { service ->
            OutageMember(service.id, service.name, hostOfServiceUrl(service.url), service.dependsOnServiceId, service.dependsOnDeviceId)
        }
        val devices = database.devices().list().map { KnownDevice(it.id, it.name, it.host) }
        val reconciled = reconcileOutageNotifications(
            cycleAlerts,
            openDownServices(services),
            decodeOutageGroups(settings.readNow().outageGroups),
            members,
            devices,
            proxmoxHost(),
            quiet,
        )
        reconciled.cancel.forEach(cancelAlert)
        settings.setOutageGroups(encodeOutageGroups(reconciled.groups))
        if (reconciled.post.isNotEmpty()) postAlerts(reconciled.post)
    }

    private fun inQuietNow(quiet: Map<String, String>): Boolean {
        val start = quietMinutes(quiet["start"]) ?: return false
        val end = quietMinutes(quiet["end"]) ?: return false
        val now = java.time.LocalTime.now()
        val minute = now.hour * 60 + now.minute
        if (start == end) return false
        return if (start < end) minute in start until end else minute >= start || minute < end
    }

    private suspend fun checkOne(
        service: ServiceEntity,
        atHome: Boolean,
        permissionOff: Boolean,
        zone: String,
        quiet: Map<String, String>?,
    ): AlertNote? {
        if (service.needsAttention) return null
        val config = mapOf(
            "thresholdMs" to service.slowThresholdMs,
            "zone" to zone,
            "quietHours" to quiet,
        )
        val state = loadState(service.id)
        val nowIso = isoUtc(System.currentTimeMillis())
        if (service.muted != state.muted) {
            advanceAlert(state, mapOf("t" to nowIso, "event" to if (service.muted) "MUTE" else "UNMUTE"), config)
            if (service.muted) cancelAlert("target:${service.id}")
            saveState(service.id, state)
        }
        if (!atHome) {
            val note = advanceAlert(state, mapOf("t" to nowIso, "check" to "AWAY"), config)
            saveState(service.id, state)
            val reason = if (permissionOff) "Local network permission is off" else "Away"
            write(service, Status.UNKNOWN, 0, null, reason)
            return note
        }
        if (isPlaceholderUrl(service.url)) {
            write(service, Status.UNKNOWN, service.failureStreak, null, "Example address")
            return null
        }
        if (service.checkType == dev.heems.labdeck.data.CheckType.HA_ENTITY.name) {
            write(service, Status.UNKNOWN, service.failureStreak, null, "Integration checks are not in this build")
            return null
        }
        val sample = probe(service)
        val event = if (sample.success) {
            mapOf("t" to nowIso, "check" to "OK", "latencyMs" to sample.latencyMs)
        } else {
            mapOf("t" to nowIso, "check" to "FAIL")
        }
        val note = advanceAlert(state, event, config)
        saveState(service.id, state)
        if (sample.success && sample.certNotAfter != null) {
            val key = dev.heems.labdeck.net.tls.HostKey.from(normalizeHttp(service.url))
            if (key != null) database.pins().setObservedNotAfter(key.host, key.port, sample.certNotAfter)
        }
        val status = runCatching { Status.valueOf(state.status) }.getOrDefault(Status.UNKNOWN)
        val error = if (sample.success) sample.error else sample.error ?: "No reply"
        write(service, status, state.fails, sample.latencyMs, error)
        return note
    }

    private suspend fun probe(service: ServiceEntity): HttpSample {
        val timeout = service.timeoutMs
        return when (service.checkType) {
            dev.heems.labdeck.data.CheckType.TCP.name -> tcpSample(service.url, timeout, explicitPort = true)
            dev.heems.labdeck.data.CheckType.REACH.name -> reachSample(service.url, timeout)
            else -> healthHttpSample(
                normalizeHttp(service.url),
                timeout,
                http,
                { pinned.forUrl(it) },
                certProbe,
            ) { pins.peek(it) != null }
        }
    }

    private fun tcpSample(raw: String, timeoutMs: Long, explicitPort: Boolean): HttpSample {
        val target = endpoint(raw, explicitPort) ?: return HttpSample(null, 0, null, "invalid address")
        val started = System.nanoTime()
        val decision = gate.decide(target.host)
        if (!decision.allowed) {
            recordBlock(decision, target.host, target.port, "tcp")
            return HttpSample(null, 0, null, decision.reason)
        }
        val address = decision.addresses.firstOrNull() ?: return HttpSample(null, 0, null, "did not resolve")
        val ok = connect(address, target.port, timeoutMs.toInt())
        val latency = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(0)
        return if (ok) HttpSample(200, latency, null, null) else HttpSample(null, latency, null, "No reply")
    }

    private fun reachSample(raw: String, timeoutMs: Long): HttpSample {
        val target = endpoint(raw, explicitPort = false) ?: return HttpSample(null, 0, null, "invalid address")
        if (target.explicit) return tcpSample(raw, timeoutMs, explicitPort = true)
        val decision = gate.decide(target.host)
        if (!decision.allowed) {
            recordBlock(decision, target.host, target.port, "reach")
            return HttpSample(null, 0, null, decision.reason)
        }
        val address = decision.addresses.firstOrNull() ?: return HttpSample(null, 0, null, "did not resolve")
        val started = System.nanoTime()
        val reachable = try {
            address.isReachable(timeoutMs.toInt().coerceAtMost(1_500))
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            false
        }
        if (reachable) {
            return HttpSample(200, ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(0), null, null)
        }
        val ports = listOf(80, 443)
        for (port in ports) {
            if (connect(address, port, timeoutMs.toInt())) {
                return HttpSample(200, ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(0), null, null)
            }
        }
        return HttpSample(null, ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(0), null, "No reply")
    }

    private fun hostAnswers(raw: String, timeoutMs: Int): Boolean {
        val target = endpoint(raw, explicitPort = false) ?: return false
        val decision = gate.decide(target.host)
        if (!decision.allowed) {
            recordBlock(decision, target.host, target.port, "probe")
            return false
        }
        val address = decision.addresses.firstOrNull() ?: return false
        if (target.explicit || "://" in raw.trim()) {
            return connect(address, target.port, timeoutMs)
        }
        val reachable = try {
            address.isReachable(timeoutMs.coerceAtMost(1_500))
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            false
        }
        if (reachable) return true
        return connect(address, 80, timeoutMs) || connect(address, 443, timeoutMs)
    }

    private fun recordBlock(decision: GateDecision, fallbackHost: String, port: Int, source: String) {
        onBlocked(decision.host.ifBlank { fallbackHost }, port, decision.reason, source)
    }

    private fun connect(address: InetAddress, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(address, port), timeoutMs.coerceAtLeast(1))
            }
            true
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            false
        }
    }

    private suspend fun loadState(id: String): AlertState {
        val row = database.alerts().get(id) ?: return AlertState()
        return AlertState(
            status = row.status,
            fails = row.fails,
            firstFailAt = row.firstFailAt,
            downSince = row.downSince,
            alertOpen = row.alertOpen,
            downTransitions = row.downTransitions.split(',').mapNotNull { it.toLongOrNull() }.toMutableList(),
            flapping = row.flapping,
            muted = row.muted,
        )
    }

    private suspend fun saveState(id: String, state: AlertState) {
        database.alerts().upsert(
            TargetAlertEntity(
                targetId = id,
                status = state.status,
                fails = state.fails,
                firstFailAt = state.firstFailAt,
                downSince = state.downSince,
                alertOpen = state.alertOpen,
                downTransitions = state.downTransitions.joinToString(","),
                flapping = state.flapping,
                muted = state.muted,
            ),
        )
    }

    private suspend fun write(
        service: ServiceEntity,
        status: Status,
        streak: Int,
        latencyMs: Long?,
        error: String?,
    ) {
        val now = System.currentTimeMillis()
        database.results().insert(
            CheckResultEntity(
                targetId = service.id,
                timestamp = now,
                status = status.name,
                latencyMs = latencyMs,
                error = error,
            ),
        )
        val outcome = when {
            error == "Away" || error == "Local network permission is off" -> "AWAY"
            status == Status.UP || status == Status.SLOW -> "OK"
            else -> "FAIL"
        }
        HistoryStore(database).record(
            CheckSampleEntity(
                targetId = service.id,
                ts = now,
                outcome = outcome,
                status = status.name,
                latencyMs = latencyMs,
            ),
        )
        database.services().setStreak(service.id, streak)
    }

    private suspend fun maintainHistoryIfDue() {
        try {
            val now = System.currentTimeMillis()
            if (!historyMaintenanceDue(now, settings.historyMaintainedAt())) return
            if (HistoryStore(database).maintain(now)) settings.setHistoryMaintainedAt(now)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        }
    }
}

private fun quietHours(start: Int?, end: Int?): Map<String, String>? {
    if (start != null && start == end) return null
    val open = formatQuietMinutes(start) ?: return null
    val close = formatQuietMinutes(end) ?: return null
    return mapOf("start" to open, "end" to close)
}

private data class Endpoint(val host: String, val port: Int, val explicit: Boolean)

private fun endpoint(raw: String, explicitPort: Boolean): Endpoint? {
    val trimmed = raw.trim()
    val withScheme = if ("://" in trimmed) trimmed else "http://$trimmed"
    val uri = try {
        URI(withScheme)
    } catch (_: Exception) {
        return null
    }
    val host = uri.host?.trim()?.removePrefix("[")?.removeSuffix("]")?.lowercase() ?: return null
    val explicit = uri.port != -1
    val port = when {
        explicit -> uri.port
        uri.scheme.equals("https", true) -> 443
        else -> 80
    }
    if (explicitPort && !explicit && !trimmed.startsWith("http", true)) {
        val pieces = trimmed.split(":")
        if (pieces.size == 2) {
            val parsed = pieces[1].toIntOrNull() ?: return null
            return Endpoint(pieces[0].lowercase(), parsed, true)
        }
    }
    return Endpoint(host, port, explicit)
}

private fun normalizeHttp(raw: String): String {
    val trimmed = raw.trim()
    return if ("://" in trimmed) trimmed else "http://$trimmed"
}

fun localChecksAllowed(permitted: Boolean, vpn: Boolean): Boolean = permitted || vpn
