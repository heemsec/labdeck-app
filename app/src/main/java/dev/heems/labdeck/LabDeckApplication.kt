package dev.heems.labdeck

import android.app.Application
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dev.heems.labdeck.checks.StatusWorker
import dev.heems.labdeck.checks.ensureHomelabChannels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class LabDeckApplication : Application() {
    lateinit var container: AppContainer
        private set
    private var screenOff: android.content.BroadcastReceiver? = null

    override fun onTerminate() {
        screenOff?.let { runCatching { unregisterReceiver(it) } }
        screenOff = null
        super.onTerminate()
    }

    override fun onCreate() {
        super.onCreate()
        dev.heems.labdeck.crash.CrashReporting.start(this)
        dev.heems.labdeck.data.consumePendingProfiles(this)
        container = AppContainer(this)
        dev.heems.labdeck.security.SessionLock.enabledNow = { container.settings.readNow().appLock }
        dev.heems.labdeck.security.SessionLock.timeoutNow = { container.settings.readNow().lockTimeoutMs }
        screenOff = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
                if (intent?.action == android.content.Intent.ACTION_SCREEN_OFF) {
                    dev.heems.labdeck.security.SessionLock.onScreenOff()
                }
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            this,
            screenOff,
            android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        ensureHomelabChannels(this)
        val request = PeriodicWorkRequestBuilder<StatusWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        CoroutineScope(Dispatchers.Default).launch {
            runCatching {
                dev.heems.labdeck.ui.shortcuts.syncFavoriteShortcuts(
                    this@LabDeckApplication,
                    container.repository.servicesOnce(),
                )
            }
        }
        runCatching {
            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "labdeck-status",
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }
}
