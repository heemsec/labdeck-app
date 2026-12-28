package dev.heems.labdeck.tools

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ToolsDefaults(
    val discoveryPorts: List<Int> = listOf(80, 443, 22),
    val commonPorts: List<Int> = listOf(22, 53, 80, 443, 445, 3389, 8006, 8123, 32400, 47989),
    val servicePorts: List<Int> = listOf(81, 3000, 3001, 8006, 8096, 8123, 8920, 32400),
    val wakePort: Int = 9,
) {
    /** Ports the expanded LAN scan probes. SSH stays a live-host hint and is not added as a service. */
    fun scanPorts(): List<Int> = (discoveryPorts + commonPorts.filter { it in WEB_OR_SERVICE } + servicePorts)
        .filter { it in 1..65535 }
        .distinct()

    companion object {
        private val WEB_OR_SERVICE = setOf(80, 443, 8006, 8123, 32400, 81, 3000, 3001, 8096, 8920)
        private val json = Json { ignoreUnknownKeys = true }
        val FALLBACK = ToolsDefaults()

        fun load(context: Context): ToolsDefaults = runCatching {
            val text = context.assets.open("tools-defaults.json").bufferedReader().use { it.readText() }
            json.decodeFromString<ToolsDefaults>(text)
        }.getOrDefault(FALLBACK)
    }
}
