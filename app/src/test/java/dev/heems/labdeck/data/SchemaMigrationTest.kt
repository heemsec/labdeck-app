package dev.heems.labdeck.data

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SchemaMigrationTest {
    @Test
    fun phase1DatabaseGainsTheTrustedCaIndex() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.deleteDatabase("phase1.db")
        writeBaseTables(context, "phase1.db", version = 1, withPhase2Tables = false)
        SQLiteDatabase.openDatabase(context.getDatabasePath("phase1.db").path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                "INSERT INTO services (id, name, groupName, url, iconKey, checkType, timeoutMs, slowThresholdMs, sortOrder, favorite, muted, integration, integrationSecretRef, failureStreak) " +
                    "VALUES ('fav', 'Nas', 'Server', 'https://nas.example.lab/', '', 'HTTP', 5000, 1000, 4, 1, 0, 'NONE', NULL, 0)",
            )
        }
        val room = open(context, "phase1.db")
        assertNoCertColumn(room)
        val favorite = room.openHelper.readableDatabase.query("SELECT favoriteRank FROM services WHERE id = 'fav'")
        assertEquals(true, favorite.moveToFirst())
        assertEquals(4, favorite.getInt(0))
        favorite.close()
        val daily = room.openHelper.readableDatabase.query("SELECT name FROM sqlite_master WHERE name = 'check_daily'")
        assertEquals(true, daily.moveToFirst())
        daily.close()
        val index = room.openHelper.readableDatabase.query(
            "SELECT name FROM sqlite_master WHERE name = 'index_trusted_ca_sha256'",
        )
        assertEquals(true, index.moveToFirst())
        index.close()
        val blocked = room.openHelper.readableDatabase.query("SELECT port, source FROM blocked_requests")
        assertEquals(true, blocked.moveToFirst())
        assertEquals(0, blocked.getInt(0))
        assertEquals("unknown", blocked.getString(1))
        blocked.close()
        room.close()
    }

    @Test
    fun phase2DatabaseDedupsTrustedCasAndAddsBlockedPort() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.deleteDatabase("phase2.db")
        writeBaseTables(context, "phase2.db", version = 2, withPhase2Tables = true)
        val room = open(context, "phase2.db")
        assertNoCertColumn(room)
        val trusted = room.openHelper.readableDatabase.query("SELECT COUNT(*) FROM trusted_ca")
        trusted.moveToFirst()
        assertEquals(1, trusted.getInt(0))
        trusted.close()
        val blocked = room.openHelper.readableDatabase.query("SELECT port, source FROM blocked_requests")
        blocked.moveToFirst()
        assertEquals(0, blocked.getInt(0))
        assertEquals("unknown", blocked.getString(1))
        blocked.close()
        room.close()
    }

    @Test
    fun phase8DatabaseMovesNeedsAttentionOutOfTheName() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.deleteDatabase("phase8.db")
        writeBaseTables(context, "phase8.db", version = 1, withPhase2Tables = false)
        SQLiteDatabase.openDatabase(context.getDatabasePath("phase8.db").path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                "INSERT INTO services (id, name, groupName, url, iconKey, checkType, timeoutMs, slowThresholdMs, sortOrder, favorite, muted, integration, integrationSecretRef, failureStreak) " +
                    "VALUES ('bad', 'Public (Needs attention)', 'Server', 'https://example.com/', '', 'HTTP', 5000, 1000, 1, 0, 1, 'NONE', NULL, 0)",
            )
        }
        val room = open(context, "phase8.db")
        val row = room.openHelper.readableDatabase.query("SELECT name, needsAttention FROM services WHERE id = 'bad'")
        assertEquals(true, row.moveToFirst())
        assertEquals("Public", row.getString(0))
        assertEquals(1, row.getInt(1))
        row.close()
        room.close()
    }

    @Test
    fun phase9DatabaseAddsDependsOnColumns() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.deleteDatabase("phase9.db")
        writeBaseTables(context, "phase9.db", version = 1, withPhase2Tables = false)
        val room = open(context, "phase9.db")
        val info = room.openHelper.readableDatabase.query("PRAGMA table_info(services)")
        val names = mutableListOf<String>()
        while (info.moveToNext()) names += info.getString(1)
        info.close()
        org.junit.Assert.assertTrue(names.contains("dependsOnServiceId"))
        org.junit.Assert.assertTrue(names.contains("dependsOnDeviceId"))
        room.close()
    }

    @Test
    fun aServiceNamedOnlyTheAttentionSuffixKeepsItsName() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.deleteDatabase("phase8-suffix.db")
        writeBaseTables(context, "phase8-suffix.db", version = 1, withPhase2Tables = false)
        SQLiteDatabase.openDatabase(context.getDatabasePath("phase8-suffix.db").path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL(
                "INSERT INTO services (id, name, groupName, url, iconKey, checkType, timeoutMs, slowThresholdMs, sortOrder, favorite, muted, integration, integrationSecretRef, failureStreak) " +
                    "VALUES ('suffix', ' (Needs attention)', 'Server', 'https://nas.example.lab/', '', 'HTTP', 5000, 1000, 1, 0, 0, 'NONE', NULL, 0)",
            )
        }
        val room = open(context, "phase8-suffix.db")
        val row = room.openHelper.readableDatabase.query("SELECT name, needsAttention FROM services WHERE id = 'suffix'")
        assertEquals(true, row.moveToFirst())
        assertEquals(" (Needs attention)", row.getString(0))
        assertEquals(0, row.getInt(1))
        row.close()
        room.close()
    }

    @Test
    fun phase3DatabaseDropsCertNotAfter() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.deleteDatabase("phase3.db")
        writeBaseTables(context, "phase3.db", version = 3, withPhase2Tables = true)
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath("phase3.db"), null).use { db ->
            db.execSQL("DROP TABLE blocked_requests")
            db.execSQL(
                "CREATE TABLE blocked_requests (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, " +
                    "`host` TEXT NOT NULL, `port` INTEGER NOT NULL, `reasonCode` TEXT NOT NULL, `source` TEXT NOT NULL)",
            )
            db.execSQL("INSERT INTO blocked_requests (timestamp, host, port, reasonCode, source) VALUES (3, 'nas.example.lab', 443, 'BLOCKED_SCHEME', 'okhttp')")
            db.execSQL("DELETE FROM trusted_ca WHERE id NOT IN (SELECT MIN(id) FROM trusted_ca GROUP BY sha256)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_trusted_ca_sha256` ON `trusted_ca` (`sha256`)")
            db.execSQL("INSERT INTO check_results (targetId, timestamp, status, latencyMs, certNotAfter, error) VALUES ('svc', 10, 'UP', 12, 99, NULL)")
            db.version = 3
        }
        val room = open(context, "phase3.db")
        assertNoCertColumn(room)
        val row = room.openHelper.readableDatabase.query("SELECT targetId, latencyMs, error FROM check_results")
        assertEquals(true, row.moveToFirst())
        assertEquals("svc", row.getString(0))
        assertEquals(12, row.getLong(1))
        row.close()
        room.close()
    }

    private fun assertNoCertColumn(room: LabDeckDatabase) {
        val info = room.openHelper.readableDatabase.query("PRAGMA table_info(check_results)")
        val names = mutableListOf<String>()
        while (info.moveToNext()) names += info.getString(1)
        info.close()
        org.junit.Assert.assertFalse(names.contains("certNotAfter"))
    }

    private fun open(context: android.content.Context, name: String): LabDeckDatabase {
        return Room.databaseBuilder(context, LabDeckDatabase::class.java, name)
            .addMigrations(
                LabDeckDatabase.MIGRATION_1_2,
                LabDeckDatabase.MIGRATION_2_3,
                LabDeckDatabase.MIGRATION_3_4,
                LabDeckDatabase.MIGRATION_4_5,
                LabDeckDatabase.MIGRATION_5_6,
                LabDeckDatabase.MIGRATION_6_7,
                LabDeckDatabase.MIGRATION_7_8,
                LabDeckDatabase.MIGRATION_8_9,
                LabDeckDatabase.MIGRATION_9_10,
            )
            .build()
            .also { it.openHelper.writableDatabase }
    }

    private fun writeBaseTables(context: android.content.Context, name: String, version: Int, withPhase2Tables: Boolean) {
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { db ->
            db.execSQL(
                "CREATE TABLE services (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `groupName` TEXT NOT NULL, `url` TEXT NOT NULL, " +
                    "`iconKey` TEXT NOT NULL, `checkType` TEXT NOT NULL, `timeoutMs` INTEGER NOT NULL, `slowThresholdMs` INTEGER NOT NULL, " +
                    "`sortOrder` INTEGER NOT NULL, `favorite` INTEGER NOT NULL, `muted` INTEGER NOT NULL, `integration` TEXT NOT NULL, " +
                    "`integrationSecretRef` TEXT, `failureStreak` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE TABLE devices (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `host` TEXT NOT NULL, `checkType` TEXT NOT NULL, " +
                    "`haEntityId` TEXT, `actions` TEXT NOT NULL, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE TABLE check_results (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `targetId` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, " +
                    "`status` TEXT NOT NULL, `latencyMs` INTEGER, `certNotAfter` INTEGER, `error` TEXT)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_check_results_targetId` ON `check_results` (`targetId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_check_results_timestamp` ON `check_results` (`timestamp`)")
            if (!withPhase2Tables) {
                db.execSQL(
                    "CREATE TABLE cert_pins (`host` TEXT NOT NULL, `sha256` TEXT NOT NULL, `approvedAt` INTEGER NOT NULL, `notAfter` INTEGER, PRIMARY KEY(`host`))",
                )
            } else {
                db.execSQL(
                    "CREATE TABLE cert_pin (`host` TEXT NOT NULL, `port` INTEGER NOT NULL, `mode` TEXT NOT NULL, `certSha256` TEXT, `spkiSha256` TEXT, " +
                        "`subject` TEXT NOT NULL, `issuer` TEXT NOT NULL, `notBefore` INTEGER NOT NULL, `notAfter` INTEGER NOT NULL, " +
                        "`allowExpired` INTEGER NOT NULL, `approvedAt` INTEGER NOT NULL, `caId` INTEGER, PRIMARY KEY(`host`, `port`))",
                )
                db.execSQL(
                    "CREATE TABLE trusted_ca (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `label` TEXT NOT NULL, `subject` TEXT NOT NULL, " +
                        "`sha256` TEXT NOT NULL, `isRoot` INTEGER NOT NULL, `der` BLOB NOT NULL, `notAfter` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL)",
                )
                db.execSQL("INSERT INTO trusted_ca (label, subject, sha256, isRoot, der, notAfter, addedAt) VALUES ('a','s','abc',1,X'00',1,1)")
                db.execSQL("INSERT INTO trusted_ca (label, subject, sha256, isRoot, der, notAfter, addedAt) VALUES ('b','s','abc',1,X'00',1,2)")
                db.execSQL(
                    "CREATE TABLE pin_event (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `host` TEXT NOT NULL, `port` INTEGER NOT NULL, " +
                        "`at` INTEGER NOT NULL, `action` TEXT NOT NULL, `oldSha256` TEXT, `newSha256` TEXT)",
                )
            }
            db.execSQL(
                "CREATE TABLE blocked_requests (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, " +
                    "`host` TEXT NOT NULL, `reasonCode` TEXT NOT NULL, `reason` TEXT NOT NULL)",
            )
            db.execSQL("INSERT INTO blocked_requests (timestamp, host, reasonCode, reason) VALUES (1, 'nas.lab', 'BLOCKED_NOT_PRIVATE', 'BLOCKED_NOT_PRIVATE')")
            db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            db.execSQL("INSERT INTO room_master_table (id, identity_hash) VALUES (42, 'legacy')")
            db.version = version
        }
    }
}
