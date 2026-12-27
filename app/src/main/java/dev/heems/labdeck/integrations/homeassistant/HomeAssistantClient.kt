package dev.heems.labdeck.integrations.homeassistant

import dev.heems.labdeck.integrations.CallFailure
import dev.heems.labdeck.integrations.CallResult
import dev.heems.labdeck.integrations.Wire
import dev.heems.labdeck.integrations.WireRequest
import dev.heems.labdeck.integrations.encodePath
import dev.heems.labdeck.integrations.joinUrl
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.widget.normalizedMac
import dev.heems.labdeck.widget.parseMac
import dev.heems.labdeck.integrations.jsonString
import dev.heems.labdeck.integrations.replyFailure
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class HaState(val entityId: String, val state: String)

enum class WakeWatch { Waiting, Up, TimedOut }

class HomeAssistant(private val wire: Wire) {
    fun state(base: String, token: String, entityId: String): CallResult<HaState> {
        if (token.any { it.isISOControl() }) return CallResult.Failed(CallFailure.MALFORMED)
        val reply = wire.exchange(
            WireRequest(joinUrl(base, "/api/states/${encodePath(entityId)}"), "GET", headers = bearer(token)),
        )
        if (reply is CallResult.Failed) return reply
        val http = reply as CallResult.Ok
        replyFailure(http.value.code)?.let { return CallResult.Failed(it) }
        return parseState(http.value.body)?.let { CallResult.Ok(it) } ?: CallResult.Failed(CallFailure.MALFORMED)
    }

    fun root(base: String, token: String): CallResult<Boolean> {
        val reply = wire.exchange(WireRequest(joinUrl(base, "/api/"), "GET", headers = bearer(token)))
        if (reply is CallResult.Failed) return reply
        val http = (reply as CallResult.Ok).value
        replyFailure(http.code)?.let { return CallResult.Failed(it) }
        val message = runCatching { json.parseToJsonElement(http.body).jsonObject["message"]?.jsonPrimitive?.content }.getOrNull()
        return if (message == "API running.") CallResult.Ok(true) else CallResult.Failed(CallFailure.MALFORMED)
    }

    fun serviceIndex(base: String, token: String): CallResult<Set<String>> {
        val reply = wire.exchange(WireRequest(joinUrl(base, "/api/services"), "GET", headers = bearer(token)))
        if (reply is CallResult.Failed) return reply
        val http = (reply as CallResult.Ok).value
        replyFailure(http.code)?.let { return CallResult.Failed(it) }
        return parseServiceIndex(http.body)?.let { CallResult.Ok(it) } ?: CallResult.Failed(CallFailure.MALFORMED)
    }

    fun wakePc(base: String, token: String, mac: String, pcIp: String): CallResult<Unit> =
        post(base, token, "wake_on_lan/send_magic_packet", wakePayload(mac, pcIp))

    fun turnOn(base: String, token: String, domain: String, entityId: String): CallResult<Unit> =
        post(base, token, "$domain/turn_on", entityPayload(entityId))

    fun vacuumStart(base: String, token: String, entityId: String): CallResult<Unit> =
        post(base, token, "vacuum/start", entityPayload(entityId))

    fun vacuumReturn(base: String, token: String, entityId: String): CallResult<Unit> =
        post(base, token, "vacuum/return_to_base", entityPayload(entityId))

    fun pressButton(base: String, token: String, entityId: String): CallResult<Unit> =
        post(base, token, "button/press", entityPayload(entityId))

    private fun post(base: String, token: String, action: String, body: String): CallResult<Unit> {
        val reply = wire.exchange(
            WireRequest(joinUrl(base, "/api/services/$action"), "POST", body, bearer(token)),
        )
        if (reply is CallResult.Failed) return reply
        val http = reply as CallResult.Ok
        replyFailure(http.value.code)?.let { return CallResult.Failed(it) }
        val element = runCatching { json.parseToJsonElement(http.value.body) }.getOrNull()
        return if (element is JsonArray) CallResult.Ok(Unit) else CallResult.Failed(CallFailure.MALFORMED)
    }
}

fun wakePayload(mac: String, pcIp: String): String =
    """{"mac":${jsonString(normalizedMac(mac).orEmpty())},"broadcast_address":${jsonString(pcIp)}}"""

/** Rejects a MAC that is not 6 bytes, and a target that is not a unicast LAN address. */
fun wakeTargetIssue(gate: LanGate, mac: String, ip: String): String? {
    if (parseMac(mac) == null) return "Use a 6-byte MAC address."
    if (!unicastAddress(ip)) return "Use the PC's own address."
    if (!gate.decide(ip.trim()).allowed) return "That address is not on the LAN."
    return null
}

fun unicastAddress(ip: String): Boolean {
    val parts = ip.trim().split('.')
    if (parts.size != 4) return false
    val numbers = parts.map { it.toIntOrNull() ?: return false }
    if (numbers.any { it !in 0..255 }) return false
    if (numbers[0] == 0 || numbers[0] == 127 || numbers[0] >= 224) return false
    if (numbers[3] == 0 || numbers[3] == 255) return false
    return true
}

fun tvDomain(raw: String): String? = when (raw.trim()) {
    "", "media_player" -> "media_player"
    "switch" -> "switch"
    else -> null
}

fun entityPayload(entityId: String): String = """{"entity_id":${jsonString(entityId)}}"""

fun wakeWatch(elapsedMs: Long, state: String?, limitMs: Long = 90_000): WakeWatch = when {
    state == "on" -> WakeWatch.Up
    elapsedMs >= limitMs -> WakeWatch.TimedOut
    else -> WakeWatch.Waiting
}

private fun bearer(token: String) = mapOf("Authorization" to "Bearer $token")

private val json = Json { ignoreUnknownKeys = true }

internal fun parseServiceIndex(body: String): Set<String>? = runCatching {
    val names = mutableSetOf<String>()
    for (row in json.parseToJsonElement(body).jsonArray) {
        val obj = row.jsonObject
        val domain = obj["domain"]?.jsonPrimitive?.content ?: return null
        val services = obj["services"]?.jsonObject?.keys ?: return null
        services.forEach { names += "$domain.$it" }
    }
    names
}.getOrNull()

private fun parseState(body: String): HaState? = runCatching {
    val obj = json.parseToJsonElement(body).jsonObject
    val idEl = obj["entity_id"] as? kotlinx.serialization.json.JsonPrimitive ?: return null
    val stateEl = obj["state"] as? kotlinx.serialization.json.JsonPrimitive ?: return null
    if (!idEl.isString || !stateEl.isString) return null
    HaState(idEl.content, stateEl.content)
}.getOrNull()
