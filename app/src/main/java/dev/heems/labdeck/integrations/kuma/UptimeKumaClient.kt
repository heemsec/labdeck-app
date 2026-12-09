package dev.heems.labdeck.integrations.kuma

import dev.heems.labdeck.integrations.CallFailure
import dev.heems.labdeck.integrations.CallResult
import dev.heems.labdeck.integrations.Wire
import dev.heems.labdeck.integrations.WireRequest
import dev.heems.labdeck.integrations.joinUrl
import dev.heems.labdeck.integrations.replyFailure
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class KumaVerdict { UP, DOWN, UNKNOWN }

class UptimeKuma(private val wire: Wire) {
    fun opinion(base: String, slug: String): CallResult<KumaVerdict> {
        val reply = wire.exchange(
            WireRequest(joinUrl(base, "/api/status-page/heartbeat/$slug"), "GET"),
        )
        if (reply is CallResult.Failed) return reply
        val http = (reply as CallResult.Ok).value
        replyFailure(http.code)?.let { return CallResult.Failed(it) }
        return parseVerdict(http.body)?.let { CallResult.Ok(it) } ?: CallResult.Failed(CallFailure.MALFORMED)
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
        else -> KumaVerdict.UP
    }
}.getOrNull()
