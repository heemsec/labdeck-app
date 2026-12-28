package dev.heems.labdeck.checks

const val RECOVERED_TIMEOUT_MS = 6L * 60 * 60 * 1000
const val STATUS_GROUP = "labdeck.status"

data class PlannedAlert(
    val tag: String,
    val channelId: String,
    val title: String,
    val body: String,
    val silent: Boolean,
    val timeoutAfterMs: Long? = null,
    val ongoing: Boolean = false,
    val summary: Boolean = false,
    val group: String? = null,
    val diagnoseId: String? = null,
    val openDashboard: Boolean = false,
    val kind: String? = null,
)

fun planStatusAlert(targetId: String, name: String, note: AlertNote): PlannedAlert {
    val channel = if (note.kind == "RECOVERED") "status_recovered" else "status_down"
    val title = when (note.kind) {
        "RECOVERED" -> "$name is back"
        "FLAPPING" -> "$name is flapping"
        else -> "$name is down"
    }
    return PlannedAlert(
        tag = "target:$targetId",
        channelId = channel,
        title = title,
        body = title,
        silent = note.silent,
        timeoutAfterMs = if (note.kind == "RECOVERED") RECOVERED_TIMEOUT_MS else null,
        ongoing = note.kind == "FLAPPING",
        diagnoseId = if (note.kind == "RECOVERED") null else targetId,
        kind = note.kind,
    )
}

fun planGroupedDownAlert(outage: GroupedOutage, silent: Boolean, tag: String = "outage:group"): PlannedAlert {
    return PlannedAlert(
        tag = tag,
        channelId = "status_down",
        title = outage.title,
        body = outage.body,
        silent = silent,
        openDashboard = true,
        kind = "DOWN",
    )
}

fun planCertAlert(host: String, level: String, silent: Boolean): PlannedAlert {
    return PlannedAlert(
        tag = "cert:$host",
        channelId = "cert_expiry",
        title = "Certificate $level",
        body = "$host is $level",
        silent = silent,
    )
}

fun finishCycle(alerts: List<PlannedAlert>, statusKinds: List<String>): List<PlannedAlert> {
    if (alerts.size < 2) return alerts
    val (summary, _) = cycleSummary(statusKinds)
    val text = summary ?: "${alerts.size} alerts"
    val grouped = alerts.map { it.copy(group = STATUS_GROUP) }
    return grouped + PlannedAlert(
        tag = "summary",
        channelId = "status_down",
        title = text,
        body = text,
        silent = alerts.all { it.silent },
        summary = true,
        group = STATUS_GROUP,
    )
}
