package dev.heems.labdeck.integrations.npm

import dev.heems.labdeck.integrations.CallFailure
import dev.heems.labdeck.integrations.CallResult
import dev.heems.labdeck.integrations.Wire
import dev.heems.labdeck.integrations.WireRequest
import dev.heems.labdeck.integrations.joinUrl
import dev.heems.labdeck.integrations.jsonString
import dev.heems.labdeck.integrations.replyFailure
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class NpmSession(val token: String, val expires: String)

data class NpmSummary(val hostCount: Int, val soonestCert: String)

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
        replyFailure(http.code)?.let { return CallResult.Failed(it) }
        if (http.body.contains("\"requires_2fa\":true")) return CallResult.Failed(CallFailure.MALFORMED)
        return parseSession(http.body)?.let { CallResult.Ok(it) } ?: CallResult.Failed(CallFailure.MALFORMED)
    }

    fun summary(base: String, token: String): CallResult<NpmSummary> {
        val headers = mapOf("Authorization" to "Bearer $token")
        val hosts = wire.exchange(WireRequest(joinUrl(base, "/api/nginx/proxy-hosts"), "GET", headers = headers))
        if (hosts is CallResult.Failed) return hosts
        val hostHttp = (hosts as CallResult.Ok).value
        replyFailure(hostHttp.code)?.let { return CallResult.Failed(it) }
        val certs = wire.exchange(WireRequest(joinUrl(base, "/api/nginx/certificates"), "GET", headers = headers))
        if (certs is CallResult.Failed) return certs
        val certHttp = (certs as CallResult.Ok).value
        replyFailure(certHttp.code)?.let { return CallResult.Failed(it) }
        val count = hostCount(hostHttp.body) ?: return CallResult.Failed(CallFailure.MALFORMED)
        val soonest = soonestCert(certHttp.body) ?: return CallResult.Failed(CallFailure.MALFORMED)
        return CallResult.Ok(NpmSummary(count, soonest))
    }
}

private val json = Json { ignoreUnknownKeys = true }

internal fun parseSession(body: String): NpmSession? = runCatching {
    val obj = json.parseToJsonElement(body).jsonObject
    val token = obj["token"]?.jsonPrimitive?.content ?: return null
    NpmSession(token, obj["expires"]?.jsonPrimitive?.content.orEmpty())
}.getOrNull()

internal fun hostCount(body: String): Int? = runCatching {
    json.parseToJsonElement(body).jsonArray.size
}.getOrNull()

internal fun soonestCert(body: String): String? = runCatching {
    json.parseToJsonElement(body).jsonArray
        .mapNotNull { it.jsonObject["expires_on"]?.jsonPrimitive?.content }
        .minOrNull()
        .orEmpty()
}.getOrNull()
