package dev.heems.labdeck.data

import android.content.Context
import dev.heems.labdeck.checks.Status

/** Placeholder catalog for review. These rows are never written to the database. */
object SampleCatalog {
    private val statuses = listOf(Status.UP, Status.SLOW, Status.DOWN, Status.UNKNOWN, Status.UP)
    private val latencies = listOf(42L, 1_420L, null, null, 18L)

    fun isSample(id: String): Boolean = id.startsWith("demo-")

    /** Sample ids and sample mode never open the in-app browser, History, or a network check. */
    fun allowsLiveOpen(id: String, demoMode: Boolean): Boolean = !demoMode && !isSample(id)

    /** Sample mode can open labeled simulated diagnostics. Live Diagnose stays off for sample ids. */
    fun allowsDiagnose(id: String, demoMode: Boolean): Boolean =
        if (demoMode) isSample(id) else !isSample(id)

    fun services(context: Context): List<ServiceEntity> =
        loadTemplate(context).services.mapIndexed { index, item ->
            ServiceEntity(
                id = "demo-$index",
                name = item.name,
                groupName = item.group,
                url = item.url,
                iconKey = item.iconKey,
                checkType = item.checkType,
                timeoutMs = item.timeoutMs,
                slowThresholdMs = item.slowThresholdMs,
                sortOrder = index,
            )
        }

    fun results(services: List<ServiceEntity>, nowMs: Long = 1_700_000_000_000L): Map<String, CheckResultEntity> =
        services.mapIndexed { index, service ->
            val status = statuses[index % statuses.size]
            service.id to CheckResultEntity(
                targetId = service.id,
                timestamp = nowMs,
                status = status.name,
                latencyMs = latencies[index % latencies.size],
                error = if (status == Status.DOWN) "SAMPLE" else null,
            )
        }.toMap()
}
