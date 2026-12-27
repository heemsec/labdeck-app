package dev.heems.labdeck.integrations.adguard

import dev.heems.labdeck.integrations.CallFailure
import dev.heems.labdeck.integrations.CallResult
import dev.heems.labdeck.integrations.Wire
import dev.heems.labdeck.integrations.WireRequest
import dev.heems.labdeck.integrations.joinUrl
import dev.heems.labdeck.integrations.replyFailure
import dev.heems.labdeck.widget.protectionJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Credentials

data class AdGuardStatus(
    val running: Boolean,
    val protectionEnabled: Boolean,
    val version: String,
    val pauseRemainingMs: Long = 0,
)

data class AdGuardStats(val queries: Long, val percentBlocked: Int, val topBlocked: String)

class AdGuardHome(private val wire: Wire) {
    fun status(base: String, user: String, pass: String): CallResult<AdGuardStatus> {
        val reply = get(base, "/control/status", user, pass)
        if (reply is CallResult.Failed) return reply
        val http = (reply as CallResult.Ok).value
        replyFailure(http.code)?.let { return CallResult.Failed(it) }
        return parseStatus(http.body)?.let { CallResult.Ok(it) } ?: CallResult.Failed(CallFailure.MALFORMED)
    }

    fun stats(base: String, user: String, pass: String): CallResult<AdGuardStats> {
        val reply = get(base, "/control/stats", user, pass)
        if (reply is CallResult.Failed) return reply
        val http = (reply as CallResult.Ok).value
        replyFailure(http.code)?.let { return CallResult.Failed(it) }
        return parseStats(http.body)?.let { CallResult.Ok(it) } ?: CallResult.Failed(CallFailure.MALFORMED)
    }

    fun pause(base: String, user: String, pass: String, minutes: Int): CallResult<Unit> =
        post(base, user, pass, protectionJson(false, minutes.coerceIn(1, 60) * 60_000L))

    fun enable(base: String, user: String, pass: String): CallResult<Unit> =
        post(base, user, pass, protectionJson(true, 0))

    private fun get(base: String, path: String, user: String, pass: String) =
        wire.exchange(WireRequest(joinUrl(base, path), "GET", headers = auth(user, pass)))

    private fun post(base: String, user: String, pass: String, body: String): CallResult<Unit> {
        val reply = wire.exchange(
            WireRequest(joinUrl(base, "/control/protection"), "POST", body, auth(user, pass)),
        )
        if (reply is CallResult.Failed) return reply
        val http = (reply as CallResult.Ok).value
        replyFailure(http.code)?.let { return CallResult.Failed(it) }
        if (http.body.trimStart().startsWith("<")) return CallResult.Failed(CallFailure.MALFORMED)
        return CallResult.Ok(Unit)
    }
}

private fun auth(user: String, pass: String) = mapOf("Authorization" to Credentials.basic(user, pass))

private val json = Json { ignoreUnknownKeys = true }

internal fun parseStatus(body: String): AdGuardStatus? = runCatching {
    val obj = json.parseToJsonElement(body).jsonObject
    AdGuardStatus(
        running = obj["running"]?.jsonPrimitive?.booleanOrNull ?: return null,
        protectionEnabled = obj["protection_enabled"]?.jsonPrimitive?.booleanOrNull ?: return null,
        version = obj["version"]?.jsonPrimitive?.content ?: "",
        pauseRemainingMs = (obj["protection_disabled_duration"]?.jsonPrimitive?.longOrNull ?: 0).coerceAtLeast(0),
    )
}.getOrNull()

internal fun parseStats(body: String): AdGuardStats? = runCatching {
    val obj = json.parseToJsonElement(body).jsonObject
    val queries = obj["num_dns_queries"]?.jsonPrimitive?.longOrNull ?: return null
    val blocked = listOf(
        "num_blocked_filtering",
        "num_replaced_safebrowsing",
        "num_replaced_safesearch",
        "num_replaced_parental",
    ).sumOf { obj[it]?.jsonPrimitive?.longOrNull ?: 0L }
    val percent = if (queries == 0L) 0 else ((blocked * 100) / queries).toInt()
    val topNode = obj["top_blocked_domains"]
    if (topNode != null && topNode !is JsonArray) return null
    val first = (topNode as? JsonArray)?.firstOrNull() as? JsonObject
    val top = first?.entries?.firstOrNull { entry ->
        val value = entry.value as? kotlinx.serialization.json.JsonPrimitive
        value != null && !value.isString && '.' in entry.key
    }?.key.orEmpty()
    AdGuardStats(queries, percent, top)
}.getOrNull()
