package dev.heems.labdeck.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class CheckType { HTTP, TCP, REACH, HA_ENTITY }

enum class IntegrationKind { NONE, HOME_ASSISTANT, PROXMOX, ADGUARD, UPTIME_KUMA, NPM }

enum class DeviceAction { WAKE, OPEN_APP, HA_SERVICE }

@Entity(tableName = "services")
data class ServiceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val groupName: String,
    val url: String,
    val iconKey: String,
    val checkType: String,
    val timeoutMs: Long = 5_000,
    val slowThresholdMs: Long = 1_000,
    val sortOrder: Int = 0,
    val favorite: Boolean = false,
    val muted: Boolean = false,
    val integration: String = IntegrationKind.NONE.name,
    val integrationSecretRef: String? = null,
    val failureStreak: Int = 0,
)

@Entity(tableName = "devices")
data class DeviceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val host: String,
    val checkType: String,
    val haEntityId: String? = null,
    val actions: String = "",
)

@Entity(
    tableName = "check_results",
    indices = [Index("targetId"), Index("timestamp")],
)
data class CheckResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val targetId: String,
    val timestamp: Long,
    val status: String,
    val latencyMs: Long?,
    val certNotAfter: Long?,
    val error: String?,
)

@Entity(tableName = "cert_pins")
data class CertPinEntity(
    @PrimaryKey val host: String,
    val sha256: String,
    val approvedAt: Long,
    val notAfter: Long?,
)

@Entity(tableName = "blocked_requests")
data class BlockedRequestEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val host: String,
    val reasonCode: String,
    val reason: String,
)
