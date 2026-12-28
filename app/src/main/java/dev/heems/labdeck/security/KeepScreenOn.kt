package dev.heems.labdeck.security

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.view.Window
import android.view.WindowManager

/** Keep the window awake with FLAG_KEEP_SCREEN_ON. This does not take a wake lock. */
fun applyKeepScreenOn(window: Window, enabled: Boolean) {
    if (enabled) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

fun devicePluggedIn(context: Context): Boolean {
    val manager = context.getSystemService(BatteryManager::class.java)
    if (manager?.isCharging == true) return true
    val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val plugged = battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
    if (plugged != 0) return true
    val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    return status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
}
