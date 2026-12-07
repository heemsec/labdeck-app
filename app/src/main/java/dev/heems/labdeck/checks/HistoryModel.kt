package dev.heems.labdeck.checks

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private const val HOUR = 3_600_000L
private const val DAY = 86_400_000L
private const val RAW_DAYS = 7L
private const val HOURLY_DAYS = 90L
private const val DAILY_DAYS = 400L
private const val FLAP_WINDOW = 60 * 60_000L

data class HistorySample(val ts: Long, val outcome: String, val status: String, val latencyMs: Long?)

data class HourBucket(
    val hourStartUtc: String,
    val localStart: String,
    val nTotal: Int,
    val nUp: Int,
    val nSlow: Int,
    val nDown: Int,
    val nUnknown: Int,
    val nFail: Int,
    val latN: Int,
    val latSum: Long,
    val latMin: Long?,
    val latMax: Long?,
    val uptimeNum: Int,
    val uptimeDen: Int,
    val uptimePct: Double?,
    val barStatus: String,
)

data class DayBucket(
    val localDate: String,
    val zoneId: String,
    val dayStartUtc: String,
    val dayEndUtc: String,
    val hoursInDay: Long,
    val hoursCovered: Int,
    val nTotal: Int,
    val nUp: Int,
    val nSlow: Int,
    val nDown: Int,
    val nUnknown: Int,
    val nFail: Int,
    val latN: Int,
    val latSum: Long,
    val latMin: Long?,
    val latMax: Long?,
    val uptimeNum: Int,
    val uptimeDen: Int,
    val uptimePct: Double?,
    val barStatus: String,
)

fun isoUtc(ms: Long): String {
    val text = Instant.ofEpochMilli(ms).toString()
    return if (text.endsWith(".000Z")) text.removeSuffix(".000Z") + "Z" else text
}

fun epochMs(iso: String): Long = Instant.parse(normalizeIso(iso)).toEpochMilli()

private fun normalizeIso(iso: String): String {
    val text = iso.trim()
    if (!text.endsWith("Z")) return text
    val body = text.removeSuffix("Z")
    if (!body.contains('.')) return body + "Z"
    val fraction = body.substringAfter('.')
    return body.substringBefore('.') + "." + fraction.padEnd(3, '0').take(3) + "Z"
}

fun barStatus(up: Int, slow: Int, down: Int): String {
    if (down > 0) return "DOWN"
    val ok = up + slow
    if (ok == 0) return "UNKNOWN"
    return if (slow * 2 > ok) "SLOW" else "UP"
}

fun historyRawCutoff(now: Long, rawDays: Long = RAW_DAYS): Long {
    val base = now - rawDays * DAY
    return base - base % HOUR
}

fun historyHourlyFloor(now: Long, zone: ZoneId): Long {
    val date = Instant.ofEpochMilli(now - HOURLY_DAYS * DAY).atZone(zone).toLocalDate()
    return date.atStartOfDay(zone).toInstant().toEpochMilli()
}

fun historyDailyCutoff(now: Long, zone: ZoneId): LocalDate =
    Instant.ofEpochMilli(now - DAILY_DAYS * DAY).atZone(zone).toLocalDate()

fun maintainHistory(
    zone: String,
    nowIso: String,
    samples: List<List<String>>,
    existingHourly: List<HourBucket> = emptyList(),
    existingDaily: List<DayBucket> = emptyList(),
    rawDays: Long = RAW_DAYS,
): Triple<List<String>, List<HourBucket>, List<DayBucket>> {
    val zoneId = ZoneId.of(zone)
    val now = epochMs(nowIso)
    val raw = linkedMapOf<Long, HistorySample>()
    samples.forEach { row ->
        val ts = epochMs(row[0])
        raw.putIfAbsent(
            ts,
            HistorySample(ts, row[1], row[2], row.getOrNull(3)?.toLongOrNull()),
        )
    }
    val hourly = existingHourly.associateBy { epochMs(it.hourStartUtc) }.toMutableMap()
    raw.values.groupBy { it.ts - it.ts % HOUR }.forEach { (start, rows) ->
        if (start + HOUR <= now) hourly[start] = aggregateHour(start, rows.sortedBy { it.ts }, zoneId)
    }
    val daily = existingDaily.associateBy { it.localDate }.toMutableMap()
    hourly.entries.groupBy { localDate(it.key, zoneId) }.forEach { (date, rows) ->
        if (dayBounds(date, zoneId).second <= now) {
            daily[date.toString()] = aggregateDay(date, rows.map { it.value }.sortedBy { it.hourStartUtc }, zone)
        }
    }
    val rawCut = historyRawCutoff(now, rawDays)
    val hourlyCut = localDate(now - HOURLY_DAYS * DAY, zoneId)
    val dailyCut = historyDailyCutoff(now, zoneId)
    val kept = raw.keys.filter { it >= rawCut }.sorted().map { isoUtc(it) }
    val hours = hourly.filterKeys { localDate(it, zoneId) >= hourlyCut }.toSortedMap().values.toList()
    val days = daily.filterKeys { LocalDate.parse(it) >= dailyCut }.toSortedMap().values.toList()
    return Triple(kept, hours, days)
}

