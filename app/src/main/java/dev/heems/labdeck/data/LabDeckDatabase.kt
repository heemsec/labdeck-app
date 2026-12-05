package dev.heems.labdeck.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ServiceEntity::class,
        DeviceEntity::class,
        CheckResultEntity::class,
        CertPinEntity::class,
        TrustedCaEntity::class,
        PinEventEntity::class,
        BlockedRequestEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class LabDeckDatabase : RoomDatabase() {
    abstract fun services(): ServiceDao
    abstract fun devices(): DeviceDao
    abstract fun results(): CheckResultDao
    abstract fun pins(): CertPinDao
    abstract fun trustedCas(): TrustedCaDao
    abstract fun pinEvents(): PinEventDao
    abstract fun blocked(): BlockedRequestDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS cert_pins")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS cert_pin (host TEXT NOT NULL, port INTEGER NOT NULL, mode TEXT NOT NULL, " +
                        "certSha256 TEXT, spkiSha256 TEXT, subject TEXT NOT NULL, issuer TEXT NOT NULL, " +
                        "notBefore INTEGER NOT NULL, notAfter INTEGER NOT NULL, allowExpired INTEGER NOT NULL, " +
                        "approvedAt INTEGER NOT NULL, caId INTEGER, PRIMARY KEY(host, port))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS trusted_ca (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, label TEXT NOT NULL, " +
                        "subject TEXT NOT NULL, sha256 TEXT NOT NULL, isRoot INTEGER NOT NULL, der BLOB NOT NULL, " +
                        "notAfter INTEGER NOT NULL, addedAt INTEGER NOT NULL)",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_trusted_ca_sha256 ON trusted_ca(sha256)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS pin_event (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, host TEXT NOT NULL, " +
                        "port INTEGER NOT NULL, at INTEGER NOT NULL, action TEXT NOT NULL, oldSha256 TEXT, newSha256 TEXT)",
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS blocked_requests_new (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "timestamp INTEGER NOT NULL, host TEXT NOT NULL, port INTEGER NOT NULL, reasonCode TEXT NOT NULL, source TEXT NOT NULL)",
                )
                db.execSQL(
                    "INSERT INTO blocked_requests_new (id, timestamp, host, port, reasonCode, source) " +
                        "SELECT id, timestamp, host, 0, reasonCode, 'unknown' FROM blocked_requests",
                )
                db.execSQL("DROP TABLE blocked_requests")
                db.execSQL("ALTER TABLE blocked_requests_new RENAME TO blocked_requests")
                db.execSQL("DELETE FROM trusted_ca WHERE id NOT IN (SELECT MIN(id) FROM trusted_ca GROUP BY sha256)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_trusted_ca_sha256` ON `trusted_ca` (`sha256`)")
            }
        }

        fun open(context: Context): LabDeckDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                LabDeckDatabase::class.java,
                "labdeck.db",
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
        }
    }
}
