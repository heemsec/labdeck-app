package dev.heems.labdeck.checks

import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.tls.CertProbe
import dev.heems.labdeck.security.pin.PinRepository
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.heems.labdeck.data.LabDeckDatabase

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OutageRunnerTest {
    @Test
    fun sampleModeDoesNotTouchTheNetwork() = runBlocking {
        var resolved = false
        val gate = LanGate(resolver = {
            resolved = true
            listOf("192.168.1.20")
        })
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val database = Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
        val pins = PinRepository(database.pins(), database.pinEvents(), kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined)) {}
        val diagnostics = OutageDiagnostics(
            gate = gate,
            http = OkHttpClient(),
            pinnedClient = { OkHttpClient() },
            certProbe = CertProbe(gate) { _, _, _, _ -> },
            pins = pins,
            sampleStatus = { "DOWN" },
            icmp = { _, _ -> error("icmp") },
            tcp = { _, _, _ -> error("tcp") },
        )
        val report = diagnostics.run(
            ServiceEntity("demo-0", "NAS", "Server", "https://nas.example.lab/", "", "HTTP"),
            DiagnosticEnvironment(demoMode = true, atHome = true, permissionOff = false),
        )
        assertFalse(resolved)
        assertFalse(report.ranNetwork)
        assertTrue(report.likelyCause.contains("Sample diagnostics"))
        assertTrue(report.steps.any { it.title == "Sample diagnostics" })
        database.close()
    }

    @Test
    fun blockedDocumentationAddressNeverConnects() = runBlocking {
        var tcpCalls = 0
        val gate = LanGate(resolver = { listOf("192.0.2.10") })
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val database = Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
        val pins = PinRepository(database.pins(), database.pinEvents(), kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined)) {}
        val diagnostics = OutageDiagnostics(
            gate = gate,
            http = OkHttpClient(),
            pinnedClient = { OkHttpClient() },
            certProbe = CertProbe(gate) { _, _, _, _ -> },
            pins = pins,
            icmp = { _, _ -> tcpCalls += 1; false },
            tcp = { _, _, _ -> tcpCalls += 1; "NO RESPONSE" },
        )
        val report = diagnostics.run(
            ServiceEntity("svc", "Public", "Server", "https://192.0.2.10/", "", "HTTP"),
            DiagnosticEnvironment(demoMode = false, atHome = true, permissionOff = false),
        )
        assertEquals(0, tcpCalls)
        assertTrue(report.likelyCause.contains("LanGate blocked"))
        database.close()
    }

    @Test
    fun lanGateRefusalIsRecordedForDiagnose() = runBlocking {
        val blocked = mutableListOf<String>()
        val gate = LanGate(resolver = { listOf("192.0.2.10") })
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val database = Room.inMemoryDatabaseBuilder(context, LabDeckDatabase::class.java).allowMainThreadQueries().build()
        val pins = PinRepository(database.pins(), database.pinEvents(), kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined)) {}
        val diagnostics = OutageDiagnostics(
            gate = gate,
            http = OkHttpClient(),
            pinnedClient = { OkHttpClient() },
            certProbe = CertProbe(gate) { _, _, _, _ -> },
            pins = pins,
            onBlocked = { _, _, reason, source -> blocked += "$source:$reason" },
        )
        diagnostics.run(
            ServiceEntity("svc", "Public", "Server", "https://192.0.2.10/", "", "HTTP"),
            DiagnosticEnvironment(demoMode = false, atHome = true, permissionOff = false),
        )
        assertTrue(blocked.any { it.startsWith("diagnose:") })
        database.close()
    }
}
