package dev.heems.labdeck.checks

data class StoredOutageGroup(
    val tag: String,
    val memberIds: List<String>,
)

data class OpenDownService(
    val id: String,
    val name: String,
    val muted: Boolean,
    val flapping: Boolean,
    val alertOpen: Boolean,
    val status: String,
)

data class OutageReconcile(
    val post: List<PlannedAlert>,
    val cancel: List<String>,
    val groups: List<StoredOutageGroup>,
)

fun encodeOutageGroups(groups: List<StoredOutageGroup>): String =
    groups.joinToString(";") { group ->
        "${group.tag}=${group.memberIds.joinToString(",")}"
    }

fun decodeOutageGroups(raw: String): List<StoredOutageGroup> =
    raw.split(';').mapNotNull { piece ->
        val tag = piece.substringBefore('=', "").trim()
        val ids = piece.substringAfter('=', "").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (tag.startsWith("outage:group") && ids.isNotEmpty()) StoredOutageGroup(tag, ids) else null
    }

fun nextOutageGroupTag(groups: List<StoredOutageGroup>): String {
    val next = groups.mapNotNull { it.tag.substringAfterLast(':').toIntOrNull() }.maxOrNull()?.plus(1) ?: 1
    return "outage:group:$next"
}

/**
 * Keep a notification for every service that is still down.
 * A partial recovery silently rewrites that group, or restores the last individual alert.
 * A later simultaneous outage gets its own tag so an earlier unresolved group stays put.
 */
fun reconcileOutageNotifications(
    cycleAlerts: List<PlannedAlert>,
    openDowns: List<OpenDownService>,
    storedGroups: List<StoredOutageGroup>,
    members: List<OutageMember>,
    devices: List<KnownDevice>,
    proxmoxHost: String?,
    quiet: Boolean,
): OutageReconcile {
    // Away and a denied local-network permission set status to UNKNOWN but leave the alert open.
    // Individual down notifications stay posted in that case, so a grouped alert must stay too.
    val stillDown = openDowns.filter { service ->
        service.alertOpen && !service.muted && !service.flapping &&
            (service.status == "DOWN" || service.status == "UNKNOWN")
    }
    val stillDownIds = stillDown.map { it.id }.toSet()
    val names = stillDown.associate { it.id to it.name }
    val cancel = mutableListOf("outage:group")
    val post = mutableListOf<PlannedAlert>()
    val newDownIds = cycleAlerts.filter { it.kind == "DOWN" }.map { it.tag.removePrefix("target:") }.toSet()
    val kept = storedGroups.map { group ->
        group.copy(memberIds = group.memberIds.filter { it in stillDownIds })
    }.filter { it.memberIds.isNotEmpty() }.toMutableList()

    kept.forEachIndexed { index, group ->
        val previous = storedGroups.firstOrNull { it.tag == group.tag }
        when {
            group.memberIds.size >= 2 && group.memberIds != previous?.memberIds -> {
                post += planGroupedDownAlert(
                    groupedOutage(
                        group.memberIds.map { id -> members.firstOrNull { it.id == id } ?: OutageMember(id, names[id] ?: id, "") },
                        members,
                        devices,
                        proxmoxHost,
                        simultaneous = false,
                        remaining = true,
                    )!!,
                    silent = true,
                    tag = group.tag,
                )
            }
            group.memberIds.size == 1 -> {
                cancel += group.tag
                val id = group.memberIds.single()
                post += planStatusAlert(id, names[id] ?: id, AlertNote("DOWN", silent = true))
                kept[index] = group.copy(memberIds = emptyList())
            }
        }
    }
    storedGroups.filter { stored -> kept.none { it.tag == stored.tag && it.memberIds.size >= 2 } }.forEach { cancel += it.tag }

    val alreadyGrouped = kept.flatMap { it.memberIds }.toSet()
    val fresh = newDownIds.filter { it in stillDownIds && it !in alreadyGrouped }
    if (fresh.size >= 2) {
        val tag = nextOutageGroupTag(kept.filter { it.memberIds.size >= 2 } + storedGroups)
        val groupMembers = fresh.map { id -> members.firstOrNull { it.id == id } ?: OutageMember(id, names[id] ?: id, "") }
        val grouped = groupedOutage(groupMembers, members, devices, proxmoxHost, simultaneous = true)!!
        post += planGroupedDownAlert(grouped, silent = quiet || cycleAlerts.filter { it.kind == "DOWN" && it.tag.removePrefix("target:") in fresh }.all { it.silent }, tag = tag)
        fresh.forEach { cancel += "target:$it" }
        kept += StoredOutageGroup(tag, fresh)
    } else {
        fresh.forEach { id ->
            cycleAlerts.firstOrNull { it.tag == "target:$id" }?.let { post += it }
        }
    }

    cycleAlerts.filter { it.kind != "DOWN" }.forEach { post += it }
    return OutageReconcile(
        post = post.distinctBy { it.tag },
        cancel = cancel.distinct(),
        groups = kept.filter { it.memberIds.size >= 2 },
    )
}
