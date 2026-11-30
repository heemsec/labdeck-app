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
import dev.heems.labdeck.data.exampleUrls
import dev.heems.labdeck.data.loadTemplate
import dev.heems.labdeck.net.LanPolicy
import dev.heems.labdeck.net.gatedClient
import dev.heems.labdeck.net.LanGate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

class AppContainer(context: Context) {
    val applicationContext: Context = context.applicationContext
    val settings = SettingsStore(applicationContext)
    val database = LabDeckDatabase.open(applicationContext)
    private val policy = AtomicReference(LanPolicy())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val gate = LanGate(policy::get)
    private val examples = exampleUrls(loadTemplate(applicationContext))
    val repository = LabDeckRepository(database, gate, examples)
    val templateExamples = loadTemplate(applicationContext).services
    val engine = CheckEngine(
        database = database,
        settings = settings,
        gate = gate,
        http = gatedClient(gate) { host, reason ->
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
        },
        permitted = { localNetworkGranted() },
        vpnActive = { vpnActive() },
    )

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
