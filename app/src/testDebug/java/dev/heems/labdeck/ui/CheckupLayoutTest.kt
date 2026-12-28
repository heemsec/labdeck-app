package dev.heems.labdeck.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import dev.heems.labdeck.checks.CheckupFinding
import dev.heems.labdeck.checks.CheckupFindingKind
import dev.heems.labdeck.checks.CheckupReport
import dev.heems.labdeck.checks.CheckupServiceOutcome
import dev.heems.labdeck.checks.CheckupServiceResult
import dev.heems.labdeck.checks.CheckupSeverity
import dev.heems.labdeck.ui.checkup.CheckupScreen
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
class CheckupLayoutTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val report = CheckupReport(
        sample = true,
        ranNetwork = false,
        headline = "Sample checkup. These results are labeled examples.",
        services = listOf(
            CheckupServiceResult(
                serviceId = "demo-0",
                serviceName = "Example server",
                outcome = CheckupServiceOutcome.RECOMMENDATIONS,
                summary = "Sample: HTTPS looks approved. Content-Security-Policy is shown as a recommendation.",
                findings = listOf(
                    CheckupFinding(
                        kind = CheckupFindingKind.MISSING_CSP,
                        severity = CheckupSeverity.RECOMMENDATION,
                        title = "Content-Security-Policy is not set",
                        why = "A Content-Security-Policy tells the browser which scripts the page may load.",
                        fix = "Add a Content-Security-Policy. This is a recommendation.",
                        serviceId = "demo-0",
                        serviceName = "Example server",
                    ),
                ),
            ),
            CheckupServiceResult(
                serviceId = "demo-1",
                serviceName = "Example monitor",
                outcome = CheckupServiceOutcome.FINDINGS,
                summary = "Sample: this placeholder uses unencrypted HTTP.",
                findings = listOf(
                    CheckupFinding(
                        kind = CheckupFindingKind.UNENCRYPTED_HTTP,
                        severity = CheckupSeverity.ISSUE,
                        title = "This service uses unencrypted HTTP",
                        why = "Plain HTTP sends pages without encryption.",
                        fix = "Prefer an https:// address.",
                        serviceId = "demo-1",
                        serviceName = "Example monitor",
                    ),
                ),
            ),
            CheckupServiceResult(
                serviceId = "demo-2",
                serviceName = "Example router",
                outcome = CheckupServiceOutcome.UNCHECKED,
                summary = "Sample: this placeholder could not be checked.",
                findings = emptyList(),
                uncheckedReason = "Sample: the host did not answer.",
            ),
        ),
    )

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun phoneDarkShowsSampleFindingsAndUnchecked() {
        render(LabDeckThemeMode.Dark, demoMode = true)
        compose.onNodeWithText("Security checkup").assertIsDisplayed()
        compose.onNodeWithText("Sample checkup. Nothing is checked on the network, and nothing is saved.").assertIsDisplayed()
        save("checkup-phone-dark")
        compose.onNodeWithText("Content-Security-Policy is not set").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Could not check").performScrollTo().assertIsDisplayed()
        save("checkup-phone-dark-findings")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-notnight-xxhdpi")
    fun phoneLightShowsSampleFindingsAndUnchecked() {
        render(LabDeckThemeMode.Light, demoMode = true)
        compose.onNodeWithText("Security checkup").assertIsDisplayed()
        save("checkup-phone-light")
        compose.onNodeWithText("This service uses unencrypted HTTP").performScrollTo().assertIsDisplayed()
        save("checkup-phone-light-findings")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-night-mdpi", fontScale = 1.3f)
    fun tabletDarkLargeFontKeepsActionsVisible() {
        render(LabDeckThemeMode.Dark, demoMode = true)
        compose.onNodeWithText("Run sample checkup again").assertIsDisplayed()
        compose.onNodeWithText("Close").assertIsDisplayed()
        save("checkup-tablet-dark-font-1.3")
    }

    private fun render(mode: LabDeckThemeMode, demoMode: Boolean) {
        compose.setContent {
            LabDeckTheme(themeMode = mode, useMaterialYou = false) {
                CheckupScreen(
                    report = report,
                    running = false,
                    progress = "",
                    error = null,
                    demoMode = demoMode,
                    serviceCount = 3,
                    onRun = {},
                    onClose = {},
                    onOpenService = {},
                    canOpen = { false },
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
