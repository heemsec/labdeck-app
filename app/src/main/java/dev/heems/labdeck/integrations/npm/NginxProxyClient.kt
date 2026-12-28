package dev.heems.labdeck.integrations.npm

import dev.heems.labdeck.integrations.CallFailure
import dev.heems.labdeck.integrations.CallResult
import dev.heems.labdeck.integrations.Wire
import dev.heems.labdeck.integrations.WireRequest
import dev.heems.labdeck.integrations.joinUrl
import dev.heems.labdeck.integrations.jsonString
import dev.heems.labdeck.integrations.replyFailure
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class NpmSession(val token: String, val expires: String)

data class NpmSummary(val hostCount: Int, val soonestCert: String)

data class NpmProxyHost(
    val names: List<String>,
    val forwardScheme: String,
    val forwardHost: String,
    val forwardPort: Int,
    val sslForced: Boolean,
    val enabled: Boolean,
)

class NginxProxyManager(private val wire: Wire) {
    fun login(base: String, identity: String, secret: String): CallResult<NpmSession> {
        val reply = wire.exchange(
            WireRequest(
                joinUrl(base, "/api/tokens"),
                "POST",
                """{"identity":${jsonString(identity)},"secret":${jsonString(secret)}}""",
            ),
        )
        if (reply is CallResult.Failed) return reply
        val http = (reply as CallResult.Ok).value
        npmFailure(http.code, http.body)?.let { return CallResult.Failed(it) }
        return readSession(http.body)
    }

    fun proxyHosts(base: String, token: String): CallResult<Int> {
        val reply = wire.exchange(WireRequest(joinUrl(base, "/api/nginx/proxy-hosts"), "GET", headers = mapOf("Authorization" to "Bearer $token")))
        if (reply is CallResult.Failed) return reply
        val http = (reply as CallResult.Ok).value
        npmFailure(http.code, http.body)?.let { return CallResult.Failed(it) }
        return hostCount(http.body)?.let { CallResult.Ok(it) } ?: CallResult.Failed(CallFailure.MALFORMED)
    }

    fun proxyHostDetails(base: String, token: String): CallResult<List<NpmProxyHost>> {
        val reply = wire.exchange(WireRequest(joinUrl(base, "/api/nginx/proxy-hosts"), "GET", headers = mapOf("Authorization" to "Bearer $token")))
        if (reply is CallResult.Failed) return reply
        val http = (reply as CallResult.Ok).value
        npmFailure(http.code, http.body)?.let { return CallResult.Failed(it) }
        return parseProxyHosts(http.body)?.let { CallResult.Ok(it) } ?: CallResult.Failed(CallFailure.MALFORMED)
    }

    fun certificates(base: String, token: String): CallResult<String> {
        val reply = wire.exchange(WireRequest(joinUrl(base, "/api/nginx/certificates"), "GET", headers = mapOf("Authorization" to "Bearer $token")))
        if (reply is CallResult.Failed) return reply
        val http = (reply as CallResult.Ok).value
        npmFailure(http.code, http.body)?.let { return CallResult.Failed(it) }
        return soonestCert(http.body)?.let { CallResult.Ok(it) } ?: CallResult.Failed(CallFailure.MALFORMED)
    }

    fun summary(base: String, token: String): CallResult<NpmSummary> {
        val headers = mapOf("Authorization" to "Bearer $token")
        val hosts = wire.exchange(WireRequest(joinUrl(base, "/api/nginx/proxy-hosts"), "GET", headers = headers))
        if (hosts is CallResult.Failed) return hosts
        val hostHttp = (hosts as CallResult.Ok).value
        npmFailure(hostHttp.code, hostHttp.body)?.let { return CallResult.Failed(it) }
        val certs = wire.exchange(WireRequest(joinUrl(base, "/api/nginx/certificates"), "GET", headers = headers))
        if (certs is CallResult.Failed) return certs
        val certHttp = (certs as CallResult.Ok).value
        npmFailure(certHttp.code, certHttp.body)?.let { return CallResult.Failed(it) }
        val count = hostCount(hostHttp.body) ?: return CallResult.Failed(CallFailure.MALFORMED)
        val soonest = soonestCert(certHttp.body) ?: return CallResult.Failed(CallFailure.MALFORMED)
        return CallResult.Ok(NpmSummary(count, soonest))
    }
}

