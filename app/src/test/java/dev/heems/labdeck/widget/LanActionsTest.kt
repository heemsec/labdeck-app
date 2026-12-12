package dev.heems.labdeck.widget

import dev.heems.labdeck.net.HostResolver
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.LanPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanActionsTest {
    @Test
    fun magicPacketIsSixFfThenTheMacSixteenTimes() {
        val mac = byteArrayOf(0x02, 0x00, 0x00, 0x00, 0x00, 0x01)
        val packet = magicPacket(mac)
        assertEquals(102, packet.size)
        assertTrue(packet.take(6).all { it == 0xFF.toByte() })
        repeat(16) { copy ->
            assertTrue(packet.copyOfRange(6 + copy * 6, 12 + copy * 6).contentEquals(mac))
        }
    }

    @Test
    fun macAcceptsColonDashAndPlainHex() {
        assertNull(parseMac("not-a-mac"))
        assertNull(parseMac("+f:00:5e:00:53:01"))
        assertNull(parseMac("+f+f+f+f+f+f"))
        assertNull(parseMac("００:00:5e:00:53:01"))
        assertNull(parseMac("٠٠:00:5e:00:53:01"))
        assertNull(parseMac("00:00-5e:00-53:01"))
        assertEquals("00:00:5e:00:53:03", normalizedMac("00-00-5E-00-53-03"))
        assertEquals("00:00:5e:00:53:07", normalizedMac("0x00005e005307"))
        val manifest = java.io.File("src/main/AndroidManifest.xml").takeIf { it.exists() }
            ?: java.io.File("app/src/main/AndroidManifest.xml")
        assertTrue(manifest.readText().contains("""<package android:name="com.limelight" />"""))
        assertTrue(parseMac("02:00:00:00:00:01")!!.contentEquals(parseMac("020000000001")))
        assertTrue(parseMac("02-00-00-00-00-01")!!.contentEquals(parseMac("02:00:00:00:00:01")))
    }

    @Test
    fun wakeRejectsABadMacAndAnOutOfRangePort() {
        assertEquals("Use a 6-byte MAC address.", validateWake("nope", "192.168.1.255", "9"))
        assertEquals("Port must be from 1 to 65535.", validateWake("02:00:00:00:00:01", "192.168.1.255", "0"))
        assertNull(validateWake("02:00:00:00:00:01", "192.168.1.255", "9"))
    }

    @Test
    fun tilesStayUnavailableUntilTheyAreConfigured() {
        assertEquals(android.service.quicksettings.Tile.STATE_UNAVAILABLE, wakeTileState(false, true).first)
        assertEquals(android.service.quicksettings.Tile.STATE_INACTIVE, wakeTileState(true, true).first)
        assertEquals(android.service.quicksettings.Tile.STATE_UNAVAILABLE, pauseTileState(false, true, true).first)
        assertEquals(android.service.quicksettings.Tile.STATE_INACTIVE, pauseTileState(true, true, true).first)
    }

    @Test
    fun adGuardPauseGoesThroughLanGate() {
        val calls = mutableListOf<String>()
        val blocked = pauseOnLan(
            gate = LanGate(policy = { LanPolicy() }, resolver = HostResolver { listOf("203.0.113.5") }),
            pageUrl = "https://adguard.example.lab/",
            durationMs = 600_000,
            user = "lab",
            pass = "secret-value",
            call = { _, _, _, _ -> calls += "called"; "Paused" },
        )
        assertTrue(calls.isEmpty())
        assertFalse(blocked.contains("secret-value"))
        val allowed = pauseOnLan(
            gate = LanGate(policy = { LanPolicy() }, resolver = HostResolver { listOf("192.168.1.20") }),
            pageUrl = "https://adguard.example.lab/",
            durationMs = 600_000,
            user = "lab",
            pass = "secret-value",
        ) { path, body, _, _ ->
            calls += "$path $body"
            "Paused"
        }
        assertEquals("/control/protection {\"enabled\":false,\"duration\":600000}", calls.single())
        assertEquals("Paused", allowed)
        assertEquals("Paused", pauseMessage(200))
        assertEquals("Check the saved login", pauseMessage(401))
        assertEquals("Couldn't pause the ad blocker", pauseMessage(500))
        assertEquals("192.168.1.255", pinnedWakeAddress(listOf("192.168.1.255"))?.hostAddress)
        assertEquals(null, pinnedWakeAddress(listOf("nas.example.lab")))
        assertTrue(cleartextLogin("https://adguard.example.lab/", emptySet(), lanAllowed = true) is CleartextLogin.Encrypted)
        assertTrue(cleartextLogin("http://adguard.example.lab/", emptySet(), lanAllowed = true) is CleartextLogin.Refuse)
        assertTrue(cleartextLogin("http://192.168.1.20/", emptySet(), lanAllowed = true) is CleartextLogin.Refuse)
        assertTrue(cleartextLogin("http://adguard.example.lab/", setOf("http://adguard.example.lab:80"), lanAllowed = true) is CleartextLogin.Warn)
        assertTrue(cleartextLogin("http://203.0.113.5/", setOf("http://203.0.113.5:80"), lanAllowed = false) is CleartextLogin.Refuse)
        val saved = encodeAdGuardLogin("https://adguard.example.lab:443", "lab", "secret-value")
        assertEquals("Check the saved login", savedLoginDecision(saved, "https://other.example.lab/", emptySet(), lanAllowed = true))
        assertEquals(null, savedLoginDecision(saved, "https://adguard.example.lab/", emptySet(), lanAllowed = true))
        val httpSaved = encodeAdGuardLogin("http://adguard.example.lab:80", "lab", "secret-value")
        assertEquals("Check the saved login", savedLoginDecision(httpSaved, "http://adguard.example.lab/", emptySet(), lanAllowed = true))
        assertEquals(null, savedLoginDecision(httpSaved, "http://adguard.example.lab/", setOf("http://adguard.example.lab:80"), lanAllowed = true))
        assertEquals("Check the saved login", savedLoginDecision(httpSaved, "http://203.0.113.5/", setOf("http://203.0.113.5:80"), lanAllowed = false))
        assertFalse(allowed.contains("secret-value"))
    }

    @Test
    fun anEditorOptInLetsThePauseSetupSave() {
        val origin = "http://adguard.example.lab:80"
        val saved = setOf(origin)
        assertTrue(httpLoginOptedIn(saved, origin))
        val kept = pauseLoginAllowlist(saved, origin, allowHttp = true)
        assertTrue(cleartextLogin("http://adguard.example.lab/", kept, lanAllowed = true) is CleartextLogin.Warn)
        val cleared = pauseLoginAllowlist(saved, origin, allowHttp = false)
        assertTrue(cleartextLogin("http://adguard.example.lab/", cleared, lanAllowed = true) is CleartextLogin.Refuse)
        assertFalse(httpLoginOptedIn(emptySet(), origin))
    }

    @Test
    fun deleteAndAnOriginChangeNameTheOptInToRemove() {
        assertEquals(
            "http://adguard.example.lab:80",
            cleartextOriginToForget("http://adguard.example.lab/control", null),
        )
        assertEquals(
            "http://adguard.example.lab:80",
            cleartextOriginToForget("http://adguard.example.lab/", "https://adguard.example.lab/"),
        )
        assertEquals(
            "http://adguard.example.lab:80",
            cleartextOriginToForget("http://adguard.example.lab/", "http://nas.example.lab/"),
        )
        assertNull(cleartextOriginToForget("http://adguard.example.lab/a", "http://adguard.example.lab/b"))
        assertNull(cleartextOriginToForget("https://adguard.example.lab/", null))
    }
}
