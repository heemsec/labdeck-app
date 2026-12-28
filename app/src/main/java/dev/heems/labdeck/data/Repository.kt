package dev.heems.labdeck.data

import dev.heems.labdeck.net.GateDecision
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.LanReasonCode
import java.util.UUID

class LabDeckRepository(
    private val database: LabDeckDatabase,
    private val gate: LanGate,
) {
    val services = database.services().observe()
    val latestResults = database.results().observeLatest()
    val blocked = database.blocked().observe()

    suspend fun save(service: ServiceEntity): GateDecision {
        val normalized = service.url.trim()
        if (isPlaceholderUrl(normalized)) {
            val sort = if (service.sortOrder == 0) database.services().maxSort() + 1 else service.sortOrder
            database.services().upsert(sanitizeDependsOn(service.copy(url = normalized, sortOrder = sort, needsAttention = false)))
            return GateDecision(true, "example.lab", LanReasonCode.ALLOWED_NAME_RESOLVED_PRIVATE)
        }
        val decision = gate.decide(normalized, asUrl = true)
        if (!decision.allowed) {
            val key = dev.heems.labdeck.net.tls.HostKey.from(normalized)
            database.blocked().insert(
                BlockedRequestEntity(
                    timestamp = System.currentTimeMillis(),
                    host = (key?.host ?: decision.host).substringBefore('/').substringBefore('?').substringBefore('#'),
                    port = key?.port ?: 0,
                    reasonCode = decision.reasonCode.name,
                    source = "editor",
                ),
            )
            return decision
        }
        val sort = if (service.sortOrder == 0) database.services().maxSort() + 1 else service.sortOrder
        database.services().upsert(sanitizeDependsOn(service.copy(url = normalized, sortOrder = sort, needsAttention = false)))
        return decision
    }

    private suspend fun sanitizeDependsOn(service: ServiceEntity): ServiceEntity {
        val parent = service.dependsOnServiceId?.takeIf { it.isNotBlank() && it != service.id }
        val cycle = parent != null && dependsOnWouldCycle(database.services().list(), service.id, parent)
        val device = service.dependsOnDeviceId?.takeIf { id -> database.devices().get(id) != null }
        return service.copy(
            dependsOnServiceId = if (cycle) null else parent,
            dependsOnDeviceId = device,
        )
    }

    suspend fun delete(id: String) {
        database.services().clearDependsOnService(id)
        database.services().delete(id)
        database.alerts().delete(id)
        database.results().deleteFor(id)
        database.history().deleteSamplesFor(id)
        database.history().deleteHoursFor(id)
        database.history().deleteDaysFor(id)
    }

    suspend fun deleteDevice(id: String) {
        database.services().clearDependsOnDevice(id)
        database.devices().delete(id)
    }

    suspend fun setFavorite(service: ServiceEntity, favorite: Boolean) {
        val rank = if (favorite) service.favoriteRank ?: (database.services().maxFavoriteRank() + 1) else null
        database.services().upsert(service.copy(favorite = favorite, favoriteRank = rank))
    }

    suspend fun markOpened(id: String, at: Long = System.currentTimeMillis()) {
        database.services().markOpened(id, at)
    }

    suspend fun clearRecents() {
        database.services().clearRecents()
    }

    suspend fun clearBlocked() = database.blocked().clear()

    fun samplesOf(id: String) = database.history().observeSamples(id)
    fun hoursOf(id: String) = database.history().observeHours(id)
    fun daysOf(id: String) = database.history().observeDays(id)
    fun recentSamples() = database.history().observeRecentSamples()

    suspend fun servicesOnce() = database.services().list()

    suspend fun latestOnce() = database.results().latestAll()

    suspend fun saveOrder(services: List<ServiceEntity>) {
        services.forEach { database.services().upsert(it) }
    }

    fun recent(targetId: String) = database.results().observeRecent(targetId)
    fun window() = database.results().observeWindow()

    fun newService(): ServiceEntity = ServiceEntity(
        id = UUID.randomUUID().toString(),
        name = "",
        groupName = "Server",
        url = "",
        iconKey = "",
        checkType = CheckType.HTTP.name,
    )
}
