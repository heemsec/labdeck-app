package dev.heems.labdeck.tools

import dev.heems.labdeck.data.BlockedLog
import dev.heems.labdeck.data.BlockedRequestEntity
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.security.SessionLock
import dev.heems.labdeck.widget.magicPacket
import dev.heems.labdeck.widget.parseMac
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase7ToolsTest {
    @Test
    fun publicHostNeverBecomesAConnectAddress() {
        assertTrue(ToolGate(LanGate()).vet("https://example.com/") is ToolTarget.Blocked)
    }

    @Test
    fun lanNameKeepsTheApprovedAddresses() {
        val target = ToolGate(LanGate(resolver = { listOf("192.168.1.20") })).vet("nas.lab") as ToolTarget.Ok
        assertEquals(listOf("192.168.1.20"), target.connectIps)
    }

    @Test
    fun limiterRejectsASecondCallInsideTheGap() {
        var now = 1_000L
        val limiter = ToolLimiter { now }
        assertTrue(limiter.allow("ping", 5_000))
        now = 2_000
        assertFalse(limiter.allow("ping", 5_000))
    }

    @Test
    fun scanStaysInsideOneSlash24() {
        val hosts = scanHosts("192.168.1.40", 16)
        assertEquals(254, hosts.size)
        assertEquals("192.168.1.1", hosts.first())
        assertEquals("192.168.1.254", hosts.last())
    }

    @Test
    fun directedBroadcastUsesTheSubnetMask() {
        assertEquals("192.168.1.255", directedBroadcast("192.168.1.40", 24))
        assertEquals("192.168.255.255", directedBroadcast("192.168.1.40", 16))
    }

    @Test
    fun portListRejectsAWideRange() {
        assertNull(parsePorts("1-100"))
        assertEquals(listOf(80, 443), parsePorts("80,443"))
    }

    @Test
    fun dnsQuestionRoundTrips() {
        assertEquals("nas.lab", DnsCodec.questionName(DnsCodec.query("nas.lab", 1, 0x1234)))
    }

    @Test
    fun icmpReplyMustCarryTheSequenceAndCookie() {
        val cookie = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        val packet = icmpEcho(7, cookie)
        assertTrue(icmpEchoMatches(packet, 7, cookie))
        assertFalse(icmpEchoMatches(packet, 8, cookie))
    }

    @Test
    fun magicPacketIsTheExistingBuilder() {
        val mac = parseMac("00:00:5E:00:53:01")!!
        assertEquals(102, magicPacket(mac).size)
    }

    @Test
    fun lockStartsLockedAndOpensInsideTheTimeout() {
        SessionLock.resetForTest()
        SessionLock.enabledNow = { true }
        SessionLock.timeoutNow = { 5 * 60_000L }
        assertTrue(SessionLock.blocks(0))
        SessionLock.unlock()
        SessionLock.onStop(0)
        SessionLock.onStart(60_000)
        assertFalse(SessionLock.blocks(60_000))
        SessionLock.onStop(60_000)
        SessionLock.onStart(60_000 + 5 * 60_000)
        assertTrue(SessionLock.blocks(60_000 + 5 * 60_000))
        SessionLock.unlock()
        SessionLock.onScreenOff()
        assertTrue(SessionLock.blocks(0))
        SessionLock.resetForTest()
    }

    @Test
    fun blockedLogDropsUrlsAndCapsTheList() {
        assertEquals("nas.lab", BlockedLog.hostOnly("https://user:secret@nas.lab/path?token=1"))
        assertEquals("nas.lab", BlockedLog.hostOnly("nas.lab"))
        val now = 1_000_000_000_000L
        val rows = (0 until 5_010).map {
            BlockedRequestEntity(timestamp = now - it, host = "nas.lab", port = 443, reasonCode = "BLOCKED", source = "tool")
        }
        assertEquals(5_000, BlockedLog.retain(rows, now).size)
    }
}