private val json = Json { ignoreUnknownKeys = true }

internal fun npmFailure(code: Int, body: String): CallFailure? {
    if (code != 400) return replyFailure(code)
    val message = runCatching {
        json.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
    }.getOrNull().orEmpty()
    val auth = listOf("password", "email", "scope", "token", "verification", "challenge", "expired", "auth")
    return if (auth.any { message.contains(it, ignoreCase = true) }) CallFailure.UNAUTHORIZED else CallFailure.HTTP
}

internal fun readSession(body: String): CallResult<NpmSession> {
    val obj = runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject
        ?: return CallResult.Failed(CallFailure.MALFORMED)
    if (jsonBool(obj, "requires_2fa") || jsonBool(obj, "requires2fa")) return CallResult.Failed(CallFailure.TWO_FACTOR)
    val tokenValue = obj["token"] as? JsonPrimitive
    val token = tokenValue?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
        ?: return CallResult.Failed(CallFailure.MALFORMED)
    val expires = (obj["expires"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
    return CallResult.Ok(NpmSession(token, expires))
}

private fun jsonBool(obj: JsonObject, name: String): Boolean {
    val primitive = obj[name] as? JsonPrimitive ?: return false
    return primitive.booleanOrNull == true
}

internal fun hostCount(body: String): Int? = runCatching {
    val rows = json.parseToJsonElement(body).jsonArray
    if (rows.any { it !is JsonObject }) return null
    rows.size
}.getOrNull()

internal fun parseProxyHosts(body: String): List<NpmProxyHost>? = runCatching {
    json.parseToJsonElement(body).jsonArray.map { row ->
        val obj = row as? JsonObject ?: return null
        val names = obj["domain_names"]?.jsonArray.orEmpty().mapNotNull { name ->
            (name as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
        }
        NpmProxyHost(
            names = names,
            forwardScheme = obj["forward_scheme"]?.jsonPrimitive?.content?.ifBlank { "http" } ?: "http",
            forwardHost = obj["forward_host"]?.jsonPrimitive?.content.orEmpty(),
            forwardPort = obj["forward_port"]?.jsonPrimitive?.content?.toIntOrNull() ?: 80,
            sslForced = (obj["ssl_forced"] as? JsonPrimitive)?.booleanOrNull == true ||
                obj["ssl_forced"]?.jsonPrimitive?.content == "1",
            enabled = (obj["enabled"] as? JsonPrimitive)?.booleanOrNull != false &&
                obj["enabled"]?.jsonPrimitive?.content != "0",
        )
    }
}.getOrNull()

internal fun soonestCert(body: String): String? = runCatching {
    val times = json.parseToJsonElement(body).jsonArray.map { row ->
        val expires = row.jsonObject["expires_on"] ?: return@map null
        val text = expires as? JsonPrimitive ?: return@runCatching null
        if (!text.isString) return@runCatching null
        certInstant(text.content)
    }.filterNotNull()
    times.minOrNull()?.toString().orEmpty()
}.getOrNull()

private fun certInstant(raw: String): java.time.Instant? = runCatching {
    val text = raw.trim().replace(" ", "T")
    if (text.endsWith("Z") || text.contains("+") || text.substringAfter("T", "").contains("-")) {
        java.time.OffsetDateTime.parse(text).toInstant()
    } else {
        java.time.LocalDateTime.parse(text).toInstant(java.time.ZoneOffset.UTC)
    }
}.getOrNull()
