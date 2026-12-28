package dev.heems.labdeck.checks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OutageDiagnosticsTest {
    @Test
    fun awayAndPermissionSkipTheNetworkStory() {
        val away = interpretDiagnostics(ProbeFacts(away = true))
        assertTrue(away.first.contains("away from home"))
        val permission = interpretDiagnostics(ProbeFacts(permissionOff = true))
        assertTrue(permission.first.contains("local network"))
        val sample = interpretDiagnostics(ProbeFacts(sample = true, sampleStatus = "DOWN"))
        assertTrue(sample.first.contains("Sample diagnostics"))
        assertTrue(sample.first.contains("No network check ran"))
    }

    @Test
    fun dnsFailureIsALikelyCauseNotACertainty() {
        val (cause, next) = interpretDiagnostics(ProbeFacts(dnsOk = false, checkType = "HTTP"))
        assertTrue(cause.contains("could not resolve"))
        assertTrue(cause.contains("likely"))
        assertTrue(next.any { it.contains("DNS") })
    }

    @Test
    fun icmpFailureDoesNotClaimTheServerIsOfflineWhenThePortAnswers() {
        val (cause, _) = interpretDiagnostics(
            ProbeFacts(dnsOk = true, icmp = false, tcp = "OPEN", httpCode = 200, httpLatencyMs = 20, checkType = "HTTP"),
        )
        assertTrue(cause.contains("ICMP is likely blocked"))
        assertFalse(cause.contains("offline"))
    }

    @Test
    fun icmpAndPortSilenceDoesNotClaimTheServerIsOffline() {
        val (cause, _) = interpretDiagnostics(
            ProbeFacts(dnsOk = true, icmp = false, tcp = "NO RESPONSE", checkType = "TCP"),
        )
        assertTrue(cause.contains("does not prove the server is offline"))
        assertFalse(cause.startsWith("The server is offline"))
    }

    @Test
    fun openPortWithFailedHttpMeansTheHostLooksOnline() {
        val (cause, _) = interpretDiagnostics(
            ProbeFacts(dnsOk = true, icmp = true, tcp = "OPEN", httpError = "timeout", checkType = "HTTP"),
        )
        assertTrue(cause.contains("server is online"))
        assertTrue(cause.contains("service did not complete"))
    }

    @Test
    fun expiredAndChangedCertificatesAreNamedAsLikelyCauses() {
        val expired = interpretDiagnostics(ProbeFacts(dnsOk = true, tcp = "OPEN", certExpired = true, https = true, tlsAttempted = true, tlsOk = true))
        assertTrue(expired.first.contains("expired"))
        val changed = interpretDiagnostics(ProbeFacts(dnsOk = true, tcp = "OPEN", certChanged = true, https = true, tlsAttempted = true, tlsOk = true))
        assertTrue(changed.first.contains("pinned"))
    }

    @Test
    fun reachabilityStepStaysInconclusiveWhenPingFails() {
        val steps = diagnosticSteps(
            ProbeFacts(dnsOk = true, icmp = false, tcp = "OPEN", checkType = "TCP"),
            "nas.example.lab",
            443,
        )
        val reach = steps.first { it.kind == DiagnosticStepKind.REACH }
        assertEquals(DiagnosticOutcome.INCONCLUSIVE, reach.outcome)
        assertTrue(reach.detail.contains("ICMP may be blocked"))
    }

    @Test
    fun simultaneousDownsGroupAndOnlyClaimAKnownHost() {
        val nas = OutageMember("nas", "NAS", "nas.example.lab")
        val plex = OutageMember("plex", "Plex", "nas.example.lab")
        val grafana = OutageMember("graf", "Grafana", "graf.example.lab")
        val sameHost = groupedOutage(listOf(nas, plex), listOf(nas, plex), emptyList(), null)
        assertEquals("2 services are down", sameHost!!.title)
        assertEquals("HOST", sameHost.cause!!.kind)
        assertTrue(sameHost.body.contains("nas.example.lab"))
        val mixed = groupedOutage(listOf(nas, grafana), listOf(nas, grafana), emptyList(), "pve.example.lab")
        assertNull(mixed!!.cause)
        assertTrue(mixed.body.contains("are down"))
        assertFalse(mixed.body.contains("went down together"))
        assertFalse(mixed.body.contains("Proxmox"))
        val together = groupedOutage(listOf(nas, plex), listOf(nas, plex), emptyList(), null, simultaneous = true)
        assertTrue(together!!.body.contains("went down together"))
    }

    @Test
    fun userDefinedDeviceAndSavedProxmoxHostAreClaimedOnlyWhenKnown() {
        val pve = KnownDevice("pve", "Proxmox", "pve.example.lab")
        val a = OutageMember("a", "Git", "git.example.lab", dependsOnDeviceId = "pve")
        val b = OutageMember("b", "Wiki", "wiki.example.lab", dependsOnDeviceId = "pve")
        val cause = sharedCause(listOf(a, b), listOf(a, b), listOf(pve), "pve.example.lab")
        assertEquals("PROXMOX", cause!!.kind)
        val unknown = sharedCause(
            listOf(a.copy(dependsOnDeviceId = null), b.copy(dependsOnDeviceId = null)),
            listOf(a, b),
            listOf(pve),
            "pve.example.lab",
        )
        assertNull(unknown)
    }

    @Test
    fun groupedNotificationReplacesIndividualDownsAndKeepsRecovery() {
        val downs = listOf(
            planStatusAlert("a", "NAS", AlertNote("DOWN", silent = true)),
            planStatusAlert("b", "Plex", AlertNote("DOWN", silent = false)),
            planStatusAlert("c", "Git", AlertNote("RECOVERED", silent = false)),
        )
        val members = listOf(
            OutageMember("a", "NAS", "nas.example.lab"),
            OutageMember("b", "Plex", "nas.example.lab"),
            OutageMember("c", "Git", "git.example.lab"),
        )
        val open = listOf(
            OpenDownService("a", "NAS", muted = false, flapping = false, alertOpen = true, status = "DOWN"),
            OpenDownService("b", "Plex", muted = false, flapping = false, alertOpen = true, status = "DOWN"),
            OpenDownService("c", "Git", muted = false, flapping = false, alertOpen = false, status = "UP"),
        )
        val collapsed = reconcileOutageNotifications(downs, open, emptyList(), members, emptyList(), null, quiet = false)
        assertTrue(collapsed.post.any { it.tag.startsWith("outage:group:") && it.body.contains("went down together") })
        assertTrue(collapsed.post.any { it.tag == "target:c" && it.channelId == "status_recovered" })
        assertTrue(collapsed.post.none { it.tag == "target:a" || it.tag == "target:b" })
        assertEquals("a", planStatusAlert("a", "NAS", AlertNote("DOWN", silent = false)).diagnoseId)
    }

    @Test
    fun flappingStaysOutOfTheGroupedDownNotification() {
        val alerts = listOf(
            planStatusAlert("a", "NAS", AlertNote("DOWN", silent = false)),
            planStatusAlert("b", "Plex", AlertNote("FLAPPING", silent = false)),
        )
        val members = listOf(
            OutageMember("a", "NAS", "nas.example.lab"),
            OutageMember("b", "Plex", "nas.example.lab"),
        )
        val open = listOf(
            OpenDownService("a", "NAS", muted = false, flapping = false, alertOpen = true, status = "DOWN"),
            OpenDownService("b", "Plex", muted = false, flapping = true, alertOpen = true, status = "DOWN"),
        )
        val collapsed = reconcileOutageNotifications(alerts, open, emptyList(), members, emptyList(), null, quiet = false)
        assertTrue(collapsed.post.any { it.tag == "target:a" })
        assertTrue(collapsed.post.any { it.tag == "target:b" && it.ongoing })
        assertTrue(collapsed.groups.isEmpty())
    }
}
