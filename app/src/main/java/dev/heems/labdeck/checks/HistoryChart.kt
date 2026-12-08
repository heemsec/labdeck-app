package dev.heems.labdeck.checks

import dev.heems.labdeck.data.CheckDailyEntity
import dev.heems.labdeck.data.CheckHourlyEntity
import dev.heems.labdeck.data.CheckSampleEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

enum class HistoryWindow(val label: String) {
    LAST_24H("24 hours"),
    LAST_90D("90 days"),
    LAST_12M("12 months"),
}

data class HistoryBar(val status: String, val latencyMs: Long?)

data class HistoryView(val bars: List<HistoryBar>, val uptimePct: Double?)

/** 24 hours of raw samples, 90 days of hourly buckets, and 12 months of the daily tier. */
fun historyView(
    window: HistoryWindow,
    nowMs: Long,
    zoneId: String,
    samples: List<CheckSampleEntity>,
    hours: List<CheckHourlyEntity>,
    days: List<CheckDailyEntity>,
): HistoryView {
    val zone = ZoneId.of(zoneId)
    return when (window) {
        HistoryWindow.LAST_24H -> {
            val rows = samples.filter { it.ts >= nowMs - 86_400_000L }.sortedBy { it.ts }
            val bars = rows.map { HistoryBar(it.status, it.latencyMs) }
            HistoryView(bars, uptimeFromStatuses(bars.map { it.status }))
        }
        HistoryWindow.LAST_90D -> {
            val floor = nowMs - 90L * 86_400_000L
            val rows = hours.filter { it.hourStart >= floor }.sortedBy { it.hourStart }
            val bars = rows.map { bucket ->
                val latency = if (bucket.latN > 0) bucket.latSum / bucket.latN else null
                HistoryBar(barStatus(bucket.nUp, bucket.nSlow, bucket.nDown), latency)
            }
            HistoryView(bars, uptimeFromCounts(rows.sumOf { it.nUp }, rows.sumOf { it.nSlow }, rows.sumOf { it.nDown }))
        }
        HistoryWindow.LAST_12M -> {
            val cut = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMs), zone).minusMonths(12).toLocalDate()
            val rows = days.filter { LocalDate.parse(it.localDate) >= cut }.sortedBy { it.localDate }
            val bars = rows.map { bucket ->
                val latency = if (bucket.latN > 0) bucket.latSum / bucket.latN else null
                HistoryBar(barStatus(bucket.nUp, bucket.nSlow, bucket.nDown), latency)
            }
            HistoryView(bars, uptimeFromCounts(rows.sumOf { it.nUp }, rows.sumOf { it.nSlow }, rows.sumOf { it.nDown }))
        }
    }
}

private fun uptimeFromStatuses(statuses: List<String>): Double? {
    var up = 0
    var slow = 0
    var down = 0
    statuses.forEach { status ->
        when (status) {
            "UP" -> up++
            "SLOW" -> slow++
            "DOWN" -> down++
        }
    }
    return uptimeFromCounts(up, slow, down)
}

private fun uptimeFromCounts(up: Int, slow: Int, down: Int): Double? {
    val den = up + slow + down
    if (den == 0) return null
    return kotlin.math.round(1000.0 * (up + slow) / den) / 10.0
}
