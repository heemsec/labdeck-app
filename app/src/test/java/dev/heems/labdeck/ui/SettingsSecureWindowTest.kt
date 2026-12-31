package dev.heems.labdeck.ui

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
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ApplicationProvider
import dev.heems.labdeck.LabDeckApplication
import dev.heems.labdeck.MainActivity
import dev.heems.labdeck.security.SessionLock
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi")
class SettingsSecureWindowTest {
    @Test
    fun settingsScreenIsNotSecureWhenPassphraseFieldsAreEmpty() {
        withUnlockedApp { activity ->
            tapLabel(activity.window.decorView, "Settings")
            waitForText(activity.window.decorView, "Export passphrase")
            assertEquals(
                0,
                activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE,
            )
        }
    }

    @Test
    fun settingsScreenIsSecureWhileAPassphraseIsTyped() {
        withUnlockedApp { activity ->
            val view = activity.window.decorView
            tapLabel(view, "Settings")
            waitForText(view, "Export passphrase")
            setFieldText(view, "Export passphrase", "twelve-chars!")
            idle()
            assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
            setFieldText(view, "Export passphrase", "")
            idle()
            assertEquals(0, activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    @Test
    fun devicesScreenIsSecureWhileATokenIsTyped() {
        withUnlockedApp { activity ->
            val view = activity.window.decorView
            tapLabel(view, "Devices")
            waitForText(view, "Long-lived token")
            assertEquals(0, activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)
            setFieldText(view, "Long-lived token", "example-token")
            idle()
            assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        }
    }

    private fun withUnlockedApp(block: (MainActivity) -> Unit) {
        val app = ApplicationProvider.getApplicationContext<LabDeckApplication>()
        runBlocking {
            app.container.settings.clearAll()
            app.container.settings.setOnboardingDone(true)
            app.container.settings.setAppLock(false)
        }
        SessionLock.resetForTest()
        SessionLock.enabledNow = { false }
        SessionLock.unlock()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        try {
            waitForText(activity.window.decorView, "Dashboard")
            block(activity)
        } finally {
            controller.pause().stop().destroy()
            idle()
        }
    }

    private fun waitForText(view: View, text: String) {
        repeat(30) {
            idle()
            if (textsOf(view).any { it.contains(text) }) return
            scrollDown(view)
        }
        assertTrue("missing $text, texts=${textsOf(view)}", textsOf(view).any { it.contains(text) })
    }

    private fun tapLabel(view: View, label: String) {
        val target = semantics(view).firstOrNull { label in it.texts } ?: return
        val x = (target.bounds.left + target.bounds.right) / 2f
        val y = (target.bounds.top + target.bounds.bottom) / 2f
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

    private fun setFieldText(view: View, label: String, value: String) {
        waitForText(view, label)
        val node = semantics(view).firstOrNull { label in it.texts || it.texts.any { text -> text.contains(label) } }
            ?: error("missing field $label")
        val setText = node.node.config.getOrNull(SemanticsActions.SetText)?.action
            ?: error("no SetText on $label")
        assertTrue(setText(AnnotatedString(value)))
        idle()
    }

    private fun scrollDown(view: View) {
        val scroll = semantics(view).mapNotNull { it.scrollBy }.firstOrNull() ?: return
        scroll(0f, (view.height / 2).toFloat())
        idle()
    }

    private fun textsOf(view: View): List<String> = semantics(view).flatMap { it.texts }

    private fun semantics(view: View): List<NodeSnap> {
        val nodes = mutableListOf<NodeSnap>()
        findComposeViews(view).forEach { compose ->
            val owner = compose.javaClass.methods.first { it.name == "getSemanticsOwner" }.invoke(compose)
            val root = owner!!.javaClass.methods.first { it.name == "getRootSemanticsNode" }.invoke(owner) as SemanticsNode
            collect(root, nodes)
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

    private fun collect(node: SemanticsNode, out: MutableList<NodeSnap>) {
        val texts = node.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty() +
            node.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty().let { if (it.isEmpty()) emptyList() else listOf(it) }
        out += NodeSnap(
            node = node,
            texts = texts,
            bounds = node.boundsInRoot,
            scrollBy = node.config.getOrNull(SemanticsActions.ScrollBy)?.action,
        )
        val children = runCatching {
            val getter = node.javaClass.methods.first { it.name.startsWith("getUnmergedChildren") }
            @Suppress("UNCHECKED_CAST")
            getter.invoke(node) as List<SemanticsNode>
        }.getOrNull()
        (if (!children.isNullOrEmpty()) children else node.children).forEach { collect(it, out) }
    }

    private fun idle() {
        shadowOf(Looper.getMainLooper()).idle()
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    private class NodeSnap(
        val node: SemanticsNode,
        val texts: List<String>,
        val bounds: androidx.compose.ui.geometry.Rect,
        val scrollBy: ((Float, Float) -> Boolean)?,
    )
}
