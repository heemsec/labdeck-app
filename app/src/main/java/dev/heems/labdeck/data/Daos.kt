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
}

@Dao
interface CertPinDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pin: CertPinEntity)

    @Query("SELECT * FROM cert_pins WHERE host = :host")
    suspend fun get(host: String): CertPinEntity?
}

@Dao
interface BlockedRequestDao {
    @Query("SELECT * FROM blocked_requests ORDER BY timestamp DESC LIMIT 200")
    fun observe(): Flow<List<BlockedRequestEntity>>

    @Insert
    suspend fun insert(request: BlockedRequestEntity)
}
