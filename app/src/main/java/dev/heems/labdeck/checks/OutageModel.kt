package dev.heems.labdeck.checks

enum class DiagnosticStepKind {
    SAMPLE,
    AWAY,
    PERMISSION,
    PLACEHOLDER,
    DNS,
    REACH,
    TCP,
    HTTP,
    TLS,
}

enum class DiagnosticOutcome {
    PASS,
    FAIL,
    SKIP,
    INCONCLUSIVE,
}

data class DiagnosticStep(
    val kind: DiagnosticStepKind,
    val outcome: DiagnosticOutcome,
    val title: String,
    val detail: String,
)

data class ProbeFacts(
    val sample: Boolean = false,
    val away: Boolean = false,
    val permissionOff: Boolean = false,
    val placeholder: Boolean = false,
    val unsupported: Boolean = false,
    val dnsOk: Boolean? = null,
    val blockedReason: String? = null,
    val icmp: Boolean? = null,
    val tcp: String? = null,
    val httpCode: Int? = null,
    val httpError: String? = null,
    val httpLatencyMs: Long? = null,
    val slowThresholdMs: Long = 1_000,
    val tlsAttempted: Boolean = false,
    val tlsOk: Boolean? = null,
    val certExpired: Boolean = false,
    val certChanged: Boolean = false,
    val https: Boolean = false,
    val checkType: String = "HTTP",
    val answeredPort: Int? = null,
    val sampleStatus: String? = null,
)

data class DiagnosticReport(
    val serviceId: String,
    val serviceName: String,
    val steps: List<DiagnosticStep>,
    val likelyCause: String,
    val nextSteps: List<String>,
    val ranNetwork: Boolean,
)

data class OutageMember(
    val id: String,
    val name: String,
    val host: String,
    val dependsOnServiceId: String? = null,
    val dependsOnDeviceId: String? = null,
)

data class KnownDevice(
    val id: String,
    val name: String,
    val host: String,
)

data class SharedCause(
    val kind: String,
    val label: String,
    val explanation: String,
)

data class GroupedOutage(
    val members: List<OutageMember>,
    val cause: SharedCause?,
    val title: String,
    val body: String,
)

