package dev.heems.labdeck.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import dev.heems.labdeck.checks.DiagnosticOutcome
import dev.heems.labdeck.checks.DiagnosticReport
import dev.heems.labdeck.checks.DiagnosticStep
import dev.heems.labdeck.checks.DiagnosticStepKind
import dev.heems.labdeck.ui.diagnostics.DiagnosticsScreen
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
class DiagnosticsLayoutTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val report = DiagnosticReport(
        serviceId = "nas",
        serviceName = "NAS",
        steps = listOf(
            DiagnosticStep(DiagnosticStepKind.DNS, DiagnosticOutcome.PASS, "DNS", "nas.example.lab resolved on the allowed network."),
            DiagnosticStep(DiagnosticStepKind.REACH, DiagnosticOutcome.INCONCLUSIVE, "Reachability", "Ping did not get a reply. ICMP may be blocked, so this is not treated as offline."),
            DiagnosticStep(DiagnosticStepKind.TCP, DiagnosticOutcome.PASS, "TCP port", "Port 443 accepted a connection."),
            DiagnosticStep(DiagnosticStepKind.HTTP, DiagnosticOutcome.FAIL, "HTTP", "The HTTP request did not finish."),
            DiagnosticStep(DiagnosticStepKind.TLS, DiagnosticOutcome.PASS, "TLS certificate", "The handshake finished and the certificate looks usable."),
        ),
        likelyCause = "The server is online, but the service did not complete an HTTP reply.",
        nextSteps = listOf("Confirm the URL path and that the process is running."),
        ranNetwork = true,
    )

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun phoneDarkShowsCauseAndSteps() {
        render(LabDeckThemeMode.Dark)
        compose.onNodeWithText("Diagnose NAS").assertIsDisplayed()
        compose.onNodeWithText("Likely cause").assertIsDisplayed()
        compose.onNodeWithText("The server is online, but the service did not complete an HTTP reply.").assertIsDisplayed()
        save("diagnostics-phone-dark")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-notnight-xxhdpi")
    fun phoneLightShowsCauseAndSteps() {
        render(LabDeckThemeMode.Light)
        compose.onNodeWithText("Diagnose NAS").assertIsDisplayed()
        compose.onNodeWithText("Likely cause").assertIsDisplayed()
        compose.onNodeWithText("The server is online, but the service did not complete an HTTP reply.").assertIsDisplayed()
        save("diagnostics-phone-light")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-night-mdpi", fontScale = 1.3f)
    fun tabletDarkLargeFontKeepsActionsVisible() {
        render(LabDeckThemeMode.Dark)
        compose.onNodeWithText("Run again").assertIsDisplayed()
        compose.onNodeWithText("Close").assertIsDisplayed()
        save("diagnostics-tablet-dark-font-1.3")
    }

    private fun render(mode: LabDeckThemeMode) {
        compose.setContent {
            LabDeckTheme(themeMode = mode, useMaterialYou = false) {
                DiagnosticsScreen(
                    serviceName = "NAS",
                    report = report,
                    running = false,
                    error = null,
                    onRun = {},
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
