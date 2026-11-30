package dev.heems.labdeck.net.tls

import dev.heems.labdeck.data.CertPinEntity
import dev.heems.labdeck.security.pin.PinRecords
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.cert.X509Certificate

class PinMatchingTest {
    private val clock = 1_795_996_800_000L
    private val fingerprints = Json.parseToJsonElement(
        javaClass.classLoader.getResource("fixtures/tls/fingerprints.json")!!.readText(),
    ).jsonObject

    @Test
    fun hostKeyNormalizesSchemesAndAddresses() {
        assertEquals("nas.example.lab:443", HostKey.from("HTTPS://NAS.Example.Lab./x")?.value)
        assertEquals("192.168.1.10:80", HostKey.from("http://192.168.1.10")?.value)
        assertEquals("[fd00::5]:8006", HostKey.from("wss://[FD00::5]:8006")?.value)
        assertEquals(null, HostKey.from("ftp://192.168.1.10/"))
    }

    @Test
    fun exactLeafPinMatches() {
        val cert = load("selfsigned_a")
        val decision = evaluator(auto = true).evaluate(key(), pinOf("selfsigned_a"), listOf(cert))
        assertTrue(decision is TrustDecision.Trusted)
    }

    @Test
    fun sameSpkiRenewalIsAcceptedOnlyWhenEnabled() {
        val renewed = load("selfsigned_a_renewed_samekey")
        val on = evaluator(auto = true).evaluate(key(), pinOf("selfsigned_a"), listOf(renewed))
        assertTrue(on is TrustDecision.RenewedSameKey)
        val off = evaluator(auto = false).evaluate(key(), pinOf("selfsigned_a"), listOf(renewed))
        val mismatch = off as TrustDecision.Mismatch
        assertTrue(mismatch.sameKey)
    }

    @Test
    fun changedKeyIsAMismatch() {
        val decision = evaluator(auto = true).evaluate(key(), pinOf("selfsigned_a"), listOf(load("selfsigned_b_rekeyed")))
        val mismatch = decision as TrustDecision.Mismatch
        assertFalse(mismatch.sameKey)
        assertEquals(MismatchReason.DIFFERENT_CERT, mismatch.reason)
    }

    @Test
    fun expiredPinRequiresAnExplicitAllowance() {
        val expired = load("selfsigned_a_expired")
        val blocked = evaluator(auto = true).evaluate(key(), pinOf("selfsigned_a_expired"), listOf(expired))
        assertEquals(MismatchReason.EXPIRED, (blocked as TrustDecision.Mismatch).reason)
        val allowed = evaluator(auto = true).evaluate(key(), pinOf("selfsigned_a_expired", allowExpired = true), listOf(expired))
        assertTrue(allowed is TrustDecision.Trusted)
    }

    @Test
    fun leafPinIgnoresHostname() {
        val wrong = evaluator(auto = true).evaluate(key(), pinOf("selfsigned_wronghost"), listOf(load("selfsigned_wronghost")))
        val nosan = evaluator(auto = true).evaluate(key(), pinOf("selfsigned_nosan_ip"), listOf(load("selfsigned_nosan_ip")))
        assertTrue(wrong is TrustDecision.Trusted)
        assertTrue(nosan is TrustDecision.Trusted)
    }