private fun aggregateHour(start: Long, samples: List<HistorySample>, zone: ZoneId): HourBucket {
    var up = 0
    var slow = 0
    var down = 0
    var unknown = 0
    var fail = 0
    var latN = 0
    var latSum = 0L
    var latMin: Long? = null
    var latMax: Long? = null
    samples.forEach { sample ->
        when (sample.status) {
            "UP" -> up++
            "SLOW" -> slow++
            "DOWN" -> down++
            else -> unknown++
        }
        if (sample.outcome == "FAIL") fail++
        if (sample.outcome == "OK") {
            val latency = sample.latencyMs ?: 0
            latN++
            latSum += latency
            latMin = latMin?.let { minOf(it, latency) } ?: latency
            latMax = latMax?.let { maxOf(it, latency) } ?: latency
        }
    }
    val finished = finish(up, slow, down)
    return HourBucket(
        isoUtc(start), localIso(start, zone), samples.size, up, slow, down, unknown, fail,
        latN, latSum, latMin, latMax, finished.first, finished.second, finished.third, barStatus(up, slow, down),
    )
}

private fun aggregateDay(date: LocalDate, hours: List<HourBucket>, zone: String): DayBucket {
    val (start, end) = dayBounds(date, ZoneId.of(zone))
    val up = hours.sumOf { it.nUp }
    val slow = hours.sumOf { it.nSlow }
    val down = hours.sumOf { it.nDown }
    val finished = finish(up, slow, down)
    val mins = hours.mapNotNull { it.latMin }
    val maxs = hours.mapNotNull { it.latMax }
    return DayBucket(
        date.toString(), zone, isoUtc(start), isoUtc(end), (end - start) / HOUR, hours.size,
        hours.sumOf { it.nTotal }, up, slow, down, hours.sumOf { it.nUnknown }, hours.sumOf { it.nFail },
        hours.sumOf { it.latN }, hours.sumOf { it.latSum }, mins.minOrNull(), maxs.maxOrNull(),
        finished.first, finished.second, finished.third, barStatus(up, slow, down),
    )
}

private fun finish(up: Int, slow: Int, down: Int): Triple<Int, Int, Double?> {
    val num = up + slow
    val den = num + down
    val pct = if (den == 0) null else kotlin.math.round(100.0 * num / den * 100.0) / 100.0
    return Triple(num, den, pct)
}

private fun localDate(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

private fun localIso(ms: Long, zone: ZoneId): String =
    ZonedDateTime.ofInstant(Instant.ofEpochMilli(ms), zone).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX"))

private fun dayBounds(date: LocalDate, zone: ZoneId): Pair<Long, Long> {
    val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return start to end
}

data class AlertState(
    var status: String = "UNKNOWN",
    var fails: Int = 0,
    var firstFailAt: Long? = null,
    var downSince: Long? = null,
    var alertOpen: Boolean = false,
    var downTransitions: MutableList<Long> = mutableListOf(),
    var flapping: Boolean = false,
    var muted: Boolean = false,
)

data class AlertNote(
    val kind: String,
    val silent: Boolean,
    val downForMs: Long? = null,
    val afterFlapping: Boolean? = null,
    val downTransitionsInWindow: Int? = null,
)

fun runStatus(events: List<Map<String, Any?>>, config: Map<String, Any?>, initial: AlertState = AlertState()): List<Pair<String, AlertNote?>> {
    val state = initial
    return events.map { event ->
        val note = advanceAlert(state, event, config)
        state.status to note
    }
}

fun advanceAlert(state: AlertState, event: Map<String, Any?>, config: Map<String, Any?>): AlertNote? {
    val threshold = (config["thresholdMs"] as? Number)?.toLong() ?: 1000L
    val zone = config["zone"] as? String ?: "America/Los_Angeles"
    val quiet = config["quietHours"] as? Map<*, *>
    return stepAlert(state, event, threshold, zone, quiet)
}

fun zoneLocalDate(ms: Long, zone: String): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.of(zone)).toLocalDate().toString()

