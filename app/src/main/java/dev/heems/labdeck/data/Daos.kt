package dev.heems.labdeck.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ServiceDao {
    @Query("SELECT * FROM services ORDER BY sortOrder, name")
    fun observe(): Flow<List<ServiceEntity>>

    @Query("SELECT * FROM services ORDER BY sortOrder, name")
    suspend fun list(): List<ServiceEntity>

    @Query("SELECT * FROM services WHERE id = :id")
    suspend fun get(id: String): ServiceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(service: ServiceEntity)

    @Query("DELETE FROM services WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM services")
    suspend fun deleteAll()

    @Query("UPDATE services SET failureStreak = :streak WHERE id = :id")
    suspend fun setStreak(id: String, streak: Int)

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM services")
    suspend fun maxSort(): Int

    @Query("SELECT COALESCE(MAX(favoriteRank), 0) FROM services")
    suspend fun maxFavoriteRank(): Int

    @Query("UPDATE services SET lastOpenedAt = :at WHERE id = :id")
    suspend fun markOpened(id: String, at: Long)

    @Query("UPDATE services SET lastOpenedAt = NULL")
    suspend fun clearRecents()

    @Query("UPDATE services SET dependsOnServiceId = NULL WHERE dependsOnServiceId = :id")
    suspend fun clearDependsOnService(id: String)

    @Query("UPDATE services SET dependsOnDeviceId = NULL WHERE dependsOnDeviceId = :id")
    suspend fun clearDependsOnDevice(id: String)
}

@Dao
interface DeviceDao {
    @Query("SELECT * FROM devices ORDER BY name")
    fun observe(): Flow<List<DeviceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: DeviceEntity)

    @Query("SELECT * FROM devices ORDER BY name")
    suspend fun list(): List<DeviceEntity>

    @Query("SELECT * FROM devices WHERE id = :id")
    suspend fun get(id: String): DeviceEntity?

    @Query("DELETE FROM devices WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM devices")
    suspend fun deleteAll()
}

@Dao
interface CheckResultDao {
    @Insert
    suspend fun insert(result: CheckResultEntity)

    @Query("SELECT * FROM check_results WHERE targetId = :targetId ORDER BY timestamp DESC LIMIT 1")
    suspend fun latest(targetId: String): CheckResultEntity?

    @Query(
        "SELECT * FROM check_results AS c WHERE timestamp = " +
            "(SELECT MAX(timestamp) FROM check_results WHERE targetId = c.targetId)",
    )
    fun observeLatest(): Flow<List<CheckResultEntity>>

    @Query("SELECT MAX(timestamp) FROM check_results")
    fun observeNewest(): Flow<Long?>

    @Query("SELECT * FROM check_results WHERE targetId = :targetId ORDER BY timestamp DESC LIMIT 48")
    fun observeRecent(targetId: String): Flow<List<CheckResultEntity>>

    @Query("SELECT * FROM check_results ORDER BY timestamp DESC LIMIT 500")
    fun observeWindow(): Flow<List<CheckResultEntity>>

    @Query(
        "SELECT * FROM check_results AS c WHERE timestamp = " +
            "(SELECT MAX(timestamp) FROM check_results WHERE targetId = c.targetId)",
    )
    suspend fun latestAll(): List<CheckResultEntity>

    @Query("DELETE FROM check_results WHERE targetId = :targetId")
    suspend fun deleteFor(targetId: String)
}

@Dao
interface TargetAlertDao {
    @Query("SELECT * FROM target_alert WHERE targetId = :targetId")
    suspend fun get(targetId: String): TargetAlertEntity?

    @Query("SELECT * FROM target_alert")
    suspend fun list(): List<TargetAlertEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: TargetAlertEntity)

    @Query("DELETE FROM target_alert WHERE targetId = :targetId")
    suspend fun delete(targetId: String)
}

@Dao
interface CertAlertDao {
    @Query("SELECT * FROM cert_alert WHERE host = :host")
    suspend fun get(host: String): CertAlertEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: CertAlertEntity)
}

@Dao
interface CertPinDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pin: CertPinEntity)

    @Query("SELECT * FROM cert_pin")
    fun observeAll(): Flow<List<CertPinEntity>>

    @Query("SELECT * FROM cert_pin")
    suspend fun list(): List<CertPinEntity>

    @Query("SELECT * FROM cert_pin WHERE host = :host AND port = :port")
    suspend fun get(host: String, port: Int): CertPinEntity?

    @Query("DELETE FROM cert_pin WHERE host = :host AND port = :port")
    suspend fun delete(host: String, port: Int)

    @Query("DELETE FROM cert_pin")
    suspend fun deleteAll()

    @Query("UPDATE cert_pin SET observedNotAfter = :notAfter WHERE host = :host AND port = :port")
    suspend fun setObservedNotAfter(host: String, port: Int, notAfter: Long)
}

@Dao
interface TrustedCaDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(ca: TrustedCaEntity): Long

    @Query("SELECT * FROM trusted_ca")
    fun observeAll(): Flow<List<TrustedCaEntity>>

    @Query("SELECT * FROM trusted_ca")
    suspend fun list(): List<TrustedCaEntity>

    @Query("DELETE FROM trusted_ca")
    suspend fun deleteAll()

    @Query("SELECT * FROM trusted_ca WHERE sha256 = :sha256")
    suspend fun bySha256(sha256: String): TrustedCaEntity?
}

@Dao
interface PinEventDao {
    @Insert
    suspend fun insert(event: PinEventEntity)

