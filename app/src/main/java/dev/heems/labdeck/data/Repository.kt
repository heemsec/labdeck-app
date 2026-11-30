package dev.heems.labdeck.data

import dev.heems.labdeck.net.GateDecision
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.LanReasonCode
import java.util.UUID

class LabDeckRepository(
    private val database: LabDeckDatabase,
    private val gate: LanGate,
    private val exampleUrls: Set<String>,
) {
    val services = database.services().observe()
    val latestResults = database.results().observeLatest()
    val blocked = database.blocked().observe()

    suspend fun save(service: ServiceEntity): GateDecision {
        val normalized = service.url.trim()
        if (exampleUrls.contains(normalized.lowercase())) {
            return GateDecision(false, normalized, LanReasonCode.BLOCKED_MALFORMED)
        }
        val decision = gate.decide(normalized)
        if (!decision.allowed) {
            database.blocked().insert(
                BlockedRequestEntity(
                    timestamp = System.currentTimeMillis(),
                    host = decision.host,
                    reasonCode = decision.reasonCode.name,
                    reason = decision.reason,
                ),
            )
            return decision
        }
        val sort = if (service.sortOrder == 0) database.services().maxSort() + 1 else service.sortOrder
        database.services().upsert(service.copy(url = normalized, sortOrder = sort))
        return decision
    }

    suspend fun delete(id: String) {
        database.services().delete(id)
    }

    fun newService(): ServiceEntity = ServiceEntity(
        id = UUID.randomUUID().toString(),
        name = "",
        groupName = "Server",
        url = "",
        iconKey = "",
        checkType = CheckType.HTTP.name,
    )
}
