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
        val sample = interpretDiagnostics(ProbeFacts(sample = true))
        assertEquals("Sample mode does not run checks.", sample.first)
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
        assertTrue(mixed.body.contains("went down together"))
        assertFalse(mixed.body.contains("Proxmox"))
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
        val collapsed = collapseSimultaneousDowns(downs, members, members, emptyList(), null)
        assertEquals(2, collapsed.size)
        assertTrue(collapsed.any { it.tag == "outage:group" && it.silent.not() && it.body.contains("nas.example.lab") })
        assertTrue(collapsed.any { it.tag == "target:c" && it.channelId == "status_recovered" })
        assertTrue(collapsed.none { it.tag == "target:a" || it.tag == "target:b" })
        val single = collapseSimultaneousDowns(listOf(downs[0]), members, members, emptyList(), null)
        assertEquals("target:a", single.single().tag)
        assertEquals("a", single.single().diagnoseId)
    }
}
