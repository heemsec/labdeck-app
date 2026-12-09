package dev.heems.labdeck.widget

import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import dev.heems.labdeck.LabDeckApplication
import dev.heems.labdeck.checks.postRenewalNotice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.DatagramPacket
import java.net.DatagramSocket
import kotlinx.coroutines.CancellationException
import java.net.InetAddress

class WakeTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        val app = application as LabDeckApplication
        val settings = app.container.settings.readNow()
        val (state, subtitle) = wakeTileState(
            configured = validateWake(settings.wakeMac, settings.wakeBroadcast, settings.wakePort.toString()) == null && settings.wakeMac.isNotBlank(),
            permissionGranted = true,
        )
        qsTile?.apply {
            this.state = state
            this.subtitle = subtitle
            contentDescription = "Wake a device, $subtitle"
            updateTile()
        }
    }

    override fun onClick() {
        val app = application as LabDeckApplication
        val settings = app.container.settings.readNow()
        val mac = parseMac(settings.wakeMac)
        if (mac == null || validateWake(settings.wakeMac, settings.wakeBroadcast, settings.wakePort.toString()) != null) {
            show("Not set up")
            return
        }
        scope.launch {
            val message = withContext(Dispatchers.IO) {
                sendWake(app.container.gate, mac, settings.wakeBroadcast, settings.wakePort)
            }
            show(message ?: "Sent")
            if (message != null) postRenewalNotice(app, "Couldn't wake the device")
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun show(subtitle: String) {
        qsTile?.apply {
            this.subtitle = subtitle
            updateTile()
        }
    }
}

internal suspend fun sendWake(gate: dev.heems.labdeck.net.LanGate, mac: ByteArray, broadcast: String, port: Int): String? {
    val decision = gate.decide(broadcast)
    if (!decision.allowed) return "That address is not on the LAN."
    return try {
        withTimeout(3_000) {
            val bytes = magicPacket(mac)
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.send(DatagramPacket(bytes, bytes.size, InetAddress.getByName(broadcast), port))
            }
        }
        null
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        "Couldn't wake the device"
    }
}

@Suppress("unused")
private val sdkGuard = Build.VERSION.SDK_INT
