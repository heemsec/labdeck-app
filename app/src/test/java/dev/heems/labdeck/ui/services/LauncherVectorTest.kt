package dev.heems.labdeck.ui.services

import dev.heems.labdeck.net.externalOpenAllowed
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LauncherVectorTest {
    private val marks = mapOf(
        "grafana" to true,
        "proxmox" to true,
        "pi-hole" to true,
        "home-assistant" to true,
        "adguard-home" to true,
        "uptime-kuma" to true,
        "nginx-proxy-manager" to true,
        "moonlight" to false,
    )

    @Test
    fun allLauncherVectorsMatch() {
        val root = JSONObject(javaClass.classLoader!!.getResource("launcher-vectors.json")!!.readText())
        val vectors = root.getJSONArray("vectors")
        assertEquals(113, root.getJSONObject("_meta").getInt("count"))
        assertEquals(113, vectors.length())
        val fixture = services(root.getJSONObject("_meta").getJSONArray("searchFixture"))
        var external = 0
        for (index in 0 until vectors.length()) {
            val vector = vectors.getJSONObject(index)
            when (vector.getString("kind")) {
                "grid" -> checkGrid(vector)
                "pane" -> checkPane(vector)
                "search" -> checkSearch(vector, fixture)
                "icon" -> checkIcon(vector)
                "monogram" -> assertEquals(vector.getString("id"), vector.getString("expected"), monogramOf(vector.getJSONObject("input").getString("name")))
                "freshness" -> {
                    val age = vector.getJSONObject("input").opt("ageMs")
                    val value = if (age == null || age == JSONObject.NULL) null else (age as Number).toLong()
                    assertEquals(vector.getString("id"), vector.getString("expected"), freshnessOf(value))
                }
                "shortcuts" -> checkShortcuts(vector)
                "widget" -> checkWidget(vector)
                "external-open" -> {
                    external++
                    assertEquals(vector.getString("id"), vector.getBoolean("expected"), externalOpenAllowed(vector.getJSONObject("input").getString("url")))
                }
            }
        }
        assertEquals(25, external)
    }

    private fun checkGrid(vector: JSONObject) {
        val input = vector.getJSONObject("input")
        val actual = gridLayout(input.getDouble("paneWidthDp"), input.getDouble("fontScale"), input.getString("mode"))
        val expected = vector.getJSONObject("expected")
        assertEquals(vector.getString("id"), expected.getString("kind"), actual["kind"])
        assertEquals(vector.getString("id"), expected.getInt("columns"), actual["columns"])
        close(vector.getString("id"), expected.getDouble("cellWidthDp"), actual["cellWidthDp"] as Double)
    }

    private fun checkPane(vector: JSONObject) {
        val input = vector.getJSONObject("input")
        val actual = paneLayout(input.getDouble("windowWidthDp"), input.getDouble("windowHeightDp"), input.optBoolean("tabletop"))
        val expected = vector.getJSONObject("expected")
        assertEquals(vector.getString("id"), expected.getBoolean("twoPane"), actual["twoPane"])
        assertEquals(vector.getString("id"), expected.getString("nav"), actual["nav"])
        close(vector.getString("id"), expected.getDouble("launcherPaneDp"), (actual["launcherPaneDp"] as Number).toDouble())
    }

    private fun checkSearch(vector: JSONObject, fixture: List<SearchService>) {
        val hits = searchServices(fixture, vector.getJSONObject("input").getString("query"))
        val expected = vector.getJSONArray("expected")
        assertEquals(vector.getString("id"), expected.length(), hits.size)
        for (index in 0 until expected.length()) {
            val row = expected.getJSONArray(index)
            close(vector.getString("id"), row.getDouble(0), hits[index].first)
            assertEquals(vector.getString("id"), row.getString(1), hits[index].second)
        }
    }

    private fun checkIcon(vector: JSONObject) {
        val input = vector.getJSONObject("input")
        val actual = iconSource(
            input.getBoolean("user_icon"),
            if (input.isNull("icon_key")) null else input.getString("icon_key"),
            marks,
            input.getString("integration"),
            input.getBoolean("favicon_present"),
            input.getBoolean("favicon_host_matches"),
            input.getString("name"),
        )
        assertEquals(vector.getString("id"), vector.getString("expected"), actual)
    }

    private fun checkShortcuts(vector: JSONObject) {
        val input = vector.getJSONObject("input")
        val favorites = pairs(input.getJSONArray("favorites"))
        val actual = selectShortcuts(favorites, input.getInt("maxCountPerActivity"), input.getInt("staticCount"))
        val expected = vector.getJSONArray("expected")
        assertEquals(vector.getString("id"), expected.length(), actual.size)
        for (index in 0 until expected.length()) {
            val row = expected.getJSONArray(index)
            assertEquals(row.getString(0), actual[index].first)
            assertEquals(row.getInt(1), actual[index].second)
        }
    }

    private fun checkWidget(vector: JSONObject) {
        val input = vector.getJSONObject("input")
        val rows = input.getJSONArray("services")
        val services = List(rows.length()) { index ->
            val row = rows.getJSONArray(index)
            WidgetService(row.getString(0), if (row.isNull(1)) null else row.getInt(1), row.getString(2), row.getInt(3))
        }
        assertEquals(vector.getJSONArray("expected").toList(), widgetSelect(services, input.getInt("n")))
    }

    private fun services(array: JSONArray) = List(array.length()) { index ->
        val row = array.getJSONObject(index)
        val tags = row.optJSONArray("tags")
        SearchService(
            row.getString("id"),
            row.getString("name"),
            row.getString("group"),
            row.optString("host"),
            if (tags == null) emptyList() else List(tags.length()) { tags.getString(it) },
            row.optBoolean("favorite"),
            if (row.isNull("lastOpened")) null else row.getLong("lastOpened"),
        )
    }

    private fun pairs(array: JSONArray) = List(array.length()) { index ->
        val row = array.getJSONArray(index)
        row.getString(0) to row.getInt(1)
    }

    private fun JSONArray.toList() = List(length()) { getString(it) }
    private fun close(id: String, expected: Double, actual: Double) {
        if (abs(expected - actual) > 0.05) assertEquals(id, expected, actual, 0.05)
    }
}
