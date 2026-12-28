package dev.heems.labdeck.discovery

import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.integrations.kuma.parseStatusMonitors
import dev.heems.labdeck.integrations.npm.parseProxyHosts
import dev.heems.labdeck.integrations.proxmox.parseLxcAddresses
import dev.heems.labdeck.integrations.proxmox.parseQemuAgentAddresses
import dev.heems.labdeck.integrations.proxmox.usableGuestAddress
import dev.heems.labdeck.tools.ToolsDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceDiscoveryTest {
    @Test
    fun distinctivePortsFillNameGroupAndIcon() {
        val proxmox = KnownServices.match(8006, null)!!
        assertEquals("Proxmox", proxmox.name)
        assertEquals("Server", proxmox.groupName)
        assertEquals("proxmox", proxmox.iconKey)
        val ha = KnownServices.match(8123, null)!!
        assertEquals("Home Assistant", ha.name)
        assertEquals("home-assistant", ha.iconKey)
        assertEquals("Plex", KnownServices.match(32400, null)!!.name)
        assertEquals("Jellyfin", KnownServices.match(8096, null)!!.name)
        assertEquals("Uptime Kuma", KnownServices.match(3001, null)!!.name)
        assertEquals("Nginx Proxy Manager", KnownServices.match(81, null)!!.name)
    }

    @Test
    fun port80NeedsAPageHintBeforeNamingAdGuardOrPiHole() {
        assertNull(KnownServices.match(80, null))
        assertEquals("Pi-hole", KnownServices.match(80, HttpHint(200, title = "Pi-hole"))!!.name)
        assertEquals("AdGuard Home", KnownServices.match(80, HttpHint(200, title = "AdGuard Home"))!!.name)
        assertNull(KnownServices.match(3000, HttpHint(200, title = "Grafana")))
    }

    @Test
    fun discoveredUrlUsesTheAddressThatAnswered() {
        val candidate = candidateFromKnown("192.168.1.10", 8006, KnownServices.match(8006, null), DiscoverySource.LAN, false, "Port 8006 answered.")
        assertEquals("https://192.168.1.10:8006/", candidate.url)
        assertEquals("http://192.168.1.20:8123/", candidateFromKnown("192.168.1.20", 8123, KnownServices.match(8123, null), DiscoverySource.LAN, false, "").url)
        assertFalse(candidate.url.contains("example.com"))
    }

    @Test
    fun savedHostAndPortAreTreatedAsDuplicates() {
        val saved = listOf(ServiceEntity("1", "HA", "Home", "http://192.168.1.20:8123/", "home-assistant", "HTTP"))
        val found = candidateFromKnown("192.168.1.20", 8123, KnownServices.match(8123, null), DiscoverySource.LAN, false, "")
        val other = candidateFromKnown("192.168.1.21", 8123, KnownServices.match(8123, null), DiscoverySource.LAN, false, "")
        val marked = markDuplicates(listOf(found, other), saved)
        assertTrue(marked[0].duplicate)
        assertFalse(marked[1].duplicate)
    }

    @Test
    fun sampleDiscoveryUsesPlaceholdersAndDoesNotClaimANetworkRun() {
        val report = sampleLanDiscovery()
        assertTrue(report.sample)
        assertFalse(report.ranNetwork)
        assertTrue(report.candidates.all { it.url.contains("192.168.1.") })
        assertTrue(report.headline.contains("Sample"))
        assertTrue(report.candidates.any { it.iconKey == "proxmox" })
        assertTrue(report.candidates.any { it.iconKey == "pi-hole" })
    }

    @Test
    fun sampleImportDoesNotInventMissingAddresses() {
        val report = sampleImport(DiscoverySource.PROXMOX)
        assertTrue(report.sample)
        assertFalse(report.ranNetwork)
        assertTrue(report.candidates.any { it.missingAddress && it.url.isBlank() })
        assertTrue(report.skipped.isNotEmpty())
    }

    @Test
    fun scanPortsFollowToolsDefaults() {
        val ports = ToolsDefaults.FALLBACK.scanPorts()
        assertTrue(ports.containsAll(listOf(80, 443, 22, 8006, 8123, 32400, 81, 3001, 8096)))
        assertFalse(ports.contains(9))
    }

    @Test
    fun proxmoxGuestParsersKeepOnlyUsableAddresses() {
        val lxc = parseLxcAddresses("""{"data":[{"inet":"192.168.1.40/24"},{"inet":"127.0.0.1/8"}]}""")
        assertEquals(listOf("192.168.1.40"), lxc)
        val qemu = parseQemuAgentAddresses(
            """{"data":{"result":[{"ip-addresses":[{"ip-address":"192.168.1.41","ip-address-type":"ipv4"},{"ip-address":"127.0.0.1"}]}]}}""",
        )
        assertEquals(listOf("192.168.1.41"), qemu)
        assertFalse(usableGuestAddress("169.254.1.1"))
    }

    @Test
    fun ipv6LiteralsAreBracketedInServiceUrls() {
        assertEquals("http://[fd12:3456:789a:1::40]/", httpUrlForAddress("fd12:3456:789a:1::40"))
        assertEquals("https://[fd12:3456:789a:1::10]:8006/", serviceUrl("fd12:3456:789a:1::10", 8006, https = true))
        assertTrue(isIpv6Literal("fd12:3456:789a:1::20"))
        assertFalse(isIpv4Literal("fd12:3456:789a:1::20"))
    }

    @Test
    fun duplicateCandidatesInOneResultKeepTheFirstAddress() {
        val first = candidateFromUrl("Home Assistant", "http://192.168.1.20:8123/", DiscoverySource.UPTIME_KUMA, false, "first")!!
        val second = candidateFromUrl("HA again", "http://192.168.1.20:8123/", DiscoverySource.UPTIME_KUMA, false, "second")!!
        val unique = dedupeCandidates(listOf(first, second))
        assertEquals(1, unique.size)
        assertEquals("Home Assistant", unique.single().name)
    }

    @Test
    fun repeatedConfirmDoesNotAddTheSameServiceTwice() = kotlinx.coroutines.runBlocking {
        val candidate = candidateFromKnown("192.168.1.20", 8123, KnownServices.match(8123, null), DiscoverySource.LAN, false, "")
        val report = DiscoveryReport(false, true, false, DiscoverySource.LAN, "Review", listOf(candidate))
        val saved = mutableListOf<ServiceEntity>()
        val first = confirmDiscoveryAdd(report, setOf(candidate.key), saved) { item ->
            saved += discoveredService(item)
            true
        }
        assertEquals(1, first.added)
        assertTrue(first.report.candidates.single().duplicate)
        assertTrue(first.selected.isEmpty())
        val second = confirmDiscoveryAdd(first.report, setOf(candidate.key), saved) { item ->
            saved += discoveredService(item)
            true
        }
        assertEquals(0, second.added)
        assertEquals(1, saved.size)
        assertTrue(second.report.candidates.single().duplicate)
    }

    @Test
    fun npmAndKumaParsersReadListedAddressesOnly() {
        val hosts = parseProxyHosts(
            """[{"domain_names":["jellyfin.example.lab"],"forward_scheme":"http","forward_host":"192.168.1.40","forward_port":8096,"ssl_forced":true,"enabled":true}]""",
        )!!
        assertEquals(listOf("jellyfin.example.lab"), hosts.single().names)
        assertEquals("192.168.1.40", hosts.single().forwardHost)
        val monitors = parseStatusMonitors(
            """{"publicGroupList":[{"monitorList":[{"name":"Home Assistant","url":"http://192.168.1.20:8123/"},{"name":"NAS"}]}]}""",
        )!!
        assertEquals("http://192.168.1.20:8123/", monitors[0].url)
        assertNull(monitors[1].url)
    }
}
