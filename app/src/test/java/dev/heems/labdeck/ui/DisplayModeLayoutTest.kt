package dev.heems.labdeck.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.BatteryManager
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.window.testing.layout.WindowLayoutInfoPublisherRule
import dev.heems.labdeck.LabDeckApplication
import dev.heems.labdeck.MainActivity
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
class DisplayModeLayoutTest {
    @get:Rule
    val publisher = WindowLayoutInfoPublisherRule()

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun sampleDisplayPhoneDarkShowsLabeledStatus() {
        withDisplay(demo = true, twoPane = false) { view, activity ->
            val shot = capture(view)
            shot.save("display-phone-dark")
            shot.assertSampleDisplay()
            shot.assertNoClippedNames()
            assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-notnight-xxhdpi")
    fun sampleDisplayPhoneLightShowsLabeledStatus() {
        withDisplay(demo = true, twoPane = false, theme = LabDeckThemeMode.Light) { view, _ ->
            val shot = capture(view)
            shot.save("display-phone-light")
            shot.assertSampleDisplay()
            shot.assertNoClippedNames()
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp-night-xxhdpi", fontScale = 2.0f)
    fun sampleDisplayNarrowLargeFontDoesNotClip() {
        withDisplay(demo = true, twoPane = false) { view, _ ->
            val shot = capture(view)
            shot.save("display-narrow-dark-font-2.0")
            shot.assertSampleDisplay()
            shot.assertNoClippedNames()
            shot.assertExitReachable()
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-night-mdpi")
    fun sampleDisplayTabletDarkShowsGrid() {
        withDisplay(demo = true, twoPane = true) { view, _ ->
            val shot = capture(view)
            shot.save("display-tablet-dark")
            shot.assertSampleDisplay()
            shot.assertNoClippedNames()
            shot.assertExitReachable()
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-night-mdpi", fontScale = 2.0f)
    fun sampleDisplayTabletLargeFontDoesNotClip() {
        withDisplay(demo = true, twoPane = true) { view, _ ->
            val shot = capture(view)
            shot.save("display-tablet-dark-font-2.0")
            shot.assertSampleDisplay()
            shot.assertNoClippedNames()
            shot.assertExitReachable()
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w891dp-h411dp-night-xxhdpi")
    fun sampleDisplayPhoneLandscapeShowsStatus() {
        withDisplay(demo = true, twoPane = false) { view, _ ->
            val shot = capture(view)
            shot.save("display-phone-landscape-dark")
            shot.assertSampleDisplay()
            shot.assertNoClippedNames()
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun keepScreenOnFollowsAlwaysPolicyAndReleasesOnExit() {
        withDisplay(demo = true, twoPane = false, keepAwake = "ALWAYS") { view, activity ->
            assertTrue(
                "display mode should keep the screen on when the user opts in",
                activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0,
            )
            waitForVisible(view, "Exit display")
            clickLabel(view, "Exit display")
            repeat(12) { idle() }
            val texts = textsOf(view)
            assertTrue("dashboard should return after exit, texts=$texts", texts.any { it.contains("Your homelab") || it.contains("Dashboard") })
            assertEquals("keep-screen-on stayed set after exit, texts=$texts", 0, activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun defaultKeepScreenOnStaysOffWhenUnplugged() {
        withDisplay(demo = true, twoPane = false, keepAwake = "WHILE_PLUGGED_IN", pluggedIn = false) { _, activity ->
            assertEquals(0, activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun defaultKeepScreenOnTurnsOnWhenPluggedIn() {
        withDisplay(demo = true, twoPane = false, keepAwake = "WHILE_PLUGGED_IN", pluggedIn = true) { _, activity ->
            assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0)
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun appLockHidesDisplayAndReleasesKeepScreenOn() {
        val app = ApplicationProvider.getApplicationContext<LabDeckApplication>()
        runBlocking {
            app.container.settings.clearAll()
            app.container.settings.setOnboardingDone(true)
            app.container.settings.setAppLock(true)
            app.container.settings.setDemoMode(true)
            app.container.settings.setTheme(LabDeckThemeMode.Dark)
            app.container.settings.setFlagSecure(true)
            app.container.settings.setDisplayKeepAwake("ALWAYS")
        }
        SessionLock.resetForTest()
        SessionLock.enabledNow = { true }
        SessionLock.unlock()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val view = activity.window.decorView
        repeat(24) {
            idle()
            if (textsOf(view).any { it.contains("Sample display") }) return@repeat
        }
        waitForVisible(view, "Sample display")
        clickLabel(view, "Sample display")
        waitForVisible(view, "Exit display")
        idle()
        assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0)
        activity.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        SessionLock.onScreenOff()
        controller.pause()
        idle()
        val texts = textsOf(view)
        assertTrue("lock screen missing after screen off, texts=$texts", texts.any { it.contains("HomeLab Deck is locked") })
        assertFalse("display stayed visible while locked, texts=$texts", texts.any { it.contains("Exit display") })
        assertFalse("sample service stayed visible while locked, texts=$texts", texts.any { it.contains("Example desktop") })
        assertEquals(0, activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        controller.stop().destroy()
        idle()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun leavingDisplayModeKeepsNavigationLabelsOnDashboard() {
        withDisplay(demo = true, twoPane = false) { view, _ ->
            clickLabel(view, "Exit display")
            repeat(10) { idle() }
            val texts = textsOf(view)
            listOf("Dashboard", "Services", "Devices", "Tools", "Settings").forEach { name ->
                assertTrue("destination $name missing after leaving display, texts=$texts", texts.any { it.contains(name) })
            }
        }
    }

    private fun withDisplay(
        demo: Boolean,
        twoPane: Boolean,
        theme: LabDeckThemeMode = LabDeckThemeMode.Dark,
        keepAwake: String = "WHILE_PLUGGED_IN",
        pluggedIn: Boolean = false,
        block: (View, MainActivity) -> Unit,
    ) {
        val app = ApplicationProvider.getApplicationContext<LabDeckApplication>()
        runBlocking {
            app.container.settings.clearAll()
            app.container.settings.setOnboardingDone(true)
            app.container.settings.setAppLock(false)
            app.container.settings.setDemoMode(demo)
            app.container.settings.setTheme(theme)
            app.container.settings.setFlagSecure(true)
            app.container.settings.setDisplayKeepAwake(keepAwake)
        }
        SessionLock.resetForTest()
        SessionLock.enabledNow = { false }
        SessionLock.unlock()
        setPluggedIn(pluggedIn)
        if (twoPane) publisher.overrideWindowLayoutInfo(TestFolds.empty())
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        if (twoPane) publisher.overrideWindowLayoutInfo(TestFolds.empty())
        val activity = controller.get()
        val view = activity.window.decorView
        repeat(30) {
            idle()
            draw(view)
            if (textsOf(view).any { it.contains("Your homelab") || it.contains(if (demo) "Sample display" else "Display mode") }) return@repeat
            scrollDown(view)
        }
        waitForVisible(view, if (demo) "Sample display" else "Display mode")
        clickLabel(view, if (demo) "Sample display" else "Display mode")
        idle()
        waitForVisible(view, "Exit display")
        scrollToTop(view)
        try {
            block(view, activity)
        } finally {
            controller.pause().stop().destroy()
            idle()
        }
    }

    private fun setPluggedIn(pluggedIn: Boolean) {
        val app = ApplicationProvider.getApplicationContext<LabDeckApplication>()
        val manager = app.getSystemService(BatteryManager::class.java)
        shadowOf(manager).setIsCharging(pluggedIn)
    }

    private fun waitFor(view: View, needle: String) = waitForVisible(view, needle)

    private fun waitForVisible(view: View, needle: String) {
        repeat(24) {
            idle()
            if (onScreen(view, needle) || textsOf(view).any { it.contains(needle) }) {
                if (onScreen(view, needle)) return
            }
            if (textsOf(view).any { it.contains("Your homelab") || it.contains("Exit display") || it.contains(needle) }) {
                scrollDown(view)
            }
        }
        val texts = textsOf(view)
        assertTrue("did not find $needle, texts=$texts", texts.any { it.contains(needle) })
    }

    private fun onScreen(view: View, needle: String): Boolean {
        val nodes = readNodes(view)
        return nodes.any { node ->
            (node.texts.any { it.contains(needle) } || node.descriptions.any { it.contains(needle) }) &&
                node.bounds.width() > 0 &&
                node.bounds.height() > 0 &&
                node.bounds.top >= 0 &&
                node.bounds.bottom <= view.height + 8
        }
    }

    private fun capture(view: View): Shot {
        repeat(4) { idle() }
        val nodes = readNodes(view)
        val accessibility = readAccessibilityTexts(view)
        return Shot(draw(view), nodes, accessibility)
    }

    private fun textsOf(view: View): List<String> =
        readNodes(view).flatMap { it.texts + it.descriptions } + readAccessibilityTexts(view)

    private fun clickLabel(view: View, label: String) {
        if (composeClick(view, label)) return
        val root = view.createAccessibilityNodeInfo() ?: return tapLabel(view, label)
        fun walk(node: android.view.accessibility.AccessibilityNodeInfo): Boolean {
            val text = node.text?.toString().orEmpty()
            val description = node.contentDescription?.toString().orEmpty()
            val matches = text == label || description == label || text.contains(label)
            if (matches && (node.isClickable || node.actionList.any { it.id == android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK })) {
                node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                idle()
                idle()
                return true
            }
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                if (walk(child)) return true
            }
            if (matches) {
                var parent = node.parent
                while (parent != null) {
                    if (parent.isClickable) {
                        parent.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                        idle()
                        idle()
                        return true
                    }
                    parent = parent.parent
                }
            }
            return false
        }
        if (!walk(root)) tapLabel(view, label)
    }

    private fun composeClick(view: View, label: String): Boolean {
        val matches = mutableListOf<SemanticsNode>()
        fun walk(node: SemanticsNode) {
            val texts = node.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
            val descriptions = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            if (texts.any { it.contains(label) } || descriptions.any { it.contains(label) }) matches += node
            node.children.forEach(::walk)
            runCatching {
                val getter = node.javaClass.methods.first { it.name.startsWith("getUnmergedChildren") }
                @Suppress("UNCHECKED_CAST")
                (getter.invoke(node) as List<SemanticsNode>).forEach(::walk)
            }
        }
        findComposeViews(view).forEach { compose ->
            val owner = compose.javaClass.methods.first { it.name == "getSemanticsOwner" }.invoke(compose)
            val root = owner!!.javaClass.methods.first { it.name == "getRootSemanticsNode" }.invoke(owner) as SemanticsNode
            walk(root)
        }
        val target = matches.firstOrNull { it.config.getOrNull(SemanticsActions.OnClick) != null }
            ?: matches.firstOrNull()
            ?: return false
        var current: SemanticsNode? = target
        while (current != null) {
            val click = current.config.getOrNull(SemanticsActions.OnClick)?.action
            if (click != null && click.invoke()) {
                idle()
                idle()
                return true
            }
            current = current.parent
        }
        return false
    }

    private fun tapLabel(view: View, label: String) {
        val nodes = readNodes(view)
        val target = nodes.filter { node ->
            (node.texts.any { it.contains(label) } || node.descriptions.any { it.contains(label) }) &&
                node.bounds.width() > 0 &&
                node.bounds.height() > 0 &&
                node.bounds.top >= 0 &&
                node.bounds.bottom <= view.height + 8
        }.minByOrNull { it.bounds.top } ?: return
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

    private fun scrollToTop(view: View) {
        repeat(8) {
            val scroll = readNodes(view).filter { it.scrollBy != null }.maxByOrNull { it.bounds.height() } ?: return
            val moved = scroll.scrollBy?.invoke(0f, -(view.height).toFloat()) == true
            idle()
            if (!moved) return
        }
    }

    private fun scrollDown(view: View): Boolean {
        val scroll = readNodes(view).filter { it.scrollBy != null }.maxByOrNull { it.bounds.width() } ?: return false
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
            for (index in 0 until view.childCount) findComposeViews(view.getChildAt(index), out)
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
            scrollBy = scroll,
        )
        val children = runCatching {
            val getter = node.javaClass.methods.first { it.name.startsWith("getUnmergedChildren") }
            @Suppress("UNCHECKED_CAST")
            getter.invoke(node) as List<SemanticsNode>
        }.getOrNull()
        (if (!children.isNullOrEmpty()) children else node.children).forEach { collectNodes(it, offsetX, offsetY, out) }
    }

    private fun readAccessibilityTexts(view: View): List<String> {
        val root = view.createAccessibilityNodeInfo() ?: return emptyList()
        val out = mutableListOf<String>()
        fun walk(node: android.view.accessibility.AccessibilityNodeInfo) {
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let { out += it }
            node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { out += it }
            for (index in 0 until node.childCount) node.getChild(index)?.let(::walk)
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
        val scrollBy: ((Float, Float) -> Boolean)?,
    )

    private class Shot(
        val bitmap: Bitmap,
        val nodes: List<NodeSnap>,
        accessibility: List<String>,
    ) {
        private val texts = (nodes.flatMap { it.texts + it.descriptions } + accessibility).distinct()

        fun save(name: String) {
            val dir = File(
                System.getProperty("labdeck.displayScreenshots")
                    ?: System.getenv("LABDECK_DISPLAY_SCREENSHOTS")
                    ?: "build/display-screenshots",
            )
            dir.mkdirs()
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }

        fun assertSampleDisplay() {
            assertTrue("sample display banner missing, texts=$texts", texts.any { it.contains("Sample display") })
            assertTrue(texts.any { it.contains("Nothing is checked on the network") })
            assertTrue("health banner missing, texts=$texts", texts.any { it.contains("down") || it.contains("All clear") })
            listOf("Example desktop", "Example home", "Example monitor", "Example router", "Example server").forEach { name ->
                assertTrue("service $name missing, texts=$texts", texts.any { it.contains(name) })
            }
            assertTrue(texts.any { it == "Up" || it.contains("Up") })
            assertTrue(texts.any { it == "Down" || it.contains("Down") })
            assertTrue("Exit display missing, texts=$texts", texts.any { it.contains("Exit display") })
        }

        fun assertNoClippedNames() {
            listOf("Example desktop", "Example home", "Example monitor", "Example router", "Example server").forEach { name ->
                val labels = nodes.filter { it.texts == listOf(name) && it.layoutWidth != null }
                labels.forEach { label ->
                    assertFalse("service $name overflowed", label.overflow == true)
                    assertTrue(
                        "service $name clipped: bounds=${label.bounds} layout=${label.layoutWidth}",
                        label.bounds.width() + 4 >= (label.layoutWidth ?: 0),
                    )
                }
            }
        }

        fun assertExitReachable() {
            assertTrue("Exit display missing, texts=$texts", texts.any { it.contains("Exit display") })
            val exit = nodes.filter { node ->
                (node.texts.any { it.contains("Exit display") } || node.descriptions.any { it.contains("Exit display") }) &&
                    node.bounds.height() > 0
            }.minByOrNull { it.bounds.top } ?: return
            assertTrue(
                "Exit display is off screen, bounds=${exit.bounds} bitmap=${bitmap.width}x${bitmap.height}",
                exit.bounds.top >= -8 && exit.bounds.bottom <= bitmap.height + 8,
            )
        }
    }
}
