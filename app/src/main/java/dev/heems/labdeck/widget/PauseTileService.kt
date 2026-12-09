package dev.heems.labdeck.widget

import android.service.quicksettings.TileService
import dev.heems.labdeck.LabDeckApplication
import dev.heems.labdeck.checks.postRenewalNotice
import dev.heems.labdeck.net.EvalMode
import dev.heems.labdeck.net.LanGate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class PauseTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        val app = application as LabDeckApplication
        val settings = app.container.settings.readNow()
        val (state, subtitle) = pauseTileState(
            adGuardAdded = settings.adguardServiceId.isNotBlank(),
            credentialsSaved = app.container.secrets.has(dev.heems.labdeck.security.SecretBox.ADGUARD),
            permissionGranted = true,
        )
        qsTile?.apply {
            this.state = state
            this.subtitle = subtitle
            contentDescription = "Pause ad blocker, $subtitle"
            updateTile()
        }
    }

    override fun onClick() {
        val app = application as LabDeckApplication
        val settings = app.container.settings.readNow()
        if (settings.adguardServiceId.isBlank() || !app.container.secrets.has(dev.heems.labdeck.security.SecretBox.ADGUARD)) {
            show("Not set up")
            return
        }
        scope.launch {
            val message = withContext(Dispatchers.IO) {
                val service = app.container.repository.servicesOnce().firstOrNull { it.id == settings.adguardServiceId }
                    ?: return@withContext "Not set up"
                val stored = app.container.secrets.get(dev.heems.labdeck.security.SecretBox.ADGUARD).orEmpty()
                val user = stored.substringBefore('\n')
                val pass = stored.substringAfter('\n', "")
                runCatching {
                    pauseOnLan(
                        app.container.gate,
                        service.url,
                        settings.adguardPauseMinutes * 60_000L,
                        user,
                        pass,
                    ) { path, body, username, password ->
                        val client = app.container.pinnedClients.forUrl(service.url)
                        postPause(client, service.url.trimEnd('/') + path, body, username, password)
                    }
                }.getOrElse { "Couldn't pause the ad blocker" }
            }
            show(message)
            if (message != "Paused") postRenewalNotice(app, message)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun show(subtitle: String) {
        qsTile?.apply {
            this.subtitle = subtitle.take(40)
            updateTile()
        }
    }
}

internal fun pauseOnLan(
    gate: LanGate,
    pageUrl: String,
    durationMs: Long,
    user: String,
    pass: String,
    call: (path: String, body: String, user: String, pass: String) -> Unit,
): String {
    val decision = gate.decide(pageUrl, EvalMode.DNS, asUrl = true)
    val outcome = pauseAdGuard(decision.allowed, { path, body -> call(path, body, user, pass) }, durationMs)
    return outcome.message
}

private fun postPause(client: OkHttpClient, url: String, body: String, user: String, pass: String) {
    withTimeoutUnavailable(client, url, body, user, pass)
}

private fun withTimeoutUnavailable(client: OkHttpClient, url: String, body: String, user: String, pass: String) {
    val request = Request.Builder()
        .url(url)
        .header("Authorization", Credentials.basic(user, pass))
        .post(body.toRequestBody("application/json".toMediaType()))
        .build()
    client.newCall(request).execute().close()
}
