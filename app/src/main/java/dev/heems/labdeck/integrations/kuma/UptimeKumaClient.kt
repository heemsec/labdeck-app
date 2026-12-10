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

data class KumaOpinion(val verdict: KumaVerdict, val monitors: String)

class UptimeKuma(private val wire: Wire) {
    fun opinion(base: String, slug: String): CallResult<KumaOpinion> {
        val encoded = encodePath(slug)
        val reply = wire.exchange(WireRequest(joinUrl(base, "/api/status-page/heartbeat/$encoded"), "GET"))
        if (reply is CallResult.Failed) return reply
        val http = (reply as CallResult.Ok).value
        replyFailure(http.code)?.let { return CallResult.Failed(it) }
        val verdict = parseVerdict(http.body) ?: return CallResult.Failed(CallFailure.MALFORMED)
        val page = wire.exchange(WireRequest(joinUrl(base, "/api/status-page/$encoded"), "GET"))
        val names = if (page is CallResult.Ok && replyFailure(page.value.code) == null) parseMonitorNames(page.value.body) else ""
        return CallResult.Ok(KumaOpinion(verdict, names))
    }
}

private val json = Json { ignoreUnknownKeys = true }

internal fun parseVerdict(body: String): KumaVerdict? = runCatching {
    val list = json.parseToJsonElement(body).jsonObject["heartbeatList"]?.jsonObject ?: return KumaVerdict.UNKNOWN
    val states = list.values.mapNotNull { beats ->
        beats.jsonArray.lastOrNull()?.jsonObject?.get("status")?.jsonPrimitive?.intOrNull
    }
    when {
        states.isEmpty() -> KumaVerdict.UNKNOWN
        states.any { it == 0 } -> KumaVerdict.DOWN
        states.any { it == 2 } -> KumaVerdict.PENDING
        states.any { it == 3 } -> KumaVerdict.MAINTENANCE
        else -> KumaVerdict.UP
    }
}.getOrNull()

internal fun parseMonitorNames(body: String): String = runCatching {
    val groups = json.parseToJsonElement(body).jsonObject["publicGroupList"]?.jsonArray ?: return ""
    groups.flatMap { group ->
        group.jsonObject["monitorList"]?.jsonArray.orEmpty().mapNotNull { monitor ->
            monitor.jsonObject["name"]?.jsonPrimitive?.content
        }
    }.joinToString(", ")
}.getOrDefault("")
