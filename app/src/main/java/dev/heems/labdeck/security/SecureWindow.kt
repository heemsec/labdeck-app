package dev.heems.labdeck.security

import android.os.Build
import android.view.Window
import android.view.WindowManager

/** Screenshots are allowed by default. FLAG_SECURE stays on while Block screenshots is on, and while a secret is on screen. Recents stay hidden while app lock is on. */
fun applySecureWindow(window: Window, settingOn: Boolean, showingSecrets: Boolean, lockOn: Boolean = false) {
    if (settingOn || showingSecrets) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    if (Build.VERSION.SDK_INT >= 33) {
        window.decorView.rootView
        (window.context as? android.app.Activity)?.setRecentsScreenshotEnabled(!lockOn && !settingOn && !showingSecrets)
    }
}

fun secretsVisible(vararg values: String): Boolean = values.any { it.isNotEmpty() }
