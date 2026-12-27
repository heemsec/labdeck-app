package dev.heems.labdeck.checks

import android.content.Context
import android.os.PowerManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.heems.labdeck.LabDeckApplication
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/** Background checks stay on WorkManager. The next period is the retry, so this worker never calls retry. */
class StatusWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as LabDeckApplication
        val saved = app.container.settings.readNow()
        if (!saved.onboardingDone || saved.demoMode) {
            if (saved.demoMode) dev.heems.labdeck.widget.pushWidgetFrom(app, force = true)
            return Result.success()
        }
        val power = applicationContext.getSystemService(PowerManager::class.java)
        if (power?.isPowerSaveMode == true) {
            dev.heems.labdeck.widget.pushWidgetFrom(app, force = true)
            return Result.success()
        }
        try {
            withTimeout(60_000) { app.container.engine.checkAll() }
        } catch (_: TimeoutCancellationException) {
            return Result.success()
        }
        return Result.success()
    }
}
