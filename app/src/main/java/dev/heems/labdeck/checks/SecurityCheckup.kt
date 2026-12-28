package dev.heems.labdeck.checks

import dev.heems.labdeck.data.CertPinEntity
import dev.heems.labdeck.data.CheckType
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.data.isPlaceholderUrl
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.MismatchReason
import dev.heems.labdeck.net.tls.PinMode
import dev.heems.labdeck.net.tls.TrustDecision
import dev.heems.labdeck.widget.httpLoginOptedIn
import dev.heems.labdeck.widget.loginOrigin

private const val DAY_MS = 86_400_000L
const val CHECKUP_EXPIRING_DAYS = 14
const val CHECKUP_CRITICAL_DAYS = 3

enum class CheckupSeverity {
    ISSUE,
    WARNING,
    RECOMMENDATION,
}

enum class CheckupServiceOutcome {
    PASSED,
    RECOMMENDATIONS,
    FINDINGS,
    UNCHECKED,
}

enum class CheckupFindingKind {
    UNENCRYPTED_HTTP,
    CLEARTEXT_LOGIN,
    CERT_UNAPPROVED,
    CERT_EXPIRED,
    CERT_EXPIRING,
    CERT_CHANGED,
    CERT_NOT_YET_VALID,
    CERT_ALLOW_EXPIRED,
    CERT_UNTRUSTED,
    CERT_NAME_MISMATCH,
    CERT_SAME_KEY_RENEWAL,
    MISSING_HSTS,
    MISSING_CSP,
    MISSING_NOSNIFF,
    MISSING_CLICKJACKING,
    IMPORTED_CA_EXPIRED,
    IMPORTED_CA_EXPIRING,
}

data class CheckupFinding(
    val kind: CheckupFindingKind,
    val severity: CheckupSeverity,
    val title: String,
    val why: String,
    val fix: String,
    val serviceId: String? = null,
    val serviceName: String? = null,
)

data class CheckupServiceResult(
    val serviceId: String,
    val serviceName: String,
    val outcome: CheckupServiceOutcome,
    val summary: String,
    val findings: List<CheckupFinding>,
    val uncheckedReason: String? = null,
    val liveChecksRan: Boolean = false,
)

data class CheckupReport(
    val sample: Boolean,
    val ranNetwork: Boolean,
    val headline: String,
    val services: List<CheckupServiceResult>,
    val extraFindings: List<CheckupFinding> = emptyList(),
) {
    val passedCount: Int get() = services.count { it.outcome == CheckupServiceOutcome.PASSED }
    val recommendationCount: Int get() = services.count { it.outcome == CheckupServiceOutcome.RECOMMENDATIONS }
    val findingsCount: Int get() = services.count { it.outcome == CheckupServiceOutcome.FINDINGS }
    val uncheckedCount: Int get() = services.count { it.outcome == CheckupServiceOutcome.UNCHECKED }
}

data class SafeSecurityHeaders(
    val hsts: Boolean = false,
    val csp: Boolean = false,
    val nosniff: Boolean = false,
    val clickjacking: Boolean = false,
)

data class HeaderRead(
    val headers: SafeSecurityHeaders?,
    val note: String? = null,
)

data class CheckupEnvironment(
    val demoMode: Boolean,
    val atHome: Boolean,
    val permissionOff: Boolean,
    val cleartextHosts: Set<String> = emptySet(),
    val nowMs: Long = System.currentTimeMillis(),
)

data class SavedCa(
    val label: String,
    val notAfter: Long,
)

private val sensitiveHeaders = setOf(
    "set-cookie",
    "cookie",
    "authorization",
    "proxy-authorization",
    "www-authenticate",
    "proxy-authenticate",
)

/**
 * Keeps only the security headers the checkup needs. Cookie and credential
 * values are dropped and never stored.
 */
fun sanitizeSecurityHeaders(headers: Iterable<Pair<String, String>>): SafeSecurityHeaders {
    var hsts = false
    var cspValue: String? = null
    var nosniff = false
    var frameOptions: String? = null
    headers.forEach { (rawName, rawValue) ->
        val name = rawName.trim().lowercase()
        if (name in sensitiveHeaders) return@forEach
        val value = rawValue.trim()
        when (name) {
            "strict-transport-security" -> if (value.isNotEmpty() && !hstsMaxAgeZero(value)) hsts = true
            "content-security-policy" -> if (value.isNotEmpty()) cspValue = value
            "x-content-type-options" -> if (value.equals("nosniff", ignoreCase = true)) nosniff = true
            "x-frame-options" -> frameOptions = value
        }
    }
    val frame = frameOptions?.trim()?.uppercase().orEmpty()
    val clickjacking = frame == "DENY" || frame == "SAMEORIGIN" || cspHasFrameAncestors(cspValue)
    return SafeSecurityHeaders(
        hsts = hsts,
        csp = !cspValue.isNullOrBlank(),
        nosniff = nosniff,
        clickjacking = clickjacking,
    )
}

