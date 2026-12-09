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
            call = { _, _, _, _ -> calls += "called" },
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
        }
        assertEquals("/control/protection {\"enabled\":false,\"duration\":600000}", calls.single())
        assertEquals("Paused", allowed)
        assertFalse(allowed.contains("secret-value"))
    }
}
