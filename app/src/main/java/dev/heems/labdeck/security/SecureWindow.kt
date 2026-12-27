package dev.heems.labdeck.security

import android.os.Build
import android.view.Window
import android.view.WindowManager

/** Screenshots are off by default, and always off while a secret is on screen. */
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
