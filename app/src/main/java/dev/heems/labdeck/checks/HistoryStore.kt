package dev.heems.labdeck.checks

import dev.heems.labdeck.data.CheckDailyEntity
import dev.heems.labdeck.data.CheckHourlyEntity
import dev.heems.labdeck.data.CheckSampleEntity
import dev.heems.labdeck.data.LabDeckDatabase
import kotlinx.coroutines.CancellationException
import java.io.File
import java.time.ZoneId

const val HISTORY_SIZE_LIMIT_BYTES = 64L * 1024 * 1024
const val HISTORY_MAINTAIN_INTERVAL_MS = 60L * 60 * 1000L

fun historyMaintenanceDue(now: Long, lastMaintainedAt: Long): Boolean =
    lastMaintainedAt <= 0L || now - lastMaintainedAt >= HISTORY_MAINTAIN_INTERVAL_MS

/**
 * Rolls raw samples into the hourly and daily tiers and prunes them.
 * Raw stays 7 days (3 days when the database is over 64 MB), hourly 90 local days, daily 400 local days.
 * Callers should run this at most once an hour.
 */
class HistoryStore(private val database: LabDeckDatabase) {
    suspend fun record(sample: CheckSampleEntity) {
        database.history().insertSample(sample)
    }

    suspend fun maintain(
        now: Long = System.currentTimeMillis(),
        zone: String = ZoneId.systemDefault().id,
        databaseBytes: Long? = null,
    ): Boolean {
        try {
            val history = database.history()
            val bytes = databaseBytes ?: databaseFileBytes(database)
            val rawDays = if (bytes > HISTORY_SIZE_LIMIT_BYTES) 3L else 7L
            val resultCutoff = historyRawCutoff(now, 7L)
            history.pruneResults(resultCutoff)
            val zoneId = ZoneId.of(zone)
            val rawCutoff = historyRawCutoff(now, rawDays)
            val hourlyFloor = historyHourlyFloor(now, zoneId)
            val dailyCutoff = historyDailyCutoff(now, zoneId).toString()
            history.targetIds().forEach { targetId ->
                val existingHours = history.hours(targetId)
                val existingDays = history.days(targetId)
                val samples = history.samples(targetId).map { row ->
                    listOf(isoUtc(row.ts), row.outcome, row.status, row.latencyMs?.toString()).filterNotNull()
                }
                val (_, hourly, daily) = maintainHistory(
                    zone,
                    isoUtc(now),
                    samples,
                    existingHours.map { it.toBucket() },
                    existingDays.map { it.toBucket(zone) },
                    rawDays,
                )
                val hourRows = hourly.map { it.toEntity(targetId) }
                val dayRows = daily.map { it.toEntity(targetId) }
                val changedHours = hourRows.filter { row ->
                    existingHours.none { it.hourStart == row.hourStart && it.sameAs(row) }
                }
                val changedDays = dayRows.filter { row ->
                    existingDays.none { it.localDate == row.localDate && it.sameAs(row) }
                }
                history.applyMaintenance(
                    targetId,
                    rawCutoff,
                    changedHours,
                    changedDays,
                    hourlyFloor,
                    dailyCutoff,
                )
            }
            return true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            return false
        }
    }
}

internal fun databaseFileBytes(database: LabDeckDatabase): Long {
    val path = database.openHelper.readableDatabase.path ?: return 0L
    return File(path).length() + File("$path-wal").length() + File("$path-shm").length()
}

private fun CheckHourlyEntity.toBucket(): HourBucket {
    val finished = finishCounts(nUp, nSlow, nDown)
    return HourBucket(
        isoUtc(hourStart), "", nTotal, nUp, nSlow, nDown, nUnknown, nFail,
        latN, latSum, latMin, latMax, finished.first, finished.second, finished.third, barStatus(nUp, nSlow, nDown),
    )
}

private fun CheckDailyEntity.toBucket(zone: String): DayBucket {
    val finished = finishCounts(nUp, nSlow, nDown)
    return DayBucket(
        localDate, zone, "", "", 0, 0, nTotal, nUp, nSlow, nDown, nUnknown, nFail,
        latN, latSum, latMin, latMax, finished.first, finished.second, finished.third, barStatus(nUp, nSlow, nDown),
    )
}

private fun finishCounts(up: Int, slow: Int, down: Int): Triple<Int, Int, Double?> {
    val num = up + slow
    val den = num + down
    val pct = if (den == 0) null else kotlin.math.floor(100.0 * num / den * 100.0 + 0.5) / 100.0
    return Triple(num, den, pct)
}

private fun HourBucket.toEntity(targetId: String) = CheckHourlyEntity(
    targetId = targetId,
    hourStart = epochMs(hourStartUtc),
    nTotal = nTotal,
    nUp = nUp,
    nSlow = nSlow,
    nDown = nDown,
    nUnknown = nUnknown,
    nFail = nFail,
    latN = latN,
    latSum = latSum,
    latMin = latMin,
    latMax = latMax,
)

private fun DayBucket.toEntity(targetId: String) = CheckDailyEntity(
    targetId = targetId,
    localDate = localDate,
    nTotal = nTotal,
    nUp = nUp,
    nSlow = nSlow,
    nDown = nDown,
    nUnknown = nUnknown,
    nFail = nFail,
    latN = latN,
    latSum = latSum,
    latMin = latMin,
    latMax = latMax,
)

private fun CheckHourlyEntity.sameAs(other: CheckHourlyEntity): Boolean =
    nTotal == other.nTotal && nUp == other.nUp && nSlow == other.nSlow && nDown == other.nDown &&
        nUnknown == other.nUnknown && nFail == other.nFail && latN == other.latN && latSum == other.latSum &&
        latMin == other.latMin && latMax == other.latMax

private fun CheckDailyEntity.sameAs(other: CheckDailyEntity): Boolean =
    nTotal == other.nTotal && nUp == other.nUp && nSlow == other.nSlow && nDown == other.nDown &&
        nUnknown == other.nUnknown && nFail == other.nFail && latN == other.latN && latSum == other.latSum &&
        latMin == other.latMin && latMax == other.latMax
