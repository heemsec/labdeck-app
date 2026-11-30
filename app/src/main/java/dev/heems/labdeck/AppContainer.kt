package dev.heems.labdeck

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.ContextCompat
import dev.heems.labdeck.checks.CheckEngine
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
    val pins = PinRepository(database.pins(), database.pinEvents(), scope) { host ->
        renewalNotice.value = "Certificate renewed for $host (same key)"
    }
    val evaluator = TrustEvaluator(
        localCa = LocalCaVerifier(trustedCas::roots, trustedCas::intermediates, System::currentTimeMillis),
        system = AndroidSystemTrust(),
        clock = System::currentTimeMillis,
        autoAcceptSameKey = { settings.readNow().autoAcceptSameKey },
    )
    val probe = CertProbe(gate, ::recordBlocked)
    val repository = LabDeckRepository(database, gate)
    val templateExamples = loadTemplate(applicationContext).services
    val engine = CheckEngine(
        database = database,
        settings = settings,
        gate = gate,
        http = gatedClient(gate, ::recordBlocked),
        permitted = { localNetworkGranted() },
        vpnActive = { vpnActive() },
        onBlocked = ::recordBlocked,
    )

    private fun recordBlocked(host: String, reason: String) {
        scope.launch {
            database.blocked().insert(
                dev.heems.labdeck.data.BlockedRequestEntity(
                    timestamp = System.currentTimeMillis(),
                    host = host,
                    reasonCode = reason,
                    reason = reason,
                ),
            )
        }
    }

    init {
        scope.launch {
            settings.flow.collect { value -> policy.set(value.toPolicy()) }
        }
    }

    private fun localNetworkGranted(): Boolean {
        if (Build.VERSION.SDK_INT < 37) return true
        return ContextCompat.checkSelfPermission(
            applicationContext,
            android.Manifest.permission.ACCESS_LOCAL_NETWORK,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun vpnActive(): Boolean {
        val manager = applicationContext.getSystemService(ConnectivityManager::class.java) ?: return false
        return manager.allNetworks.any { network ->
            manager.getNetworkCapabilities(network)
                ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }
    }
}
