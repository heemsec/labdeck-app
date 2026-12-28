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
                put("displayKeepAwake", saved.displayKeepAwake)
                put("displayNight", saved.displayNight)
                put("displayPixelShift", saved.displayPixelShift)
                put("displayRefreshSeconds", saved.displayRefreshSeconds)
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
            put("pins", buildJsonArray { pins.forEach { add(pinJson(it, cas)) } })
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
        val suffixChecks = obj["lanGate"]?.jsonObject?.get("suffixes")?.jsonArray.orEmpty().map {
            dev.heems.labdeck.net.LanConfig.suffix(it.jsonPrimitive.content)
        }
        val warnings = suffixChecks.flatMap { it.warnings }.distinct()
        val warnText = if (warnings.isEmpty()) "" else " LAN suffix warnings: ${warnings.joinToString(", ")}."
        return "$services services, $devices devices, $pins pins, $cas certificate files, $secrets secrets, ${suffixChecks.size} LAN suffixes. This replaces the current list and the saved integration secrets. An empty device or certificate list leaves the current ones in place.$warnText"
    }

    fun skippedDevices(payload: ByteArray, gate: LanGate): Int = skippedDeviceNotes(payload, gate).size

    fun skippedDeviceNotes(payload: ByteArray, gate: LanGate): List<String> {
        val obj = json.parseToJsonElement(payload.decodeToString()).jsonObject
        val devices = obj["devices"]?.jsonArray ?: return emptyList()
        return devices.mapNotNull { item ->
            val device = item.jsonObject
            val host = device["host"]?.jsonPrimitive?.content.orEmpty()
            val id = device["id"]?.jsonPrimitive?.content
            when {
                id == null -> "a device with no id"
                host.isNotBlank() && !gate.decide(host).allowed -> "$host (${gate.decide(host).reason})"
                else -> null
            }
        }
    }

    suspend fun replace(
        database: LabDeckDatabase,
        settings: SettingsStore,
        secrets: SecretBox,
        payload: ByteArray,
        gate: LanGate,
        importPins: Boolean = true,
        boundOrigins: Set<String> = emptySet(),
    ) {
        val obj = json.parseToJsonElement(payload.decodeToString()).jsonObject
        val services = obj.getValue("services").jsonArray.map { readService(it.jsonObject, gate) }
        database.withTransaction {
            database.services().deleteAll()
            services.forEach { database.services().upsert(it) }
            val devices = obj["devices"]?.jsonArray
            if (devices != null && devices.isNotEmpty()) {
                val accepted = devices.mapNotNull { device -> readDevice(device.jsonObject, gate) }
                if (accepted.isNotEmpty()) {
                    database.devices().deleteAll()
                    accepted.forEach { database.devices().upsert(it) }
                }
            }
            val serviceIds = database.services().list().map { it.id }.toSet()
            val deviceIds = database.devices().list().map { it.id }.toSet()
            database.services().list().forEach { service ->
                val nextService = service.dependsOnServiceId?.takeIf { it in serviceIds && it != service.id }
                val nextDevice = service.dependsOnDeviceId?.takeIf { it in deviceIds }
                if (nextService != service.dependsOnServiceId || nextDevice != service.dependsOnDeviceId) {
                    database.services().upsert(service.copy(dependsOnServiceId = nextService, dependsOnDeviceId = nextDevice))
                }
            }
            val cas = obj["caCerts"]?.jsonArray
            val caIds = mutableMapOf<String, Long>()
            val legacyCaIds = mutableMapOf<Long, Long>()
            if (cas != null && cas.isNotEmpty()) {
                database.trustedCas().deleteAll()
                cas.forEach { ca ->
                    readCa(ca.jsonObject)?.let { entity ->
                        val id = database.trustedCas().upsert(entity)
                        caIds[entity.sha256] = id
                        ca.jsonObject["id"]?.jsonPrimitive?.content?.toLongOrNull()?.let { legacyCaIds[it] = id }
                    }
                }
            } else {
                database.trustedCas().list().forEach { caIds[it.sha256] = it.id }
            }
            database.pins().deleteAll()
            if (importPins) {
                obj["pins"]?.jsonArray?.forEach { pin ->
                    readPin(pin.jsonObject, caIds, legacyCaIds)?.let { database.pins().upsert(it) }
                }
            }
        }
        obj["settings"]?.jsonObject?.let { saved ->
            if (saved["flagSecure"]?.jsonPrimitive?.content == "true") settings.setFlagSecure(true)
            if (saved["appLock"]?.jsonPrimitive?.content == "true") settings.setAppLock(true)
            saved["displayKeepAwake"]?.jsonPrimitive?.content?.let { settings.setDisplayKeepAwake(it) }
            saved["displayNight"]?.jsonPrimitive?.content?.let { settings.setDisplayNight(it == "true") }
            saved["displayPixelShift"]?.jsonPrimitive?.content?.let { settings.setDisplayPixelShift(it == "true") }
            saved["displayRefreshSeconds"]?.jsonPrimitive?.content?.toIntOrNull()?.let { settings.setDisplayRefreshSeconds(it) }
        }
        val suffixes = obj["lanGate"]?.jsonObject?.get("suffixes")?.jsonArray.orEmpty().mapNotNull { item ->
            val check = dev.heems.labdeck.net.LanConfig.suffix(item.jsonPrimitive.content)
            check.canonical?.takeIf { check.result == dev.heems.labdeck.net.ConfigResult.VALID }
        }
        if (suffixes.isNotEmpty()) settings.setSuffixes(suffixes.joinToString(", "))
        secretNames.forEach { secrets.remove(it) }
        val origins = (boundOrigins + services.mapNotNull { dev.heems.labdeck.widget.loginOrigin(it.url) })
            .mapNotNull { dev.heems.labdeck.widget.loginOrigin(it) ?: it }
            .toSet()
        obj["secrets"]?.jsonObject?.forEach { (ref, value) ->
            val stored = value.jsonPrimitive.content
            val origin = dev.heems.labdeck.widget.loginOrigin(stored.substringBefore('\n'))
            if (ref in secretNames && origin != null && origin in origins) secrets.put(ref, stored)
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
        put("needsAttention", service.needsAttention)
        put("integration", service.integration)
        service.integrationSecretRef?.let { put("integrationSecretRef", it) }
        service.dependsOnServiceId?.let { put("dependsOnServiceId", it) }
        service.dependsOnDeviceId?.let { put("dependsOnDeviceId", it) }
    }

    private fun pinJson(pin: CertPinEntity, cas: List<TrustedCaEntity>) = buildJsonObject {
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
        pin.caId?.let { id -> cas.firstOrNull { it.id == id }?.sha256?.let { put("caSha256", it) } }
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
        put("id", ca.id)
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
        val rawName = obj["name"]?.jsonPrimitive?.content.orEmpty()
        val marked = rawName.endsWith(" (Needs attention)")
        val name = if (marked) rawName.removeSuffix(" (Needs attention)") else rawName
        return ServiceEntity(
            id = obj.getValue("id").jsonPrimitive.content,
            name = name,
            needsAttention = !allowed || marked || obj["needsAttention"]?.jsonPrimitive?.content == "true",
            muted = !allowed || obj["muted"]?.jsonPrimitive?.content == "true",
            groupName = obj["group"]?.jsonPrimitive?.content ?: obj["groupName"]?.jsonPrimitive?.content ?: "Server",
            url = url,
            iconKey = obj["iconKey"]?.jsonPrimitive?.content.orEmpty(),
            checkType = obj["checkType"]?.jsonPrimitive?.content ?: "HTTP",
            timeoutMs = obj["timeoutMs"]?.jsonPrimitive?.content?.toLongOrNull() ?: 5_000,
            slowThresholdMs = obj["slowThresholdMs"]?.jsonPrimitive?.content?.toLongOrNull() ?: 1_000,
            sortOrder = obj["sortOrder"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0,
            favorite = obj["favorite"]?.jsonPrimitive?.content == "true",
            integration = obj["integration"]?.jsonPrimitive?.content ?: "NONE",
            integrationSecretRef = obj["integrationSecretRef"]?.jsonPrimitive?.content,
            dependsOnServiceId = obj["dependsOnServiceId"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != obj["id"]?.jsonPrimitive?.content },
            dependsOnDeviceId = obj["dependsOnDeviceId"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
        )
    }

    private fun readPin(obj: JsonObject, caIds: Map<String, Long>, legacyCaIds: Map<Long, Long>): CertPinEntity? {
        val host = obj["host"]?.jsonPrimitive?.content ?: return null
        val port = obj["port"]?.jsonPrimitive?.content?.toIntOrNull() ?: return null
        val caSha = obj["caSha256"]?.jsonPrimitive?.content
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
            caId = caSha?.let { caIds[it] }
                ?: obj["caId"]?.jsonPrimitive?.content?.toLongOrNull()?.let { legacyCaIds[it] },
            observedNotAfter = obj["observedNotAfter"]?.jsonPrimitive?.content?.toLongOrNull(),
        )
    }

    private fun readDevice(obj: JsonObject, gate: LanGate): DeviceEntity? {
        val id = obj["id"]?.jsonPrimitive?.content ?: return null
        val host = obj["host"]?.jsonPrimitive?.content.orEmpty()
        if (host.isNotBlank() && !gate.decide(host).allowed) return null
        return DeviceEntity(
            id = id,
            name = obj["name"]?.jsonPrimitive?.content.orEmpty(),
            host = host,
            checkType = obj["checkType"]?.jsonPrimitive?.content ?: "TCP",
            haEntityId = obj["haEntityId"]?.jsonPrimitive?.content,
            actions = obj["actions"]?.jsonPrimitive?.content.orEmpty(),
        )
    }

    private fun readCa(obj: JsonObject): TrustedCaEntity? {
        val encoded = obj["der"]?.jsonPrimitive?.content ?: return null
        val der = runCatching { Base64.decode(encoded, Base64.NO_WRAP) }.getOrNull() ?: return null
        val cert = runCatching { dev.heems.labdeck.net.tls.loadCertificate(der) }.getOrNull() ?: return null
        if (!dev.heems.labdeck.security.pin.TrustedCaRepository.isCertificateAuthority(cert)) return null
        return TrustedCaEntity(
            label = obj["label"]?.jsonPrimitive?.content.orEmpty().ifBlank { cert.subjectX500Principal.name },
            subject = cert.subjectX500Principal.name,
            sha256 = dev.heems.labdeck.net.tls.sha256Hex(cert.encoded),
            isRoot = cert.subjectX500Principal == cert.issuerX500Principal,
            der = cert.encoded,
            notAfter = cert.notAfter.time,
            addedAt = obj["addedAt"]?.jsonPrimitive?.content?.toLongOrNull() ?: System.currentTimeMillis(),
        )
    }
}
