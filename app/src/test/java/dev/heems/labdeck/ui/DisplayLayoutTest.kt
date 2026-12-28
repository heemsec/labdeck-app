package dev.heems.labdeck.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.window.testing.layout.WindowLayoutInfoPublisherRule
import dev.heems.labdeck.LabDeckApplication
import dev.heems.labdeck.MainActivity
import dev.heems.labdeck.data.ServiceEntity
import dev.heems.labdeck.security.SessionLock
import dev.heems.labdeck.ui.panes.TestFolds
import dev.heems.labdeck.ui.theme.LabDeckThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
        shot.assertUnlockReachable()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-notnight-xxhdpi")
    fun lockScreenPhoneLightIsReadableAndHidesContent() {
        val shot = launch(lock = true, demo = false, theme = LabDeckThemeMode.Light, twoPane = false)
        shot.save("lock-phone-light")
        shot.assertLocked()
        shot.assertTitleContrast(dark = false)
        shot.assertUnlockReachable()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w640dp-h320dp-night-mdpi", fontScale = 2.0f)
    fun lockScreenShortLargeFontKeepsUnlockReachable() {
        val shot = launch(lock = true, demo = false, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("lock-short-dark-font-2.0")
        shot.assertLocked()
        shot.assertTitleContrast(dark = true)
        shot.assertUnlockReachable()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun dashboardPhoneDark() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("dashboard-phone-dark")
        shot.assertDashboard(twoPane = false)
        shot.assertNavigationIdentifiable()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-notnight-xxhdpi")
    fun dashboardPhoneLight() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Light, twoPane = false)
        shot.save("dashboard-phone-light")
        shot.assertDashboard(twoPane = false)
        shot.assertNavigationIdentifiable()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi", fontScale = 2.0f)
    fun dashboardPhoneDarkLargeFont() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("dashboard-phone-dark-font-2.0")
        shot.assertDashboard(twoPane = false)
        shot.assertNavigationIdentifiable()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-night-xxhdpi")
    fun dashboardNarrowPhoneDark() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("dashboard-narrow-dark")
        shot.assertDashboard(twoPane = false)
        shot.assertNavigationIdentifiable()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-night-xxhdpi", fontScale = 2.0f)
    fun dashboardNarrowPhoneDarkLargeFont() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("dashboard-narrow-dark-font-2.0")
        shot.assertDashboard(twoPane = false)
        shot.assertNavigationIdentifiable()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-notnight-xxhdpi")
    fun dashboardNarrowPhoneLight() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Light, twoPane = false)
        shot.save("dashboard-narrow-light")
        shot.assertDashboard(twoPane = false)
        shot.assertNavigationIdentifiable()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun dashboardPhone360DarkKeepsNavigationLabels() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("dashboard-phone-360-dark")
        shot.assertDashboard(twoPane = false)
        shot.assertNavigationLabelsVisible()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xxhdpi", fontScale = 1.3f)
    fun dashboardPhone360Font13KeepsNavigationLabels() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("dashboard-phone-360-dark-font-1.3")
        shot.assertDashboard(twoPane = false)
        shot.assertNavigationLabelsVisible()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xxhdpi", fontScale = 2.0f)
    fun dashboardPhone360Font20KeepsNavigationLabels() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("dashboard-phone-360-dark-font-2.0")
        shot.assertDashboard(twoPane = false)
        shot.assertNavigationLabelsVisible()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi", fontScale = 1.3f)
    fun dashboardPhone411Font13KeepsNavigationLabels() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("dashboard-phone-411-dark-font-1.3")
        shot.assertDashboard(twoPane = false)
        shot.assertNavigationLabelsVisible()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-night-xxhdpi", fontScale = 1.3f)
    fun dashboardNarrowPhoneFont13KeepsNavigationLabels() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("dashboard-narrow-dark-font-1.3")
        shot.assertDashboard(twoPane = false)
        shot.assertNavigationLabelsVisible()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-night-mdpi", fontScale = 1.3f)
    fun dashboardTabletRailFont13KeepsNavigationLabels() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = true)
        shot.save("dashboard-tablet-dark-font-1.3")
        shot.assertDashboard(twoPane = true)
        shot.assertNavigationLabelsVisible()
        shot.assertBalancedSplit()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-night-mdpi", fontScale = 2.0f)
    fun dashboardTabletRailFont20KeepsNavigationLabels() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = true)
        shot.save("dashboard-tablet-dark-font-2.0")
        shot.assertDashboard(twoPane = true)
        shot.assertNavigationLabelsVisible()
        shot.assertBalancedSplit()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w800dp-h480dp-night-mdpi", fontScale = 2.0f)
    fun shortRailFont20KeepsEveryDestinationReachable() {
        val reached = linkedSetOf<String>()
        withActivity(demo = true, twoPane = true) { view, activity ->
            reached += visibleDestinations(view)
            repeat(8) {
                if (reached.containsAll(destinationNames)) return@repeat
                if (!scrollRail(view)) return@repeat
                reached += visibleDestinations(view)
            }
            scrollRailTo(view, "Settings")
            tapLabel(view, "Settings")
            repeat(8) { idle() }
            val texts = readNodes(view).flatMap { it.texts + it.descriptions } + readAccessibilityTexts(view)
            assertTrue("Settings was not reachable from the short rail, texts=$texts", texts.any { it.contains("Settings") })
            assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        }
        assertEquals("short rail destinations=$reached", destinationNames.toSet(), reached)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w700dp-h500dp-night-mdpi", fontScale = 2.0f)
    fun customRailHidesWhenSinglePaneBrowserOpens() {
        withActivity(demo = false, twoPane = false) { view, activity ->
            val app = ApplicationProvider.getApplicationContext<LabDeckApplication>()
            runBlocking {
                app.container.database.services().upsert(
                    ServiceEntity(
                        id = "nas",
                        name = "Nas",
                        groupName = "Server",
                        url = "https://example.lab/",
                        iconKey = "",
                        checkType = "HTTP",
                    ),
                )
            }
            val before = visibleDestinations(view)
            assertEquals("custom rail labels missing before open, visible=$before", destinationNames.toSet(), before)
            var seen = emptyList<String>()
            repeat(30) {
                idle()
                draw(view)
                seen = readNodes(view).flatMap { it.texts + it.descriptions } + readAccessibilityTexts(view)
                if (seen.any { it.contains("Nas") }) return@repeat
            }
            repeat(8) {
                if (seen.any { it.contains("Nas") }) return@repeat
                idle()
                draw(view)
                seen = readNodes(view).flatMap { it.texts + it.descriptions } + readAccessibilityTexts(view)
                if (seen.any { it.contains("Nas") }) return@repeat
                if (!scrollDown(readNodes(view), view)) return@repeat
                seen = readNodes(view).flatMap { it.texts + it.descriptions } + readAccessibilityTexts(view)
            }
            assertTrue("service Nas never appeared on the dashboard, texts=$seen", seen.any { it.contains("Nas") })
            repeat(8) {
                val nodes = readNodes(view)
                val nas = nodes.firstOrNull { "Nas" in it.texts || "Nas" in it.descriptions }
                val onScreen = nas != null && nas.bounds.top >= 0 && nas.bounds.bottom <= view.height && nas.bounds.height() > 0
                if (onScreen) return@repeat
                if (!scrollDown(nodes, view)) return@repeat
            }
            tapLabel(view, "Nas")
            var after = visibleDestinations(view)
            repeat(20) {
                idle()
                draw(view)
                after = visibleDestinations(view)
                if (after.isEmpty()) return@repeat
            }
            val texts = readNodes(view).flatMap { it.texts + it.descriptions } + readAccessibilityTexts(view)
            assertTrue(
                "custom rail stayed visible with the browser open, visible=$after texts=$texts",
                after.isEmpty(),
            )
            assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w841dp-h701dp-night-mdpi")
    fun dashboardUnfoldedDark() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = true)
        shot.save("dashboard-unfolded-dark")
        shot.assertDashboard(twoPane = true)
        shot.assertNavigationIdentifiable()
        shot.assertNoGhostDetailTitle()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w841dp-h701dp-notnight-mdpi")
    fun dashboardUnfoldedLight() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Light, twoPane = true)
        shot.save("dashboard-unfolded-light")
        shot.assertDashboard(twoPane = true)
        shot.assertNavigationIdentifiable()
        shot.assertNoGhostDetailTitle()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-night-mdpi")
    fun dashboardTabletDark() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = true)
        shot.save("dashboard-tablet-dark")
        shot.assertDashboard(twoPane = true)
        shot.assertNavigationIdentifiable()
        shot.assertBalancedSplit()
        shot.assertNoGhostDetailTitle()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-notnight-mdpi")
    fun dashboardTabletLight() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Light, twoPane = true)
        shot.save("dashboard-tablet-light")
        shot.assertDashboard(twoPane = true)
        shot.assertNavigationIdentifiable()
        shot.assertBalancedSplit()
        shot.assertNoGhostDetailTitle()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun servicesPhoneDarkKeepsNamesReadable() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false, destination = "Services")
        shot.save("services-phone-dark")
        shot.assertServicesReadable()
        shot.assertToolbarOnOneRow()
        shot.assertNavigationIdentifiable()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-night-xxhdpi")
    fun servicesNarrowPhoneDarkKeepsNamesReadable() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false, destination = "Services")
        shot.save("services-narrow-dark")
        shot.assertServicesReadable()
        shot.assertToolbarOnOneRow()
        shot.assertNavigationIdentifiable()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-night-xxhdpi", fontScale = 2.0f)
    fun servicesNarrowPhoneLargeFontKeepsNamesReadable() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false, destination = "Services")
        shot.save("services-narrow-dark-font-2.0")
        shot.assertServicesReadable()
        shot.assertNavigationIdentifiable()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w841dp-h701dp-night-mdpi")
    fun servicesUnfoldedDarkKeepsNamesReadable() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = true, destination = "Services")
        shot.save("services-unfolded-dark")
        shot.assertServicesReadable()
        shot.assertToolbarOnOneRow()
        shot.assertNavigationIdentifiable()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-night-mdpi")
    fun servicesTabletDarkKeepsNamesReadable() {
        val shot = launch(lock = false, demo = true, theme = LabDeckThemeMode.Dark, twoPane = true, destination = "Services")
        shot.save("services-tablet-dark")
        shot.assertServicesReadable()
        shot.assertToolbarOnOneRow()
        shot.assertNavigationIdentifiable()
        shot.assertBalancedSplit()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w841dp-h701dp-night-mdpi")
    fun lockScreenUnfoldedDarkHidesContent() {
        val shot = launch(lock = true, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("lock-unfolded-dark")
        shot.assertLocked()
        shot.assertTitleContrast(dark = true)
        shot.assertUnlockReachable()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w841dp-h701dp-notnight-mdpi")
    fun lockScreenUnfoldedLightHidesContent() {
        val shot = launch(lock = true, demo = true, theme = LabDeckThemeMode.Light, twoPane = false)
        shot.save("lock-unfolded-light")
        shot.assertLocked()
        shot.assertTitleContrast(dark = false)
        shot.assertUnlockReachable()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-night-mdpi")
    fun lockScreenTabletDarkHidesContent() {
        val shot = launch(lock = true, demo = true, theme = LabDeckThemeMode.Dark, twoPane = false)
        shot.save("lock-tablet-dark")
        shot.assertLocked()
        shot.assertTitleContrast(dark = true)
        shot.assertUnlockReachable()
        shot.assertLockContentCentered()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-notnight-mdpi")
    fun lockScreenTabletLightHidesContent() {
        val shot = launch(lock = true, demo = true, theme = LabDeckThemeMode.Light, twoPane = false)
        shot.save("lock-tablet-light")
        shot.assertLocked()
        shot.assertTitleContrast(dark = false)
        shot.assertUnlockReachable()
        shot.assertLockContentCentered()
    }

    private val destinationNames = listOf("Dashboard", "Services", "Devices", "Tools", "Settings")

    private fun withActivity(
        demo: Boolean,
        twoPane: Boolean,
        block: (View, MainActivity) -> Unit,
    ) {
        val app = ApplicationProvider.getApplicationContext<LabDeckApplication>()
        runBlocking {
            app.container.settings.clearAll()
            app.container.settings.setOnboardingDone(true)
            app.container.settings.setAppLock(false)
            app.container.settings.setDemoMode(demo)
            app.container.settings.setTheme(LabDeckThemeMode.Dark)
            app.container.settings.setFlagSecure(true)
        }
        SessionLock.resetForTest()
        SessionLock.enabledNow = { false }
        SessionLock.unlock()
        if (twoPane) publisher.overrideWindowLayoutInfo(TestFolds.empty())
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        if (twoPane) publisher.overrideWindowLayoutInfo(TestFolds.empty())
        val activity = controller.get()
        val view = activity.window.decorView
        repeat(20) {
            idle()
            val texts = readNodes(view).flatMap { it.texts + it.descriptions } + readAccessibilityTexts(view)
            if (texts.any { it.contains("Dashboard") } && texts.any { it.contains("Your homelab") || it.contains("Add service") || it.contains("Services you add") }) {
                return@repeat
            }
        }
        try {
            block(view, activity)
        } finally {
            controller.pause().stop().destroy()
            idle()
        }
    }

    private fun visibleDestinations(view: View): Set<String> {
        val bitmap = draw(view)
        return readNodes(view).mapNotNull { node ->
            val name = node.texts.singleOrNull() ?: return@mapNotNull null
            if (name !in destinationNames) return@mapNotNull null
            val onScreen = node.bounds.width() > 0 &&
                node.bounds.height() > 0 &&
                node.bounds.left >= 0 &&
                node.bounds.top >= 0 &&
                node.bounds.right <= bitmap.width &&
                node.bounds.bottom <= bitmap.height
            if (onScreen) name else null
        }.toSet()
    }

    private fun contentScroll(nodes: List<NodeSnap>): NodeSnap? =
        nodes.filter { it.scrollBy != null }.maxByOrNull { it.bounds.width() }

    private fun scrollRail(view: View): Boolean {
        val rail = readNodes(view)
            .filter { it.scrollBy != null && it.bounds.left <= view.width / 4 }
            .minByOrNull { it.bounds.left }
            ?: return false
        val moved = rail.scrollBy?.invoke(0f, (view.height / 3).toFloat()) == true
        idle()
        idle()
        return moved
    }

    private fun scrollRailTo(view: View, label: String) {
        repeat(8) {
            if (label in visibleDestinations(view)) return
            if (!scrollRail(view)) return
        }
    }

    private fun launch(
        lock: Boolean,
        demo: Boolean,
        theme: LabDeckThemeMode,
        twoPane: Boolean,
        destination: String = "Dashboard",
    ): Shot {
        val app = ApplicationProvider.getApplicationContext<LabDeckApplication>()
        runBlocking {
            app.container.settings.clearAll()
            app.container.settings.setOnboardingDone(true)
            app.container.settings.setAppLock(lock)
            app.container.settings.setDemoMode(demo)
            app.container.settings.setTheme(theme)
            app.container.settings.setFlagSecure(true)
            app.container.settings.setServicesGrid(true)
        }
        SessionLock.resetForTest()
        SessionLock.enabledNow = { lock }
        if (!lock) SessionLock.unlock()
        if (twoPane) publisher.overrideWindowLayoutInfo(TestFolds.empty())
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        if (twoPane) publisher.overrideWindowLayoutInfo(TestFolds.empty())
        val activity = controller.get()
        val view = activity.window.decorView
        var nodes = emptyList<NodeSnap>()
        for (attempt in 0 until 20) {
            idle()
            nodes = readNodes(view)
            val texts = nodes.flatMap { it.texts + it.descriptions } + readAccessibilityTexts(view)
            val ready = if (twoPane) {
                texts.any { it.contains("Select a service") }
            } else {
                texts.any { it.contains("HomeLab Deck is locked") || it.contains("Your homelab, at a glance.") || it.contains("Dashboard") }
            }
            if (ready) break
            if (twoPane) publisher.overrideWindowLayoutInfo(TestFolds.empty())
        }
        repeat(4) { idle() }
        if (!lock && destination == "Services") {
            tapLabel(view, "Services")
            repeat(10) { idle() }
        }
        val headerNodes = readNodes(view)
        val headerAccess = readAccessibilityTexts(view)
        val contrastBitmap = draw(view)
        val seen = (headerNodes.flatMap { it.texts + it.descriptions } + headerAccess).toMutableList()
        if (lock) {
            revealUnlock(view)
        } else if (destination == "Services") {
            revealServiceNames(view, seen)
        } else {
            revealServiceCard(view, seen)
        }
        if (!lock) scrollToTop(view)
        nodes = readNodes(view)
        val accessibility = readAccessibilityTexts(view) + seen
        val bitmap = draw(view)
        assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        controller.pause().stop().destroy()
        idle()
        return Shot(bitmap, nodes, accessibility, headerNodes, headerAccess, contrastBitmap)
    }

    private fun revealUnlock(view: View) {
        repeat(8) {
            val nodes = readNodes(view)
            if (unlockPainted(draw(view))) return
            if (!scrollDown(nodes, view)) {
                scrollLockFallback(view)
            }
        }
    }

    private fun revealServiceCard(view: View, seen: MutableList<String>) {
        repeat(8) {
            val texts = readNodes(view).flatMap { it.texts + it.descriptions } + readAccessibilityTexts(view)
            seen += texts
            if (seen.any { it.contains("Example desktop") } && seen.any { it.contains("Example home") }) return
            if (!scrollDown(readNodes(view), view)) return
        }
    }

    private fun revealServiceNames(view: View, seen: MutableList<String>) {
        val needed = listOf("Example desktop", "Example home", "Example monitor", "Example router", "Example server")
        repeat(12) {
            val texts = readNodes(view).flatMap { it.texts + it.descriptions } + readAccessibilityTexts(view)
            seen += texts
            if (needed.all { name -> seen.any { it.contains(name) } }) return
            if (!scrollDown(readNodes(view), view)) return
        }
    }

    private fun tapLabel(view: View, label: String) {
        val nodes = readNodes(view)
        val target = nodes.firstOrNull { label in it.texts || label in it.descriptions }
            ?: return
        val x = target.bounds.exactCenterX()
        val y = target.bounds.exactCenterY()
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0)
        val up = MotionEvent.obtain(now, now + 16, MotionEvent.ACTION_UP, x, y, 0)
        view.dispatchTouchEvent(down)
        view.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
        idle()
        idle()
    }

    private fun unlockNode(nodes: List<NodeSnap>): NodeSnap? =
        nodes.filter { "Unlock" in it.texts }.maxByOrNull { it.bounds.height() }

    private fun scrollLockFallback(view: View) {
        val x = view.width / 2f
        val start = view.height * 0.75f
        val end = view.height * 0.25f
        val now = SystemClock.uptimeMillis()
        view.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, start, 0))
        view.dispatchTouchEvent(MotionEvent.obtain(now, now + 16, MotionEvent.ACTION_MOVE, x, (start + end) / 2f, 0))
        view.dispatchTouchEvent(MotionEvent.obtain(now, now + 32, MotionEvent.ACTION_UP, x, end, 0))
        idle()
        idle()
    }

    private fun scrollToTop(view: View) {
        repeat(8) {
            val nodes = readNodes(view)
            val scroll = contentScroll(nodes) ?: return
            val moved = scroll.scrollBy?.invoke(0f, -(view.height).toFloat()) == true
            idle()
            if (!moved) return
        }
    }

    private fun scrollDown(nodes: List<NodeSnap>, view: View): Boolean {
        val scroll = contentScroll(nodes) ?: return false
        val moved = scroll.scrollBy?.invoke(0f, (view.height / 2).toFloat()) == true
        idle()
        idle()
        return moved
    }

    private fun idle() {
        shadowOf(Looper.getMainLooper()).idle()
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    private fun draw(view: View): Bitmap {
        val bitmap = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun readNodes(view: View): List<NodeSnap> {
        val nodes = mutableListOf<NodeSnap>()
        findComposeViews(view).forEach { compose ->
            val location = IntArray(2)
            compose.getLocationInWindow(location)
            val owner = compose.javaClass.methods.first { it.name == "getSemanticsOwner" }.invoke(compose)
            val root = owner!!.javaClass.methods.first { it.name == "getRootSemanticsNode" }.invoke(owner) as SemanticsNode
            collectNodes(root, location[0], location[1], nodes)
        }
        return nodes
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

    private fun collectNodes(node: SemanticsNode, offsetX: Int, offsetY: Int, out: MutableList<NodeSnap>) {
        val texts = node.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
        val descriptions = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        val bounds = node.boundsInRoot
        val layout = textLayout(node)
        val scroll = node.config.getOrNull(SemanticsActions.ScrollBy)?.action
        out += NodeSnap(
            texts = texts,
            descriptions = descriptions,
            bounds = Rect(
                offsetX + bounds.left.toInt(),
                offsetY + bounds.top.toInt(),
                offsetX + bounds.right.toInt(),
                offsetY + bounds.bottom.toInt(),
            ),
            overflow = layout?.hasVisualOverflow,
            layoutWidth = layout?.size?.width,
            layoutHeight = layout?.size?.height,
            scrollBy = scroll,
        )
        semanticChildren(node).forEach { collectNodes(it, offsetX, offsetY, out) }
    }

    private fun semanticChildren(node: SemanticsNode): List<SemanticsNode> {
        val unmerged = runCatching {
            val getter = node.javaClass.methods.first { it.name.startsWith("getUnmergedChildren") }
            @Suppress("UNCHECKED_CAST")
            getter.invoke(node) as List<SemanticsNode>
        }.getOrNull()
        return if (!unmerged.isNullOrEmpty()) unmerged else node.children
    }

    private fun readAccessibilityTexts(view: View): List<String> {
        val root = view.createAccessibilityNodeInfo() ?: return emptyList()
        val out = mutableListOf<String>()
        fun walk(node: AccessibilityNodeInfo) {
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let { out += it }
            node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { out += it }
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let(::walk)
            }
        }
        walk(root)
        return out
    }

    private fun textLayout(node: SemanticsNode): TextLayoutResult? {
        val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return null
        val results = mutableListOf<TextLayoutResult>()
        return if (action(results)) results.firstOrNull() else null
    }

    private class NodeSnap(
        val texts: List<String>,
        val descriptions: List<String>,
        val bounds: Rect,
        val overflow: Boolean?,
        val layoutWidth: Int?,
        val layoutHeight: Int?,
        val scrollBy: ((Float, Float) -> Boolean)?,
    ) {
        override fun toString(): String =
            "texts=$texts bounds=$bounds overflow=$overflow layoutWidth=$layoutWidth layoutHeight=$layoutHeight"
    }

    private class Shot(
        val bitmap: Bitmap,
        val nodes: List<NodeSnap>,
        accessibility: List<String>,
        headerNodes: List<NodeSnap>,
        headerAccess: List<String>,
        val contrastBitmap: Bitmap,
    ) {
        private val headerTexts: List<String> =
            headerNodes.flatMap { it.texts + it.descriptions } + headerAccess
        private val texts: List<String> =
            (headerTexts + nodes.flatMap { it.texts + it.descriptions } + accessibility).distinct()
        private val header = headerNodes

        fun assertLocked() {
            assertTrue("lock texts=$texts", texts.any { it.contains("HomeLab Deck is locked") })
            assertTrue(texts.any { it.contains("Unlock") })
            assertFalse(texts.any { it.contains("Your homelab, at a glance.") })
            assertFalse(texts.any { it.contains("Example desktop") })
            assertFalse(texts.any { it == "Dashboard" })
        }

        fun assertDashboard(twoPane: Boolean) {
            assertTrue("dashboard texts=$texts", texts.any { it.contains("Sample data") })
            assertTrue("tagline missing, texts=$texts", texts.any { it.contains("Your homelab, at a glance.") })
            assertTaglineDoesNotOverlap()
            assertEqualsAwayOnce()
            assertTrue("service cards missing, texts=$texts", texts.any { it.contains("Example desktop") })
            assertTrue(texts.any { it.contains("Example home") })
            assertTrue(texts.any { it.contains("1 Down") })
            assertTrue(texts.any { it.contains("1 Slow") })
            assertTrue(texts.any { it.contains("1 Unknown") })
            assertTrue(texts.any { it.contains("2 Up") })
            assertContentPainted()
            if (twoPane) {
                assertTrue("two-pane texts=$texts", texts.any { it.contains("Select a service") })
                val titles = header.filter { node -> node.texts.any { it == "Select a service" } }
                    .distinctBy { "${it.bounds.left},${it.bounds.top},${it.bounds.right},${it.bounds.bottom}" }
                assertEquals("Select a service should appear once, titles=$titles", 1, titles.size)
            }
        }

        fun assertServicesReadable() {
            val names = listOf("Example desktop", "Example home", "Example monitor", "Example router", "Example server")
            names.forEach { name ->
                assertTrue("service $name missing, texts=$texts", texts.any { it.contains(name) })
                val labels = (header + nodes).filter { it.texts == listOf(name) && it.layoutWidth != null }
                labels.forEach { label ->
                    assertFalse("service $name overflowed: $label", label.overflow == true)
                    assertTrue(
                        "service $name clipped: $label",
                        label.bounds.width() + 4 >= (label.layoutWidth ?: 0),
                    )
                }
            }
            assertFalse("grid still shows a bare Example label, texts=$texts", texts.any { it == "Example" })
        }

        fun assertToolbarOnOneRow() {
            val list = (header + nodes).filter { "List" in it.texts && it.bounds.width() > 0 }.maxByOrNull { it.bounds.width() }
            val clear = (header + nodes).filter { "Clear recents" in it.texts && it.bounds.width() > 0 }.maxByOrNull { it.bounds.width() }
            assertTrue("List control missing, texts=$texts", list != null)
            assertTrue("Clear recents missing, texts=$texts", clear != null)
            val overlap = minOf(list!!.bounds.bottom, clear!!.bounds.bottom) - maxOf(list.bounds.top, clear.bounds.top)
            assertTrue(
                "List and Clear recents should share a row, list=${list.bounds} clear=${clear.bounds}",
                overlap > 0 && clear.bounds.left >= list.bounds.right - 8,
            )
        }

        fun assertNavigationIdentifiable() {
            assertNavigationLabelsVisible()
        }

        fun assertNavigationLabelsVisible() {
            val names = listOf("Dashboard", "Services", "Devices", "Tools", "Settings")
            names.forEach { name ->
                val maxLabelHeight = (bitmap.height / 6).coerceAtLeast(48)
                val labels = nodes.filter {
                    it.texts == listOf(name) &&
                        it.layoutWidth != null &&
                        it.bounds.height() in 1..maxLabelHeight
                }
                val visible = labels.filter { label ->
                    val layoutWidth = label.layoutWidth ?: 0
                    val span = paintedSpan(bitmap, label.bounds)
                    label.bounds.width() > 0 &&
                        label.bounds.height() > 0 &&
                        label.bounds.left >= 0 &&
                        label.bounds.top >= 0 &&
                        label.bounds.right <= bitmap.width &&
                        label.bounds.bottom <= bitmap.height &&
                        label.bounds.width() + 4 >= layoutWidth &&
                        painted(bitmap, label.bounds) &&
                        span + maxOf(16, layoutWidth / 12) >= layoutWidth
                }
                assertTrue(
                    "destination $name label is missing or clipped, labels=$labels bitmap=${bitmap.width}x${bitmap.height}",
                    visible.isNotEmpty(),
                )
            }
        }

        fun assertLockContentCentered() {
            val title = header.nodesTitle()
            assertTrue("lock title node missing, texts=$headerTexts", title != null)
            val center = (title!!.bounds.left + title.bounds.right) / 2
            val screenCenter = bitmap.width / 2
            assertTrue(
                "lock content is not centered, titleCenter=$center screenCenter=$screenCenter bounds=${title.bounds}",
                kotlin.math.abs(center - screenCenter) <= bitmap.width / 8,
            )
        }

        fun assertBalancedSplit() {
            val detail = nodes.firstOrNull { node -> node.texts.any { it == "Select a service" } }
                ?: header.firstOrNull { node -> node.texts.any { it == "Select a service" } }
            assertTrue("detail placeholder missing", detail != null)
            val listRight = detail!!.bounds.left
            val detailWidth = bitmap.width - listRight
            assertTrue(
                "tablet split is unbalanced, detail starts at $listRight of ${bitmap.width}",
                listRight > bitmap.width * 0.38 && detailWidth > bitmap.width * 0.32,
            )
        }

        fun assertNoGhostDetailTitle() {
            val titles = (header + nodes).filter { node -> node.texts.any { it == "Select a service" } && node.bounds.height() > 0 }
            assertTrue("detail title missing", titles.isNotEmpty())
            val title = titles.minBy { it.bounds.top }
            assertTrue("detail title is clipped at the top: ${title.bounds}", title.bounds.top >= 8)
            var ghost = 0
            val background = luminance(bitmap.getPixel((title.bounds.left + 8).coerceAtMost(bitmap.width - 1), 2.coerceAtMost(bitmap.height - 1)))
            val left = (title.bounds.left - 8).coerceAtLeast(0)
            val right = (title.bounds.right + 40).coerceAtMost(bitmap.width)
            for (y in 0 until (title.bounds.top - 4).coerceAtLeast(0)) {
                for (x in left until right) {
                    if (kotlin.math.abs(luminance(bitmap.getPixel(x, y)) - background) > 0.18) ghost++
                }
            }
            assertTrue("faint detail title pixels above the real title, ghost=$ghost bounds=${title.bounds}", ghost < 12)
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

        fun assertTaglineDoesNotOverlap() {
            val tagline = (header + nodes).firstOrNull { node ->
                node.texts.any { it.contains("Your homelab, at a glance.") }
            } ?: return
            val fraction = (header + nodes).firstOrNull { node ->
                node.texts.any { it.matches(Regex("""\d+ / \d+""")) }
            }
            if (fraction != null) {
                assertTrue(
                    "tagline overlaps the health fraction: tagline=${tagline.bounds} fraction=${fraction.bounds}",
                    tagline.bounds.bottom <= fraction.bounds.top + 4,
                )
            }
            val line = tagline.layoutHeight ?: tagline.bounds.height()
            assertTrue("tagline is clipped: $tagline", tagline.bounds.height() + 4 >= line)
            assertFalse("tagline overflowed itself: $tagline", tagline.overflow == true)
        }

        fun assertEqualsAwayOnce() {
            val awayNodes = (header + nodes)
                .filter { node -> node.texts.any { it.trim() == "Away" } && node.bounds.height() > 0 }
                .distinctBy { "${it.bounds.left},${it.bounds.top},${it.bounds.right},${it.bounds.bottom}" }
            assertTrue("Away missing, texts=$texts", awayNodes.isNotEmpty() || texts.any { it.trim() == "Away" })
            if (awayNodes.isNotEmpty()) {
                assertTrue("Away should appear once, got ${awayNodes.size} in $texts", awayNodes.size == 1)
            }
        }

        fun assertTitleContrast(dark: Boolean) {
            val title = header.nodesTitle()
            assertTrue("lock title node missing, texts=$headerTexts", title != null)
            val bounds = title!!.bounds
            assertTrue("lock title bounds empty: $bounds", bounds.width() > 8 && bounds.height() > 8)
            var contrasting = 0
            var sampled = 0
            val left = bounds.left.coerceIn(0, contrastBitmap.width - 1)
            val right = bounds.right.coerceIn(left + 1, contrastBitmap.width)
            val top = bounds.top.coerceIn(0, contrastBitmap.height - 1)
            val bottom = bounds.bottom.coerceIn(top + 1, contrastBitmap.height)
            for (y in top until bottom step 2) {
                for (x in left until right step 2) {
                    sampled++
                    val lum = luminance(contrastBitmap.getPixel(x, y))
                    if (dark && lum > 0.55) contrasting++
                    if (!dark && lum < 0.35) contrasting++
                }
            }
            assertTrue(
                "lock title contrast too low, contrasting=$contrasting sampled=$sampled bounds=$bounds",
                contrasting >= 12,
            )
        }

        fun assertUnlockReachable() {
            assertTrue("Unlock label is not visible in the captured texts", texts.any { it == "Unlock" })
            assertTrue("Unlock button was not fully painted in ${bitmap.width}x${bitmap.height}", unlockPainted(bitmap))
        }

        fun save(name: String) {
            val configured = System.getProperty("labdeck.displayScreenshots")
                ?: System.getenv("LABDECK_DISPLAY_SCREENSHOTS")
            val dir = if (configured.isNullOrBlank()) File("build/display-screenshots") else File(configured)
            dir.mkdirs()
            File(dir, "$name.png").outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }

        private fun List<NodeSnap>.nodesTitle(): NodeSnap? =
            firstOrNull { node -> node.texts.any { it.contains("HomeLab Deck is locked") } }
    }
}

private fun unlockPainted(bitmap: Bitmap): Boolean {
    var top = bitmap.height
    var bottom = -1
    var hits = 0
    for (y in 0 until bitmap.height step 2) {
        for (x in 0 until bitmap.width step 2) {
            val color = bitmap.getPixel(x, y)
            val r = (color shr 16) and 0xff
            val g = (color shr 8) and 0xff
            val b = color and 0xff
            if (b > 140 && r > 70 && b > r + 20 && b > g) {
                hits++
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
    }
    return hits > 20 && top >= 0 && bottom <= bitmap.height - 4 && bottom - top >= 16
}

private fun paintedSpan(bitmap: Bitmap, bounds: Rect): Int {
    val background = luminance(bitmap.getPixel(bounds.left.coerceIn(0, bitmap.width - 1), bounds.top.coerceIn(0, bitmap.height - 1)))
    var minX = bitmap.width
    var maxX = -1
    val left = bounds.left.coerceIn(0, bitmap.width - 1)
    val right = bounds.right.coerceIn(left + 1, bitmap.width)
    val top = bounds.top.coerceIn(0, bitmap.height - 1)
    val bottom = bounds.bottom.coerceIn(top + 1, bitmap.height)
    for (y in top until bottom) {
        for (x in left until right) {
            if (kotlin.math.abs(luminance(bitmap.getPixel(x, y)) - background) > 0.18) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
            }
        }
    }
    return if (maxX >= minX) maxX - minX + 1 else 0
}

private fun painted(bitmap: Bitmap, bounds: Rect): Boolean {
    var hits = 0
    val left = bounds.left.coerceIn(0, bitmap.width - 1)
    val right = bounds.right.coerceIn(left + 1, bitmap.width)
    val top = bounds.top.coerceIn(0, bitmap.height - 1)
    val bottom = bounds.bottom.coerceIn(top + 1, bitmap.height)
    for (y in top until bottom step 2) {
        for (x in left until right step 2) {
            if (luminance(bitmap.getPixel(x, y)) > 0.25) hits++
        }
    }
    return hits >= 6
}

private fun luminance(color: Int): Double {
    val r = ((color shr 16) and 0xff) / 255.0
    val g = ((color shr 8) and 0xff) / 255.0
    val b = (color and 0xff) / 255.0
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}
