package dev.heems.labdeck.export

import dev.heems.labdeck.BuildConfig
import androidx.room.withTransaction
import dev.heems.labdeck.data.CertPinEntity
import dev.heems.labdeck.data.DeviceEntity
import dev.heems.labdeck.data.LabDeckDatabase
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.data.SettingsStore
import dev.heems.labdeck.data.TrustedCaEntity
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.security.SecretBox
import android.util.Base64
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
    val secretNames = setOf(
        SecretBox.ADGUARD,
        SecretBox.HOME_ASSISTANT,
        SecretBox.PROXMOX,
        SecretBox.PROXMOX_POWER,
        SecretBox.NPM,
    )

    suspend fun snapshot(database: LabDeckDatabase, settings: SettingsStore, secrets: SecretBox, includeSecrets: Boolean): ByteArray {
        val saved = settings.readNow()
        val services = database.services().list()
        val pins = database.pins().list()
        val devices = database.devices().list()
        val cas = database.trustedCas().list()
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
            put("devices", buildJsonArray { devices.forEach { add(deviceJson(it)) } })
            put("pins", buildJsonArray { pins.forEach { add(pinJson(it)) } })
            put("caCerts", buildJsonArray { cas.forEach { add(caJson(it)) } })
            if (includeSecrets) {
                put("secrets", buildJsonObject {
                    secretNames.forEach { ref -> secrets.get(ref)?.let { put(ref, it) } }
                })
            }
        }
        return payload.toString().encodeToByteArray()
    }

    fun summary(payload: ByteArray): String {
        val obj = json.parseToJsonElement(payload.decodeToString()).jsonObject
        val services = obj["services"]?.jsonArray?.size ?: 0
        val devices = obj["devices"]?.jsonArray?.size ?: 0
        val pins = obj["pins"]?.jsonArray?.size ?: 0
        val cas = obj["caCerts"]?.jsonArray?.size ?: 0
        val secrets = obj["secrets"]?.jsonObject?.size ?: 0
        return "$services services, $devices devices, $pins pins, $cas certificate files, $secrets secrets. This replaces the current list."
    }

    suspend fun replace(
        database: LabDeckDatabase,
        settings: SettingsStore,
        secrets: SecretBox,
        payload: ByteArray,
        gate: LanGate,
        importPins: Boolean = true,
    ) {
        val obj = json.parseToJsonElement(payload.decodeToString()).jsonObject
        val services = obj.getValue("services").jsonArray.map { readService(it.jsonObject, gate) }
        database.withTransaction {
            database.services().deleteAll()
            services.forEach { database.services().upsert(it) }
            database.pins().deleteAll()
            if (importPins) {
                obj["pins"]?.jsonArray?.forEach { pin -> readPin(pin.jsonObject)?.let { database.pins().upsert(it) } }
            }
            database.devices().deleteAll()
            obj["devices"]?.jsonArray?.forEach { device -> readDevice(device.jsonObject)?.let { database.devices().upsert(it) } }
            database.trustedCas().deleteAll()
            obj["caCerts"]?.jsonArray?.forEach { ca -> readCa(ca.jsonObject)?.let { database.trustedCas().upsert(it) } }
        }
        obj["settings"]?.jsonObject?.let { saved ->
            if (saved["flagSecure"]?.jsonPrimitive?.content == "true") settings.setFlagSecure(true)
            if (saved["appLock"]?.jsonPrimitive?.content == "true") settings.setAppLock(true)
        }
        val suffixes = obj["lanGate"]?.jsonObject?.get("suffixes")?.jsonArray.orEmpty().mapNotNull { item ->
            val check = dev.heems.labdeck.net.LanConfig.suffix(item.jsonPrimitive.content)
            check.canonical?.takeIf { check.result == dev.heems.labdeck.net.ConfigResult.VALID }
        }
        if (suffixes.isNotEmpty()) settings.setSuffixes(suffixes.joinToString(", "))
        obj["secrets"]?.jsonObject?.forEach { (ref, value) ->
            val stored = value.jsonPrimitive.content
            if (ref in secretNames && '\n' in stored) secrets.put(ref, stored)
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
        put("allowExpired", pin.allowExpired)
        put("approvedAt", pin.approvedAt)
        pin.caId?.let { put("caId", it) }
        pin.observedNotAfter?.let { put("observedNotAfter", it) }
    }

    private fun deviceJson(device: DeviceEntity) = buildJsonObject {
        put("id", device.id)
        put("name", device.name)
        put("host", device.host)
        put("checkType", device.checkType)
        device.haEntityId?.let { put("haEntityId", it) }
        put("actions", device.actions)
    }

    private fun caJson(ca: TrustedCaEntity) = buildJsonObject {
        put("label", ca.label)
        put("subject", ca.subject)
        put("sha256", ca.sha256)
        put("isRoot", ca.isRoot)
        put("der", Base64.encodeToString(ca.der, Base64.NO_WRAP))
        put("notAfter", ca.notAfter)
        put("addedAt", ca.addedAt)
    }

    private fun readService(obj: JsonObject, gate: LanGate): ServiceEntity {
        val url = obj["url"]?.jsonPrimitive?.content.orEmpty()
        val allowed = url.isBlank() || dev.heems.labdeck.data.isPlaceholderUrl(url) || gate.decide(url, asUrl = true).allowed
        val name = obj["name"]?.jsonPrimitive?.content.orEmpty()
        return ServiceEntity(
        id = obj.getValue("id").jsonPrimitive.content,
        name = if (allowed) name else "$name (Needs attention)",
        groupName = obj["group"]?.jsonPrimitive?.content ?: obj["groupName"]?.jsonPrimitive?.content ?: "Server",
        url = url,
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
    }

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
            allowExpired = obj["allowExpired"]?.jsonPrimitive?.content == "true",
            approvedAt = obj["approvedAt"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
            caId = obj["caId"]?.jsonPrimitive?.content?.toLongOrNull(),
            observedNotAfter = obj["observedNotAfter"]?.jsonPrimitive?.content?.toLongOrNull(),
        )
    }

    private fun readDevice(obj: JsonObject): DeviceEntity? {
        val id = obj["id"]?.jsonPrimitive?.content ?: return null
        return DeviceEntity(
            id = id,
            name = obj["name"]?.jsonPrimitive?.content.orEmpty(),
            host = obj["host"]?.jsonPrimitive?.content.orEmpty(),
            checkType = obj["checkType"]?.jsonPrimitive?.content ?: "TCP",
            haEntityId = obj["haEntityId"]?.jsonPrimitive?.content,
            actions = obj["actions"]?.jsonPrimitive?.content.orEmpty(),
        )
    }

    private fun readCa(obj: JsonObject): TrustedCaEntity? {
        val der = obj["der"]?.jsonPrimitive?.content ?: return null
        return TrustedCaEntity(
            label = obj["label"]?.jsonPrimitive?.content.orEmpty(),
            subject = obj["subject"]?.jsonPrimitive?.content.orEmpty(),
            sha256 = obj["sha256"]?.jsonPrimitive?.content.orEmpty(),
            isRoot = obj["isRoot"]?.jsonPrimitive?.content == "true",
            der = Base64.decode(der, Base64.NO_WRAP),
            notAfter = obj["notAfter"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
            addedAt = obj["addedAt"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
        )
    }
}
