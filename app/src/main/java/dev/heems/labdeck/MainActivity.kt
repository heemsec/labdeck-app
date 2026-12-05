package dev.heems.labdeck

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import dev.heems.labdeck.ui.LabDeckRoot
import dev.heems.labdeck.ui.LocalAppContainer

class MainActivity : ComponentActivity() {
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
        setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                val start = if (intent?.data?.host == "services") "Services" else "Dashboard"
                LabDeckRoot(startDestination = start)
            }
        }
    }
}
