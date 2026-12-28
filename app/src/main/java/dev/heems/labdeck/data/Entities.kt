package dev.heems.labdeck.data

import androidx.room.ColumnInfo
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
    val favoriteRank: Int? = null,
    val lastOpenedAt: Long? = null,
    @ColumnInfo(defaultValue = "")
    val tags: String = "",
    @ColumnInfo(defaultValue = "0")
    val needsAttention: Boolean = false,
    val dependsOnServiceId: String? = null,
    val dependsOnDeviceId: String? = null,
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
    val error: String?,
)

@Entity(tableName = "cert_pin", primaryKeys = ["host", "port"])
data class CertPinEntity(
    val host: String,
    val port: Int,
    val mode: String,
    val certSha256: String?,
    val spkiSha256: String?,
    val subject: String,
    val issuer: String,
    val notBefore: Long,
    val notAfter: Long,
    val allowExpired: Boolean = false,
    val approvedAt: Long,
    val caId: Long? = null,
    val observedNotAfter: Long? = null,
)

@Entity(
    tableName = "trusted_ca",
    indices = [Index(value = ["sha256"], unique = true)],
)
data class TrustedCaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val subject: String,
    val sha256: String,
    val isRoot: Boolean,
    val der: ByteArray,
    val notAfter: Long,
    val addedAt: Long,
)

@Entity(tableName = "pin_event")
data class PinEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val host: String,
    val port: Int,
    val at: Long,
    val action: String,
    val oldSha256: String?,
    val newSha256: String?,
)

@Entity(tableName = "target_alert")
data class TargetAlertEntity(
    @PrimaryKey val targetId: String,
    val status: String,
    val fails: Int,
    val firstFailAt: Long?,
    val downSince: Long?,
    val alertOpen: Boolean,
    val downTransitions: String,
    val flapping: Boolean,
    val muted: Boolean,
)

@Entity(tableName = "cert_alert")
data class CertAlertEntity(
    @PrimaryKey val host: String,
    val lastLocalDate: String,
    val lastLevel: String,
)

@Entity(
    tableName = "check_sample",
    indices = [Index(value = ["targetId", "ts"], unique = true)],
)
data class CheckSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val targetId: String,
    val ts: Long,
    val outcome: String,
    val status: String,
    val latencyMs: Long?,
)

@Entity(
    tableName = "check_hourly",
    indices = [Index(value = ["targetId", "hourStart"], unique = true)],
)
data class CheckHourlyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val targetId: String,
    val hourStart: Long,
    val nTotal: Int,
    val nUp: Int,
    val nSlow: Int,
    val nDown: Int,
    val nUnknown: Int,
    val nFail: Int,
    val latN: Int,
    val latSum: Long,
    val latMin: Long?,
    val latMax: Long?,
)

@Entity(
    tableName = "check_daily",
    indices = [Index(value = ["targetId", "localDate"], unique = true)],
)
data class CheckDailyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val targetId: String,
    val localDate: String,
    val nTotal: Int,
    val nUp: Int,
    val nSlow: Int,
    val nDown: Int,
    val nUnknown: Int,
    val nFail: Int,
    val latN: Int,
    val latSum: Long,
    val latMin: Long?,
    val latMax: Long?,
)

/** Export copies drop lastOpenedAt. Recents stay on the device. */
fun ServiceEntity.forExport(): ServiceEntity = copy(lastOpenedAt = null)

@Entity(tableName = "blocked_requests")
data class BlockedRequestEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val host: String,
    val port: Int,
    val reasonCode: String,
    val source: String,
    val count: Int = 1,
)
