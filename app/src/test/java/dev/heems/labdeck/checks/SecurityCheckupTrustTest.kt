package dev.heems.labdeck.checks

import dev.heems.labdeck.data.CertPinEntity
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.LocalCaVerifier
import dev.heems.labdeck.net.tls.PinMode
import dev.heems.labdeck.net.tls.SystemTrust
import dev.heems.labdeck.net.tls.TrustDecision
import dev.heems.labdeck.net.tls.TrustEvaluator
import dev.heems.labdeck.net.tls.loadCertificate
import dev.heems.labdeck.net.tls.toObserved
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.cert.X509Certificate

class SecurityCheckupTrustTest {
    private val clock = 1_795_996_800_000L
    private val service = ServiceEntity("svc", "NAS", "Server", "https://svc.example.lab/", "", "HTTP")
    private val fingerprints = Json.parseToJsonElement(
        javaClass.classLoader.getResource("fixtures/tls/fingerprints.json")!!.readText(),
    ).jsonObject

    @Test
    fun localCaRenewalWithANewKeyStaysTrusted() {
        val pin = pinOf("localca_leaf_direct", PinMode.LOCAL_CA)
        val renewed = load("localca_leaf_via_intermediate")
        val chain = listOf(renewed, load("localca_intermediate"))
        val decision = evaluator(auto = true, local = true, system = false).evaluate(key(), pin, chain)
        assertTrue(decision is TrustDecision.Trusted)
        val findings = liveCertFindings(service, pin, renewed.notBefore.time, renewed.notAfter.time, decision, clock)
        assertFalse(findings.any { it.kind == CheckupFindingKind.CERT_CHANGED || it.kind == CheckupFindingKind.CERT_UNTRUSTED })
    }

    @Test
    fun localCaUntrustedCertificateIsAFinding() {
        val pin = pinOf("localca_leaf_direct", PinMode.LOCAL_CA)
        val evil = load("evilca_leaf")
        val decision = evaluator(auto = true, local = true, system = false).evaluate(key(), pin, listOf(evil, load("evilca_root")))
        assertTrue(decision is TrustDecision.Mismatch)
        val findings = liveCertFindings(service, pin, evil.notBefore.time, evil.notAfter.time, decision, clock)
        assertTrue(findings.any { it.kind == CheckupFindingKind.CERT_UNTRUSTED && it.severity == CheckupSeverity.ISSUE })
    }

    @Test
    fun systemRenewalWithANewKeyStaysTrustedWhenTheChainStillVerifies() {
        val pin = pinOf("selfsigned_a", PinMode.SYSTEM)
        val renewed = load("selfsigned_b_rekeyed")
        val decision = evaluator(auto = true, local = false, system = true).evaluate(key(), pin, listOf(renewed))
        assertTrue(decision is TrustDecision.Trusted)
        val findings = liveCertFindings(service, pin, renewed.notBefore.time, renewed.notAfter.time, decision, clock)
        assertFalse(findings.any { it.kind == CheckupFindingKind.CERT_CHANGED })
    }

    @Test
    fun systemUntrustedCertificateIsAFindingEvenIfTheLeafHashIsUnchanged() {
        val pin = pinOf("selfsigned_a", PinMode.SYSTEM)
        val leaf = load("selfsigned_a")
        val decision = evaluator(auto = true, local = false, system = false).evaluate(key(), pin, listOf(leaf))
        assertTrue(decision is TrustDecision.Mismatch)
        val findings = liveCertFindings(service, pin, leaf.notBefore.time, leaf.notAfter.time, decision, clock)
        assertTrue(findings.any { it.kind == CheckupFindingKind.CERT_UNTRUSTED })
    }

    @Test
    fun sameKeyLeafRenewalFollowsAutoAccept() {
        val pin = pinOf("selfsigned_a", PinMode.LEAF)
        val renewed = load("selfsigned_a_renewed_samekey")
        val on = evaluator(auto = true, local = false, system = false).evaluate(key(), pin, listOf(renewed))
        assertTrue(on is TrustDecision.RenewedSameKey)
        val onFindings = liveCertFindings(service, pin, renewed.notBefore.time, renewed.notAfter.time, on, clock)
        assertTrue(onFindings.any { it.kind == CheckupFindingKind.CERT_SAME_KEY_RENEWAL && it.severity == CheckupSeverity.WARNING })
        assertFalse(onFindings.any { it.kind == CheckupFindingKind.CERT_CHANGED })
        val off = evaluator(auto = false, local = false, system = false).evaluate(key(), pin, listOf(renewed))
        assertTrue(off is TrustDecision.Mismatch)
        val offFindings = liveCertFindings(service, pin, renewed.notBefore.time, renewed.notAfter.time, off, clock)
        assertTrue(offFindings.any { it.kind == CheckupFindingKind.CERT_CHANGED && it.severity == CheckupSeverity.ISSUE })
    }

    @Test
    fun localCaNameMismatchIsReported() {
        val pin = pinOf("localca_leaf_direct", PinMode.LOCAL_CA)
        val wrong = load("localca_leaf_wronghost")
        val decision = evaluator(auto = true, local = true, system = false).evaluate(key(), pin, listOf(wrong))
        val findings = liveCertFindings(service, pin, wrong.notBefore.time, wrong.notAfter.time, decision, clock)
        assertTrue(findings.any { it.kind == CheckupFindingKind.CERT_NAME_MISMATCH })
    }

    private fun evaluator(auto: Boolean, local: Boolean, system: Boolean) = TrustEvaluator(
        localCa = LocalCaVerifier(
            { if (local) listOf(load("localca_root")) else emptyList() },
            { if (local) listOf(load("localca_intermediate")) else emptyList() },
            { clock },
        ),
        system = SystemTrust { _, _ -> system },
        clock = { clock },
        autoAcceptSameKey = { auto },
    )

    private fun key() = HostKey.of("svc.example.lab", 443)

    private fun load(name: String): X509Certificate =
        loadCertificate(javaClass.classLoader.getResource("fixtures/tls/$name.crt.pem")!!.readBytes())

    private fun pinOf(name: String, mode: PinMode): CertPinEntity {
        val cert = fingerprints.jsonObject.getValue("certs").jsonObject.getValue(name).jsonObject
        val observed = load(name).toObserved()
        return CertPinEntity(
            host = "svc.example.lab",
            port = 443,
            mode = mode.name,
            certSha256 = cert.getValue("sha256_cert").jsonPrimitive.content,
            spkiSha256 = cert.getValue("sha256_spki").jsonPrimitive.content,
            subject = cert.getValue("subject").jsonPrimitive.content,
            issuer = cert.getValue("issuer").jsonPrimitive.content,
            notBefore = observed.notBefore,
            notAfter = observed.notAfter,
            approvedAt = clock,
        )
    }
}
