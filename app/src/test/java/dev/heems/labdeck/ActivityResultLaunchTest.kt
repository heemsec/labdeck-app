package dev.heems.labdeck

import android.Manifest
import android.app.Activity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ActivityResultLaunchTest {
    @Test
    fun localNetworkPermissionLaunchAcceptsActivityResultRequestCode() {
        launchPermission(
            "local-network",
            Manifest.permission.ACCESS_LOCAL_NETWORK,
        )
    }

    @Test
    fun notificationPermissionLaunchAcceptsActivityResultRequestCode() {
        launchPermission(
            "alerts",
            Manifest.permission.POST_NOTIFICATIONS,
        )
    }

    @Test
    fun backupExportLaunchAcceptsActivityResultRequestCode() {
        launchForStartedActivity(
            "export",
            ActivityResultContracts.CreateDocument("application/octet-stream"),
            "homelabdeck-backup.bin",
        )
    }

    @Test
    fun backupImportLaunchAcceptsActivityResultRequestCode() {
        launchForStartedActivity(
            "import",
            ActivityResultContracts.OpenDocument(),
            arrayOf("application/octet-stream", "*/*"),
        )
    }

    @Test
    fun editorImagePickerLaunchAcceptsActivityResultRequestCode() {
        launchForStartedActivity(
            "editor-image",
            ActivityResultContracts.PickVisualMedia(),
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    private fun launchPermission(key: String, permission: String) {
        launchAndAssert(key, ActivityResultContracts.RequestPermission(), permission) { activity ->
            val request = shadowOf(activity).lastRequestedPermission
            assertNotNull("$permission launch should request the permission", request)
            assertTrue(
                request!!.requestedPermissions.contains(permission),
            )
            assertActivityResultRequestCode(request.requestCode)
        }
    }

    private fun <I> launchForStartedActivity(
        key: String,
        contract: ActivityResultContract<I, *>,
        input: I,
    ) {
        launchAndAssert(key, contract, input) { activity ->
            val started = shadowOf(activity).nextStartedActivityForResult
            assertNotNull("${contract.javaClass.simpleName} launch should start an activity for result", started)
            assertNotNull(started!!.intent)
            assertActivityResultRequestCode(started.requestCode)
        }
    }

    private fun <I> launchAndAssert(
        key: String,
        contract: ActivityResultContract<I, *>,
        input: I,
        afterLaunch: (Activity) -> Unit,
    ) {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        try {
            val launcher = activity.activityResultRegistry.register(key, contract) { }
            try {
                launcher.launch(input)
            } catch (error: Throwable) {
                fail("${contract.javaClass.simpleName} launch threw ${error.javaClass.name}: ${error.message}")
            }
            afterLaunch(activity)
            launcher.unregister()
        } finally {
            activity.finish()
        }
    }

    private fun assertActivityResultRequestCode(requestCode: Int) {
        assertTrue(
            "Activity Result request code $requestCode should be >= 0x10000 and accepted",
            requestCode >= 0x10000,
        )
    }
}
