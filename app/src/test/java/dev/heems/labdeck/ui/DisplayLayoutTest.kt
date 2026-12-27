package dev.heems.labdeck.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.core.app.ApplicationProvider
import androidx.window.testing.layout.WindowLayoutInfoPublisherRule
import dev.heems.labdeck.LabDeckApplication
import dev.heems.labdeck.MainActivity
import dev.heems.labdeck.security.SessionLock
import dev.heems.labdeck.ui.panes.TestFolds
import dev.heems.labdeck.ui.theme.LabDeckThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DisplayLayoutTest {
    @get:Rule
    val publisher = WindowLayoutInfoPublisherRule()

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun lockScreenPhoneDarkIsReadableAndHidesContent() {
        val shot = launch(lock = true, demo = false, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("lock-phone-dark")
        shot.assertLocked()
        shot.assertTitleContrast(dark = true)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-notnight-xxhdpi")
    fun lockScreenPhoneLightIsReadableAndHidesContent() {
        val shot = launch(lock = true, demo = false, theme = LabDeckThemeMode.Light, twoPane = false)
        shot.save("lock-phone-light")
        shot.assertLocked()
        shot.assertTitleContrast(dark = false)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun dashboardPhoneDark() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("dashboard-phone-dark")
        shot.assertDashboard(twoPane = false)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-notnight-xxhdpi")
    fun dashboardPhoneLight() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Light, twoPane = false)
        shot.save("dashboard-phone-light")
        shot.assertDashboard(twoPane = false)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi", fontScale = 1.3f)
    fun dashboardPhoneDarkLargeFont() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("dashboard-phone-dark-font-1.3")
        shot.assertDashboard(twoPane = false)
        shot.assertTrueLabel("Dashboard")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w841dp-h701dp-night-mdpi")
    fun dashboardUnfoldedDark() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = true)
        shot.save("dashboard-unfolded-dark")
        shot.assertDashboard(twoPane = true)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w841dp-h701dp-notnight-mdpi")
    fun dashboardUnfoldedLight() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Light, twoPane = true)
        shot.save("dashboard-unfolded-light")
        shot.assertDashboard(twoPane = true)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-night-mdpi")
    fun dashboardTabletDark() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = true)
        shot.save("dashboard-tablet-dark")
        shot.assertDashboard(twoPane = true)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-notnight-mdpi")
    fun dashboardTabletLight() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Light, twoPane = true)
        shot.save("dashboard-tablet-light")
        shot.assertDashboard(twoPane = true)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w841dp-h701dp-night-mdpi")
    fun lockScreenUnfoldedDarkHidesContent() {
        val shot = launch(lock = true, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("lock-unfolded-dark")
        shot.assertLocked()
        shot.assertTitleContrast(dark = true)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w841dp-h701dp-notnight-mdpi")
    fun lockScreenUnfoldedLightHidesContent() {
        val shot = launch(lock = true, demo = true, theme = LabDeckThemeMode.Light, twoPane = false)
        shot.save("lock-unfolded-light")
        shot.assertLocked()
        shot.assertTitleContrast(dark = false)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-night-mdpi")
    fun lockScreenTabletDarkHidesContent() {
        val shot = launch(lock = true, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("lock-tablet-dark")
        shot.assertLocked()
        shot.assertTitleContrast(dark = true)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-notnight-mdpi")
    fun lockScreenTabletLightHidesContent() {
        val shot = launch(lock = true, demo = true, theme = LabDeckThemeMode.Light, twoPane = false)
        shot.save("lock-tablet-light")
        shot.assertLocked()
        shot.assertTitleContrast(dark = false)
    }

    private fun launch(lock: Boolean, demo: Boolean, theme: LabDeckThemeMode, twoPane: Boolean): Shot {
        val app = ApplicationProvider.getApplicationContext<LabDeckApplication>()
        runBlocking {
            app.container.settings.clearAll()
            app.container.settings.setOnboardingDone(true)
            app.container.settings.setAppLock(lock)
            app.container.settings.setDemoMode(demo)
            app.container.settings.setTheme(theme)
            app.container.settings.setFlagSecure(true)
        }
        SessionLock.resetForTest()
        SessionLock.enabledNow = { lock }
        if (!lock) SessionLock.unlock()
        if (twoPane) publisher.overrideWindowLayoutInfo(TestFolds.empty())
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        if (twoPane) publisher.overrideWindowLayoutInfo(TestFolds.empty())
        val activity = controller.get()
        val view = activity.window.decorView
        var texts = emptyList<String>()
        var bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        for (attempt in 0 until 20) {
            shadowOf(Looper.getMainLooper()).idle()
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            texts = readTexts(view)
            val ready = if (twoPane) {
                texts.any { it.contains("Select a service") }
            } else {
                texts.any { it.contains("HomeLab Deck is locked") || it.contains("Your homelab, at a glance.") || it.contains("Dashboard") }
            }
            if (ready) break
            if (twoPane) publisher.overrideWindowLayoutInfo(TestFolds.empty())
        }
        repeat(4) {
            shadowOf(Looper.getMainLooper()).idle()
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        }
        texts = readTexts(view)
        bitmap = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        controller.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        return Shot(bitmap, texts)
    }

    private fun readTexts(view: View): List<String> {
        val texts = mutableListOf<String>()
        findComposeViews(view).forEach { compose ->
            val owner = compose.javaClass.methods.first { it.name == "getSemanticsOwner" }.invoke(compose)
            val root = owner!!.javaClass.methods.first { it.name == "getRootSemanticsNode" }.invoke(owner) as SemanticsNode
            collectSemantics(root, texts)
        }
        return texts
    }

    private fun findComposeViews(view: View, out: MutableList<View> = mutableListOf()): List<View> {
        if (view.javaClass.name.endsWith("AndroidComposeView")) out += view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findComposeViews(view.getChildAt(index), out)
            }
        }
        return out
    }

    private fun collectSemantics(node: SemanticsNode, out: MutableList<String>) {
        node.config.getOrNull(SemanticsProperties.Text)?.forEach { out += it.text }
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.let { out += it }
        node.children.forEach { collectSemantics(it, out) }
    }

    private class Shot(val bitmap: Bitmap, val texts: List<String>) {
        fun assertLocked() {
            assertTrue("lock texts=$texts", texts.any { it.contains("HomeLab Deck is locked") })
            assertTrue(texts.any { it.contains("Unlock") })
            assertFalse(texts.any { it.contains("Your homelab, at a glance.") })
            assertFalse(texts.any { it.contains("Example desktop") })
            assertFalse(texts.any { it == "Dashboard" })
        }

        fun assertDashboard(twoPane: Boolean) {
            assertTrue(texts.any { it.contains("Sample data") })
            assertContentPainted()
            if (twoPane) {
                assertTrue("two-pane texts=$texts", texts.any { it.contains("Select a service") })
            } else {
                assertTrue("dashboard texts=$texts", texts.any { it.contains("Your homelab, at a glance.") })
                assertEqualsAwayOnce()
                assertTrue(texts.any { it.contains("Example desktop") })
                assertTrue(texts.any { it.contains("1 Down") })
                assertTrue(texts.any { it.contains("1 Slow") })
                assertTrue(texts.any { it.contains("1 Unknown") })
                assertTrue(texts.any { it.contains("2 Up") })
                assertTrue(texts.any { it == "Dashboard" })
            }
        }

        fun assertContentPainted() {
            var contrast = 0
            val background = luminance(bitmap.getPixel(bitmap.width / 2, 8))
            for (y in bitmap.height / 5 until bitmap.height * 4 / 5 step 6) {
                for (x in bitmap.width / 4 until bitmap.width * 3 / 4 step 6) {
                    if (kotlin.math.abs(luminance(bitmap.getPixel(x, y)) - background) > 0.15) contrast++
                }
            }
            assertTrue("dashboard content was not painted, contrast=$contrast", contrast > 20)
        }

        fun assertTrueLabel(label: String) {
            assertTrue("expected full label $label in $texts", texts.any { it == label })
        }

        fun assertEqualsAwayOnce() {
            val away = texts.count { it == "Away" || it.endsWith(" Away") }
            assertTrue("Away should appear once, got $away in $texts", away == 1)
        }

        fun assertTitleContrast(dark: Boolean) {
            val sample = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
            val luminance = luminance(sample)
            if (dark) assertTrue("lock title area should be light on dark, lum=$luminance", luminance > 0.4 || hasLightText())
            else assertTrue("lock title area should be dark on light, lum=$luminance", luminance < 0.6 || hasDarkText())
        }

        private fun hasLightText(): Boolean {
            for (y in bitmap.height / 3 until (bitmap.height * 2 / 3) step 4) {
                for (x in 24 until bitmap.width / 2 step 4) {
                    if (luminance(bitmap.getPixel(x, y)) > 0.7) return true
                }
            }
            return false
        }

        private fun hasDarkText(): Boolean {
            for (y in bitmap.height / 3 until (bitmap.height * 2 / 3) step 4) {
                for (x in 24 until bitmap.width / 2 step 4) {
                    if (luminance(bitmap.getPixel(x, y)) < 0.2) return true
                }
            }
            return false
        }

        fun save(name: String) {
            val dirs = listOf(File("/opt/cursor/artifacts"), File("build/display-screenshots"))
            dirs.forEach { dir ->
                runCatching {
                    dir.mkdirs()
                    File(dir, "$name.png").outputStream().use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                }
            }
        }
    }
}

private fun luminance(color: Int): Double {
    val r = ((color shr 16) and 0xff) / 255.0
    val g = ((color shr 8) and 0xff) / 255.0
    val b = (color and 0xff) / 255.0
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}