    @Test
    fun chainViaIntermediateAndEvilCa() {
        val root = load("localca_root")
        val intermediate = load("localca_intermediate")
        val leaf = load("localca_leaf_via_intermediate")
        val chain = loadAll("chain_via_intermediate.pem")
        val withIntermediate = verifier(listOf(root), listOf(intermediate))
        assertTrue(withIntermediate.verify(listOf(leaf), "svc.example.lab") is LocalCaResult.Ok)
        assertTrue(withIntermediate.verify(listOf(leaf), "192.168.1.10") is LocalCaResult.Ok)
        val leafOnly = verifier(listOf(root), emptyList())
        assertTrue(leafOnly.verify(listOf(leaf), "svc.example.lab") is LocalCaResult.NotIssuedByImportedCa)
        assertTrue(leafOnly.verify(chain, "svc.example.lab") is LocalCaResult.Ok)
        val evil = verifier(listOf(root), emptyList())
        val evilChain = listOf(load("evilca_leaf"), load("evilca_root"))
        assertTrue(evil.verify(evilChain, "svc.example.lab") is LocalCaResult.NotIssuedByImportedCa)
        assertTrue(verifier(listOf(root), emptyList()).verify(listOf(load("localca_leaf_expired")), "svc.example.lab") is LocalCaResult.Expired)
        assertTrue(verifier(listOf(root), emptyList()).verify(listOf(load("localca_leaf_wronghost")), "svc.example.lab") is LocalCaResult.NameMismatch)
    }

    @Test
    fun fingerprintLayoutAndRenewalEvent() {
        val hex = fingerprints.jsonObject.getValue("certs").jsonObject.getValue("selfsigned_a").jsonObject.getValue("sha256_cert").jsonPrimitive.content
        val lines = formatFingerprint(hex).lines()
        assertEquals(4, lines.size)
        assertTrue(lines.all { it.split(":").size == 8 })
        val pin = pinOf("selfsigned_a")
        val (updated, event) = PinRecords.renew(pin, load("selfsigned_a_renewed_samekey").toObserved(), clock)
        assertEquals("AUTO_RENEWED_SAME_KEY", event.action)
        assertEquals(pin.certSha256, event.oldSha256)
        assertEquals(updated.certSha256, event.newSha256)
        assertFalse(updated.certSha256 == pin.certSha256)
        assertEquals(pin.spkiSha256, updated.spkiSha256)
    }

    @Test
    fun proceedIsOnlyGrantedOnATrustedLeaf() {
        val source = listOf(
            java.io.File("src/main/java/dev/heems/labdeck/ui/browser/LabDeckWebView.kt"),
            java.io.File("app/src/main/java/dev/heems/labdeck/ui/browser/LabDeckWebView.kt"),
        ).first { it.isFile }.readText()
        assertEquals(1, Regex("handler\\.proceed\\(\\)").findAll(source).count())
    }

    private fun evaluator(auto: Boolean) = TrustEvaluator(
        localCa = verifier(emptyList(), emptyList()),
        system = SystemTrust { _, _ -> false },
        clock = { clock },
        autoAcceptSameKey = { auto },
    )

    private fun verifier(roots: List<X509Certificate>, intermediates: List<X509Certificate>) =
        LocalCaVerifier({ roots }, { intermediates }, { clock })

    private fun key() = HostKey.of("svc.example.lab", 443)

    private fun load(name: String): X509Certificate =
        loadCertificate(javaClass.classLoader.getResource("fixtures/tls/$name.crt.pem")!!.readBytes())

    private fun loadAll(name: String) =
        loadCertificates(javaClass.classLoader.getResource("fixtures/tls/$name")!!.readBytes())

    private fun pinOf(name: String, allowExpired: Boolean = false): CertPinEntity {
        val cert = fingerprints.jsonObject.getValue("certs").jsonObject.getValue(name).jsonObject
        return CertPinEntity(
            host = "svc.example.lab",
            port = 443,
            mode = PinMode.LEAF.name,
            certSha256 = cert.getValue("sha256_cert").jsonPrimitive.content,
            spkiSha256 = cert.getValue("sha256_spki").jsonPrimitive.content,
            subject = cert.getValue("subject").jsonPrimitive.content,
            issuer = cert.getValue("issuer").jsonPrimitive.content,
            notBefore = 0,
            notAfter = if (allowExpired || name.contains("expired")) 1 else clock + 86_400_000,
            allowExpired = allowExpired,
            approvedAt = clock,
        )
    }
}
