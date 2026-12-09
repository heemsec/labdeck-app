package dev.heems.labdeck.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import dev.heems.labdeck.checks.ensureHomelabChannels
import dev.heems.labdeck.checks.postDeviceAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun setTileEnabled(context: Context, service: Class<*>, enabled: Boolean) {
    context.packageManager.setComponentEnabledSetting(
        ComponentName(context, service),
        if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        PackageManager.DONT_KILL_APP,
    )
}

object TileActions {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun run(service: TileService, block: () -> Unit) {
        if (service.isSecure && service.isLocked) service.unlockAndRun(block) else block()
    }
}

fun localNetworkAllowed(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < 37) return true
    return ContextCompat.checkSelfPermission(
        context,
        android.Manifest.permission.ACCESS_LOCAL_NETWORK,
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
}

fun openPermissionScreen(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        .setData(Uri.parse("package:${context.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

internal fun notifyDeviceAction(context: Context, text: String) {
    ensureHomelabChannels(context)
    postDeviceAction(context, text)
}
