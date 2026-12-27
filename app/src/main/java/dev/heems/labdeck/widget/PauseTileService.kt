package dev.heems.labdeck.widget

import android.service.quicksettings.TileService
import dev.heems.labdeck.LabDeckApplication
import dev.heems.labdeck.net.EvalMode
import dev.heems.labdeck.net.LanGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class PauseTileService : TileService() {
    override fun onStartListening() {
        val app = application as LabDeckApplication
        val settings = app.container.settings.readNow()
        val (state, subtitle) = pauseTileState(
            adGuardAdded = settings.adguardServiceId.isNotBlank(),
            credentialsSaved = app.container.secrets.has(dev.heems.labdeck.security.SecretBox.ADGUARD),
            permissionGranted = localNetworkAllowed(this),
        )
        qsTile?.apply {
            if (settings.adguardServiceName.isNotBlank()) label = settings.adguardServiceName
            this.state = state
            this.subtitle = subtitle
            contentDescription = "Pause ad blocker, $subtitle"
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
                val message = try {
                    withContext(Dispatchers.IO) { pauseNow(app) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    "Couldn't pause the ad blocker"
                }
                show(message)
                if (message != "Paused") notifyDeviceAction(app, message)
            }
        }
    }

    private fun show(subtitle: String) {
        qsTile?.apply {
            this.subtitle = subtitle.take(40)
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

private fun pauseNow(app: LabDeckApplication): String {
    val settings = app.container.settings.readNow()
    if (settings.adguardServiceId.isBlank() || !app.container.secrets.has(dev.heems.labdeck.security.SecretBox.ADGUARD)) {
        return "Not set up"
    }
    val service = kotlinx.coroutines.runBlocking { app.container.repository.servicesOnce() }
        .firstOrNull { it.id == settings.adguardServiceId }
        ?: return "Not set up"
    val stored = app.container.secrets.get(dev.heems.labdeck.security.SecretBox.ADGUARD).orEmpty()
    val allowlist = settings.cleartextHosts.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    val onLan = app.container.gate.decide(service.url, asUrl = true).allowed
    savedLoginDecision(stored, service.url, allowlist, onLan)?.let { return it }
    val (user, pass) = adGuardLoginFor(stored, service.url) ?: return "Check the saved login"
    return pauseOnLan(
        app.container.gate,
        service.url,
        settings.adguardPauseMinutes * 60_000L,
        user,
        pass,
    ) { path, body, username, password ->
        val client = app.container.pinnedClients.forUrl(service.url)
        postPause(client, service.url.trimEnd('/') + path, body, username, password)
    }
}

internal fun pauseOnLan(
    gate: LanGate,
    pageUrl: String,
    durationMs: Long,
    user: String,
    pass: String,
    call: (path: String, body: String, user: String, pass: String) -> String,
): String {
    val decision = gate.decide(pageUrl, EvalMode.DNS, asUrl = true)
    val outcome = pauseAdGuard(decision.allowed, { path, body -> call(path, body, user, pass) }, durationMs)
    return outcome.message
}

internal fun postPause(client: OkHttpClient, url: String, body: String, user: String, pass: String): String {
    val request = Request.Builder()
        .url(url)
        .header("Authorization", Credentials.basic(user, pass))
        .post(body.toRequestBody("application/json".toMediaType()))
        .build()
    client.newCall(request).execute().use { response ->
        return pauseMessage(response.code)
    }
}