private fun stepAlert(state: AlertState, event: Map<String, Any?>, threshold: Long, zone: String, quiet: Map<*, *>?): AlertNote? {
    val t = epochMs(event["t"] as String)
    fun emit(kind: String, downForMs: Long? = null, afterFlapping: Boolean? = null, count: Int? = null): AlertNote? {
        if (state.muted) return null
        state.alertOpen = kind == "DOWN" || kind == "FLAPPING"
        return AlertNote(kind, inQuiet(t, zone, quiet), downForMs, afterFlapping, count)
    }
    if (event.containsKey("event")) {
        when (event["event"]) {
            "RESTART" -> if (event["stateKept"] == false) {
                state.status = "UNKNOWN"
                state.fails = 0
                state.firstFailAt = null
                state.downSince = null
                state.alertOpen = false
                state.downTransitions.clear()
                state.flapping = false
                state.muted = false
            }
            "MUTE" -> {
                state.muted = true
                state.alertOpen = false
            }
            "UNMUTE" -> state.muted = false
        }
        return null
    }
    val check = event["check"] as String
    if (check == "AWAY") {
        state.status = "UNKNOWN"
        state.fails = 0
        state.firstFailAt = null
        return null
    }
    state.downTransitions.removeAll { t - it >= FLAP_WINDOW }
    val exiting = state.flapping && state.downTransitions.isEmpty()
    if (exiting) state.flapping = false
    if (check == "OK") {
        val latency = (event["latencyMs"] as Number).toLong()
        state.status = if (latency > threshold) "SLOW" else "UP"
        state.fails = 0
        state.firstFailAt = null
        val note = if (!state.flapping && state.alertOpen) {
            if (exiting) emit("RECOVERED", afterFlapping = true) else emit("RECOVERED", downForMs = t - (state.downSince ?: t))
        } else {
            null
        }
        if (note?.kind == "RECOVERED") state.alertOpen = false
        state.downSince = null
        return note
    }
    state.fails += 1
    if (state.firstFailAt == null) state.firstFailAt = t
    if (state.fails < 2) return null
    val newly = state.status != "DOWN"
    state.status = "DOWN"
    if (newly) {
        if (!(state.alertOpen && state.downSince != null)) state.downSince = state.firstFailAt
        state.downTransitions += t
        if (!state.flapping && state.downTransitions.size >= 3) {
            state.flapping = true
            return emit("FLAPPING", count = state.downTransitions.size)
        }
    }
    if (state.downSince == null) state.downSince = state.firstFailAt
    if (state.flapping) return null
    if (exiting && state.alertOpen) return emit("DOWN", afterFlapping = true)
    if (!state.alertOpen && newly) return emit("DOWN")
    return null
}

private fun inQuiet(t: Long, zone: String, quiet: Map<*, *>?): Boolean {
    if (quiet == null) return false
    val start = quietMinutes(quiet["start"]) ?: return false
    val end = quietMinutes(quiet["end"]) ?: return false
    val time = Instant.ofEpochMilli(t).atZone(ZoneId.of(zone)).toLocalTime()
    val minute = time.hour * 60 + time.minute
    if (start == end) return false
    return if (start < end) minute in start until end else minute >= start || minute < end
}

/** Minutes since midnight, or null when the stored value is blank or not a clock time. */
fun quietMinutes(value: Any?): Int? = when (value) {
    is Number -> value.toInt().takeIf { it in 0..1439 }
    is String -> parseQuietClock(value)
    else -> null
}

fun parseQuietClock(text: String?): Int? {
    val trimmed = text?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    trimmed.toIntOrNull()?.let { if (it in 0..1439) return it }
    val parsed = runCatching {
        LocalTime.parse(trimmed, java.time.format.DateTimeFormatter.ofPattern("H:mm"))
    }.getOrNull() ?: return null
    return parsed.hour * 60 + parsed.minute
}

fun formatQuietMinutes(minutes: Int?): String? {
    val value = minutes?.takeIf { it in 0..1439 } ?: return null
    return "%02d:%02d".format(value / 60, value % 60)
}

fun certAlert(
    nowIso: String,
    notAfterIso: String,
    zone: String,
    lastDate: String?,
    lastLevel: String?,
    quiet: Map<String, String>?,
): Triple<String, Boolean, Boolean?> {
    val now = epochMs(nowIso)
    val left = epochMs(notAfterIso) - now
    val level = when {
        left <= 0 -> "EXPIRED"
        left <= 3 * DAY -> "CRITICAL"
        left <= 14 * DAY -> "WARNING"
        else -> "NONE"
    }
    val rank = mapOf("NONE" to 0, "WARNING" to 1, "CRITICAL" to 2, "EXPIRED" to 3)
    var notify = level != "NONE"
    if (notify && lastDate != null && lastLevel != null) {
        val sameDay = lastDate == Instant.ofEpochMilli(now).atZone(ZoneId.of(zone)).toLocalDate().toString()
        if (sameDay && rank.getValue(level) <= rank.getValue(lastLevel)) notify = false
    }
    val silent = if (notify) inQuiet(now, zone, quiet) else null
    return Triple(level, notify, silent)
}

fun cycleSummary(kinds: List<String>): Pair<String?, Int> {
    if (kinds.size < 2) return null to kinds.size
    val downs = kinds.count { it == "DOWN" || it == "FLAPPING" }
    val ups = kinds.count { it == "RECOVERED" }
    val parts = mutableListOf<String>()
    if (downs > 0) parts += "$downs service${if (downs == 1) "" else "s"} down"
    if (ups > 0) parts += "$ups back up"
    return parts.joinToString(", ") to 1
}