fun headerFindings(
    service: ServiceEntity,
    https: Boolean,
    headers: SafeSecurityHeaders,
): List<CheckupFinding> {
    val findings = mutableListOf<CheckupFinding>()
    if (https && !headers.hsts) {
        findings += recommendation(
            service,
            CheckupFindingKind.MISSING_HSTS,
            "HSTS is not set",
            "HTTP Strict Transport Security tells a browser to keep using HTTPS for this host. Without it, a later visit can still start on plain HTTP.",
            "On the reverse proxy or the service, send Strict-Transport-Security with a max-age. This is a recommendation for a LAN service, not proof the service is unsafe.",
        )
    }
    if (!headers.csp) {
        findings += recommendation(
            service,
            CheckupFindingKind.MISSING_CSP,
            "Content-Security-Policy is not set",
            "A Content-Security-Policy tells the browser which scripts and frames the page may load. It reduces the damage if a page is tricked into running unexpected content.",
            "Add a Content-Security-Policy that matches how this service actually works. Start strict, then loosen only what the page needs. This is a recommendation.",
        )
    }
    if (!headers.nosniff) {
        findings += recommendation(
            service,
            CheckupFindingKind.MISSING_NOSNIFF,
            "X-Content-Type-Options is not set to nosniff",
            "Without nosniff, some browsers guess a file's type. A guessed type can treat a download as a script.",
            "Send X-Content-Type-Options: nosniff. This is a recommendation.",
        )
    }
    if (!headers.clickjacking) {
        findings += recommendation(
            service,
            CheckupFindingKind.MISSING_CLICKJACKING,
            "Clickjacking protection is missing",
            "Clickjacking hides this page inside another page and tricks someone into tapping a control they cannot see clearly.",
            "Send X-Frame-Options: DENY or SAMEORIGIN, or a Content-Security-Policy with frame-ancestors. This is a recommendation.",
        )
    }
    return findings
}

fun savedServiceFindings(
    service: ServiceEntity,
    pin: CertPinEntity?,
    environment: CheckupEnvironment,
): List<CheckupFinding> {
    val findings = mutableListOf<CheckupFinding>()
    val url = service.url.trim()
    val http = url.startsWith("http://", ignoreCase = true)
    val https = url.startsWith("https://", ignoreCase = true)
    if (http) {
        findings += issue(
            service,
            CheckupFindingKind.UNENCRYPTED_HTTP,
            "This service uses unencrypted HTTP",
            "Plain HTTP sends pages, cookies, and anything typed into the page without encryption. Anyone on the same network path can read or change that traffic.",
            "Prefer an https:// address for this service. If the service cannot speak HTTPS, keep it on the LAN and do not send a password over HTTP unless you have accepted that risk.",
        )
        val origin = loginOrigin(url)
        if (httpLoginOptedIn(environment.cleartextHosts, origin) || !service.integrationSecretRef.isNullOrBlank()) {
            findings += issue(
                service,
                CheckupFindingKind.CLEARTEXT_LOGIN,
                "A login or token can travel over HTTP",
                "A password or token sent over HTTP is visible to anyone who can see the traffic. HomeLab Deck already asks before sending a login that way.",
                "Turn on HTTPS for this service, then turn off Allow plain HTTP login. Keep the token only for an https:// origin.",
            )
        }
    }
    if (https) {
        if (pin == null) {
            findings += issue(
                service,
                CheckupFindingKind.CERT_UNAPPROVED,
                "The certificate is not approved yet",
                "HomeLab Deck uses trust on first use. Until you approve the certificate, the app cannot treat this HTTPS service as the one you meant to open.",
                "Open the service, compare the fingerprint with the one on the server, and approve it only if they match.",
            )
        } else {
            if (pin.allowExpired) {
                findings += warning(
                    service,
                    CheckupFindingKind.CERT_ALLOW_EXPIRED,
                    "An expired certificate is trusted for this host",
                    "You chose to trust this certificate even after its end date. An expired certificate no longer proves the same current identity.",
                    "Renew the certificate on the server, then approve the new one in HomeLab Deck.",
                )
            }
            savedCertExpiry(pin)?.let { expiry ->
                findings += expiryFindings(service, expiry, environment.nowMs, pin.allowExpired)
            }
        }
    }
    return findings
}