fun interpretDiagnostics(facts: ProbeFacts): Pair<String, List<String>> {
    if (facts.sample) {
        return sampleCause(facts.sampleStatus) to listOf(
            "This is a sample result. Turn off sample data in Settings to diagnose a real service.",
        )
    }
    if (facts.permissionOff) {
        return "This phone is not allowed to use the local network, so the checks cannot run." to listOf(
            "Allow local network access for HomeLab Deck, then run Diagnose again.",
        )
    }
    if (facts.away) {
        return "This phone looks away from home, so HomeLab Deck did not treat the service as down." to listOf(
            "Connect to the home network or the saved VPN, then run Diagnose again.",
            "If you are home, check the home probe host in Settings.",
        )
    }
    if (facts.placeholder) {
        return "This card still uses an example address, so live checks stay off." to listOf(
            "Edit the service and save a real LAN address.",
        )
    }
    if (facts.unsupported) {
        return "This service uses an integration check that this build does not run." to listOf(
            "Use an HTTP, TCP, or reach check, or wait for a later build.",
        )
    }
    if (facts.blockedReason != null) {
        return "LanGate blocked this address, so the phone never contacted it." to listOf(
            "Confirm the host is on the LAN, an allowed suffix, or a saved VPN range.",
            "Open Settings and review the blocked-request log.",
        )
    }
    if (facts.dnsOk == false) {
        return "This phone could not resolve the service name. That is a likely DNS problem, not proof the server is off." to listOf(
            "Check that the phone is using the home DNS resolver.",
            "Confirm the name still exists on the LAN.",
            "Try the service by IP address if you know it.",
        )
    }
    if (facts.certExpired) {
        return "The certificate looks expired. The service may still be running." to listOf(
            "Renew the certificate on the server.",
            "Open Certificates if you need to review the saved pin.",
        )
    }
    if (facts.certChanged) {
        return "The certificate looks different from the one this app pinned. That can be a renewal or a different server." to listOf(
            "Open the service and compare the old and new fingerprints before approving.",
            "If you did not renew the certificate, treat this as untrusted until you confirm it.",
        )
    }
    if (facts.httpError == "The certificate is not approved yet.") {
        return "The certificate has not been approved in HomeLab Deck yet. The host may still be online." to listOf(
            "Open the service and approve the certificate if you trust it.",
            "Compare the fingerprint with the one on the server.",
        )
    }
    if (facts.tlsAttempted && facts.tlsOk == false && facts.tcp == "OPEN") {
        return "The port answered, but the TLS handshake did not finish. The certificate or TLS setup is a likely cause." to listOf(
            "Inspect the certificate with the TLS tool.",
            "Confirm the service is speaking HTTPS on this port.",
        )
    }
    val httpCode = facts.httpCode
    if (httpCode != null && httpCode >= 500) {
        return "The server answered, but the service returned HTTP $httpCode. The host looks online." to listOf(
            "Check the service logs on the server.",
            "Retry after the service finishes restarting.",
        )
    }
    if (facts.tcp == "OPEN" && facts.httpError != null && facts.checkType == "HTTP") {
        return "The server is online, but the service did not complete an HTTP reply." to listOf(
            "Confirm the URL path and that the process is running.",
            "Check whether a reverse proxy is up while the app behind it is not.",
        )
    }
    if (facts.tcp == "CLOSED") {
        return "The host answered, but nothing accepted a connection on this port. The server looks online and the service looks stopped." to listOf(
            "Start the service or container.",
            "Confirm the saved port matches the service.",
        )
    }
    if (facts.icmp == false && facts.tcp == "OPEN") {
        return "Ping did not get a reply, but the port answered. ICMP is likely blocked. The server looks online." to listOf(
            "Ignore ping for this host if a firewall drops it.",
            "Use the port and HTTP results rather than ping.",
        )
    }
    val latency = facts.httpLatencyMs
    if (facts.httpError == null && latency != null && latency > facts.slowThresholdMs && (httpCode == null || httpCode < 500)) {
        return "The service answered, but more slowly than the saved threshold. Congestion or a busy host is a likely cause." to listOf(
            "Run Diagnose again to see whether the delay stays high.",
            "Check load on the host if several services slowed down together.",
        )
    }
    if (facts.icmp == true && facts.tcp != "OPEN" && facts.tcp != null) {
        return "The host answered ping, but the service port did not. The server looks online and the service looks unavailable." to listOf(
            "Check that the service is listening on the saved port.",
            "Look at the host firewall for that port.",
        )
    }
    if ((facts.icmp == false || facts.icmp == null) && facts.tcp == "NO RESPONSE") {
        return "The host did not answer ping or the service port. Ping may be blocked, so this does not prove the server is offline." to listOf(
            "Check power, cabling, and the switch port if you can.",
            "Try another service on the same host.",
            "If ping is disabled on that host, rely on the port result.",
        )
    }
    if (facts.dnsOk == true && facts.tcp == "OPEN" && (facts.httpError == null || facts.checkType != "HTTP") && !facts.certExpired && !facts.certChanged) {
        return "The checks that apply to this service succeeded. If the card still looks down, run a recheck." to listOf(
            "Recheck the service from the dashboard.",
            "Open History to see whether this was a brief blip.",
        )
    }
    return "The checks did not point to one likely cause." to listOf(
        "Run Diagnose again.",
        "Open Tools and repeat DNS, ping, and the port check by hand.",
    )
}

