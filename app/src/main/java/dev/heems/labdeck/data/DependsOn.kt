package dev.heems.labdeck.data

/** True when pointing [serviceId] at [parentId] would close a Depends on loop. */
fun dependsOnWouldCycle(services: List<ServiceEntity>, serviceId: String, parentId: String): Boolean {
    if (serviceId.isBlank() || parentId.isBlank() || serviceId == parentId) return true
    val byId = services.associateBy { it.id }
    var current: String? = parentId
    val seen = mutableSetOf<String>()
    while (current != null && seen.add(current)) {
        if (current == serviceId) return true
        current = byId[current]?.dependsOnServiceId?.takeIf { it.isNotBlank() }
    }
    return false
}
