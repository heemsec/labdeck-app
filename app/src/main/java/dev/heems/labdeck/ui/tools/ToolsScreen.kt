package dev.heems.labdeck.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request

@Composable
fun ToolsScreen(modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val gate = remember(container) { ToolGate(container.gate) }
    val limiter = remember { ToolLimiter { android.os.SystemClock.elapsedRealtime() } }
    var target by remember { mutableStateOf("") }
    var ports by remember { mutableStateOf("443") }
    var mac by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    fun run(block: suspend () -> String) {
        scope.launch { result = block() }
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.nav_tools), style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(target, { target = it }, label = { Text(stringResource(R.string.tools_target)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(ports, { ports = it }, label = { Text("Ports") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(mac, { mac = it }, label = { Text("Wake MAC") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Button(onClick = { run { portCheck(gate, limiter, container, target, ports) } }) { Text("Port check") }
        Button(onClick = { run { ping(gate, limiter, container, target) } }) { Text("Ping") }
        Button(onClick = { run { dns(gate, limiter, container, target) } }) { Text("DNS lookup") }
        Button(onClick = { run { headers(gate, limiter, container, target) } }) { Text("HTTP headers") }
        Button(onClick = { run { tls(container, target) } }) { Text("TLS inspector") }
        Button(onClick = { run { wake(gate, limiter, container, target, mac) } }) { Text("Wake") }
        Button(onClick = { run { scan(gate, limiter, container, target) } }) { Text("Scan /24") }
        if (result.isNotEmpty()) Text(result, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun blocked(target: ToolTarget, container: dev.heems.labdeck.AppContainer, source: String): String? {
    val no = target as? ToolTarget.Blocked ?: return null
    container.recordBlocked(targetHost(target), 0, no.reasonCode, source)
    return "Blocked: ${no.reasonCode}"
}

private fun targetHost(target: ToolTarget): String = (target as? ToolTarget.Ok)?.host ?: "redacted"

private suspend fun portCheck(gate: ToolGate, limiter: ToolLimiter, container: dev.heems.labdeck.AppContainer, raw: String, ports: String): String {
    if (!limiter.allow("ports", 1_000)) return "Wait a moment before the next check."
    val vetted = gate.vet(raw)
    blocked(vetted, container, "TOOL_PORT")?.let { return it }
    val ok = vetted as ToolTarget.Ok
    val list = parsePorts(ports) ?: return "Enter up to 64 ports."
    val ip = ok.connectIps.firstOrNull() ?: return "No address to connect to."
    return withContext(Dispatchers.IO) {
        list.joinToString("\n") { port -> "$ip:$port ${ToolSockets.tcpState(ip, port, 1_500)}" }
    }
}

private suspend fun ping(gate: ToolGate, limiter: ToolLimiter, container: dev.heems.labdeck.AppContainer, raw: String): String {
    if (!limiter.allow("ping", 1_000)) return "Wait a moment before the next check."
    val vetted = gate.vet(raw)
    blocked(vetted, container, "TOOL_PING")?.let { return it }
    val ip = (vetted as ToolTarget.Ok).connectIps.firstOrNull() ?: return "No address to connect to."
    return withContext(Dispatchers.IO) {
        val started = android.os.SystemClock.elapsedRealtime()
        val icmp = ToolSockets.icmpReachable(ip, 1_000)
        val ms = android.os.SystemClock.elapsedRealtime() - started
        if (icmp == true) return@withContext "$ip answered in $ms ms"
        val state = ToolSockets.tcpState(ip, 443, 1_500)
        if (state == "NO RESPONSE") "$ip no response" else "$ip answered in ${android.os.SystemClock.elapsedRealtime() - started} ms ($state)"
    }
}

private suspend fun dns(gate: ToolGate, limiter: ToolLimiter, container: dev.heems.labdeck.AppContainer, raw: String): String {
    if (!limiter.allow("dns", 500)) return "Wait a moment before the next check."
    val vetted = gate.vet(raw)
    blocked(vetted, container, "TOOL_DNS")?.let { return it }
    val ok = vetted as ToolTarget.Ok
    return ok.connectIps.joinToString("\n").ifBlank { "No answers." }
}

private suspend fun headers(gate: ToolGate, limiter: ToolLimiter, container: dev.heems.labdeck.AppContainer, raw: String): String {
    if (!limiter.allow("http", 1_000)) return "Wait a moment before the next check."
    val url = if ("://" in raw) raw.trim() else "https://${raw.trim()}"
    val vetted = gate.vet(url)
    blocked(vetted, container, "TOOL_HTTP")?.let { return it }
    return withContext(Dispatchers.IO) {
        runCatching {
            val client = container.pinnedClients.forUrl(url)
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
        is ProbeResult.Blocked -> "Blocked: ${probe.reason}"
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
    blocked(vetted, container, "TOOL_WOL")?.let { return it }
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
    blocked(vetted, container, "TOOL_SCAN")?.let { return it }
    val ip = (vetted as ToolTarget.Ok).connectIps.firstOrNull() ?: return "No address to scan from."
    val hosts = scanHosts(ip, 24)
    return withContext(Dispatchers.IO) {
        hosts.mapNotNull { host ->
            val state = ToolSockets.tcpState(host, 443, 400)
            if (state == "NO RESPONSE") null else "$host $state"
        }.joinToString("\n").ifBlank { "No hosts answered." }
    }
}
