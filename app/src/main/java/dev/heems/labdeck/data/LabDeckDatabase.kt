package dev.heems.labdeck.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ServiceEntity::class,
        DeviceEntity::class,
        CheckResultEntity::class,
        CertPinEntity::class,
        BlockedRequestEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class LabDeckDatabase : RoomDatabase() {
    abstract fun services(): ServiceDao
    abstract fun devices(): DeviceDao
    abstract fun results(): CheckResultDao
    abstract fun pins(): CertPinDao
    abstract fun blocked(): BlockedRequestDao

    companion object {
        fun open(context: Context): LabDeckDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                LabDeckDatabase::class.java,
                "labdeck.db",
            ).build()
        }
    }
}
