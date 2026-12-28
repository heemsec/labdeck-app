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
        TargetAlertEntity::class,
        CertAlertEntity::class,
        CheckSampleEntity::class,
        CheckHourlyEntity::class,
        CheckDailyEntity::class,
    ],
    version = 10,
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
    abstract fun alerts(): TargetAlertDao
    abstract fun certAlerts(): CertAlertDao
    abstract fun history(): HistoryDao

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

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS check_results_new (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`targetId` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `status` TEXT NOT NULL, `latencyMs` INTEGER, `error` TEXT)",
                )
                db.execSQL(
                    "INSERT INTO check_results_new (id, targetId, timestamp, status, latencyMs, error) " +
                        "SELECT id, targetId, timestamp, status, latencyMs, error FROM check_results",
                )
                db.execSQL("DROP TABLE check_results")
                db.execSQL("ALTER TABLE check_results_new RENAME TO check_results")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_check_results_targetId` ON `check_results` (`targetId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_check_results_timestamp` ON `check_results` (`timestamp`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `target_alert` (`targetId` TEXT NOT NULL, `status` TEXT NOT NULL, `fails` INTEGER NOT NULL, " +
                        "`firstFailAt` INTEGER, `downSince` INTEGER, `alertOpen` INTEGER NOT NULL, `downTransitions` TEXT NOT NULL, " +
                        "`flapping` INTEGER NOT NULL, `muted` INTEGER NOT NULL, PRIMARY KEY(`targetId`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cert_alert` (`host` TEXT NOT NULL, `lastLocalDate` TEXT NOT NULL, `lastLevel` TEXT NOT NULL, " +
                        "PRIMARY KEY(`host`))",
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE services ADD COLUMN favoriteRank INTEGER")
                db.execSQL("ALTER TABLE services ADD COLUMN lastOpenedAt INTEGER")
                db.execSQL("UPDATE services SET favoriteRank = sortOrder WHERE favorite = 1")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `check_sample` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`targetId` TEXT NOT NULL, `ts` INTEGER NOT NULL, `outcome` TEXT NOT NULL, `status` TEXT NOT NULL, `latencyMs` INTEGER)",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_check_sample_targetId_ts` ON `check_sample` (`targetId`, `ts`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `check_hourly` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `targetId` TEXT NOT NULL, " +
                        "`hourStart` INTEGER NOT NULL, `nTotal` INTEGER NOT NULL, `nUp` INTEGER NOT NULL, `nSlow` INTEGER NOT NULL, " +
                        "`nDown` INTEGER NOT NULL, `nUnknown` INTEGER NOT NULL, `nFail` INTEGER NOT NULL, `latN` INTEGER NOT NULL, " +
                        "`latSum` INTEGER NOT NULL, `latMin` INTEGER, `latMax` INTEGER)",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_check_hourly_targetId_hourStart` ON `check_hourly` (`targetId`, `hourStart`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `check_daily` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `targetId` TEXT NOT NULL, " +
                        "`localDate` TEXT NOT NULL, `nTotal` INTEGER NOT NULL, `nUp` INTEGER NOT NULL, `nSlow` INTEGER NOT NULL, " +
                        "`nDown` INTEGER NOT NULL, `nUnknown` INTEGER NOT NULL, `nFail` INTEGER NOT NULL, `latN` INTEGER NOT NULL, " +
                        "`latSum` INTEGER NOT NULL, `latMin` INTEGER, `latMax` INTEGER)",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_check_daily_targetId_localDate` ON `check_daily` (`targetId`, `localDate`)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cert_pin ADD COLUMN observedNotAfter INTEGER")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE services ADD COLUMN tags TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE blocked_requests ADD COLUMN count INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE services ADD COLUMN needsAttention INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "UPDATE services SET needsAttention = 1, name = substr(name, 1, length(name) - 18) " +
                        "WHERE name LIKE '% (Needs attention)' AND length(name) > 18",
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE services ADD COLUMN dependsOnServiceId TEXT")
                db.execSQL("ALTER TABLE services ADD COLUMN dependsOnDeviceId TEXT")
            }
        }

        fun open(context: Context): LabDeckDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                LabDeckDatabase::class.java,
                "labdeck.db",
            ).addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
            ).build()
        }
    }
}