    @Query("SELECT * FROM pin_event WHERE host = :host AND port = :port ORDER BY at DESC")
    fun observe(host: String, port: Int): Flow<List<PinEventEntity>>
}

@Dao
abstract class HistoryDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertSample(sample: CheckSampleEntity)

    @Query(
        "SELECT targetId FROM check_sample UNION SELECT targetId FROM check_hourly UNION SELECT targetId FROM check_daily",
    )
    abstract suspend fun targetIds(): List<String>

    @Query("SELECT * FROM check_sample WHERE targetId = :targetId ORDER BY ts")
    abstract suspend fun samples(targetId: String): List<CheckSampleEntity>

    @Query("SELECT * FROM check_hourly WHERE targetId = :targetId")
    abstract suspend fun hours(targetId: String): List<CheckHourlyEntity>

    @Query("SELECT * FROM check_daily WHERE targetId = :targetId")
    abstract suspend fun days(targetId: String): List<CheckDailyEntity>

    @Query("DELETE FROM check_sample WHERE targetId = :targetId AND ts < :cutoff")
    abstract suspend fun deleteSamplesBefore(targetId: String, cutoff: Long)

    @Query("DELETE FROM check_sample WHERE targetId = :targetId")
    abstract suspend fun deleteSamples(targetId: String)

    @Query("DELETE FROM check_hourly WHERE targetId = :targetId AND hourStart < :cutoff")
    abstract suspend fun deleteHoursBefore(targetId: String, cutoff: Long)

    @Query("DELETE FROM check_daily WHERE targetId = :targetId AND localDate < :cutoff")
    abstract suspend fun deleteDaysBefore(targetId: String, cutoff: String)

    @Query("SELECT * FROM check_sample WHERE targetId = :targetId ORDER BY ts")
    abstract fun observeSamples(targetId: String): Flow<List<CheckSampleEntity>>

    @Query("SELECT * FROM check_hourly WHERE targetId = :targetId ORDER BY hourStart")
    abstract fun observeHours(targetId: String): Flow<List<CheckHourlyEntity>>

    @Query("SELECT * FROM check_daily WHERE targetId = :targetId ORDER BY localDate")
    abstract fun observeDays(targetId: String): Flow<List<CheckDailyEntity>>

    @Query(
        "SELECT id, targetId, ts, outcome, status, latencyMs FROM (" +
            "SELECT id, targetId, ts, outcome, status, latencyMs, " +
            "ROW_NUMBER() OVER (PARTITION BY targetId ORDER BY ts DESC) AS sampleRank " +
            "FROM check_sample) WHERE sampleRank <= 12 ORDER BY ts",
    )
    abstract fun observeRecentSamples(): Flow<List<CheckSampleEntity>>

    @Query("DELETE FROM check_hourly WHERE targetId = :targetId")
    abstract suspend fun deleteHours(targetId: String)

    @Query("DELETE FROM check_daily WHERE targetId = :targetId")
    abstract suspend fun deleteDays(targetId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertHours(rows: List<CheckHourlyEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertDays(rows: List<CheckDailyEntity>)

    @Query("DELETE FROM check_results WHERE timestamp < :cutoff")
    abstract suspend fun pruneResults(cutoff: Long)

    @Query("DELETE FROM check_sample WHERE targetId = :targetId")
    abstract suspend fun deleteSamplesFor(targetId: String)

    @Query("DELETE FROM check_hourly WHERE targetId = :targetId")
    abstract suspend fun deleteHoursFor(targetId: String)

    @Query("DELETE FROM check_daily WHERE targetId = :targetId")
    abstract suspend fun deleteDaysFor(targetId: String)

    @Transaction
    open suspend fun applyMaintenance(
        targetId: String,
        rawCutoff: Long,
        hours: List<CheckHourlyEntity>,
        days: List<CheckDailyEntity>,
        hourlyCutoff: Long,
        dailyCutoff: String,
    ) {
        deleteSamplesBefore(targetId, rawCutoff)
        deleteHoursBefore(targetId, hourlyCutoff)
        deleteDaysBefore(targetId, dailyCutoff)
        if (hours.isNotEmpty()) upsertHours(hours)
        if (days.isNotEmpty()) upsertDays(days)
    }
}

@Dao
interface BlockedRequestDao {
    @Query("SELECT * FROM blocked_requests ORDER BY timestamp DESC LIMIT 500")
    fun observe(): Flow<List<BlockedRequestEntity>>

    @Insert
    suspend fun insert(request: BlockedRequestEntity)

    @Query(
        "SELECT * FROM blocked_requests WHERE source = :source AND host = :host AND reasonCode = :reason " +
            "AND timestamp >= :since ORDER BY timestamp DESC LIMIT 1",
    )
    suspend fun recentMatch(source: String, host: String, reason: String, since: Long): BlockedRequestEntity?

    @Query("SELECT COUNT(*) FROM blocked_requests WHERE timestamp >= :since AND host != '*'")
    suspend fun newRowsSince(since: Long): Int

    @Query("UPDATE blocked_requests SET timestamp = :now, count = count + 1 WHERE id = :id")
    suspend fun bump(id: Long, now: Long)

    @Query("DELETE FROM blocked_requests WHERE timestamp < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query(
        "DELETE FROM blocked_requests WHERE id NOT IN (" +
            "SELECT id FROM blocked_requests ORDER BY timestamp DESC LIMIT :keep)",
    )
    suspend fun trimTo(keep: Int)

    @Query("DELETE FROM blocked_requests")
    suspend fun clear()
}
