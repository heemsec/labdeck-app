package dev.heems.labdeck.integrations.proxmox

import dev.heems.labdeck.integrations.CallFailure
import dev.heems.labdeck.integrations.CallResult
import dev.heems.labdeck.integrations.Wire
import dev.heems.labdeck.integrations.WireRequest
import dev.heems.labdeck.integrations.encodePath
import dev.heems.labdeck.integrations.joinUrl
import dev.heems.labdeck.integrations.replyFailure
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class PveGuest(val kind: String, val vmid: Int, val node: String, val name: String, val status: String)

data class PveNode(val name: String, val status: String, val cpuPercent: Int, val memPercent: Int, val uptimeSeconds: Long)

enum class PowerAction { START, SHUTDOWN, REBOOT }

enum class PowerGate { READY, NEEDS_POWER_TOKEN, NEEDS_CONFIRM }

fun proxmoxTokenShape(token: String): Boolean = '@' in token && '!' in token && '=' in token

class Proxmox(private val wire: Wire) {
    fun resources(base: String, token: String): CallResult<Pair<List<PveNode>, List<PveGuest>>> {
        val reply = wire.exchange(WireRequest(joinUrl(base, "/api2/json/cluster/resources"), "GET", headers = pve(token)))
        if (reply is CallResult.Failed) return reply
        val http = (reply as CallResult.Ok).value
        replyFailure(http.code)?.let { return CallResult.Failed(it) }
        return parseResources(http.body)?.let { CallResult.Ok(it) } ?: CallResult.Failed(CallFailure.MALFORMED)
    }

    fun power(
        base: String,
        powerToken: String?,
        powerEnabled: Boolean,
        confirmed: Boolean,
        guest: PveGuest,
        action: PowerAction,
    ): CallResult<Unit> {
        when (powerGate(powerEnabled, powerToken?.isNotBlank() == true, confirmed)) {
            PowerGate.NEEDS_POWER_TOKEN -> return CallResult.Failed(CallFailure.NEEDS_POWER_TOKEN)
            PowerGate.NEEDS_CONFIRM -> return CallResult.Failed(CallFailure.NEEDS_CONFIRM)
            PowerGate.READY -> if (powerToken == null || !proxmoxTokenShape(powerToken)) {
                return CallResult.Failed(CallFailure.NEEDS_POWER_TOKEN)
            }
        }
        val verb = when (action) {
            PowerAction.START -> "start"
            PowerAction.SHUTDOWN -> "shutdown"
            PowerAction.REBOOT -> "reboot"
        }
        val kind = if (guest.kind == "lxc") "lxc" else "qemu"
        val reply = wire.exchange(
            WireRequest(
                joinUrl(base, "/api2/json/nodes/${encodePath(guest.node)}/$kind/${guest.vmid}/status/$verb"),
                "POST",
                "",
                pve(powerToken.orEmpty()),
                contentType = "application/x-www-form-urlencoded",
            ),
        )
        if (reply is CallResult.Failed) return reply
        val http = (reply as CallResult.Ok).value
        replyFailure(http.code)?.let { return CallResult.Failed(it) }
        if (http.body.trimStart().startsWith("<")) return CallResult.Failed(CallFailure.MALFORMED)
        return CallResult.Ok(Unit)
    }
}

fun powerGate(powerEnabled: Boolean, tokenPresent: Boolean, confirmed: Boolean): PowerGate = when {
    !powerEnabled || !tokenPresent -> PowerGate.NEEDS_POWER_TOKEN
    !confirmed -> PowerGate.NEEDS_CONFIRM
    else -> PowerGate.READY
}

private fun pve(token: String) = mapOf("Authorization" to "PVEAPIToken=$token")

private val json = Json { ignoreUnknownKeys = true }

internal fun parseResources(body: String): Pair<List<PveNode>, List<PveGuest>>? = runCatching {
    val data = json.parseToJsonElement(body).jsonObject["data"]?.jsonArray ?: return null
    val nodes = mutableListOf<PveNode>()
    val guests = mutableListOf<PveGuest>()
    data.forEach { element ->
        val row = element.jsonObject
        when (row["type"]?.jsonPrimitive?.content) {
            "node" -> nodes += PveNode(
                name = row["node"]?.jsonPrimitive?.content ?: return null,
                status = row["status"]?.jsonPrimitive?.content ?: "",
                cpuPercent = ((row["cpu"]?.jsonPrimitive?.doubleOrNull ?: 0.0) * 100).toInt(),
                memPercent = percent(row["mem"]?.jsonPrimitive?.longOrNull, row["maxmem"]?.jsonPrimitive?.longOrNull),
                uptimeSeconds = row["uptime"]?.jsonPrimitive?.longOrNull ?: 0,
            )
            "qemu", "lxc" -> guests += PveGuest(
                kind = row["type"]?.jsonPrimitive?.content ?: return null,
                vmid = row["vmid"]?.jsonPrimitive?.content?.toIntOrNull() ?: return null,
                node = row["node"]?.jsonPrimitive?.content ?: return null,
                name = row["name"]?.jsonPrimitive?.content ?: row["vmid"]?.jsonPrimitive?.content.orEmpty(),
                status = row["status"]?.jsonPrimitive?.content ?: "",
            )
        }
    }
    nodes to guests
}.getOrNull()

private fun percent(used: Long?, max: Long?): Int {
    if (used == null || max == null || max == 0L) return 0
    return ((used * 100) / max).toInt()
}
