package dev.heems.labdeck.checks

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.heems.labdeck.LabDeckApplication

/** Background checks stay on WorkManager. The next period is the retry, so this worker never calls retry. */
class StatusWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as LabDeckApplication
        if (app.container.settings.readNow().onboardingDone) {
            app.container.engine.checkAll()
        }
        return Result.success()
    }
}