fun savedCertExpiry(pin: CertPinEntity): Long? =
    pin.observedNotAfter ?: if (pin.mode == PinMode.LEAF.name) pin.notAfter else null

fun liveCertFindings(
    service: ServiceEntity,
    pin: CertPinEntity?,
    notBefore: Long,
    notAfter: Long,
    decision: TrustDecision,
    nowMs: Long,
): List<CheckupFinding> {
    val findings = mutableListOf<CheckupFinding>()
    if (nowMs < notBefore) {
        findings += issue(
            service,
            CheckupFindingKind.CERT_NOT_YET_VALID,
            "The certificate is not valid yet",
            "The certificate start date is still in the future. Clocks or a newly issued certificate can cause this. Until that date, the certificate is not meant to be trusted.",
            "Check the server clock and the certificate dates. Open the service after the start date, or replace the certificate.",
        )
    }
    findings += expiryFindings(service, notAfter, nowMs, pin?.allowExpired == true)
    findings += trustFindings(service, decision)
    return findings.distinctBy { it.kind }
}

fun trustFindings(service: ServiceEntity, decision: TrustDecision): List<CheckupFinding> = when (decision) {
    is TrustDecision.Trusted -> emptyList()
    is TrustDecision.RenewedSameKey -> listOf(
        warning(
            service,
            CheckupFindingKind.CERT_SAME_KEY_RENEWAL,
            "The certificate was renewed with the same key",
            "HomeLab Deck can accept a renewal that keeps the same key. This checkup does not update the saved pin.",
            "Open the service if you want HomeLab Deck to record the renewed certificate.",
        ),
    )
    is TrustDecision.NeedsApproval -> buildList {
        add(
            issue(
                service,
                CheckupFindingKind.CERT_UNAPPROVED,
                "The certificate is not approved yet",
                "HomeLab Deck uses trust on first use. Until you approve the certificate, the app cannot treat this HTTPS service as the one you meant to open.",
                "Open the service, compare the fingerprint with the one on the server, and approve it only if they match.",
            ),
        )
        if (decision.nameMismatch) add(nameMismatchFinding(service))
    }
    is TrustDecision.Mismatch -> when (decision.reason) {
        MismatchReason.EXPIRED -> emptyList()
        MismatchReason.NAME_MISMATCH -> listOf(nameMismatchFinding(service))
        MismatchReason.CA_NOT_TRUSTED, MismatchReason.NO_LONGER_SYSTEM_TRUSTED -> listOf(
            issue(
                service,
                CheckupFindingKind.CERT_UNTRUSTED,
                "The certificate is no longer trusted",
                "HomeLab Deck trusts this host through a local CA or the system trust store. The live certificate no longer matches that trust.",
                "Open the service and review the certificate. Approve a replacement only if you trust the new chain.",
            ),
        )
        MismatchReason.DIFFERENT_CERT -> listOf(
            issue(
                service,
                CheckupFindingKind.CERT_CHANGED,
                if (decision.sameKey) {
                    "The certificate was renewed and is not accepted yet"
                } else {
                    "The certificate does not match the saved pin"
                },
                if (decision.sameKey) {
                    "The certificate changed but kept the same key. Automatic acceptance is off, so HomeLab Deck still treats this as unapproved."
                } else {
                    "The certificate on the server is different from the one HomeLab Deck saved. That can be a renewal, or a different server answering for this name."
                },
                "Open the service and compare the old and new fingerprints before approving. If you did not renew the certificate, treat this as untrusted until you confirm it.",
            ),
        )
    }
}

fun importedCaFindings(cas: List<SavedCa>, nowMs: Long): List<CheckupFinding> =
    cas.mapNotNull { ca ->
        val left = ca.notAfter - nowMs
        when {
            left <= 0L -> CheckupFinding(
                kind = CheckupFindingKind.IMPORTED_CA_EXPIRED,
                severity = CheckupSeverity.ISSUE,
                title = "Imported CA ${ca.label} is expired",
                why = "A local certificate authority is what HomeLab Deck uses to trust certificates you issued yourself. An expired CA can no longer vouch for those certificates.",
                fix = "Issue a new local CA, import it, and approve the service certificates that depend on it.",
            )
            left <= CHECKUP_EXPIRING_DAYS * DAY_MS -> CheckupFinding(
                kind = CheckupFindingKind.IMPORTED_CA_EXPIRING,
                severity = CheckupSeverity.WARNING,
                title = "Imported CA ${ca.label} expires soon",
                why = "When this local CA expires, services that depend on it will stop matching the saved trust.",
                fix = "Plan a replacement CA and re-approve the service certificates before the end date.",
            )
            else -> null
        }
    }

