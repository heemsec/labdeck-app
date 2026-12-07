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
import dev.heems.labdeck.checks.EXTRA_OPEN_HISTORY
import dev.heems.labdeck.ui.LabDeckRoot
import dev.heems.labdeck.ui.LocalAppContainer

class MainActivity : ComponentActivity() {
    private var openHistoryId by mutableStateOf<String?>(null)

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
        openHistoryId = intent?.getStringExtra(EXTRA_OPEN_HISTORY)
        setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                val start = if (intent?.data?.host == "services") "Services" else "Dashboard"
                val history = openHistoryId
                LabDeckRoot(
                    startDestination = start,
                    openHistoryId = history,
                    onHistoryConsumed = { openHistoryId = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openHistoryId = intent.getStringExtra(EXTRA_OPEN_HISTORY)
    }
}
