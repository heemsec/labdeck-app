package dev.heems.labdeck.widget

import android.service.quicksettings.TileService
import dev.heems.labdeck.LabDeckApplication
import dev.heems.labdeck.net.LanGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicReference

class WakeTileService : TileService() {
    override fun onStartListening() {
        val app = application as LabDeckApplication
        val settings = app.container.settings.readNow()
        val device = selectedWakeDevice(settings.wakeDevices, settings.wakeSelected)
        val configured = device != null && validateWake(device.mac, device.broadcast, device.port.toString()) == null
        val (state, subtitle) = wakeTileState(configured, localNetworkAllowed(this))
        qsTile?.apply {
            this.state = state
            this.subtitle = if (configured) device?.name ?: subtitle else subtitle
            contentDescription = "Wake a device, $subtitle"
            updateTile()
        }
    }

    override fun onClick() {
        if (dev.heems.labdeck.security.SessionLock.blocks()) {
            openApp()
            return
        }
        TileActions.run(this) {
            if (!localNetworkAllowed(this)) {
                openPermissionScreen(this)
                return@run
            }
            val app = application as LabDeckApplication
            TileActions.scope.launch {
                val settings = app.container.settings.readNow()
                val device = selectedWakeDevice(settings.wakeDevices, settings.wakeSelected)
                val mac = device?.let { parseMac(it.mac) }
                if (device == null || mac == null) {
                    show("Not set up")
                    return@launch
                }
                val message = withContext(Dispatchers.IO) {
                    sendWake(app.container.gate, mac, device.broadcast, device.port)
                }
                show(message ?: "Sent")
                if (message != null) notifyDeviceAction(app, "Couldn't wake the device")
            }
        }
    }

    private fun show(subtitle: String) {
        qsTile?.apply {
            this.subtitle = subtitle
            updateTile()
        }
    }

    private fun openApp() {
        val intent = android.content.Intent(this, dev.heems.labdeck.MainActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            collapseWithPendingIntent(intent)
        } else {
            collapseWithIntent(intent)
        }
    }

    @androidx.annotation.RequiresApi(34)
    @android.annotation.SuppressLint("NewApi")
    private fun collapseWithPendingIntent(intent: android.content.Intent) {
            val pending = android.app.PendingIntent.getActivity(
                this,
                0,
                intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(pending)
    }

    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    private fun collapseWithIntent(intent: android.content.Intent) {
        @Suppress("DEPRECATION")
        startActivityAndCollapse(intent)
    }
}

internal fun sendWake(gate: LanGate, mac: ByteArray, broadcast: String, port: Int): String? {
    val decision = gate.decide(broadcast)
    if (!decision.allowed) return "That address is not on the LAN."
    val address = pinnedWakeAddress(decision.connectIps) ?: return "That address is not on the LAN."
    return sendPacket(mac, address, port)
}

internal fun sendPacket(mac: ByteArray, address: InetAddress, port: Int): String? {
    val bytes = magicPacket(mac)
    val packet = DatagramPacket(bytes, bytes.size, address, port)
    val socket = DatagramSocket()
    val failure = AtomicReference<String?>(null)
    return try {
        socket.broadcast = true
        socket.soTimeout = 3_000
        val worker = Thread {
            try {
                socket.send(packet)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failure.set("Couldn't wake the device")
            }
        }
        worker.start()
        worker.join(3_000)
        if (worker.isAlive) {
            socket.close()
            worker.join(500)
            "Couldn't wake the device"
        } else {
            failure.get()
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        "Couldn't wake the device"
    } finally {
        runCatching { socket.close() }
    }
}
