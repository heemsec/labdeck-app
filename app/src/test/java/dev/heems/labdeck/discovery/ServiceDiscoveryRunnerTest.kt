package dev.heems.labdeck.discovery

import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.integrations.CallResult
import dev.heems.labdeck.integrations.Wire
import dev.heems.labdeck.integrations.WireReply
import dev.heems.labdeck.integrations.WireRequest
import dev.heems.labdeck.integrations.kuma.UptimeKuma
import dev.heems.labdeck.integrations.npm.NginxProxyManager
import dev.heems.labdeck.integrations.proxmox.Proxmox
import dev.heems.labdeck.net.LanGate
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceDiscoveryRunnerTest {
    @Test
    fun sampleModeDoesNotTouchTheNetwork() = runBlocking {
        var resolved = false
        var probes = 0
        var fetches = 0
        val runner = ServiceDiscoveryRunner(
            gate = LanGate(resolver = {
                resolved = true
                listOf("192.168.1.20")
            }),
            http = OkHttpClient(),
            tcpOpen = { _, _, _ ->
                probes += 1
                true
            },
            fetchHttp = {
                fetches += 1
                HttpHint(200, title = "Pi-hole")
            },
        )
        val report = runner.run(
            emptyList(),
            DiscoveryEnvironment(demoMode = true, permissionOff = false, scanFrom = "192.168.1.20"),
        )
        assertFalse(resolved)
        assertEquals(0, probes)
        assertEquals(0, fetches)
        assertTrue(report.sample)
        assertFalse(report.ranNetwork)
        assertTrue(report.candidates.isNotEmpty())
    }

    @Test
    fun ipv6ScanFromAddressAsksForAnIpv4Address() = runBlocking {
        var probes = 0
        val runner = ServiceDiscoveryRunner(
            gate = LanGate(),
            http = OkHttpClient(),
            tcpOpen = { _, _, _ ->
                probes += 1
                true
            },
        )
        val report = runner.run(
            emptyList(),
            DiscoveryEnvironment(demoMode = false, permissionOff = false, scanFrom = "fd12:3456:789a:1::20"),
        )
        assertEquals(0, probes)
        assertFalse(report.ranNetwork)
        assertTrue(report.headline.contains("IPv4"))
        assertTrue(report.candidates.isEmpty())
    }

    @Test
    fun documentationAddressIsBlockedBeforeAnyProbe() = runBlocking {
        var probes = 0
        val blocked = mutableListOf<String>()
        val runner = ServiceDiscoveryRunner(
            gate = LanGate(),
            http = OkHttpClient(),
            tcpOpen = { _, _, _ ->
                probes += 1
                true
            },
            onBlocked = { host, _, reason, source -> blocked += "$source:$host:$reason" },
        )
        val report = runner.run(
            emptyList(),
            DiscoveryEnvironment(demoMode = false, permissionOff = false, scanFrom = "192.0.2.10"),
        )
        assertEquals(0, probes)
        assertFalse(report.ranNetwork)
        assertTrue(blocked.any { it.startsWith("DISCOVERY:") })
        assertTrue(report.headline.contains("LAN"))
    }

    @Test
    fun liveDiscoveryRecognizesAnOpenHomeAssistantPort() = runBlocking {
        val runner = ServiceDiscoveryRunner(
            gate = LanGate(),
            http = OkHttpClient(),
            tcpOpen = { ip, port, _ -> ip == "192.168.1.20" && port == 8123 },
            fetchHttp = { HttpHint(200, title = "Home Assistant") },
        )
        val report = runner.run(
            listOf(ServiceEntity("saved", "Other", "Server", "http://192.168.1.50/", "", "HTTP")),
            DiscoveryEnvironment(demoMode = false, permissionOff = false, scanFrom = "192.168.1.20"),
        )
        assertTrue(report.ranNetwork)
        val ha = report.candidates.single { it.port == 8123 }
        assertEquals("Home Assistant", ha.name)
        assertEquals("http://192.168.1.20:8123/", ha.url)
        assertEquals("home-assistant", ha.iconKey)
        assertFalse(ha.duplicate)
    }

    @Test
    fun importSampleModeDoesNotCallTheIntegration() = runBlocking {
        var calls = 0
        val wire = Wire {
            calls += 1
            CallResult.Ok(WireReply(200, "{}"))
        }
        val runner = ServiceImportRunner(LanGate(), Proxmox(wire), NginxProxyManager(wire), UptimeKuma(wire))
        val report = runner.run(
            emptyList(),
            ImportEnvironment(demoMode = true, permissionOff = false, source = DiscoverySource.NPM, baseUrl = "https://npm.example.lab/"),
        )
        assertEquals(0, calls)
        assertTrue(report.sample)
        assertFalse(report.ranNetwork)
    }

    @Test
    fun proxmoxImportUsesReportedGuestAddressesOnly() = runBlocking {
        val seen = mutableListOf<String>()
        val wire = Wire { request: WireRequest ->
            seen += request.url
            when {
                request.url.endsWith("/cluster/resources") -> CallResult.Ok(
                    WireReply(
                        200,
                        """{"data":[{"type":"qemu","vmid":101,"node":"pve","name":"media","status":"running"},{"type":"lxc","vmid":102,"node":"pve","name":"backup","status":"running"}]}""",
                    ),
                )
                request.url.contains("/qemu/101/agent/") -> CallResult.Ok(
                    WireReply(200, """{"data":{"result":[{"ip-addresses":[{"ip-address":"192.168.1.40"}]}]}}"""),
                )
                request.url.contains("/lxc/102/interfaces") -> CallResult.Ok(WireReply(200, """{"data":[]}"""))
                else -> CallResult.Ok(WireReply(200, """{"data":[]}"""))
            }
        }
        val runner = ServiceImportRunner(LanGate(), Proxmox(wire), NginxProxyManager(wire), UptimeKuma(wire))
        val report = runner.run(
            emptyList(),
            ImportEnvironment(
                demoMode = false,
                permissionOff = false,
                source = DiscoverySource.PROXMOX,
                baseUrl = "https://192.168.1.10:8006/",
                token = "user@pam!deck=secret",
            ),
        )
        assertTrue(seen.all { it.startsWith("https://192.168.1.10:8006/") })
        assertTrue(seen.none { "secret" in it })
        val media = report.candidates.single { it.name == "media" }
        assertEquals("http://192.168.1.40/", media.url)
        val backup = report.candidates.single { it.name == "backup" }
        assertTrue(backup.missingAddress)
        assertTrue(backup.url.isBlank())
    }

    @Test
    fun proxmoxImportBracketsAnIpv6GuestAndKeepsTheOtherGuest() = runBlocking {
        val wire = Wire { request: WireRequest ->
            when {
                request.url.endsWith("/cluster/resources") -> CallResult.Ok(
                    WireReply(
                        200,
                        """{"data":[{"type":"qemu","vmid":101,"node":"pve","name":"media","status":"running"},{"type":"lxc","vmid":102,"node":"pve","name":"files","status":"running"}]}""",
                    ),
                )
                request.url.contains("/qemu/101/agent/") -> CallResult.Ok(
                    WireReply(200, """{"data":{"result":[{"ip-addresses":[{"ip-address":"fd12:3456:789a:1::40","ip-address-type":"ipv6"}]}]}}"""),
                )
                request.url.contains("/lxc/102/interfaces") -> CallResult.Ok(
                    WireReply(200, """{"data":[{"inet":"192.168.1.41/24"}]}"""),
                )
                else -> CallResult.Ok(WireReply(200, """{"data":[]}"""))
            }
        }
        val runner = ServiceImportRunner(LanGate(), Proxmox(wire), NginxProxyManager(wire), UptimeKuma(wire))
        val report = runner.run(
            emptyList(),
            ImportEnvironment(
                demoMode = false,
                permissionOff = false,
                source = DiscoverySource.PROXMOX,
                baseUrl = "https://192.168.1.10:8006/",
                token = "user@pam!deck=secret",
            ),
        )
        assertEquals("http://[fd12:3456:789a:1::40]/", report.candidates.single { it.name == "media" }.url)
        assertEquals("http://192.168.1.41/", report.candidates.single { it.name == "files" }.url)
    }

    @Test
    fun kumaImportSkipsMonitorsWithoutAnAddress() = runBlocking {
        val wire = Wire {
            CallResult.Ok(
                WireReply(
                    200,
                    """{"publicGroupList":[{"monitorList":[{"name":"Home Assistant","url":"http://192.168.1.20:8123/"},{"name":"NAS"}]}]}""",
                ),
            )
        }
        val runner = ServiceImportRunner(LanGate(), Proxmox(wire), NginxProxyManager(wire), UptimeKuma(wire))
        val report = runner.run(
            emptyList(),
            ImportEnvironment(
                demoMode = false,
                permissionOff = false,
                source = DiscoverySource.UPTIME_KUMA,
                baseUrl = "http://192.168.1.11:3001/",
                slug = "lab",
            ),
        )
        assertEquals("http://192.168.1.20:8123/", report.candidates.single { it.name == "Home Assistant" }.url)
        assertTrue(report.candidates.single { it.name == "NAS" }.missingAddress)
    }

    @Test
    fun npmImportKeepsLanNamesAndForwardAddresses() = runBlocking {
        val wire = Wire { request ->
            when {
                request.url.endsWith("/api/tokens") -> CallResult.Ok(WireReply(200, """{"token":"tok","expires":"later"}"""))
                request.url.endsWith("/api/nginx/proxy-hosts") -> CallResult.Ok(
                    WireReply(
                        200,
                        """[{"domain_names":["jellyfin.example.lab"],"forward_scheme":"http","forward_host":"192.168.1.40","forward_port":8096,"ssl_forced":true,"enabled":1},{"domain_names":["public.example.com"],"forward_scheme":"http","forward_host":"192.0.2.10","forward_port":80,"ssl_forced":false,"enabled":true}]""",
                    ),
                )
                else -> CallResult.Ok(WireReply(200, "[]"))
            }
        }
        val runner = ServiceImportRunner(
            LanGate(resolver = { host -> if (host.endsWith("example.lab")) listOf("192.168.1.40") else listOf("192.0.2.10") }),
            Proxmox(wire),
            NginxProxyManager(wire),
            UptimeKuma(wire),
        )
        val report = runner.run(
            emptyList(),
            ImportEnvironment(
                demoMode = false,
                permissionOff = false,
                source = DiscoverySource.NPM,
                baseUrl = "http://192.168.1.4:81/",
                identity = "admin@example.lab",
                secret = "secret",
            ),
        )
        assertTrue(report.candidates.any { it.url == "https://jellyfin.example.lab/" })
        assertTrue(report.candidates.any { it.missingAddress && it.name == "public.example.com" })
        assertTrue(report.candidates.none { "192.0.2.10" in it.url })
    }

    @Test
    fun npmImportBracketsAnIpv6ForwardHost() = runBlocking {
        val wire = Wire { request ->
            when {
                request.url.endsWith("/api/tokens") -> CallResult.Ok(WireReply(200, """{"token":"tok","expires":"later"}"""))
                request.url.endsWith("/api/nginx/proxy-hosts") -> CallResult.Ok(
                    WireReply(
                        200,
                        """[{"domain_names":["public.example.com"],"forward_scheme":"http","forward_host":"fd12:3456:789a:1::40","forward_port":8096,"ssl_forced":false,"enabled":true},{"domain_names":["files.example.lab"],"forward_scheme":"http","forward_host":"192.168.1.41","forward_port":80,"ssl_forced":false,"enabled":true}]""",
                    ),
                )
                else -> CallResult.Ok(WireReply(200, "[]"))
            }
        }
        val runner = ServiceImportRunner(
            LanGate(resolver = { host ->
                when {
                    host == "public.example.com" -> listOf("192.0.2.10")
                    host.endsWith("example.lab") -> listOf("192.168.1.41")
                    else -> listOf(host)
                }
            }),
            Proxmox(wire),
            NginxProxyManager(wire),
            UptimeKuma(wire),
        )
        val report = runner.run(
            emptyList(),
            ImportEnvironment(
                demoMode = false,
                permissionOff = false,
                source = DiscoverySource.NPM,
                baseUrl = "http://192.168.1.4:81/",
                identity = "admin@example.lab",
                secret = "secret",
            ),
        )
        assertEquals("http://[fd12:3456:789a:1::40]:8096/", report.candidates.single { it.name == "public.example.com" }.url)
        assertTrue(report.candidates.any { it.url == "http://files.example.lab/" })
        assertTrue(report.candidates.none { it.url.contains("fd12:3456:789a:1::40") && !it.url.contains("[fd12:3456:789a:1::40]") })
    }

    @Test
    fun kumaImportDedupesMonitorsWithTheSameUrl() = runBlocking {
        val wire = Wire {
            CallResult.Ok(
                WireReply(
                    200,
                    """{"publicGroupList":[{"monitorList":[{"name":"Home Assistant","url":"http://192.168.1.20:8123/"},{"name":"HA again","url":"http://192.168.1.20:8123/"}]}]}""",
                ),
            )
        }
        val runner = ServiceImportRunner(LanGate(), Proxmox(wire), NginxProxyManager(wire), UptimeKuma(wire))
        val report = runner.run(
            emptyList(),
            ImportEnvironment(
                demoMode = false,
                permissionOff = false,
                source = DiscoverySource.UPTIME_KUMA,
                baseUrl = "http://192.168.1.11:3001/",
                slug = "lab",
            ),
        )
        assertEquals(1, report.candidates.count { it.url == "http://192.168.1.20:8123/" })
    }
}
