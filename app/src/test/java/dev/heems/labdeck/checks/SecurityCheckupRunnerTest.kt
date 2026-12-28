package dev.heems.labdeck.checks

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.heems.labdeck.data.LabDeckDatabase
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.tls.CertProbe
import dev.heems.labdeck.net.tls.HostKey
import dev.heems.labdeck.net.tls.ProbeResult
import dev.heems.labdeck.security.pin.PinRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SecurityCheckupRunnerTest {
    @Test
    fun sampleModeDoesNotTouchTheNetwork() = runBlocking {
        var resolved = false
        var handshakes = 0
        var fetches = 0
        val gate = LanGate(resolver = {
            resolved = true
            listOf("192.168.1.20")
        })
        val runner = runner(
            gate = gate,
            handshake = {
                handshakes += 1
                ProbeResult.Failed("TLS_ALERT", "no")
            },
            fetchHeaders = { _, _, _ ->
                fetches += 1
                HeaderRead(SafeSecurityHeaders())
            },
        )
        val report = runner.run(
            listOf(ServiceEntity("demo-0", "NAS", "Server", "https://nas.example.lab/", "", "HTTP")),
            emptyList(),
            CheckupEnvironment(demoMode = true, atHome = true, permissionOff = false),
        )
        assertFalse(resolved)
        assertEquals(0, handshakes)
        assertEquals(0, fetches)
        assertFalse(report.ranNetwork)
        assertTrue(report.sample)
        assertTrue(report.headline.contains("Sample"))
    }

    @Test
    fun blockedDocumentationAddressNeverConnects() = runBlocking {
        var fetches = 0
        var handshakes = 0
        val blocked = mutableListOf<String>()
        val gate = LanGate(resolver = { listOf("192.0.2.10") })
        val runner = runner(
            gate = gate,
            onBlocked = { _, _, reason, source -> blocked += "$source:$reason" },
            handshake = {
                handshakes += 1
                ProbeResult.Failed("TLS_ALERT", "no")
            },
            fetchHeaders = { _, _, _ ->
                fetches += 1
                HeaderRead(null)
            },
        )
        val report = runner.run(
            listOf(ServiceEntity("svc", "Public", "Server", "https://192.0.2.10/", "", "HTTP")),
            emptyList(),
            CheckupEnvironment(demoMode = false, atHome = true, permissionOff = false),
        )
        assertEquals(0, fetches)
        assertEquals(0, handshakes)
        assertTrue(blocked.any { it.startsWith("checkup:") })
        assertEquals(CheckupServiceOutcome.FINDINGS, report.services.single().outcome)
        assertTrue(report.services.single().uncheckedReason!!.contains("LanGate"))
        assertFalse(report.ranNetwork)
    }

    @Test
    fun awayHttpsWithoutSavedFindingsIsUncheckedNotPassed() = runBlocking {
        val gate = LanGate(resolver = { error("should not resolve") })
        val pinHost = "nas.lab"
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val database = Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
        val pins = PinRepository(database.pins(), database.pinEvents(), CoroutineScope(Dispatchers.Unconfined))
        database.pins().upsert(
            dev.heems.labdeck.data.CertPinEntity(
                host = pinHost,
                port = 443,
                mode = "LEAF",
                certSha256 = "AA",
                spkiSha256 = "BB",
                subject = "CN=nas.lab",
                issuer = "CN=nas.lab",
                notBefore = 1L,
                notAfter = System.currentTimeMillis() + 40L * 86_400_000L,
                approvedAt = 1L,
            ),
        )
        val key = HostKey.of(pinHost, 443)
        var spins = 0
        while (pins.peek(key) == null && spins < 40) {
            kotlinx.coroutines.delay(25)
            spins += 1
        }
        assertTrue(pins.peek(key) != null)
        val report = runner(gate = gate, pins = pins).run(
            listOf(ServiceEntity("svc", "NAS", "Server", "https://nas.lab/", "", "HTTP")),
            emptyList(),
            CheckupEnvironment(demoMode = false, atHome = false, permissionOff = false),
        )
        assertEquals(CheckupServiceOutcome.UNCHECKED, report.services.single().outcome)
        assertFalse(report.ranNetwork)
        database.close()
    }

    @Test
    fun needsAttentionSkipsTheLiveCheck() = runBlocking {
        var resolved = false
        val gate = LanGate(resolver = {
            resolved = true
            listOf("192.168.1.20")
        })
        val report = runner(gate).run(
            listOf(ServiceEntity("svc", "NAS", "Server", "https://nas.lab/", "", "HTTP", needsAttention = true)),
            emptyList(),
            CheckupEnvironment(demoMode = false, atHome = true, permissionOff = false),
        )
        assertFalse(resolved)
        assertEquals(CheckupServiceOutcome.FINDINGS, report.services.single().outcome)
        assertTrue(report.services.single().uncheckedReason!!.contains("needs attention"))
        assertFalse(report.ranNetwork)
    }

    private fun runner(
        gate: LanGate,
        pins: PinRepository? = null,
        onBlocked: (String, Int, String, String) -> Unit = { _, _, _, _ -> },
        handshake: suspend (HostKey) -> ProbeResult = { ProbeResult.Failed("TLS_ALERT", "no") },
        fetchHeaders: (String, Long, Boolean) -> HeaderRead = { _, _, _ -> HeaderRead(SafeSecurityHeaders()) },
        evaluator: dev.heems.labdeck.net.tls.TrustEvaluator = dummyEvaluator(),
    ): SecurityCheckupRunner {
        val resolvedPins = pins ?: run {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            val database = Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
            PinRepository(database.pins(), database.pinEvents(), CoroutineScope(Dispatchers.Unconfined))
        }
        return SecurityCheckupRunner(
            gate = gate,
            pinnedClient = { OkHttpClient() },
            certProbe = CertProbe(gate) { _, _, _, _ -> },
            pins = resolvedPins,
            evaluator = evaluator,
            onBlocked = onBlocked,
            handshake = handshake,
            fetchHeaders = fetchHeaders,
        )
    }

    private fun dummyEvaluator() = dev.heems.labdeck.net.tls.TrustEvaluator(
        localCa = dev.heems.labdeck.net.tls.LocalCaVerifier({ emptyList() }, { emptyList() }, System::currentTimeMillis),
        system = dev.heems.labdeck.net.tls.SystemTrust { _, _ -> false },
        clock = System::currentTimeMillis,
        autoAcceptSameKey = { true },
    )
}