fun serviceOutcome(
    findings: List<CheckupFinding>,
    uncheckedReason: String?,
    liveNeeded: Boolean,
    liveChecksRan: Boolean,
): CheckupServiceOutcome {
    val serious = findings.any { it.severity == CheckupSeverity.ISSUE || it.severity == CheckupSeverity.WARNING }
    if (serious) return CheckupServiceOutcome.FINDINGS
    if (liveNeeded && !liveChecksRan) return CheckupServiceOutcome.UNCHECKED
    if (uncheckedReason != null && findings.isEmpty()) return CheckupServiceOutcome.UNCHECKED
    if (findings.any { it.severity == CheckupSeverity.RECOMMENDATION }) return CheckupServiceOutcome.RECOMMENDATIONS
    return CheckupServiceOutcome.PASSED
}

fun serviceSummary(outcome: CheckupServiceOutcome, findings: List<CheckupFinding>, uncheckedReason: String?): String =
    when (outcome) {
        CheckupServiceOutcome.PASSED -> "The checks that apply to this service passed."
        CheckupServiceOutcome.RECOMMENDATIONS -> "No urgent problem. Some recommended headers are missing."
        CheckupServiceOutcome.FINDINGS -> findings.firstOrNull { it.severity != CheckupSeverity.RECOMMENDATION }?.title
            ?: "This service has findings to review."
        CheckupServiceOutcome.UNCHECKED -> uncheckedReason ?: "This service could not be checked."
    }

fun checkupHeadline(reportServices: List<CheckupServiceResult>, sample: Boolean): String {
    if (sample) return "Sample checkup. These results are labeled examples."
    if (reportServices.isEmpty()) return "Add a saved service, then run the checkup."
    val findings = reportServices.count { it.outcome == CheckupServiceOutcome.FINDINGS }
    val unchecked = reportServices.count { it.outcome == CheckupServiceOutcome.UNCHECKED }
    val recommendations = reportServices.count { it.outcome == CheckupServiceOutcome.RECOMMENDATIONS }
    val passed = reportServices.count { it.outcome == CheckupServiceOutcome.PASSED }
    return buildString {
        if (findings > 0) append("$findings with findings. ")
        if (recommendations > 0) append("$recommendations with recommendations. ")
        if (passed > 0) append("$passed passed. ")
        if (unchecked > 0) append("$unchecked could not be checked.")
    }.trim().ifBlank { "The checkup finished." }
}

fun sampleCheckupReport(services: List<ServiceEntity>): CheckupReport {
    val results = services.map { service -> sampleServiceResult(service) }
    return CheckupReport(
        sample = true,
        ranNetwork = false,
        headline = checkupHeadline(results, sample = true),
        services = results,
    )
}

fun hostKeyOf(service: ServiceEntity): HostKey? {
    val url = service.url.trim()
    val withScheme = if ("://" in url) url else "https://$url"
    return HostKey.from(withScheme)
}

fun checkupUrl(service: ServiceEntity): String {
    val url = service.url.trim()
    return if ("://" in url) url else "https://$url"
}

fun needsLiveHttp(service: ServiceEntity): Boolean =
    service.checkType == CheckType.HTTP.name &&
        (checkupUrl(service).startsWith("http://", true) || checkupUrl(service).startsWith("https://", true))

fun isHttpsService(service: ServiceEntity): Boolean =
    checkupUrl(service).startsWith("https://", true)

fun placeholderUnchecked(service: ServiceEntity): Boolean = isPlaceholderUrl(service.url)

