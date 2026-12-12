package dev.heems.labdeck.net.tls

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.heems.labdeck.data.LabDeckDatabase
import dev.heems.labdeck.security.pin.PinRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.security.cert.CertificateException
import javax.net.ssl.SSLPeerUnverifiedException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PinnedHandshakeTest {
    @Test
    fun factoryTrustsThePinnedLeafAndRejectsADifferentOne() = runBlocking {
        val held = HeldCertificate.Builder()
            .commonName("nas.example.lab")
            .addSubjectAlternativeName("nas.example.lab")
            .build()
        val server = httpsServer(held)
        server.enqueue(MockResponse().setBody("ok"))
        server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "https://other.example.lab:${server.port}/"))
        server.start()
        val database = database()
        try {
            val pins = pins(database)
            val key = HostKey.of("nas.example.lab", server.port)
            pins.approve(key, held.certificate.toObserved(), PinMode.LEAF, allowExpired = true)
            val client = factory(pins).forUrl("https://nas.example.lab:${server.port}/")
            val response = client.newCall(Request.Builder().url("https://nas.example.lab:${server.port}/").build()).execute()
            assertEquals(200, response.code)
            response.close()

            val redirected = client.newCall(Request.Builder().url("https://nas.example.lab:${server.port}/").build()).execute()
            assertEquals(302, redirected.code)
            redirected.close()
            assertEquals("nas.example.lab", server.takeRequest().requestUrl?.host)
            assertEquals("nas.example.lab", server.takeRequest().requestUrl?.host)

            val other = HeldCertificate.Builder()
                .commonName("nas.example.lab")
                .addSubjectAlternativeName("nas.example.lab")
                .build()
            val mismatch = pins(database)
            val refused = mismatch.approve(key, other.certificate.toObserved(), PinMode.LEAF, allowExpired = true)
            assertTrue(refused is dev.heems.labdeck.security.pin.PinApproval.NeedsRepin)
            assertEquals(held.certificate.toObserved().certSha256, database.pins().get(key.host, key.port)?.certSha256)
            mismatch.repin(key, other.certificate.toObserved())
            val rejected = factory(mismatch).forUrl("https://nas.example.lab:${server.port}/")
            val failure = runCatching {
                rejected.newCall(Request.Builder().url("https://nas.example.lab:${server.port}/").build()).execute()
            }.exceptionOrNull()
            assertTrue(generateSequence(failure) { it.cause }.any { it is PinException && it is CertificateException })
        } finally {
            server.shutdown()
            database.close()
        }
    }

    @Test
    fun hostnameMismatchAndAForeignHostFail() {
        val held = HeldCertificate.Builder()
            .commonName("other.example.lab")
            .addSubjectAlternativeName("other.example.lab")
            .build()
        val server = httpsServer(held)
        server.enqueue(MockResponse().setBody("ok"))
        server.start()
        val database = database()
        try {
            val pins = pins(database)
            val key = HostKey.of("nas.example.lab", server.port)
            runBlocking { pins.approve(key, held.certificate.toObserved(), PinMode.LEAF, allowExpired = true) }
            val client = factory(pins).forUrl("https://nas.example.lab:${server.port}/")
            val mismatch = runCatching {
                client.newCall(Request.Builder().url("https://nas.example.lab:${server.port}/").build()).execute()
            }.exceptionOrNull()
            assertTrue(generateSequence(mismatch) { it.cause }.any { it is SSLPeerUnverifiedException })
            val foreign = runCatching {
                client.newCall(Request.Builder().url("https://other.example.lab:${server.port}/").build()).execute()
            }.exceptionOrNull()
            assertTrue(foreign is java.io.IOException || generateSequence(foreign) { it.cause }.any { it is java.io.IOException })
        } finally {
            server.shutdown()
            database.close()
        }
    }

    private fun httpsServer(held: HeldCertificate): MockWebServer {
        val certs = HandshakeCertificates.Builder().heldCertificate(held).build()
        return MockWebServer().apply { useHttps(certs.sslSocketFactory(), false) }
    }

    private fun database(): LabDeckDatabase {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        return Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
    }

    private fun pins(database: LabDeckDatabase) = PinRepository(
        database.pins(),
        database.pinEvents(),
        CoroutineScope(Dispatchers.Unconfined),
    )

    private fun factory(pins: PinRepository) = PinnedClientFactory(
        OkHttpClient.Builder().dns { listOf(InetAddress.getByName("127.0.0.1")) }.build(),
        pins,
        TrustEvaluator(
            LocalCaVerifier(roots = { emptyList() }, intermediates = { emptyList() }, clock = { System.currentTimeMillis() }),
            system = SystemTrust { _, _ -> false },
            clock = { System.currentTimeMillis() },
            autoAcceptSameKey = { false },
        ),
    )
}
