package dev.heems.labdeck.net.tls

import dev.heems.labdeck.data.CertPinEntity
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.cert.CertificateException
import javax.net.ssl.SSLContext

class PinnedHandshakeTest {
    @Test
    fun pinnedLeafCompletesARealHandshakeAndADifferentLeafDoesNot() {
        val held = HeldCertificate.Builder().commonName("nas.example.lab").build()
        val serverCerts = HandshakeCertificates.Builder().heldCertificate(held).build()
        val server = MockWebServer()
        server.useHttps(serverCerts.sslSocketFactory(), false)
        server.enqueue(MockResponse().setBody("ok"))
        server.start()
        try {
            val pin = pinFor(held.certificate)
            val trusted = client(pin)
            val response = trusted.newCall(Request.Builder().url(server.url("/")).build()).execute()
            assertEquals(200, response.code)
            response.close()
            val other = HeldCertificate.Builder().commonName("nas.example.lab").build()
            val rejected = client(pinFor(other.certificate))
            val failure = runCatching {
                rejected.newCall(Request.Builder().url(server.url("/")).build()).execute()
            }.exceptionOrNull()
            assertTrue(failure != null)
        } finally {
            server.shutdown()
        }
    }

    private fun pinFor(cert: java.security.cert.X509Certificate) = CertPinEntity(
        host = "nas.example.lab",
        port = 443,
        mode = PinMode.LEAF.name,
        certSha256 = sha256Hex(cert.encoded),
        spkiSha256 = sha256Hex(cert.publicKey.encoded),
        subject = "CN=nas.example.lab",
        issuer = "CN=nas.example.lab",
        notBefore = 0,
        notAfter = Long.MAX_VALUE / 4,
        allowExpired = true,
        approvedAt = 1,
    )

    private fun client(pin: CertPinEntity): OkHttpClient {
        val key = HostKey.of(pin.host, pin.port)
        val manager = PinningTrustManager(
            key,
            { pin },
            TrustEvaluator(
                LocalCaVerifier(roots = { emptyList() }, intermediates = { emptyList() }, clock = { 1 }),
                system = SystemTrust { _, _ -> false },
                clock = { 1_700_000_000_000 },
                autoAcceptSameKey = { false },
            ),
            {},
        )
        val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(manager), null) }
        return OkHttpClient.Builder()
            .sslSocketFactory(context.socketFactory, manager)
            .hostnameVerifier { _, _ -> true }
            .build()
    }
}
