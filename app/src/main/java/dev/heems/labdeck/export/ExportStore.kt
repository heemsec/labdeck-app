package dev.heems.labdeck.export

import dev.heems.labdeck.BuildConfig
import dev.heems.labdeck.data.CertPinEntity
import dev.heems.labdeck.data.LabDeckDatabase
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.data.SettingsStore
import dev.heems.labdeck.security.SecretBox
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.security.SecureRandom
import java.time.Instant

object ExportStore {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun snapshot(database: LabDeckDatabase, settings: SettingsStore, secrets: SecretBox, includeSecrets: Boolean): ByteArray {
        val saved = settings.readNow()
        val services = database.services().list()
        val pins = database.pins().list()
        val groups = services.map { it.groupName }.distinct()
        val payload = buildJsonObject {
            put("format", "labdeck-export")
            put("schemaVersion", 1)
            put("exportedAt", Instant.now().toString())
            put("app", buildJsonObject {
                put("versionName", BuildConfig.VERSION_NAME)
                put("versionCode", BuildConfig.VERSION_CODE)
            })
            put("settings", buildJsonObject {
                put("flagSecure", saved.flagSecure)
                put("appLock", saved.appLock)
                put("probeHost", saved.probeHost)
            })
            put("lanGate", buildJsonObject {
                put("suffixes", buildJsonArray { saved.suffixes.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(JsonPrimitive(it)) } })
                put("vpnCidrs", buildJsonArray { })
            })
            put("groups", buildJsonArray {
                groups.forEachIndexed { index, name ->
                    add(buildJsonObject {
                        put("id", name)
                        put("name", name)
                        put("sortOrder", index)
                    })
                }
            })
            put("services", buildJsonArray { services.forEach { add(serviceJson(it)) } })
            put("devices", buildJsonArray { })
            put("pins", buildJsonArray { pins.forEach { add(pinJson(it)) } })
            put("caCerts", buildJsonArray { })
            if (includeSecrets) {
                put("secrets", buildJsonObject {
                    services.mapNotNull { it.integrationSecretRef }.distinct().forEach { ref ->
                        secrets.get(ref)?.let { put(ref, it) }
                    }
                })
            }
        }
        return payload.toString().encodeToByteArray()
    }

    suspend fun replace(database: LabDeckDatabase, settings: SettingsStore, secrets: SecretBox, payload: ByteArray) {
        val obj = json.parseToJsonElement(payload.decodeToString()).jsonObject
        val services = obj.getValue("services").jsonArray.map { readService(it.jsonObject) }
        database.services().deleteAll()
        services.forEach { database.services().upsert(it) }
        obj["pins"]?.jsonArray?.forEach { pin ->
            readPin(pin.jsonObject)?.let { database.pins().upsert(it) }
        }
        obj["settings"]?.jsonObject?.let { saved ->
            saved["flagSecure"]?.jsonPrimitive?.content?.toBooleanStrictOrNull()?.let { settings.setFlagSecure(it) }
            saved["appLock"]?.jsonPrimitive?.content?.toBooleanStrictOrNull()?.let { settings.setAppLock(it) }
        }
        obj["secrets"]?.jsonObject?.forEach { (ref, value) ->
            secrets.put(ref, value.jsonPrimitive.content)
        }
    }

    fun seal(passphrase: String, payload: ByteArray, includeSecrets: Boolean): ByteArray {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        return ExportContainer.write(passphrase, payload, salt, iv, 65_536, 3, 4, if (includeSecrets) 1 else 0)
    }

    private fun serviceJson(service: ServiceEntity) = buildJsonObject {
        put("id", service.id)
        put("name", service.name)
        put("group", service.groupName)
        put("url", service.url)
        put("iconKey", service.iconKey)
        put("checkType", service.checkType)
        put("timeoutMs", service.timeoutMs)
        put("slowThresholdMs", service.slowThresholdMs)
        put("sortOrder", service.sortOrder)
        put("favorite", service.favorite)
        put("muted", service.muted)
        put("integration", service.integration)
        service.integrationSecretRef?.let { put("integrationSecretRef", it) }
    }

    private fun pinJson(pin: CertPinEntity) = buildJsonObject {
        put("host", pin.host)
        put("port", pin.port)
        put("mode", pin.mode)
        pin.certSha256?.let { put("certSha256", it) }
        pin.spkiSha256?.let { put("spkiSha256", it) }
        put("subject", pin.subject)
        put("issuer", pin.issuer)
        put("notBefore", pin.notBefore)
        put("notAfter", pin.notAfter)
        put("approvedAt", pin.approvedAt)
    }

    private fun readService(obj: JsonObject) = ServiceEntity(
        id = obj.getValue("id").jsonPrimitive.content,
        name = obj["name"]?.jsonPrimitive?.content.orEmpty(),
        groupName = obj["group"]?.jsonPrimitive?.content ?: obj["groupName"]?.jsonPrimitive?.content ?: "Server",
        url = obj["url"]?.jsonPrimitive?.content.orEmpty(),
        iconKey = obj["iconKey"]?.jsonPrimitive?.content.orEmpty(),
        checkType = obj["checkType"]?.jsonPrimitive?.content ?: "HTTP",
        timeoutMs = obj["timeoutMs"]?.jsonPrimitive?.content?.toLongOrNull() ?: 5_000,
        slowThresholdMs = obj["slowThresholdMs"]?.jsonPrimitive?.content?.toLongOrNull() ?: 1_000,
        sortOrder = obj["sortOrder"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0,
        favorite = obj["favorite"]?.jsonPrimitive?.content == "true",
        muted = obj["muted"]?.jsonPrimitive?.content == "true",
        integration = obj["integration"]?.jsonPrimitive?.content ?: "NONE",
        integrationSecretRef = obj["integrationSecretRef"]?.jsonPrimitive?.content,
    )

    private fun readPin(obj: JsonObject): CertPinEntity? {
        val host = obj["host"]?.jsonPrimitive?.content ?: return null
        val port = obj["port"]?.jsonPrimitive?.content?.toIntOrNull() ?: return null
        return CertPinEntity(
            host = host,
            port = port,
            mode = obj["mode"]?.jsonPrimitive?.content ?: "LEAF",
            certSha256 = obj["certSha256"]?.jsonPrimitive?.content,
            spkiSha256 = obj["spkiSha256"]?.jsonPrimitive?.content,
            subject = obj["subject"]?.jsonPrimitive?.content.orEmpty(),
            issuer = obj["issuer"]?.jsonPrimitive?.content.orEmpty(),
            notBefore = obj["notBefore"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
            notAfter = obj["notAfter"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
            approvedAt = obj["approvedAt"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
        )
    }
}
