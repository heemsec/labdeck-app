package dev.heems.labdeck.checks

import dev.heems.labdeck.data.CheckResultEntity
import dev.heems.labdeck.data.LabDeckDatabase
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
import kotlinx.coroutines.Dispatchers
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
    return HttpChecks.execute(http, url, timeout)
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
) {
    private val mutex = Mutex()
    private val _phase = MutableStateFlow(CheckPhase())
    val phase: StateFlow<CheckPhase> = _phase

    suspend fun checkAll() {
        if (!mutex.tryLock()) return
        try {
            _phase.value = _phase.value.copy(checking = true)
            withContext(Dispatchers.IO) { runChecks() }
        } finally {
            _phase.value = _phase.value.copy(checking = false, checkedAt = System.currentTimeMillis())
            mutex.unlock()
        }
    }

    suspend fun recheck(id: String) {
        withContext(Dispatchers.IO) {
            val service = database.services().get(id) ?: return@withContext
            val snapshot = snapshot()
            val atHome = (snapshot.permitted && snapshot.home) || snapshot.vpn
            checkOne(service, atHome, permissionOff = !snapshot.permitted && !snapshot.vpn)
        }
    }

    private suspend fun runChecks() {
        val services = database.services().list()
        val current = settings.readNow()
        val allowed = permitted()
        val vpn = vpnActive()
        val home = allowed && current.probeHost.isNotBlank() && hostAnswers(current.probeHost, 1_500)
        _phase.value = _phase.value.copy(home = home, vpn = vpn, permitted = allowed)
        val atHome = (allowed && home) || vpn
        services.forEach { service -> checkOne(service, atHome, permissionOff = !allowed && !vpn) }
    }

    private suspend fun snapshot(): CheckPhase = _phase.value

    private suspend fun checkOne(service: ServiceEntity, atHome: Boolean, permissionOff: Boolean) {
        if (!atHome) {
            val reason = if (permissionOff) "Local network permission is off" else "Away"
            write(service, Status.UNKNOWN, 0, null, null, reason)
            return
        }
        if (isPlaceholderUrl(service.url)) {
            write(service, Status.UNKNOWN, service.failureStreak, null, null, "Example address")
            return
        }
        if (service.checkType == dev.heems.labdeck.data.CheckType.HA_ENTITY.name) {
            write(service, Status.UNKNOWN, service.failureStreak, null, null, "Integration checks are not in this build")
            return
        }
        val sample = probe(service)
        val previous = database.results().latest(service.id)?.status?.let { runCatching { Status.valueOf(it) }.getOrNull() }
        val decision = StatusRules.decide(
            previous = previous,
            streak = service.failureStreak,
            success = sample.success,
            latencyMs = sample.latencyMs,
            slowThresholdMs = service.slowThresholdMs,
            atHome = true,
        )
        write(service, decision.status, decision.streak, sample.latencyMs, sample.certNotAfter, decision.error ?: sample.error)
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
        } catch (_: Exception) {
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
        } catch (_: Exception) {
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
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun write(
        service: ServiceEntity,
        status: Status,
        streak: Int,
        latencyMs: Long?,
        certNotAfter: Long?,
        error: String?,
    ) {
        database.results().insert(
            CheckResultEntity(
                targetId = service.id,
                timestamp = System.currentTimeMillis(),
                status = status.name,
                latencyMs = latencyMs,
                certNotAfter = certNotAfter,
                error = error,
            ),
        )
        database.services().setStreak(service.id, streak)
    }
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
