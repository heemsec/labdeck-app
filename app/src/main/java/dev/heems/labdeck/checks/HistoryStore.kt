package dev.heems.labdeck.checks

import dev.heems.labdeck.data.CheckDailyEntity
import dev.heems.labdeck.data.CheckHourlyEntity
import dev.heems.labdeck.data.CheckSampleEntity
import dev.heems.labdeck.data.LabDeckDatabase
import java.time.ZoneId

/**
 * Rolls raw samples into the hourly and daily tiers and prunes them in one transaction per target.
 * Raw stays 7 days, hourly 90 local days, daily 400 local days.
 */
class HistoryStore(private val database: LabDeckDatabase) {
    suspend fun record(sample: CheckSampleEntity) {
        database.history().insertSample(sample)
    }

    suspend fun maintain(now: Long = System.currentTimeMillis(), zone: String = ZoneId.systemDefault().id) {
        val history = database.history()
        val cutoff = now - 7L * 86_400_000L
        history.pruneResults(cutoff - cutoff % 3_600_000L)
        history.targetIds().forEach { targetId ->
            val samples = history.samples(targetId).map { row ->
                listOf(isoUtc(row.ts), row.outcome, row.status, row.latencyMs?.toString()).filterNotNull()
            }
            val hours = history.hours(targetId).map { it.toBucket(zone) }
            val days = history.days(targetId).map { it.toBucket(zone) }
            val (keptIso, hourly, daily) = maintainHistory(zone, isoUtc(now), samples, hours, days)
            val kept = keptIso.map { epochMs(it) }
            history.rewrite(
                targetId,
                kept,
                hourly.map { it.toEntity(targetId) },
                daily.map { it.toEntity(targetId) },
            )
        }
    }
}

private fun CheckHourlyEntity.toBucket(zone: String): HourBucket {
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
