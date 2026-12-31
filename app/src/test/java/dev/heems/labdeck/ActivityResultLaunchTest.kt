package dev.heems.labdeck

import android.Manifest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ActivityResultLaunchTest {
    @Test
    fun localNetworkPermissionLaunchDoesNotCrash() {
        launchWithoutException(
            "local-network",
            ActivityResultContracts.RequestPermission(),
            Manifest.permission.ACCESS_LOCAL_NETWORK,
        )
    }

    @Test
    fun notificationPermissionLaunchDoesNotCrash() {
        launchWithoutException(
            "alerts",
            ActivityResultContracts.RequestPermission(),
            Manifest.permission.POST_NOTIFICATIONS,
        )
    }

    @Test
    fun backupExportLaunchDoesNotCrash() {
        launchWithoutException(
            "export",
            ActivityResultContracts.CreateDocument("application/octet-stream"),
            "homelabdeck-backup.bin",
        )
    }

    @Test
    fun backupImportLaunchDoesNotCrash() {
        launchWithoutException(
            "import",
            ActivityResultContracts.OpenDocument(),
            arrayOf("application/octet-stream", "*/*"),
        )
    }

    private fun <I> launchWithoutException(
        key: String,
        contract: ActivityResultContract<I, *>,
        input: I,
    ) {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        try {
            val launcher = activity.activityResultRegistry.register(key, contract) { }
            try {
                launcher.launch(input)
            } catch (error: Throwable) {
                fail("${contract.javaClass.simpleName} launch threw ${error.javaClass.name}: ${error.message}")
            } finally {
                launcher.unregister()
            }
        } finally {
            activity.finish()
        }
    }
}
