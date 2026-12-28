package dev.heems.labdeck

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import dev.heems.labdeck.security.SessionLock
import dev.heems.labdeck.security.applySecureWindow
import dev.heems.labdeck.ui.shortcuts.PendingEntryStore
import dev.heems.labdeck.ui.LabDeckRoot
import dev.heems.labdeck.ui.LocalAppContainer

class MainActivity : FragmentActivity() {
    private var openHistoryId by mutableStateOf<String?>(null)
    private var openCertHost by mutableStateOf<String?>(null)
    private var entryTick by androidx.compose.runtime.mutableIntStateOf(0)
    private var locked by mutableStateOf(true)
    private var screenOff: android.content.BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val container = (application as LabDeckApplication).container
        val dark = container.settings.readNow().isDark(resources.configuration)
        setTheme(if (dark) R.style.Theme_LabDeck else R.style.Theme_LabDeck_Light)
        super.onCreate(savedInstanceState)
        val bars = if (dark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        window.decorView.setBackgroundColor(if (dark) 0xFF0F1012.toInt() else 0xFFF6F6F7.toInt())
        val saved = container.settings.readNow()
        locked = SessionLock.blocks()
        applySecureWindow(window, saved.flagSecure, showingSecrets = false, lockOn = saved.appLock)
        dev.heems.labdeck.security.applyKeepScreenOn(window, false)
        accept(intent)
        screenOff = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                    SessionLock.onScreenOff()
                    locked = SessionLock.blocks()
                    if (locked) dev.heems.labdeck.security.applyKeepScreenOn(window, false)
                }
            }
        }
        ContextCompat.registerReceiver(
            this,
            screenOff,
            android.content.IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                LabDeckRoot(
                    startDestination = "Dashboard",
                    openHistoryId = openHistoryId,
                    onHistoryConsumed = { openHistoryId = null },
                    openCertHost = openCertHost,
                    onCertConsumed = { openCertHost = null },
                    entryTick = entryTick,
                    locked = locked,
                    onUnlock = ::promptUnlock,
                )
            }
        }
    }

    private fun promptUnlock() {
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    SessionLock.unlock()
                    locked = false
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.lock_title))
                .setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                )
                .build(),
        )
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        dev.heems.labdeck.ui.browser.BrowserSessionRegistry.current?.retainVisible()
    }

    override fun onStart() {
        super.onStart()
        SessionLock.onStart(SystemClock.elapsedRealtime())
        locked = SessionLock.blocks()
        if (locked) dev.heems.labdeck.security.applyKeepScreenOn(window, false)
        dev.heems.labdeck.ui.browser.BrowserSessionRegistry.current?.resumeOpen()
    }

    override fun onResume() {
        super.onResume()
        locked = SessionLock.blocks()
        if (locked) dev.heems.labdeck.security.applyKeepScreenOn(window, false)
    }

    override fun onPause() {
        locked = SessionLock.blocks()
        dev.heems.labdeck.security.applyKeepScreenOn(window, false)
        super.onPause()
    }

    override fun onStop() {
        dev.heems.labdeck.security.applyKeepScreenOn(window, false)
        if (!isChangingConfigurations) {
            dev.heems.labdeck.ui.browser.BrowserSessionRegistry.current?.pauseInBackground()
            SessionLock.onStop(SystemClock.elapsedRealtime())
            locked = SessionLock.blocks()
        }
        super.onStop()
    }

    override fun onDestroy() {
        screenOff?.let { runCatching { unregisterReceiver(it) } }
        screenOff = null
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        accept(intent)
    }

    private fun accept(incoming: Intent?) {
        if (PendingEntryStore.launchAccepted(incoming)) {
            entryTick += 1
        } else {
            PendingEntryStore.drop()
        }
        setIntent(Intent(Intent.ACTION_MAIN))
    }
}