fun diagnosticSteps(facts: ProbeFacts, host: String, port: Int): List<DiagnosticStep> {
    val steps = mutableListOf<DiagnosticStep>()
    if (facts.sample) {
        steps += DiagnosticStep(
            DiagnosticStepKind.SAMPLE,
            DiagnosticOutcome.SKIP,
            "Sample diagnostics",
            "Sample mode does not touch the network. These steps are labeled examples.",
        )
        steps += sampleSteps(facts.sampleStatus, host, port)
        return steps
    }
    if (facts.permissionOff) {
        steps += DiagnosticStep(DiagnosticStepKind.PERMISSION, DiagnosticOutcome.FAIL, "Local network", "Local network permission is off.")
        return steps
    }
    if (facts.away) {
        steps += DiagnosticStep(DiagnosticStepKind.AWAY, DiagnosticOutcome.FAIL, "Home network", "This phone looks away from home.")
        return steps
    }
    if (facts.placeholder) {
        steps += DiagnosticStep(DiagnosticStepKind.PLACEHOLDER, DiagnosticOutcome.SKIP, "Example address", "Live checks stay off for example.lab.")
        return steps
    }
    if (facts.unsupported) {
        steps += DiagnosticStep(DiagnosticStepKind.HTTP, DiagnosticOutcome.SKIP, "Check type", "Integration checks are not in this build.")
        return steps
    }
    steps += when {
        facts.blockedReason != null -> DiagnosticStep(
            DiagnosticStepKind.DNS,
            DiagnosticOutcome.FAIL,
            "DNS",
            "LanGate blocked $host (${facts.blockedReason}).",
        )
        facts.dnsOk == true -> DiagnosticStep(DiagnosticStepKind.DNS, DiagnosticOutcome.PASS, "DNS", "$host resolved on the allowed network.")
        facts.dnsOk == false -> DiagnosticStep(DiagnosticStepKind.DNS, DiagnosticOutcome.FAIL, "DNS", "This phone could not resolve $host.")
        else -> DiagnosticStep(DiagnosticStepKind.DNS, DiagnosticOutcome.SKIP, "DNS", "DNS was not needed.")
    }
    if (facts.blockedReason != null || facts.dnsOk == false) return steps
    steps += when (facts.icmp) {
        true -> DiagnosticStep(DiagnosticStepKind.REACH, DiagnosticOutcome.PASS, "Reachability", "The host answered ping.")
        false -> DiagnosticStep(
            DiagnosticStepKind.REACH,
            DiagnosticOutcome.INCONCLUSIVE,
            "Reachability",
            "Ping did not get a reply. ICMP may be blocked, so this is not treated as offline.",
        )
        null -> DiagnosticStep(DiagnosticStepKind.REACH, DiagnosticOutcome.SKIP, "Reachability", "Ping was not available for this address.")
    }
    if (facts.checkType != "REACH" || facts.tcp != null) {
        steps += when (facts.tcp) {
            "OPEN" -> DiagnosticStep(DiagnosticStepKind.TCP, DiagnosticOutcome.PASS, "TCP port", "Port ${facts.answeredPort ?: port} accepted a connection.")
            "CLOSED" -> DiagnosticStep(DiagnosticStepKind.TCP, DiagnosticOutcome.FAIL, "TCP port", "Port ${facts.answeredPort ?: port} refused the connection.")
            "NO RESPONSE" -> DiagnosticStep(DiagnosticStepKind.TCP, DiagnosticOutcome.FAIL, "TCP port", "Port ${facts.answeredPort ?: port} did not answer.")
            else -> DiagnosticStep(DiagnosticStepKind.TCP, DiagnosticOutcome.SKIP, "TCP port", "No TCP port was checked.")
        }
    }
    if (facts.checkType == "HTTP") {
        steps += when {
            facts.httpCode != null && facts.httpCode < 500 && facts.httpError == null -> DiagnosticStep(
                DiagnosticStepKind.HTTP,
                if ((facts.httpLatencyMs ?: 0) > facts.slowThresholdMs) DiagnosticOutcome.INCONCLUSIVE else DiagnosticOutcome.PASS,
                "HTTP",
                "HTTP ${facts.httpCode} in ${facts.httpLatencyMs ?: 0} ms.",
            )
            facts.httpCode != null -> DiagnosticStep(
                DiagnosticStepKind.HTTP,
                DiagnosticOutcome.FAIL,
                "HTTP",
                facts.httpError ?: "HTTP ${facts.httpCode}.",
            )
            facts.tcp == "OPEN" -> DiagnosticStep(
                DiagnosticStepKind.HTTP,
                DiagnosticOutcome.FAIL,
                "HTTP",
                facts.httpError ?: "The HTTP request did not finish.",
            )
            else -> DiagnosticStep(DiagnosticStepKind.HTTP, DiagnosticOutcome.SKIP, "HTTP", "HTTP was skipped because the port did not open.")
        }
    }
    if (facts.https) {
        steps += when {
            facts.certExpired -> DiagnosticStep(DiagnosticStepKind.TLS, DiagnosticOutcome.FAIL, "TLS certificate", "The certificate looks expired.")
            facts.certChanged -> DiagnosticStep(DiagnosticStepKind.TLS, DiagnosticOutcome.FAIL, "TLS certificate", "The certificate does not match the saved pin.")
            facts.tlsOk == true -> DiagnosticStep(DiagnosticStepKind.TLS, DiagnosticOutcome.PASS, "TLS certificate", "The handshake finished and the certificate looks usable.")
            facts.tlsAttempted -> DiagnosticStep(DiagnosticStepKind.TLS, DiagnosticOutcome.FAIL, "TLS certificate", "The TLS handshake did not finish.")
            else -> DiagnosticStep(DiagnosticStepKind.TLS, DiagnosticOutcome.SKIP, "TLS certificate", "TLS was skipped.")
        }
    }
    return steps
}

