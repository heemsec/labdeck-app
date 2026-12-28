package dev.heems.labdeck.integrations.kuma

import dev.heems.labdeck.integrations.CallFailure
import dev.heems.labdeck.integrations.CallResult
import dev.heems.labdeck.integrations.Wire
import dev.heems.labdeck.integrations.WireRequest
import dev.heems.labdeck.integrations.encodePath
import dev.heems.labdeck.integrations.joinUrl
import dev.heems.labdeck.integrations.replyFailure
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class KumaVerdict { UP, DOWN, PENDING, MAINTENANCE, UNKNOWN }

data class KumaCounts(val up: Int = 0, val down: Int = 0, val pending: Int = 0, val maintenance: Int = 0)

data class KumaOpinion(val verdict: KumaVerdict, val counts: KumaCounts, val monitors: String)

/**
 * The one place that maps Uptime Kuma heartbeat codes to a page verdict.
 * Down wins. Otherwise a pending monitor makes the page Pending, then maintenance
 * makes it Maintenance, then up. Pending and maintenance are not down and do not alert.
 */
object KumaStatusMap {
    const val CODE_DOWN = 0
    const val CODE_UP = 1
    const val CODE_PENDING = 2
    const val CODE_MAINTENANCE = 3

    fun ofCode(code: Int): KumaVerdict = when (code) {
        CODE_DOWN -> KumaVerdict.DOWN
        CODE_UP -> KumaVerdict.UP
        CODE_PENDING -> KumaVerdict.PENDING
        CODE_MAINTENANCE -> KumaVerdict.MAINTENANCE
        else -> KumaVerdict.UNKNOWN
    }

    fun page(counts: KumaCounts): KumaVerdict = when {
        counts.down > 0 -> KumaVerdict.DOWN
        counts.pending > 0 -> KumaVerdict.PENDING
        counts.maintenance > 0 -> KumaVerdict.MAINTENANCE
        counts.up > 0 -> KumaVerdict.UP
        else -> KumaVerdict.UNKNOWN
    }

    fun countsTowardDown(verdict: KumaVerdict): Boolean = verdict == KumaVerdict.DOWN

    fun raisesAlert(verdict: KumaVerdict): Boolean = verdict == KumaVerdict.DOWN

    fun badgeWord(verdict: KumaVerdict): String = when (verdict) {
        KumaVerdict.PENDING -> "checking"
        KumaVerdict.MAINTENANCE -> "planned"
        KumaVerdict.UP -> "Up"
        KumaVerdict.DOWN -> "Down"
        KumaVerdict.UNKNOWN -> "Unknown"
    }
}

class UptimeKuma(private val wire: Wire) {
    fun opinion(base: String, slug: String): CallResult<KumaOpinion> {
        val encoded = encodePath(slug)
        val reply = wire.exchange(WireRequest(joinUrl(base, "/api/status-page/heartbeat/$encoded"), "GET"))
        if (reply is CallResult.Failed) return reply
        val http = (reply as CallResult.Ok).value
        kumaFailure(http.code)?.let { return CallResult.Failed(it) }
        val reading = parseHeartbeat(http.body) ?: return CallResult.Failed(CallFailure.MALFORMED)
        val page = wire.exchange(WireRequest(joinUrl(base, "/api/status-page/$encoded"), "GET"))
        val names = if (page is CallResult.Ok && kumaFailure(page.value.code) == null) parseMonitorNames(page.value.body) else ""
        return CallResult.Ok(KumaOpinion(reading.verdict, reading.counts, names))
    }

    fun monitors(base: String, slug: String): CallResult<List<KumaMonitor>> {
        val encoded = encodePath(slug)
        val page = wire.exchange(WireRequest(joinUrl(base, "/api/status-page/$encoded"), "GET"))
        if (page is CallResult.Failed) return page
        val http = (page as CallResult.Ok).value
        kumaFailure(http.code)?.let { return CallResult.Failed(it) }
        return parseStatusMonitors(http.body)?.let { CallResult.Ok(it) } ?: CallResult.Failed(CallFailure.MALFORMED)
    }
}

data class KumaMonitor(val name: String, val url: String?)

private val json = Json { ignoreUnknownKeys = true }

private fun kumaFailure(code: Int): CallFailure? = if (code == 403) CallFailure.HTTP else replyFailure(code)

data class KumaReading(val verdict: KumaVerdict, val counts: KumaCounts)

internal fun parseHeartbeat(body: String): KumaReading? = runCatching {
    val root = json.parseToJsonElement(body).jsonObject
    val rawList = root["heartbeatList"] ?: return KumaReading(KumaVerdict.UNKNOWN, KumaCounts())
    val list = rawList as? kotlinx.serialization.json.JsonObject ?: return null
    var up = 0
    var down = 0
    var pending = 0
    var maintenance = 0
    list.values.forEach { beats ->
        val rows = beats as? kotlinx.serialization.json.JsonArray ?: return null
        val status = rows.lastOrNull()?.jsonObject?.get("status") ?: return@forEach
        val code = (status as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull ?: return null
        when (KumaStatusMap.ofCode(code)) {
            KumaVerdict.UP -> up += 1
            KumaVerdict.DOWN -> down += 1
            KumaVerdict.PENDING -> pending += 1
            KumaVerdict.MAINTENANCE -> maintenance += 1
            KumaVerdict.UNKNOWN -> Unit
        }
    }
    val counts = KumaCounts(up, down, pending, maintenance)
    KumaReading(KumaStatusMap.page(counts), counts)
}.getOrNull()

internal fun parseMonitorNames(body: String): String = runCatching {
    val groups = json.parseToJsonElement(body).jsonObject["publicGroupList"]?.jsonArray ?: return ""
    groups.flatMap { group ->
        group.jsonObject["monitorList"]?.jsonArray.orEmpty().mapNotNull { monitor ->
            monitor.jsonObject["name"]?.jsonPrimitive?.content
        }
    }.joinToString(", ")
}.getOrDefault("")

internal fun parseStatusMonitors(body: String): List<KumaMonitor>? = runCatching {
    val groups = json.parseToJsonElement(body).jsonObject["publicGroupList"]?.jsonArray ?: return emptyList()
    groups.flatMap { group ->
        group.jsonObject["monitorList"]?.jsonArray.orEmpty().mapNotNull { monitor ->
            val obj = monitor.jsonObject
            val name = obj["name"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            val url = obj["url"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() }
            KumaMonitor(name, url)
        }
    }
}.getOrNull()