private fun sampleServiceResult(service: ServiceEntity): CheckupServiceResult {
    val http = service.url.trim().startsWith("http://", true)
    return when (service.id) {
        "demo-0" -> {
            val findings = headerFindings(
                service,
                https = true,
                headers = SafeSecurityHeaders(hsts = true, csp = false, nosniff = true, clickjacking = true),
            )
            CheckupServiceResult(
                serviceId = service.id,
                serviceName = service.name,
                outcome = CheckupServiceOutcome.RECOMMENDATIONS,
                summary = "Sample: HTTPS looks approved. Content-Security-Policy is shown as a recommendation.",
                findings = findings,
                liveChecksRan = false,
            )
        }
        "demo-1" -> {
            val findings = savedServiceFindings(service, pin = null, CheckupEnvironment(true, true, false)) +
                headerFindings(service, https = false, SafeSecurityHeaders(nosniff = false, csp = true, clickjacking = true))
            CheckupServiceResult(
                serviceId = service.id,
                serviceName = service.name,
                outcome = CheckupServiceOutcome.FINDINGS,
                summary = "Sample: this placeholder uses unencrypted HTTP.",
                findings = findings,
                liveChecksRan = false,
            )
        }
        "demo-2" -> CheckupServiceResult(
            serviceId = service.id,
            serviceName = service.name,
            outcome = CheckupServiceOutcome.UNCHECKED,
            summary = "Sample: this placeholder could not be checked.",
            findings = emptyList(),
            uncheckedReason = "Sample: the host did not answer, so live header and certificate checks are shown as unchecked.",
            liveChecksRan = false,
        )
        "demo-3" -> {
            val findings = if (http) {
                savedServiceFindings(service, null, CheckupEnvironment(true, true, false))
            } else {
                emptyList()
            }
            val outcome = if (findings.isEmpty()) CheckupServiceOutcome.PASSED else CheckupServiceOutcome.FINDINGS
            CheckupServiceResult(
                serviceId = service.id,
                serviceName = service.name,
                outcome = outcome,
                summary = if (http) "Sample: this placeholder uses unencrypted HTTP." else "Sample: the checks that apply passed.",
                findings = findings,
                liveChecksRan = false,
            )
        }
        else -> CheckupServiceResult(
            serviceId = service.id,
            serviceName = service.name,
            outcome = CheckupServiceOutcome.PASSED,
            summary = "Sample: the checks that apply to this placeholder passed.",
            findings = emptyList(),
            liveChecksRan = false,
        )
    }
}

private fun nameMismatchFinding(service: ServiceEntity) = issue(
    service,
    CheckupFindingKind.CERT_NAME_MISMATCH,
    "The certificate name does not match this host",
    "For a local CA or system trust, HomeLab Deck checks that the certificate names this host. A mismatch means the app will not treat the certificate as belonging to this service.",
    "Use a certificate whose name matches the saved host, or open the service and review the trust choice.",
)

private fun expiryFindings(
    service: ServiceEntity,
    notAfter: Long,
    nowMs: Long,
    allowExpired: Boolean,
): List<CheckupFinding> {
    if (notAfter <= 0L) return emptyList()
    val left = notAfter - nowMs
    return when {
        left <= 0L && !allowExpired -> listOf(
            issue(
                service,
                CheckupFindingKind.CERT_EXPIRED,
                "The certificate is expired",
                "An expired certificate is past the date its issuer said it should be trusted. Browsers and HomeLab Deck treat that as a failed identity check unless you override it.",
                "Renew the certificate on the server, then open the service and approve the new certificate.",
            ),
        )
        left <= 0L -> emptyList()
        left <= CHECKUP_EXPIRING_DAYS * DAY_MS -> listOf(
            warning(
                service,
                CheckupFindingKind.CERT_EXPIRING,
                if (left <= CHECKUP_CRITICAL_DAYS * DAY_MS) {
                    "The certificate expires in 3 days or less"
                } else {
                    "The certificate expires soon"
                },
                "A certificate that is about to expire will start failing checks on its end date. Renewing early avoids a sudden trust error.",
                "Renew the certificate on the server before it expires, then approve the new certificate if the fingerprint changes.",
            ),
        )
        else -> emptyList()
    }
}

private fun issue(service: ServiceEntity, kind: CheckupFindingKind, title: String, why: String, fix: String) =
    CheckupFinding(kind, CheckupSeverity.ISSUE, title, why, fix, service.id, service.name)

private fun warning(service: ServiceEntity, kind: CheckupFindingKind, title: String, why: String, fix: String) =
    CheckupFinding(kind, CheckupSeverity.WARNING, title, why, fix, service.id, service.name)

private fun recommendation(service: ServiceEntity, kind: CheckupFindingKind, title: String, why: String, fix: String) =
    CheckupFinding(kind, CheckupSeverity.RECOMMENDATION, title, why, fix, service.id, service.name)

private fun hstsMaxAgeZero(value: String): Boolean {
    val maxAge = value.split(';').map { it.trim() }.firstOrNull { it.startsWith("max-age", ignoreCase = true) }
        ?: return false
    val number = maxAge.substringAfter('=', "").trim()
    return number == "0"
}

private fun cspHasFrameAncestors(csp: String?): Boolean {
    if (csp.isNullOrBlank()) return false
    return csp.split(';').any { directive ->
        directive.trim().startsWith("frame-ancestors", ignoreCase = true)
    }
}
