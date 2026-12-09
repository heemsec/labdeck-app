package dev.heems.labdeck.checks

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.heems.labdeck.data.CheckSampleEntity
import dev.heems.labdeck.data.LabDeckDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HistoryStoreTest {
    @Test
    fun rollsUpPrunesKeepsTheOpenHourAndIsIdempotent() = runBlocking {
        val db = database()
        val store = HistoryStore(db)
        val now = Instant.parse("2026-06-15T12:30:00Z").toEpochMilli()
        val step = 15L * 60_000L
        var ts = now - 10L * 86_400_000L
        while (ts <= now) {
            store.record(sample("svc", ts))
            ts += step
        }
        store.record(sample("svc", now - 500L * 86_400_000L))
        assertTrue(store.maintain(now, "UTC", databaseBytes = 1))
        val samples = db.history().samples("svc")
        val hours = db.history().hours("svc")
        val days = db.history().days("svc")
        val cutoff = historyRawCutoff(now, 7)
        val hourStart = now - now % 3_600_000L
        assertTrue(samples.isNotEmpty())
        assertTrue(samples.all { it.ts >= cutoff })
        assertTrue(samples.any { it.ts >= hourStart && it.ts <= now })
        assertTrue(hours.none { it.hourStart == hourStart })
        assertTrue(hours.isNotEmpty())
        assertTrue(days.isNotEmpty())
        val dailyCut = historyDailyCutoff(now, ZoneOffset.UTC)
        assertTrue(days.all { !LocalDate.parse(it.localDate).isBefore(dailyCut) })
        assertTrue(samples.none { it.ts < now - 400L * 86_400_000L })
        val before = snapshot(db)
        assertTrue(store.maintain(now, "UTC", databaseBytes = 1))
        assertEquals(before, snapshot(db))
        db.close()
    }

    @Test
    fun oversizedDatabaseKeepsThreeDaysOfRaw() = runBlocking {
        val db = database()
        val store = HistoryStore(db)
        val now = Instant.parse("2026-06-15T12:00:00Z").toEpochMilli()
        var ts = now - 6L * 86_400_000L
        while (ts < now) {
            store.record(sample("svc", ts))
            ts += 3_600_000L
        }
        assertTrue(store.maintain(now, "UTC", databaseBytes = HISTORY_SIZE_LIMIT_BYTES + 1))
        val cutoff = historyRawCutoff(now, 3)
        val samples = db.history().samples("svc")
        assertTrue(samples.isNotEmpty())
        assertTrue(samples.all { it.ts >= cutoff })
        assertTrue(db.history().hours("svc").isNotEmpty())
        db.close()
    }

    @Test
    fun guardReadsTheRealDatabaseFile() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.deleteDatabase("size.db")
        val db = Room.databaseBuilder(context, LabDeckDatabase::class.java, "size.db").allowMainThreadQueries().build()
        val store = HistoryStore(db)
        val now = Instant.parse("2026-06-15T12:00:00Z").toEpochMilli()
        var ts = now - 6L * 86_400_000L
        while (ts < now) {
            store.record(sample("svc", ts))
            ts += 3_600_000L
        }
        val sql = db.openHelper.writableDatabase
        sql.query("PRAGMA wal_checkpoint(FULL)").close()
        val path = sql.path ?: error("database path")
        val expected = File(path).length() + File("$path-wal").length() + File("$path-shm").length()
        val measured = databaseFileBytes(db)
        assertEquals(expected, measured)
        assertTrue(measured > 0)
        assertTrue(measured < HISTORY_SIZE_LIMIT_BYTES)
        assertTrue(store.maintain(now, "UTC"))
        val kept = db.history().samples("svc")
        val week = historyRawCutoff(now, 7)
        assertTrue(kept.all { it.ts >= week })
        val before = kept.size
        assertTrue(store.maintain(now, "UTC", databaseBytes = HISTORY_SIZE_LIMIT_BYTES + 1))
        val trimmed = db.history().samples("svc")
        val threeDays = historyRawCutoff(now, 3)
        assertTrue(trimmed.all { it.ts >= threeDays })
        assertTrue(trimmed.size < before)
        db.close()
    }

    private fun database(): LabDeckDatabase {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        return Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    private fun sample(id: String, ts: Long) = CheckSampleEntity(
        targetId = id,
        ts = ts,
        outcome = "OK",
        status = "UP",
        latencyMs = 12,
    )

    private suspend fun snapshot(db: LabDeckDatabase): String {
        val samples = db.history().samples("svc").map { it.ts }
        val hours = db.history().hours("svc").map { "${it.hourStart}:${it.nTotal}:${it.nUp}" }
        val days = db.history().days("svc").map { "${it.localDate}:${it.nTotal}:${it.nUp}" }
        return listOf(samples, hours, days).joinToString("|")
    }
}
