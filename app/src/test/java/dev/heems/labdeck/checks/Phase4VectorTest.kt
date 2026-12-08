package dev.heems.labdeck.checks

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase4VectorTest {
    @Test
    fun vectorsMatchTheReference() {
        val root = JSONObject(javaClass.classLoader!!.getResource("phase4-vectors.json")!!.readText())
        val rollup = root.getJSONArray("rollupVectors")
        val status = root.getJSONArray("statusVectors")
        val certs = root.getJSONArray("certVectors")
        val cycles = root.getJSONArray("cycleVectors")
        assertEquals(60, rollup.length() + status.length() + certs.length() + cycles.length())
        for (index in 0 until rollup.length()) checkRollup(rollup.getJSONObject(index))
        for (index in 0 until status.length()) checkStatus(status.getJSONObject(index))
        for (index in 0 until certs.length()) checkCert(certs.getJSONObject(index))
        for (index in 0 until cycles.length()) checkCycle(cycles.getJSONObject(index))
    }

    private fun checkRollup(vector: JSONObject) {
        val input = vector.getJSONObject("input")
        val samples = if (input.has("samples")) rows(input.getJSONArray("samples")) else emptyList()
        val existingHours = if (input.has("existingHourly")) hours(input.getJSONArray("existingHourly")) else emptyList()
        val existingDays = if (input.has("existingDaily")) days(input.getJSONArray("existingDaily")) else emptyList()
        val result = maintainHistory(input.getString("zone"), input.getString("now"), samples, existingHours, existingDays)
        val expected = vector.getJSONObject("expected")
        val id = vector.getString("id")
        if (expected.has("rawKept")) {
            val kept = expected.getJSONArray("rawKept")
            assertEquals(id, kept.length(), result.first.size)
            for (index in 0 until kept.length()) assertEquals("$id raw", kept.getString(index), result.first[index])
        }
        if (expected.has("hourly")) compareObjects(id, expected.getJSONArray("hourly"), result.second.map { hourMap(it) })
        if (expected.has("daily")) compareObjects(id, expected.getJSONArray("daily"), result.third.map { dayMap(it) })
    }

    private fun checkStatus(vector: JSONObject) {
        val input = vector.getJSONObject("input")
        val events = input.getJSONArray("events")
        val parsed = buildList {
            for (index in 0 until events.length()) {
                val event = events.getJSONObject(index)
                val map = mutableMapOf<String, Any?>()
                event.keys().forEach { key -> map[key] = if (event.isNull(key)) null else event.get(key) }
                add(map)
            }
        }
        val config = mutableMapOf<String, Any?>("thresholdMs" to 1000, "zone" to "America/Los_Angeles")
        if (input.has("config")) {
            val extra = input.getJSONObject("config")
            extra.keys().forEach { key ->
                val value = extra.get(key)
                config[key] = when {
                    extra.isNull(key) -> null
                    value is JSONObject -> value.keys().asSequence().associateWith { value.getString(it) }
                    else -> value
                }
            }
        }
        val steps = runStatus(parsed, config)
        val expected = vector.getJSONObject("expected").getJSONArray("steps")
        assertEquals(vector.getString("id"), expected.length(), steps.size)
        for (index in 0 until expected.length()) {
            val row = expected.getJSONObject(index)
            val id = vector.getString("id")
            assertEquals(id, row.getString("status"), steps[index].first)
            if (row.isNull("notify")) {
                assertEquals(id, null, steps[index].second)
            } else {
                val notify = row.getJSONObject("notify")
                val note = steps[index].second
                assertTrue(id, note != null)
                assertEquals(notify.getString("kind"), note!!.kind)
                assertEquals(notify.getBoolean("silent"), note.silent)
                if (notify.has("downForMs")) assertEquals(notify.getLong("downForMs"), note.downForMs)
                if (notify.has("afterFlapping")) assertEquals(notify.getBoolean("afterFlapping"), note.afterFlapping)
                if (notify.has("downTransitionsInWindow")) {
                    assertEquals(notify.getInt("downTransitionsInWindow"), note.downTransitionsInWindow)
                }
            }
        }
    }

    private fun checkCert(vector: JSONObject) {
        val input = vector.getJSONObject("input")
        val last = if (input.has("lastNotified")) input.getJSONObject("lastNotified") else null
        val quiet = if (input.has("quietHours")) input.getJSONObject("quietHours") else null
        val result = certAlert(
            input.getString("now"),
            input.getString("notAfter"),
            input.optString("zone", "America/Los_Angeles"),
            last?.optString("localDate"),
            last?.optString("level"),
            if (quiet == null) null else mapOf("start" to quiet.getString("start"), "end" to quiet.getString("end")),
        )
        val expected = vector.getJSONObject("expected")
        assertEquals(vector.getString("id"), expected.getString("level"), result.first)
        assertEquals(vector.getString("id"), expected.getBoolean("notify"), result.second)
        if (expected.has("silent")) assertEquals(vector.getString("id"), expected.getBoolean("silent"), result.third)
    }

    private fun checkCycle(vector: JSONObject) {
        val notes = vector.getJSONObject("input").getJSONArray("notifications")
        val list = List(notes.length()) { notes.getJSONObject(it).getString("kind") }
        val (summary, count) = cycleSummary(list)
        val expected = vector.getJSONObject("expected")
        val wanted = if (expected.isNull("summary")) null else expected.getString("summary")
        assertEquals(vector.getString("id"), wanted, summary)
        assertEquals(vector.getString("id"), expected.getInt("alertingCount"), count)
    }

    private fun compareObjects(id: String, expected: JSONArray, actual: List<Map<String, Any?>>) {
        assertEquals(id, expected.length(), actual.size)
        for (index in 0 until expected.length()) {
            val row = expected.getJSONObject(index)
            val got = actual[index]
            row.keys().forEach { key ->
                val wanted = if (row.isNull(key)) null else row.get(key)
                assertEquals("$id $key", text(wanted), text(got[key]))
            }
        }
    }

    private fun text(value: Any?): String? = when (value) {
        null, JSONObject.NULL -> null
        is Number -> if (value.toDouble() == value.toLong().toDouble()) value.toLong().toString() else value.toString()
        else -> value.toString()
    }

    private fun rows(array: JSONArray) = List(array.length()) { index ->
        val row = array.getJSONArray(index)
        List(row.length()) { row.get(it).toString() }
    }

    private fun hours(array: JSONArray) = List(array.length()) { index ->
        val row = array.getJSONObject(index)
        HourBucket(
            hourStartUtc = row.getString("hourStartUtc"),
            localStart = row.optString("localStart"),
            nTotal = row.optInt("nTotal"),
            nUp = row.optInt("nUp"),
            nSlow = row.optInt("nSlow"),
            nDown = row.optInt("nDown"),
            nUnknown = row.optInt("nUnknown"),
            nFail = row.optInt("nFail"),
            latN = row.optInt("latN"),
            latSum = row.optLong("latSum"),
            latMin = if (row.has("latMin") && !row.isNull("latMin")) row.getLong("latMin") else null,
            latMax = if (row.has("latMax") && !row.isNull("latMax")) row.getLong("latMax") else null,
            uptimeNum = row.optInt("uptimeNum"),
            uptimeDen = row.optInt("uptimeDen"),
            uptimePct = if (row.has("uptimePct") && !row.isNull("uptimePct")) row.getDouble("uptimePct") else null,
            barStatus = row.optString("barStatus"),
        )
    }

    private fun days(array: JSONArray) = List(array.length()) { index ->
        val row = array.getJSONObject(index)
        DayBucket(
            localDate = row.getString("localDate"),
            zoneId = row.optString("zoneId"),
            dayStartUtc = row.optString("dayStartUtc"),
            dayEndUtc = row.optString("dayEndUtc"),
            hoursInDay = row.optLong("hoursInDay"),
            hoursCovered = row.optInt("hoursCovered"),
            nTotal = row.optInt("nTotal"),
            nUp = row.optInt("nUp"),
            nSlow = row.optInt("nSlow"),
            nDown = row.optInt("nDown"),
            nUnknown = row.optInt("nUnknown"),
            nFail = row.optInt("nFail"),
            latN = row.optInt("latN"),
            latSum = row.optLong("latSum"),
            latMin = if (row.has("latMin") && !row.isNull("latMin")) row.getLong("latMin") else null,
            latMax = if (row.has("latMax") && !row.isNull("latMax")) row.getLong("latMax") else null,
            uptimeNum = row.optInt("uptimeNum"),
            uptimeDen = row.optInt("uptimeDen"),
            uptimePct = if (row.has("uptimePct") && !row.isNull("uptimePct")) row.getDouble("uptimePct") else null,
            barStatus = row.optString("barStatus"),
        )
    }

    private fun hourMap(hour: HourBucket) = mapOf(
        "hourStartUtc" to hour.hourStartUtc,
        "localStart" to hour.localStart,
        "nTotal" to hour.nTotal,
        "nUp" to hour.nUp,
        "nSlow" to hour.nSlow,
        "nDown" to hour.nDown,
        "nUnknown" to hour.nUnknown,
        "nFail" to hour.nFail,
        "latN" to hour.latN,
        "latSum" to hour.latSum,
        "latMin" to hour.latMin,
        "latMax" to hour.latMax,
        "uptimeNum" to hour.uptimeNum,
        "uptimeDen" to hour.uptimeDen,
        "uptimePct" to hour.uptimePct,
        "barStatus" to hour.barStatus,
    )

    private fun dayMap(day: DayBucket) = mapOf(
        "localDate" to day.localDate,
        "zoneId" to day.zoneId,
        "dayStartUtc" to day.dayStartUtc,
        "dayEndUtc" to day.dayEndUtc,
        "hoursInDay" to day.hoursInDay,
        "hoursCovered" to day.hoursCovered,
        "nTotal" to day.nTotal,
        "nUp" to day.nUp,
        "nSlow" to day.nSlow,
        "nDown" to day.nDown,
        "nUnknown" to day.nUnknown,
        "nFail" to day.nFail,
        "latN" to day.latN,
        "latSum" to day.latSum,
        "latMin" to day.latMin,
        "latMax" to day.latMax,
        "uptimeNum" to day.uptimeNum,
        "uptimeDen" to day.uptimeDen,
        "uptimePct" to day.uptimePct,
        "barStatus" to day.barStatus,
    )
}
