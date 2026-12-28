package dev.heems.labdeck

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.ContextCompat
import dev.heems.labdeck.checks.CheckEngine
import dev.heems.labdeck.checks.OutageDiagnostics
import dev.heems.labdeck.checks.SecurityCheckupRunner
import dev.heems.labdeck.checks.cancelHomelabAlert
import dev.heems.labdeck.checks.postHomelabAlerts
import dev.heems.labdeck.data.LabDeckDatabase
import dev.heems.labdeck.data.LabDeckRepository
import dev.heems.labdeck.data.SettingsStore
import dev.heems.labdeck.data.loadTemplate
import dev.heems.labdeck.net.LanPolicy
import dev.heems.labdeck.net.gatedClient
import dev.heems.labdeck.net.LanGate
import dev.heems.labdeck.net.tls.AndroidSystemTrust
import dev.heems.labdeck.net.tls.CertProbe
import dev.heems.labdeck.net.tls.LocalCaVerifier
import dev.heems.labdeck.checks.postRenewalNotice
import dev.heems.labdeck.net.tls.PinnedClientFactory
import dev.heems.labdeck.net.tls.TrustEvaluator
import dev.heems.labdeck.security.pin.PinRepository
import dev.heems.labdeck.security.pin.TrustedCaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

class AppContainer(context: Context) {
    val applicationContext: Context = context.applicationContext
    val settings = SettingsStore(applicationContext)
    val database = LabDeckDatabase.open(applicationContext)
    private val policy = AtomicReference(settings.readNow().toPolicy())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val gate = LanGate(policy::get)
    val renewalNotice = MutableStateFlow<String?>(null)
    val trustedCas = TrustedCaRepository(database.trustedCas(), scope)
    val pins = PinRepository(database.pins(), database.pinEvents(), scope) { key ->
        val text = "Certificate renewed for ${key.value} (same key)"
        if (renewalNotice.value != text) {
            renewalNotice.value = text
            postRenewalNotice(applicationContext, text)
        }
    }
    val evaluator = TrustEvaluator(
        localCa = LocalCaVerifier(trustedCas::roots, trustedCas::intermediates, System::currentTimeMillis),
        system = AndroidSystemTrust(),
        clock = System::currentTimeMillis,
        autoAcceptSameKey = { settings.readNow().autoAcceptSameKey },
    )
    val probe = CertProbe(gate, ::recordBlocked)
    val pinnedClients = PinnedClientFactory(gatedClient(gate, ::recordBlocked), pins, evaluator) { decision ->
        scope.launch { pins.renew(decision) }
    }
    val secrets = dev.heems.labdeck.security.SecretBox(applicationContext)
    val repository = LabDeckRepository(database, gate)
    val templateExamples = loadTemplate(applicationContext).services
    val engine = CheckEngine(
        database = database,
        settings = settings,
        gate = gate,
        http = gatedClient(gate, ::recordBlocked),
        pinned = pinnedClients,
        certProbe = probe,
        pins = pins,
        permitted = { localNetworkGranted() },
        vpnActive = { vpnActive() },
        onBlocked = ::recordBlocked,
        postAlerts = { alerts ->
            if (dev.heems.labdeck.checks.alertsEnabled(applicationContext)) postHomelabAlerts(applicationContext, alerts)
        },
        cancelAlert = { cancelHomelabAlert(applicationContext, it) },
        onFinished = {
            val app = applicationContext as? LabDeckApplication
            if (app != null) dev.heems.labdeck.widget.pushWidgetFrom(app, force = false)
        },
        proxmoxHost = {
            dev.heems.labdeck.checks.proxmoxHostOf(
                dev.heems.labdeck.integrations.IntegrationFields(applicationContext)
                    .get(dev.heems.labdeck.integrations.IntegrationFields.PVE_URL),
            )
        },
    )
    private val diagnosticPins = PinnedClientFactory(gatedClient(gate, ::recordBlocked), pins, evaluator)
    val diagnostics = OutageDiagnostics(
        gate = gate,
        http = gatedClient(gate, ::recordBlocked),
        pinnedClient = { diagnosticPins.forUrl(it) },
        certProbe = probe,
        pins = pins,
        onBlocked = ::recordBlocked,
        sampleStatus = { id ->
            val services = dev.heems.labdeck.data.SampleCatalog.services(applicationContext)
            val results = dev.heems.labdeck.data.SampleCatalog.results(services)
            results[id]?.status
        },
    )
    val checkup = SecurityCheckupRunner(
        gate = gate,
        pinnedClient = { diagnosticPins.forUrl(it) },
        certProbe = probe,
        pins = pins,
        evaluator = evaluator,
        onBlocked = ::recordBlocked,
    )

    fun recordBlocked(host: String, port: Int, reasonCode: String, source: String) {
        val cleanHost = dev.heems.labdeck.data.BlockedLog.hostOnly(host) ?: "redacted"
        scope.launch {
            val now = System.currentTimeMillis()
            database.blocked().deleteOlderThan(now - dev.heems.labdeck.data.BlockedLog.RETAIN_MS)
            database.blocked().trimTo(dev.heems.labdeck.data.BlockedLog.MAX_ROWS)
            val match = database.blocked().recentMatch(source, cleanHost, reasonCode, now - 10 * 60_000L)
            if (match != null) {
                database.blocked().bump(match.id, now)
                return@launch
            }
            val flood = database.blocked().newRowsSince(now - 60_000L) >= 100
            val storedHost = if (flood) "*" else cleanHost
            val overflow = if (flood) database.blocked().recentMatch(source, "*", reasonCode, now - 10 * 60_000L) else null
            if (overflow != null) {
                database.blocked().bump(overflow.id, now)
                return@launch
            }
            database.blocked().insert(
                dev.heems.labdeck.data.BlockedRequestEntity(
                    timestamp = now,
                    host = storedHost,
                    port = port,
                    reasonCode = reasonCode,
                    source = source,
                ),
            )
        }
    }

    fun localNetworkGranted(): Boolean {
        if (Build.VERSION.SDK_INT < 37) return true
        return ContextCompat.checkSelfPermission(
            applicationContext,
            android.Manifest.permission.ACCESS_LOCAL_NETWORK,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    init {
        scope.launch {
            settings.flow.collect { value -> policy.set(value.toPolicy()) }
        }
    }

    private fun vpnActive(): Boolean {
        val manager = applicationContext.getSystemService(ConnectivityManager::class.java) ?: return false
        return manager.allNetworks.any { network ->
            manager.getNetworkCapabilities(network)
                ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }
    }
}
