package dev.heems.labdeck.checks

import dev.heems.labdeck.data.CertPinEntity
import dev.heems.labdeck.data.ServiceEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityCheckupTest {
    private val nas = ServiceEntity("nas", "NAS", "Server", "https://nas.example.lab/", "", "HTTP")
    private val monitor = ServiceEntity("mon", "Monitor", "Monitoring", "http://192.168.1.10/", "", "HTTP")
    private val now = 1_800_000_000_000L

    @Test
    fun httpIsAnIssueAndMissingHeadersStayRecommendations() {
        val http = savedServiceFindings(monitor, pin = null, CheckupEnvironment(false, true, false, nowMs = now))
        assertTrue(http.any { it.kind == CheckupFindingKind.UNENCRYPTED_HTTP && it.severity == CheckupSeverity.ISSUE })
        val headers = headerFindings(
            nas,
            https = true,
            headers = SafeSecurityHeaders(),
        )
        assertTrue(headers.isNotEmpty())
        assertTrue(headers.all { it.severity == CheckupSeverity.RECOMMENDATION })
        assertTrue(headers.none { it.severity == CheckupSeverity.ISSUE })
        assertEquals(
            CheckupServiceOutcome.RECOMMENDATIONS,
            serviceOutcome(headers, null, liveNeeded = true, liveChecksRan = true),
        )
    }

    @Test
    fun cookieAndCredentialHeadersAreDropped() {
        val safe = sanitizeSecurityHeaders(
            listOf(
                "Set-Cookie" to "session=secret",
                "Authorization" to "Bearer secret",
                "Cookie" to "a=b",
                "X-Content-Type-Options" to "nosniff",
                "Content-Security-Policy" to "default-src 'self'; frame-ancestors 'none'",
            ),
        )
        assertTrue(safe.nosniff)
        assertTrue(safe.csp)
        assertTrue(safe.clickjacking)
        assertFalse(safe.hsts)
    }

    @Test
    fun unapprovedExpiredAndChangedCertificatesAreIssues() {
        val unapproved = savedServiceFindings(nas, pin = null, CheckupEnvironment(false, true, false, nowMs = now))
        assertTrue(unapproved.any { it.kind == CheckupFindingKind.CERT_UNAPPROVED })
        val pin = pin(notAfter = now + 40 * 86_400_000L, sha = "AA")
        val trusted = dev.heems.labdeck.net.tls.TrustDecision.Trusted(
            dev.heems.labdeck.net.tls.PinMode.LEAF,
            observed("AA"),
        )
        val expired = liveCertFindings(nas, pin, now - 10_000, now - 1, trusted, now)
        assertTrue(expired.any { it.kind == CheckupFindingKind.CERT_EXPIRED && it.severity == CheckupSeverity.ISSUE })
        val changed = liveCertFindings(
            nas,
            pin,
            now - 10_000,
            now + 40 * 86_400_000L,
            dev.heems.labdeck.net.tls.TrustDecision.Mismatch(
                pin,
                observed("BB"),
                sameKey = false,
                dev.heems.labdeck.net.tls.MismatchReason.DIFFERENT_CERT,
            ),
            now,
        )
        assertTrue(changed.any { it.kind == CheckupFindingKind.CERT_CHANGED })
        val soon = liveCertFindings(nas, pin, now - 10_000, now + 5 * 86_400_000L, trusted, now)
        assertTrue(soon.any { it.kind == CheckupFindingKind.CERT_EXPIRING && it.severity == CheckupSeverity.WARNING })
        val future = liveCertFindings(nas, pin, now + 86_400_000L, now + 40 * 86_400_000L, trusted, now)
        assertTrue(future.any { it.kind == CheckupFindingKind.CERT_NOT_YET_VALID })
    }

    @Test
    fun localCaAndSystemSavedExpiryIgnoresTheOriginalPinDate() {
        val local = pin(notAfter = now - 1, sha = "AA").copy(mode = "LOCAL_CA", observedNotAfter = null)
        val system = pin(notAfter = now - 1, sha = "AA").copy(mode = "SYSTEM", observedNotAfter = null)
        assertTrue(savedServiceFindings(nas, local, CheckupEnvironment(false, true, false, nowMs = now)).none { it.kind == CheckupFindingKind.CERT_EXPIRED })
        assertTrue(savedServiceFindings(nas, system, CheckupEnvironment(false, true, false, nowMs = now)).none { it.kind == CheckupFindingKind.CERT_EXPIRED })
        val seen = local.copy(observedNotAfter = now - 1)
        assertTrue(savedServiceFindings(nas, seen, CheckupEnvironment(false, true, false, nowMs = now)).any { it.kind == CheckupFindingKind.CERT_EXPIRED })
        val leaf = pin(notAfter = now - 1, sha = "AA")
        assertTrue(savedServiceFindings(nas, leaf, CheckupEnvironment(false, true, false, nowMs = now)).any { it.kind == CheckupFindingKind.CERT_EXPIRED })
    }

    @Test
    fun sampleResultsStayWithTheServiceWhenTheListIsReordered() {
        val services = listOf(nas.copy(id = "demo-0"), monitor.copy(id = "demo-1"), monitor.copy(id = "demo-2"))
        val first = sampleCheckupReport(services)
        val second = sampleCheckupReport(services.reversed())
        assertEquals(first.services.associate { it.serviceId to it.outcome }, second.services.associate { it.serviceId to it.outcome })
        assertEquals(CheckupServiceOutcome.RECOMMENDATIONS, first.services.first { it.serviceId == "demo-0" }.outcome)
        assertEquals(CheckupServiceOutcome.UNCHECKED, first.services.first { it.serviceId == "demo-2" }.outcome)
    }

    @Test
    fun headerChecksApplyOnlyToHttpServices() {
        assertTrue(needsLiveHttp(nas))
        assertFalse(needsLiveHttp(nas.copy(checkType = "TCP")))
        assertFalse(needsLiveHttp(nas.copy(checkType = "REACH")))
    }

    @Test
    fun sameOriginRedirectsStayOnTheService() {
        assertEquals("https://nas.example.lab/login", sameOriginRedirect("https://nas.example.lab/", "/login"))
        assertEquals(null, sameOriginRedirect("https://nas.example.lab/", "https://other.example.lab/"))
        assertEquals(null, sameOriginRedirect("https://nas.example.lab/", "http://nas.example.lab/"))
    }

    @Test
    fun passedAndUncheckedStayDistinct() {
        assertEquals(
            CheckupServiceOutcome.PASSED,
            serviceOutcome(emptyList(), null, liveNeeded = true, liveChecksRan = true),
        )
        assertEquals(
            CheckupServiceOutcome.UNCHECKED,
            serviceOutcome(emptyList(), "Away", liveNeeded = true, liveChecksRan = false),
        )
        val report = CheckupReport(
            sample = false,
            ranNetwork = true,
            headline = "",
            services = listOf(
                CheckupServiceResult("a", "A", CheckupServiceOutcome.PASSED, "ok", emptyList(), liveChecksRan = true),
                CheckupServiceResult("b", "B", CheckupServiceOutcome.UNCHECKED, "no", emptyList(), "Away"),
            ),
        )
        assertEquals(1, report.passedCount)
        assertEquals(1, report.uncheckedCount)
        assertTrue(checkupHeadline(report.services, sample = false).contains("could not be checked"))
        assertTrue(checkupHeadline(report.services, sample = false).contains("passed"))
    }

    @Test
    fun sampleReportIsLabeledAndDoesNotClaimANetworkPass() {
        val report = sampleCheckupReport(
            listOf(
                nas.copy(id = "demo-0"),
                monitor.copy(id = "demo-1"),
                monitor.copy(id = "demo-2"),
                monitor.copy(id = "demo-3"),
                nas.copy(id = "demo-4"),
            ),
        )
        assertTrue(report.sample)
        assertFalse(report.ranNetwork)
        assertTrue(report.headline.contains("Sample"))
        assertTrue(report.services.any { it.outcome == CheckupServiceOutcome.UNCHECKED })
        assertTrue(report.services.any { it.outcome == CheckupServiceOutcome.FINDINGS })
        assertTrue(report.services.flatMap { it.findings }.any { it.severity == CheckupSeverity.RECOMMENDATION })
        assertTrue(report.services.flatMap { it.findings }.none { it.severity == CheckupSeverity.ISSUE && it.title.contains("header", ignoreCase = true) })
    }

    @Test
    fun importedCaExpiryUsesSavedDates() {
        val findings = importedCaFindings(
            listOf(SavedCa("Lab CA", now - 1), SavedCa("Soon CA", now + 2 * 86_400_000L), SavedCa("Good CA", now + 40 * 86_400_000L)),
            now,
        )
        assertEquals(2, findings.size)
        assertTrue(findings.any { it.kind == CheckupFindingKind.IMPORTED_CA_EXPIRED && it.severity == CheckupSeverity.ISSUE })
        assertTrue(findings.any { it.kind == CheckupFindingKind.IMPORTED_CA_EXPIRING && it.severity == CheckupSeverity.WARNING })
    }

    private fun pin(notAfter: Long, sha: String) = CertPinEntity(
        host = "nas.example.lab",
        port = 443,
        mode = "LEAF",
        certSha256 = sha,
        spkiSha256 = "DD",
        subject = "CN=nas.example.lab",
        issuer = "CN=nas.example.lab",
        notBefore = now - 86_400_000L,
        notAfter = notAfter,
        approvedAt = now,
    )

    private fun observed(sha: String) = dev.heems.labdeck.net.tls.ObservedCert(
        certSha256 = sha,
        spkiSha256 = "DD",
        subject = "CN=nas.example.lab",
        issuer = "CN=nas.example.lab",
        sans = listOf("nas.example.lab"),
        notBefore = now - 86_400_000L,
        notAfter = now + 40 * 86_400_000L,
        selfSigned = true,
        der = byteArrayOf(1),
    )
}
