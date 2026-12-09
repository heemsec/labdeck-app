package dev.heems.labdeck

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.heems.labdeck.ui.shortcuts.PendingEntryStore
import dev.heems.labdeck.ui.LabDeckRoot
import dev.heems.labdeck.ui.LocalAppContainer

class MainActivity : ComponentActivity() {
    private var openHistoryId by mutableStateOf<String?>(null)
    private var openCertHost by mutableStateOf<String?>(null)
    private var entryTick by androidx.compose.runtime.mutableIntStateOf(0)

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
        accept(intent)
        setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                LabDeckRoot(
                    startDestination = "Dashboard",
                    openHistoryId = openHistoryId,
                    onHistoryConsumed = { openHistoryId = null },
                    openCertHost = openCertHost,
                    onCertConsumed = { openCertHost = null },
                    entryTick = entryTick,
                )
            }
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        dev.heems.labdeck.ui.browser.BrowserSessionRegistry.current?.retainVisible()
    }

    override fun onStart() {
        super.onStart()
        dev.heems.labdeck.ui.browser.BrowserSessionRegistry.current?.resumeOpen()
    }

    override fun onStop() {
        if (!isChangingConfigurations) {
            dev.heems.labdeck.ui.browser.BrowserSessionRegistry.current?.pauseInBackground()
        }
        super.onStop()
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
