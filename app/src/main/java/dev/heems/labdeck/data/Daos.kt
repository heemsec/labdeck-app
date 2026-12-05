package dev.heems.labdeck.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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

    @Query("UPDATE services SET failureStreak = :streak WHERE id = :id")
    suspend fun setStreak(id: String, streak: Int)

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM services")
    suspend fun maxSort(): Int
}

@Dao
interface DeviceDao {
    @Query("SELECT * FROM devices ORDER BY name")
    fun observe(): Flow<List<DeviceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: DeviceEntity)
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
}

@Dao
interface TargetAlertDao {
    @Query("SELECT * FROM target_alert WHERE targetId = :targetId")
    suspend fun get(targetId: String): TargetAlertEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: TargetAlertEntity)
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

    @Query("SELECT * FROM cert_pin WHERE host = :host AND port = :port")
    suspend fun get(host: String, port: Int): CertPinEntity?

    @Query("DELETE FROM cert_pin WHERE host = :host AND port = :port")
    suspend fun delete(host: String, port: Int)
}

@Dao
interface TrustedCaDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(ca: TrustedCaEntity): Long

    @Query("SELECT * FROM trusted_ca")
    fun observeAll(): Flow<List<TrustedCaEntity>>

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
interface BlockedRequestDao {
    @Query("SELECT * FROM blocked_requests ORDER BY timestamp DESC LIMIT 200")
    fun observe(): Flow<List<BlockedRequestEntity>>

    @Insert
    suspend fun insert(request: BlockedRequestEntity)
}
