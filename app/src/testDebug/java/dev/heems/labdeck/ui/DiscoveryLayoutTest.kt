package dev.heems.labdeck.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import dev.heems.labdeck.discovery.DiscoverySource
import dev.heems.labdeck.discovery.sampleLanDiscovery
import dev.heems.labdeck.ui.discovery.DiscoveryScreen
import dev.heems.labdeck.ui.theme.LabDeckTheme
import dev.heems.labdeck.ui.theme.LabDeckThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DiscoveryLayoutTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val report = sampleLanDiscovery()

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun phoneDarkShowsSampleDiscovery() {
        render(LabDeckThemeMode.Dark)
        compose.onNodeWithText("Sample discovery").assertIsDisplayed()
        compose.onNodeWithText("Sample discovery. Nothing is checked on the network, and nothing is saved.").assertIsDisplayed()
        save("discovery-phone-dark")
        compose.onNodeWithText("Proxmox").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("https://192.168.1.10:8006/").performScrollTo().assertIsDisplayed()
        save("discovery-phone-dark-results")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-notnight-xxhdpi")
    fun phoneLightShowsSampleDiscovery() {
        render(LabDeckThemeMode.Light)
        compose.onNodeWithText("Sample discovery").assertIsDisplayed()
        save("discovery-phone-light")
        compose.onNodeWithText("Home Assistant").performScrollTo().assertIsDisplayed()
        save("discovery-phone-light-results")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-night-mdpi", fontScale = 1.3f)
    fun tabletDarkLargeFontKeepsActionsVisible() {
        render(LabDeckThemeMode.Dark)
        compose.onNodeWithText("Run sample discovery again").assertIsDisplayed()
        compose.onNodeWithText("Close").assertIsDisplayed()
        compose.onNodeWithText("Review sample selection").performScrollTo().assertIsDisplayed()
        save("discovery-tablet-dark-font-1.3")
    }

    private fun render(mode: LabDeckThemeMode) {
        compose.setContent {
            LabDeckTheme(themeMode = mode, useMaterialYou = false) {
                DiscoveryScreen(
                    source = DiscoverySource.LAN,
                    demoMode = true,
                    scanFrom = "192.168.1.20",
                    onScanFromChange = {},
                    report = report,
                    running = false,
                    progress = "",
                    error = null,
                    selected = report.candidates.filter { !it.duplicate && !it.missingAddress }.map { it.key }.toSet(),
                    addedNote = null,
                    finishOnboarding = false,
                    onToggle = { _, _ -> },
                    onStart = {},
                    onCancel = {},
                    onConfirm = {},
                    onClose = {},
                )
            }
        }
    }

    private fun save(name: String) {
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File(System.getProperty("labdeck.displayScreenshots") ?: "build/display-screenshots")
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val artifacts = File("/opt/cursor/artifacts")
        if (artifacts.isDirectory || artifacts.mkdirs()) {
            File(artifacts, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
