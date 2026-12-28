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
        return if (parseTaskId(http.body) != null) CallResult.Ok(Unit) else CallResult.Failed(CallFailure.MALFORMED)
    }

    fun nodes(base: String, token: String): CallResult<List<PveNode>> =
        readData(base, token, "/api2/json/nodes") { parseNodeList(it) }

    fun nodeStatus(base: String, token: String, node: String): CallResult<PveNode> =
        readData(base, token, "/api2/json/nodes/${encodePath(node)}/status") { parseNodeStatus(node, it) }

    fun guests(base: String, token: String, node: String, kind: String): CallResult<List<PveGuest>> =
        readData(base, token, "/api2/json/nodes/${encodePath(node)}/${encodePath(kind)}") { parseGuestList(node, kind, it) }

    fun guestAddresses(base: String, token: String, guest: PveGuest): CallResult<List<String>> {
        val path = if (guest.kind == "lxc") {
            "/api2/json/nodes/${encodePath(guest.node)}/lxc/${guest.vmid}/interfaces"
        } else {
            "/api2/json/nodes/${encodePath(guest.node)}/qemu/${guest.vmid}/agent/network-get-interfaces"
        }
        val reply = wire.exchange(WireRequest(joinUrl(base, path), "GET", headers = pve(token)))
        if (reply is CallResult.Failed) return reply
        val http = (reply as CallResult.Ok).value
        if (http.code == 500 || http.code == 501) return CallResult.Ok(emptyList())
        replyFailure(http.code)?.let { return CallResult.Failed(it) }
        val addresses = if (guest.kind == "lxc") parseLxcAddresses(http.body) else parseQemuAgentAddresses(http.body)
        return addresses?.let { CallResult.Ok(it) } ?: CallResult.Ok(emptyList())
    }

    fun task(base: String, token: String, node: String, upid: String): CallResult<Pair<Boolean, Boolean?>> =
        readData(base, token, "/api2/json/nodes/${encodePath(node)}/tasks/${encodePath(upid)}/status") { parseTask(it) }

    private fun <T> readData(base: String, token: String, path: String, parse: (String) -> T?): CallResult<T> {
        val reply = wire.exchange(WireRequest(joinUrl(base, path), "GET", headers = pve(token)))
        if (reply is CallResult.Failed) return reply
        val http = (reply as CallResult.Ok).value
        replyFailure(http.code)?.let { return CallResult.Failed(it) }
        return parse(http.body)?.let { CallResult.Ok(it) } ?: CallResult.Failed(CallFailure.MALFORMED)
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
    val dataNode = json.parseToJsonElement(body).jsonObject["data"] ?: return emptyList<PveNode>() to emptyList()
    if (dataNode.toString() == "null") return emptyList<PveNode>() to emptyList()
    val data = dataNode.jsonArray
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

internal fun parseTaskId(body: String): String? = runCatching {
    val data = json.parseToJsonElement(body).jsonObject["data"] as? kotlinx.serialization.json.JsonPrimitive ?: return null
    data.content.takeIf { data.isString && it.startsWith("UPID:") }
}.getOrNull()

internal fun parseNodeList(body: String): List<PveNode>? = runCatching {
    val data = json.parseToJsonElement(body).jsonObject["data"] ?: return null
    parseResources("""{"data":$data}""")?.first
}.getOrNull()

internal fun parseNodeStatus(name: String, body: String): PveNode? = runCatching {
    val data = json.parseToJsonElement(body).jsonObject["data"]?.jsonObject ?: return null
    val memory = data["memory"]?.jsonObject
    PveNode(
        name = name,
        status = "online",
        cpuPercent = ((data["cpu"]?.jsonPrimitive?.doubleOrNull ?: 0.0) * 100).toInt(),
        memPercent = percent(memory?.get("used")?.jsonPrimitive?.longOrNull, memory?.get("total")?.jsonPrimitive?.longOrNull),
        uptimeSeconds = data["uptime"]?.jsonPrimitive?.longOrNull ?: 0,
    )
}.getOrNull()

internal fun parseGuestList(node: String, kind: String, body: String): List<PveGuest>? = runCatching {
    json.parseToJsonElement(body).jsonObject["data"]?.jsonArray?.map { row ->
        val obj = row.jsonObject
        PveGuest(
            kind = kind,
            vmid = obj["vmid"]?.jsonPrimitive?.content?.toIntOrNull() ?: return null,
            node = node,
            name = obj["name"]?.jsonPrimitive?.content ?: "",
            status = obj["status"]?.jsonPrimitive?.content ?: "",
        )
    }
}.getOrNull()

internal fun parseTask(body: String): Pair<Boolean, Boolean?>? = runCatching {
    val data = json.parseToJsonElement(body).jsonObject["data"]?.jsonObject ?: return null
    val status = data["status"]?.jsonPrimitive?.content ?: return null
    val finished = status != "running"
    val ok = if (!finished) null else status == "stopped" && data["exitstatus"]?.jsonPrimitive?.content == "OK"
    finished to ok
}.getOrNull()

internal fun parseLxcAddresses(body: String): List<String>? = runCatching {
    val data = json.parseToJsonElement(body).jsonObject["data"]?.jsonArray ?: return emptyList()
    data.mapNotNull { row ->
        val inet = row.jsonObject["inet"]?.jsonPrimitive?.content ?: return@mapNotNull null
        inet.substringBefore('/').takeIf { usableGuestAddress(it) }
    }.distinct()
}.getOrNull()

internal fun parseQemuAgentAddresses(body: String): List<String>? = runCatching {
    val data = json.parseToJsonElement(body).jsonObject["data"] ?: return emptyList()
    val rows = when (data) {
        is kotlinx.serialization.json.JsonArray -> data
        is kotlinx.serialization.json.JsonObject -> data["result"]?.jsonArray ?: return emptyList()
        else -> return emptyList()
    }
    rows.flatMap { row ->
        row.jsonObject["ip-addresses"]?.jsonArray.orEmpty().mapNotNull { address ->
            val value = address.jsonObject["ip-address"]?.jsonPrimitive?.content ?: return@mapNotNull null
            value.takeIf { usableGuestAddress(it) }
        }
    }.distinct()
}.getOrNull()

internal fun usableGuestAddress(value: String): Boolean {
    val host = value.trim().lowercase()
    if (host.isEmpty() || host == "127.0.0.1" || host == "::1" || host.startsWith("127.")) return false
    if (host.startsWith("169.254.") || host.startsWith("fe80:")) return false
    return true
}

private fun percent(used: Long?, max: Long?): Int {
    if (used == null || max == null || max == 0L) return 0
    return ((used * 100) / max).toInt()
}