fun sharedCause(
    downs: List<OutageMember>,
    services: List<OutageMember>,
    devices: List<KnownDevice>,
    proxmoxHost: String?,
): SharedCause? {
    if (downs.size < 2) return null
    val hosts = downs.map { it.host.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
    if (hosts.size == 1 && downs.all { it.host.isNotBlank() }) {
        val host = hosts.single()
        val pve = proxmoxHost?.trim()?.lowercase().orEmpty()
        if (pve.isNotEmpty() && host == pve) {
            return SharedCause(
                kind = "PROXMOX",
                label = host,
                explanation = "These services share the saved Proxmox host $host. That host is a likely shared cause.",
            )
        }
        return SharedCause(
            kind = "HOST",
            label = host,
            explanation = "These services share the host $host. That host is a likely shared cause.",
        )
    }
    val deviceIds = downs.mapNotNull { it.dependsOnDeviceId?.takeIf(String::isNotBlank) }.distinct()
    if (deviceIds.size == 1 && downs.all { it.dependsOnDeviceId == deviceIds.single() }) {
        val device = devices.firstOrNull { it.id == deviceIds.single() }
        if (device != null) {
            val pve = proxmoxHost?.trim()?.lowercase().orEmpty()
            val proxmox = pve.isNotEmpty() && device.host.trim().lowercase() == pve
            return SharedCause(
                kind = if (proxmox) "PROXMOX" else "DEVICE",
                label = device.name,
                explanation = if (proxmox) {
                    "These services are marked as depending on ${device.name}, the saved Proxmox host. That server is a likely shared cause."
                } else {
                    "These services are marked as depending on ${device.name}. That device is a likely shared cause."
                },
            )
        }
    }
    val serviceIds = downs.mapNotNull { it.dependsOnServiceId?.takeIf(String::isNotBlank) }.distinct()
    if (serviceIds.size == 1 && downs.all { it.dependsOnServiceId == serviceIds.single() }) {
        val parent = services.firstOrNull { it.id == serviceIds.single() }
        if (parent != null) {
            return SharedCause(
                kind = "SERVICE",
                label = parent.name,
                explanation = "These services are marked as depending on ${parent.name}. That service is a likely shared cause.",
            )
        }
    }
    return null
}

fun groupedOutage(
    downs: List<OutageMember>,
    services: List<OutageMember>,
    devices: List<KnownDevice>,
    proxmoxHost: String?,
    simultaneous: Boolean = false,
    remaining: Boolean = false,
): GroupedOutage? {
    if (downs.size < 2) return null
    val cause = sharedCause(downs, services, devices, proxmoxHost)
    val names = downs.joinToString(", ") { it.name }
    val title = "${downs.size} services are down"
    val lead = when {
        remaining -> "$names are still down."
        simultaneous -> "$names went down together."
        else -> "$names are down."
    }
    val body = if (cause == null) lead else "$lead ${cause.explanation}"
    return GroupedOutage(downs, cause, title, body)
}

fun hostOfServiceUrl(url: String): String {
    val trimmed = url.trim()
    val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
    return dev.heems.labdeck.net.tls.HostKey.from(withScheme)?.host
        ?: trimmed.substringAfter("://").substringBefore('/').substringBefore(':').lowercase()
}

fun proxmoxHostOf(url: String?): String? {
    val raw = url?.trim().orEmpty()
    if (raw.isEmpty()) return null
    return hostOfServiceUrl(raw).takeIf { it.isNotBlank() }
}

private fun sampleCause(status: String?): String = when (status) {
    "DOWN" -> "Sample diagnostics: this placeholder looks down. No network check ran."
    "SLOW" -> "Sample diagnostics: this placeholder looks slow. No network check ran."
    else -> "Sample diagnostics: this placeholder is not down. No network check ran."
}

private fun sampleSteps(status: String?, host: String, port: Int): List<DiagnosticStep> {
    val down = status == "DOWN"
    val slow = status == "SLOW"
    return listOf(
        DiagnosticStep(DiagnosticStepKind.DNS, DiagnosticOutcome.PASS, "DNS", "Sample: $host would be resolved on the allowed network."),
        DiagnosticStep(
            DiagnosticStepKind.REACH,
            DiagnosticOutcome.INCONCLUSIVE,
            "Reachability",
            "Sample: ping is shown as unclear so a blocked ICMP reply is not treated as offline.",
        ),
        DiagnosticStep(
            DiagnosticStepKind.TCP,
            if (down) DiagnosticOutcome.FAIL else DiagnosticOutcome.PASS,
            "TCP port",
            if (down) "Sample: port $port did not answer." else "Sample: port $port accepted a connection.",
        ),
        DiagnosticStep(
            DiagnosticStepKind.HTTP,
            when {
                down -> DiagnosticOutcome.SKIP
                slow -> DiagnosticOutcome.INCONCLUSIVE
                else -> DiagnosticOutcome.PASS
            },
            "HTTP",
            when {
                down -> "Sample: HTTP was skipped because the port did not open."
                slow -> "Sample: HTTP 200 in 1420 ms."
                else -> "Sample: HTTP 200 in 42 ms."
            },
        ),
    )
}
