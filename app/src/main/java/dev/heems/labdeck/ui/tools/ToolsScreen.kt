package dev.heems.labdeck.ui.tools

import android.net.DnsResolver
import android.os.CancellationSignal
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.heems.labdeck.R
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.ProbeResult
import dev.heems.labdeck.tools.DnsCodec
import dev.heems.labdeck.tools.ToolGate
import dev.heems.labdeck.tools.ToolLimiter
import dev.heems.labdeck.tools.ToolSockets
import dev.heems.labdeck.tools.ToolTarget
import dev.heems.labdeck.tools.parsePorts
import dev.heems.labdeck.tools.scanHosts
import dev.heems.labdeck.ui.LocalAppContainer
import dev.heems.labdeck.widget.magicPacket
import dev.heems.labdeck.widget.parseMac
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.util.concurrent.Executors
import kotlin.coroutines.resume

private val dnsTypes = listOf("A" to 1, "AAAA" to 28, "CNAME" to 5, "PTR" to 12, "SRV" to 33, "TXT" to 16)

@Composable
fun ToolsScreen(
    modifier: Modifier = Modifier,
    onOpenCheckup: () -> Unit = {},
    onDiscover: () -> Unit = {},
    onOpenDisplay: () -> Unit = {},
) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val gate = remember(container) { ToolGate(container.gate) }
    val limiter = remember { ToolLimiter { android.os.SystemClock.elapsedRealtime() } }
    var target by remember { mutableStateOf("") }
    var ports by remember { mutableStateOf("443") }
    var mac by remember { mutableStateOf("") }
    var dnsType by remember { mutableStateOf("A") }
    var echoes by remember { mutableStateOf("4") }
    var result by remember { mutableStateOf("") }
    var recent by remember { mutableStateOf(loadRecent(context)) }
    var confirmWake by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun rememberTarget(value: String) {
        recent = (listOf(value.trim()) + recent.filter { it != value.trim() }).filter { it.isNotEmpty() }.take(10)
        saveRecent(context, recent)
    }
    fun run(block: suspend () -> String) {
        if (!container.localNetworkGranted()) {
            result = "Local network permission is off."
            return
        }
        rememberTarget(target)
        scope.launch { result = block() }
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.nav_tools), style = MaterialTheme.typography.headlineSmall)
        Button(
            onClick = onDiscover,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text("Find services") }
        Text(
            "Looks for common services on this network. Nothing is added until you confirm.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onOpenCheckup,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text("Security checkup") }
        Text(
            "Reviews saved services for HTTP, certificates, and recommended headers. Nothing is changed.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onOpenDisplay,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.display_mode)) }
        Text(
            stringResource(R.string.settings_display_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(target, { target = it }, label = { Text(stringResource(R.string.tools_target)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(ports, { ports = it }, label = { Text("Ports") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(mac, { mac = it }, label = { Text("Wake MAC") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(echoes, { echoes = it }, label = { Text("Ping echoes (1-10)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        dnsTypes.forEach { (name, _) ->
            TextButton(onClick = { dnsType = name }) { Text(if (dnsType == name) "[$name]" else name) }
        }
        if (recent.isNotEmpty()) {
            Text("Recent targets", style = MaterialTheme.typography.titleSmall)
            recent.forEach { item ->
                TextButton(onClick = { target = item }) { Text(item) }
            }
            TextButton(onClick = {
                recent = emptyList()
                saveRecent(context, recent)
            }) { Text("Clear recent targets") }
        }
        Button(onClick = { run { portCheck(gate, limiter, container, target, ports) } }) { Text("Port check") }
        Button(onClick = { run { ping(gate, limiter, container, target, echoes.toIntOrNull() ?: 4) } }) { Text("Ping") }
        Button(onClick = { run { dns(gate, limiter, container, context, target, dnsType) } }) { Text("DNS lookup") }
        Button(onClick = { run { headers(gate, limiter, container, target) } }) { Text("HTTP headers") }
        Button(onClick = { run { tls(container, target) } }) { Text("TLS inspector") }
        Button(onClick = { confirmWake = true }) { Text("Wake") }
        Button(onClick = { run { scan(gate, limiter, container, target) } }) { Text("Scan /24") }
        if (result.isNotEmpty()) Text(result, style = MaterialTheme.typography.bodyMedium)
    }
    if (confirmWake) {
        AlertDialog(
            onDismissRequest = { confirmWake = false },
            confirmButton = {
                TextButton(onClick = {
                    confirmWake = false
                    val go = { run { wake(gate, limiter, container, target, mac) } }
                    if (container.settings.readNow().reauthActions) {
                        val host = context as? androidx.fragment.app.FragmentActivity
                        if (host != null) {
                            androidx.biometric.BiometricPrompt(
                                host,
                                androidx.core.content.ContextCompat.getMainExecutor(host),
                                object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                                    override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) {
                                        go()
                                    }
                                },
                            ).authenticate(
                                androidx.biometric.BiometricPrompt.PromptInfo.Builder()
                                    .setTitle("Confirm")
                                    .setAllowedAuthenticators(
                                        androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                                            androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                                    )
                                    .build(),
                            )
                        }
                    } else {
                        go()
                    }
                }) { Text("Wake") }
            },
            dismissButton = { TextButton(onClick = { confirmWake = false }) { Text("Cancel") } },
            text = { Text("Send a wake packet to this device?") },
        )
    }
}

private fun recentKey() = "tool_recent_targets"

private fun loadRecent(context: android.content.Context): List<String> =
    context.getSharedPreferences("tools", android.content.Context.MODE_PRIVATE)
        .getString(recentKey(), "")
        .orEmpty()
        .split('\n')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .take(10)

private fun saveRecent(context: android.content.Context, items: List<String>) {
    context.getSharedPreferences("tools", android.content.Context.MODE_PRIVATE)
        .edit()
        .putString(recentKey(), items.take(10).joinToString("\n"))
        .apply()
}

private fun blocked(target: ToolTarget, container: dev.heems.labdeck.AppContainer, source: String, raw: String): String? {
    val no = target as? ToolTarget.Blocked ?: return null
    container.recordBlocked(raw, 0, no.reasonCode, source)
    return "Blocked: ${no.reasonCode}"
}

private suspend fun portCheck(gate: ToolGate, limiter: ToolLimiter, container: dev.heems.labdeck.AppContainer, raw: String, ports: String): String {
    if (!limiter.allow("ports", 1_000)) return "Wait a moment before the next check."
    val vetted = gate.vet(raw)
    blocked(vetted, container, "TOOL_PORT", raw)?.let { return it }
    val ok = vetted as ToolTarget.Ok
    val list = parsePorts(ports) ?: return "Enter up to 64 ports."
    val ip = ok.connectIps.firstOrNull() ?: return "No address to connect to."
    return withContext(Dispatchers.IO) {
        list.joinToString("\n") { port -> "$ip:$port ${ToolSockets.tcpState(ip, port, 1_500)}" }
    }
}

private suspend fun ping(gate: ToolGate, limiter: ToolLimiter, container: dev.heems.labdeck.AppContainer, raw: String, echoes: Int): String {
    if (!limiter.allow("ping", 1_000)) return "Wait a moment before the next check."
    val vetted = gate.vet(raw)
    blocked(vetted, container, "TOOL_PING", raw)?.let { return it }
    val ip = (vetted as ToolTarget.Ok).connectIps.firstOrNull() ?: return "No address to connect to."
    val count = echoes.coerceIn(1, 10)
    return withContext(Dispatchers.IO) {
        (1..count).joinToString("\n") { seq ->
            val started = android.os.SystemClock.elapsedRealtime()
            val icmp = ToolSockets.icmpReachable(ip, 1_000)
            val ms = android.os.SystemClock.elapsedRealtime() - started
            when {
                icmp == true -> "$ip seq=$seq answered in $ms ms"
                else -> {
                    val state = ToolSockets.tcpState(ip, 443, 1_500)
                    if (state == "NO RESPONSE") "$ip seq=$seq no response" else "$ip seq=$seq answered in ${android.os.SystemClock.elapsedRealtime() - started} ms ($state)"
                }
            }
        }
    }
}

private suspend fun dns(
    gate: ToolGate,
    limiter: ToolLimiter,
    container: dev.heems.labdeck.AppContainer,
    context: android.content.Context,
    raw: String,
    typeName: String,
): String {
    if (!limiter.allow("dns", 500)) return "Wait a moment before the next check."
    val vetted = gate.vet(raw)
    blocked(vetted, container, "TOOL_DNS", raw)?.let { return it }
    val ok = vetted as ToolTarget.Ok
    val type = dnsTypes.first { it.first == typeName }.second
    val queryName = if (type == 12) ptrName(ok.host) ?: ok.host else ok.host
    val answers = queryDns(context, queryName, type)
    val gated = if (type == 1 || type == 28) {
        answers.joinToString("\n") { answer ->
            val verdict = if (container.gate.decide(answer).allowed) "allowed" else "would be blocked"
            "$answer $verdict"
        }
    } else {
        answers.joinToString("\n")
    }
    return gated.ifBlank { ok.connectIps.joinToString("\n").ifBlank { "No answers." } }
}

private fun ptrName(host: String): String? {
    val parts = host.split('.')
    if (parts.size != 4 || parts.any { it.toIntOrNull() !in 0..255 }) return null
    return parts.reversed().joinToString(".") + ".in-addr.arpa"
}

private suspend fun queryDns(context: android.content.Context, name: String, type: Int): List<String> =
    suspendCancellableCoroutine { cont ->
        val network = context.getSystemService(android.net.ConnectivityManager::class.java)?.activeNetwork
        if (network == null) {
            cont.resume(emptyList())
            return@suspendCancellableCoroutine
        }
        val signal = CancellationSignal()
        cont.invokeOnCancellation { signal.cancel() }
        DnsResolver.getInstance().rawQuery(
            network,
            name,
            DnsResolver.CLASS_IN,
            type,
            DnsResolver.FLAG_EMPTY,
            Executors.newSingleThreadExecutor(),
            signal,
            object : DnsResolver.Callback<ByteArray> {
                override fun onAnswer(answer: ByteArray, rcode: Int) {
                    if (cont.isActive) cont.resume(DnsCodec.answers(answer))
                }

                override fun onError(error: DnsResolver.DnsException) {
                    if (cont.isActive) cont.resume(emptyList())
                }
            },
        )
    }

private suspend fun headers(gate: ToolGate, limiter: ToolLimiter, container: dev.heems.labdeck.AppContainer, raw: String): String {
    if (!limiter.allow("http", 1_000)) return "Wait a moment before the next check."
    val url = if ("://" in raw) raw.trim() else "https://${raw.trim()}"
    val vetted = gate.vet(url)
    blocked(vetted, container, "TOOL_HTTP", url)?.let { return it }
    return withContext(Dispatchers.IO) {
        runCatching {
            val ok = vetted as ToolTarget.Ok
            val client = container.pinnedClients.forUrl(url).newBuilder()
                .dns { host ->
                    if (host.equals(ok.host, ignoreCase = true)) ok.connectIps.map { java.net.InetAddress.getByName(it) }
                    else throw java.net.UnknownHostException("Blocked $host")
                }
                .build()
            client.newCall(Request.Builder().url(url).header("Range", "bytes=0-0").get().build()).execute().use { response ->
                buildString {
                    append(response.code).append('\n')
                    response.headers.forEach { (name, value) ->
                        val shown = if (name.equals("Set-Cookie", true) || name.equals("Authorization", true)) "••••" else value
                        append(name).append(": ").append(shown).append('\n')
                    }
                }
            }
        }.getOrElse { "The request failed." }
    }
}

private suspend fun tls(container: dev.heems.labdeck.AppContainer, raw: String): String {
    val host = raw.trim().removePrefix("https://").substringBefore('/')
    val key = HostKey.from("https://$host") ?: return "Enter a host."
    return when (val probe = container.probe.handshake(key)) {
        is ProbeResult.Blocked -> {
            container.recordBlocked(host, key.port, probe.reason, "TOOL_TLS")
            "Blocked: ${probe.reason}"
        }
        is ProbeResult.Failed -> probe.message
        is ProbeResult.Ok -> probe.chain.joinToString("\n") { cert ->
            "${cert.subjectX500Principal.name} until ${cert.notAfter}"
        }
    }
}

private suspend fun wake(gate: ToolGate, limiter: ToolLimiter, container: dev.heems.labdeck.AppContainer, raw: String, macText: String): String {
    if (!limiter.allow("wol", 5_000)) return "Wait a moment before the next wake."
    val mac = parseMac(macText) ?: return "Use a 6-byte MAC address."
    val vetted = gate.vet(raw)
    blocked(vetted, container, "TOOL_WOL", raw)?.let { return it }
    val ip = (vetted as ToolTarget.Ok).connectIps.firstOrNull() ?: return "No address to connect to."
    val packet = magicPacket(mac)
    return withContext(Dispatchers.IO) {
        repeat(3) { ToolSockets.udpSend(ip, 9, packet, broadcast = ip.endsWith(".255")) }
        "Sent 3 wake packets to $ip."
    }
}

private suspend fun scan(gate: ToolGate, limiter: ToolLimiter, container: dev.heems.labdeck.AppContainer, raw: String): String {
    if (!limiter.allow("scan", 60_000)) return "Scan available after the cooldown."
    if (raw.isBlank()) return "Enter this phone's LAN address."
    val vetted = gate.vet(raw)
    blocked(vetted, container, "TOOL_SCAN", raw)?.let { return it }
    val ip = (vetted as ToolTarget.Ok).connectIps.firstOrNull() ?: return "No address to scan from."
    val hosts = scanHosts(ip, 24)
    val deadline = android.os.SystemClock.elapsedRealtime() + 90_000
    val gateLimit = Semaphore(32)
    return withContext(Dispatchers.IO) {
        coroutineScope {
            hosts.map { host ->
                async {
                    if (android.os.SystemClock.elapsedRealtime() > deadline) return@async null
                    gateLimit.withPermit {
                        if (android.os.SystemClock.elapsedRealtime() > deadline) return@withPermit null
                        val state = ToolSockets.tcpState(host, 443, 400)
                        if (state == "NO RESPONSE") null else "$host $state"
                    }
                }
            }.awaitAll().filterNotNull().joinToString("\n").ifBlank {
                if (android.os.SystemClock.elapsedRealtime() > deadline) "Stopped after 90 seconds." else "No hosts answered."
            }
        }
    }
}
