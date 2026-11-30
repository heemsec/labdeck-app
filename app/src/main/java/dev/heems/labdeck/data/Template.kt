package dev.heems.labdeck.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class TemplateFile(
    val services: List<TemplateService> = emptyList(),
    val devices: List<TemplateDevice> = emptyList(),
)

@Serializable
data class TemplateService(
    val name: String,
    val group: String,
    val url: String,
    val iconKey: String = "",
    val checkType: String = CheckType.HTTP.name,
    val timeoutMs: Long = 5_000,
    val slowThresholdMs: Long = 1_000,
)

@Serializable
data class TemplateDevice(
    val name: String,
    val host: String,
    val checkType: String = CheckType.TCP.name,
    val actions: List<String> = emptyList(),
)

private val templateJson = Json { ignoreUnknownKeys = true }

fun loadTemplate(context: Context): TemplateFile {
    val text = context.assets.open("template.json").bufferedReader().use { it.readText() }
    return templateJson.decodeFromString(text)
}

fun isPlaceholderUrl(url: String): Boolean {
    val host = url.trim()
        .substringAfter("://")
        .substringBefore("/")
        .substringBefore("?")
        .substringBefore("#")
        .substringAfterLast("@")
        .removePrefix("[")
        .substringBefore("]")
        .substringBefore(":")
        .lowercase()
    return host == "example.lab"
}
