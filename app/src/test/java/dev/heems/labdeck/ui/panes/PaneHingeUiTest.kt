package dev.heems.labdeck.ui.panes

import android.graphics.Rect
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.window.testing.layout.WindowLayoutInfoPublisherRule
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h800dp-mdpi")
class PaneHingeUiTest {
    private val publisher = WindowLayoutInfoPublisherRule()
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(publisher).around(compose)

    @Test
    fun noFoldingFeatureKeepsTheListAtFortyTwoPercent() {
        showSplit()
        publisher.overrideWindowLayoutInfo(TestFolds.empty())
        compose.waitForIdle()
        compose.onNodeWithTag("list").assertWidthIsEqualTo(400.dp)
        compose.onNodeWithTag("gap").assertWidthIsEqualTo(24.dp)
    }

    @Test
    fun aFakeVerticalFoldingFeatureMovesTheListToTheHinge() {
        showSplit()
        val feature = TestFolds.vertical(Rect(0, 0, 1280, 800), 640, 40)
        publisher.overrideWindowLayoutInfo(TestFolds.layout(feature))
        compose.waitForIdle()
        compose.onNodeWithTag("list").assertWidthIsEqualTo(540.dp)
        compose.onNodeWithTag("gap").assertWidthIsEqualTo(40.dp)
    }

    @Test
    fun aFakeTabletopFoldStaysOnePane() {
        showSplit()
        val feature = TestFolds.horizontal(Rect(0, 0, 1280, 800), 400, 40)
        publisher.overrideWindowLayoutInfo(TestFolds.layout(feature))
        compose.waitForIdle()
        compose.onNodeWithTag("list").assertWidthIsEqualTo(1280.dp)
        compose.onNodeWithTag("gap").assertWidthIsEqualTo(0.dp)
    }

    private fun showSplit() {
        compose.setContent {
            val pane = rememberLabDeckPane()
            Row {
                Box(Modifier.testTag("list").width(pane.listDp.dp).height(8.dp))
                Box(Modifier.testTag("gap").width(pane.spacerDp.dp).height(8.dp))
            }
        }
        compose.waitForIdle()
    }
}
